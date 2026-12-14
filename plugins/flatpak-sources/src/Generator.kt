// SPDX-License-Identifier: GPL-3.0-or-later
package org.meshtastic.toolchain.flatpak

import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.io.path.exists
import kotlin.io.path.extension
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.streams.asSequence

private const val CENTRAL = "https://repo1.maven.org/maven2"
private const val CENTRAL_MIRROR = "https://repo.maven.apache.org/maven2"
private const val JETBRAINS_JDK_FEED = "https://download.jetbrains.com/jdk/feed/v1/jdks.json.xz"
private val SIDECAR_EXTENSIONS = setOf("sha1", "sha256", "sha512", "md5", "flag", "lastUpdated", "lock", "tmp")

/** What a repository says about one URL; the only thing the generator asks the network. */
internal interface Remote {
    /** The SHA-1 the repository publishes for [url] (from `<url>.sha1`), or null when it has none. */
    fun sha1(url: String): String?

    /** Whether [url] is served at all. */
    fun exists(url: String): Boolean
}

internal class GeneratorInput(
    val sharedDir: Path,
    val bootstrapDir: Path,
    val wrapperText: String,
    val settings: GeneratorSettings,
    val remote: Remote,
    /** The decompressed `jdks.json` that maps a JDK archive's SHA-256 to its URL, or null when none is available. */
    val jdkCatalog: String?,
)

internal data class GeneratorSettings(
    val repositories: List<String>,
    val destPrefix: String,
    val excludeSuffixes: List<String>,
    val includeSidecars: Boolean,
    val includeMetadata: Boolean,
    val probe: Boolean,
    val concurrency: Int,
    val downloadUrls: Map<String, String>,
    val skipDownloads: List<String>,
)

internal class GeneratorResult(val sources: List<Source>, val envSnippet: String, val warnings: List<String>)

internal class GenerationFailed(val problems: List<String>) :
    IllegalStateException("flatpak-sources found ${problems.size} problem(s):\n" + problems.joinToString("\n") { "  - $it" })

internal fun generate(input: GeneratorInput): GeneratorResult {
    val problems = mutableListOf<String>()
    val warnings = mutableListOf<String>()
    val s = input.settings
    val sources = mutableListOf<Source>()
    sources += bootstrapSources(input, problems)
    sources += mavenSources(input, problems, warnings)
    sources += downloadSources(input, problems)
    if (s.includeMetadata) sources += metadataSources(input)
    if (problems.isNotEmpty()) throw GenerationFailed(problems)
    return GeneratorResult(sources.sortedWith(compareBy({ it.dest }, { it.destFilename })), envSnippet(s.destPrefix), warnings)
}

internal fun envSnippet(destPrefix: String): String = """
    # Build commands for the flatpak-builder module that stages flatpak-sources.json. The two directories are written to
    # during the build, so they must live in the build directory, as the staged sources do.
    export KOTLIN_CLI_NO_WELCOME_BANNER=1
    export KOTLIN_CLI_BOOTSTRAP_CACHE_DIR="${'$'}PWD/$destPrefix/bootstrap"
    export KOTLIN_SHARED_CACHE_DIR="${'$'}PWD/$destPrefix/shared"
    # Then run the packaging command the sources were generated from, for example:
    #   ./kotlin package -m desktopApp -f executable-jar
""".trimIndent() + "\n"

private fun sha256(path: Path): String = digest("SHA-256", path)

private fun digest(algorithm: String, path: Path): String {
    val md = MessageDigest.getInstance(algorithm)
    Files.newInputStream(path).use { input ->
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

private fun wrapperValue(text: String, key: String): String? =
    Regex("^$key=([A-Za-z0-9._+-]+)\\s*$", RegexOption.MULTILINE).find(text)?.groupValues?.get(1)

private fun bootstrapSources(input: GeneratorInput, problems: MutableList<String>): List<Source> {
    val version = wrapperValue(input.wrapperText, "kotlin_cli_version")
    val sha = wrapperValue(input.wrapperText, "kotlin_cli_sha256")
    if (version == null || sha == null) {
        problems += "the ./kotlin wrapper has no kotlin_cli_version / kotlin_cli_sha256 line"
        return emptyList()
    }
    val dest = "${input.settings.destPrefix}/bootstrap"
    val cliDir = input.bootstrapDir.resolve("kotlin-cli-$version")
    val flag = cliDir.resolve(".flag")
    if (!flag.exists() || flag.readText().trim() != sha) {
        problems += "KOTLIN_CLI_BOOTSTRAP_CACHE_DIR has no kotlin-cli-$version extracted with the wrapper's checksum: run ./kotlin once with it set"
        return emptyList()
    }
    val root = Regex("^KOTLIN_CLI_DOWNLOAD_ROOT=\"\\$\\{KOTLIN_CLI_DOWNLOAD_ROOT:-([^}]+)}\"", RegexOption.MULTILINE)
        .find(input.wrapperText)?.groupValues?.get(1)
    if (root == null) {
        problems += "the ./kotlin wrapper has no default KOTLIN_CLI_DOWNLOAD_ROOT"
        return emptyList()
    }
    val result = mutableListOf(
        // The wrapper extracts with `tar -x -C <dir>` (no top-level directory), so strip nothing.
        Source("archive", "$dest/kotlin-cli-$version", url = "$root/org/jetbrains/kotlin/kotlin-cli/$version/kotlin-cli-$version-dist.tgz", sha256 = sha, stripComponents = 0),
        inlineSource(sha, "$dest/kotlin-cli-$version", ".flag"),
    )
    result += jreSources(cliDir.resolve("bin/launcher.sh"), dest, problems)
    return result
}

/** The launcher names the JRE it runs the CLI with and carries every platform's checksum; the Linux ones are emitted. */
private fun jreSources(launcher: Path, dest: String, problems: MutableList<String>): List<Source> {
    if (!launcher.exists()) {
        problems += "$launcher is missing, so the CLI's JRE cannot be mapped"
        return emptyList()
    }
    val text = launcher.readText()
    val zulu = wrapperValue(text, "\\s*zulu_version")
    val java = wrapperValue(text, "\\s*java_version")
    if (zulu == null || java == null) {
        problems += "$launcher has no zulu_version / java_version line"
        return emptyList()
    }
    val arches = mapOf("x64" to "x86_64", "aarch64" to "aarch64")
    return arches.flatMap { (jreArch, flatpakArch) ->
        val sha = Regex("\"linux $jreArch\"\\)\\s+jre_sha256=([0-9a-f]{64})").find(text)?.groupValues?.get(1)
        if (sha == null) {
            problems += "$launcher has no linux $jreArch jre_sha256"
            emptyList()
        } else {
            val name = "zulu$zulu-ca-jre$java-linux_$jreArch"
            listOf(
                Source("archive", "$dest/$name", url = "https://cdn.azul.com/zulu/bin/$name.tar.gz", sha256 = sha, stripComponents = 0, onlyArches = listOf(flatpakArch)),
                Source("inline", "$dest/$name", ".flag", contents = sha, onlyArches = listOf(flatpakArch)),
            )
        }
    }
}

private class Artifact(val group: String, val artifact: String, val version: String, val file: Path, val relPath: String)

private fun findArtifacts(root: Path, s: GeneratorSettings): List<Artifact> {
    if (!root.isDirectory()) return emptyList()
    // <group dirs>/<artifactId>/<version>/<artifactId>-<version>[-classifier].<ext>; the directories the Toolchain
    // unpacks aars into sit beside the files and are not artifacts.
    return Files.walk(root).use { stream ->
        stream.asSequence().filter { it.isRegularFile() }.mapNotNull { file ->
            val rel = root.relativize(file)
            if (rel.nameCount < 4) return@mapNotNull null
            val version = rel.getName(rel.nameCount - 2).name
            val artifact = rel.getName(rel.nameCount - 3).name
            val name = file.name
            if (!name.startsWith("$artifact-$version") || file.extension in SIDECAR_EXTENSIONS) return@mapNotNull null
            if (s.excludeSuffixes.any { name.endsWith(it) }) return@mapNotNull null
            val group = (0 until rel.nameCount - 3).joinToString(".") { rel.getName(it).name }
            Artifact(group, artifact, version, file, rel.joinToString("/"))
        }.sortedBy { it.relPath }.toList()
    }
}

private fun mavenSources(input: GeneratorInput, problems: MutableList<String>, warnings: MutableList<String>): List<Source> {
    val s = input.settings
    val artifacts = findArtifacts(input.sharedDir.resolve(".m2.cache"), s)
    val pool = Executors.newFixedThreadPool(s.concurrency.coerceAtLeast(1))
    try {
        val tasks = artifacts.map { a -> Callable { resolve(a, input) } }
        val results = pool.invokeAll(tasks).map { it.get() }
        val out = mutableListOf<Source>()
        results.forEachIndexed { i, r ->
            val a = artifacts[i]
            when (r) {
                is Resolution.Found -> {
                    if (!r.verified) warnings += "${a.relPath}: served by ${r.repo} but the repository publishes no .sha1 to compare"
                    val dest = "${s.destPrefix}/shared/.m2.cache/${a.relPath.substringBeforeLast('/')}"
                    val mirrors = if (r.repo == CENTRAL) listOf("$CENTRAL_MIRROR/${a.relPath}") else emptyList()
                    out += fileSource(r.url, sha256(a.file), dest, a.file.name, mirrors)
                    if (s.includeSidecars) {
                        a.file.parent.listDirectoryEntries().filter {
                            it.isRegularFile() && it.name.startsWith("${a.file.name}.") && it.extension in setOf("sha1", "sha256", "sha512", "md5")
                        }.forEach { out += inlineSource(it.readText(), dest, it.name) }
                    }
                }
                is Resolution.Failed -> problems += "${a.relPath}: ${r.reason}"
            }
        }
        return out
    } finally {
        pool.shutdown()
    }
}

private sealed interface Resolution {
    class Found(val repo: String, val url: String, val verified: Boolean) : Resolution
    class Failed(val reason: String) : Resolution
}

private fun resolve(a: Artifact, input: GeneratorInput): Resolution {
    val s = input.settings
    if (a.version.endsWith("-SNAPSHOT")) {
        return Resolution.Failed("a SNAPSHOT has no stable URL to pin; depend on a release before generating")
    }
    val repos = s.repositories.map { it.trimEnd('/') }
    if (!s.probe) return Resolution.Found(repos.first(), "${repos.first()}/${a.relPath}", verified = false)
    val local by lazy { digest("SHA-1", a.file) }
    for (repo in repos) {
        val url = "$repo/${a.relPath}"
        val remote = input.remote.sha1(url)
        if (remote != null) {
            if (remote.equals(local, ignoreCase = true)) return Resolution.Found(repo, url, verified = true)
        } else if (input.remote.exists(url)) {
            return Resolution.Found(repo, url, verified = false)
        }
    }
    return Resolution.Failed("no repository in ${repos} serves these bytes")
}

private fun downloadSources(input: GeneratorInput, problems: MutableList<String>): List<Source> {
    val dir = input.sharedDir.resolve("download.cache")
    if (!dir.isDirectory()) return emptyList()
    val s = input.settings
    val dest = "${s.destPrefix}/shared/download.cache"
    val catalog = jdkUrlsBySha(input.jdkCatalog)
    val out = mutableListOf<Source>()
    for (file in dir.listDirectoryEntries().filter { it.isRegularFile() && it.extension != "meta" }.sortedBy { it.name }) {
        // `<10 hex>-<file name>`; the prefix is the Toolchain's and is reproduced as is.
        val plain = file.name.substringAfter('-')
        if (s.skipDownloads.any { plain.startsWith(it) }) continue
        val meta = dir.resolve(file.name + ".meta")
        val sha = sha256(file)
        val url = s.downloadUrls[plain] ?: catalog[sha] ?: builtInUrl(plain)
        if (url == null) {
            problems += "download.cache/${file.name}: no URL known; add `$plain=<url>` to downloadUrls, or its name to skipDownloads"
            continue
        }
        out += fileSource(url, sha, dest, file.name)
        if (meta.exists()) out += inlineSource(meta.readText(), dest, meta.name)
    }
    return out
}

private fun builtInUrl(name: String): String? = when {
    name == "jdks.json.xz" -> JETBRAINS_JDK_FEED
    else -> Regex("^junit-platform-console-standalone-(.+)\\.jar$").find(name)?.groupValues?.get(1)?.let {
        "$CENTRAL/org/junit/platform/junit-platform-console-standalone/$it/$name"
    }
}

private fun jdkUrlsBySha(catalog: String?): Map<String, String> {
    if (catalog == null) return emptyMap()
    val pair = Regex("\"url\"\\s*:\\s*\"([^\"]+)\"[^{}]*?\"sha256\"\\s*:\\s*\"([0-9a-f]{64})\"")
    return pair.findAll(catalog).associate { it.groupValues[2] to it.groupValues[1] }
}

private fun metadataSources(input: GeneratorInput): List<Source> {
    val root = input.sharedDir.resolve("caches/maven-metadata")
    if (!root.isDirectory()) return emptyList()
    return Files.walk(root).use { stream ->
        stream.asSequence().filter { it.isRegularFile() }.map { file ->
            val rel = root.relativize(file)
            val parent = rel.parent?.joinToString("/")
            val dest = "${input.settings.destPrefix}/shared/caches/maven-metadata" + (parent?.let { "/$it" } ?: "")
            inlineSource(file.readText(), dest, file.name)
        }.toList()
    }
}
