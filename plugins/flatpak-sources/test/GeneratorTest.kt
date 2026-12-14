// SPDX-License-Identifier: GPL-3.0-or-later
package org.meshtastic.toolchain.flatpak

import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val CLI_SHA = "b1bbd3fa495771d4c0f1f35ad45d2457efbde68b0b4dadaa98cf8790db45e3f0"
private const val X64 = "12277af4957cd249dc7aa50017ddde967a826fa48971b2411752fefe48e5ca8b"
private const val ARM = "164c7293bc17dcd21e56f84778cacfe57501a66c7ad3265b7f9f36c4cd9ec1e0"
private const val CENTRAL = "https://repo1.maven.org/maven2"
private const val GOOGLE = "https://dl.google.com/dl/android/maven2"

private val WRAPPER = """
    kotlin_cli_version=0.15.0
    kotlin_cli_sha256=$CLI_SHA
    KOTLIN_CLI_DOWNLOAD_ROOT="${'$'}{KOTLIN_CLI_DOWNLOAD_ROOT:-https://packages.jetbrains.team/maven/p/amper/amper}"
""".trimIndent()

private val LAUNCHER = """
      zulu_version=25.38.201
      java_version=25.0.5.1
        "linux x64")      jre_sha256=$X64 ;;
        "linux aarch64")  jre_sha256=$ARM ;;
""".trimIndent()

private fun sha1(bytes: ByteArray) = MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }

private class FakeRemote(private val served: Map<String, ByteArray>) : Remote {
    override fun sha1(url: String) = served[url]?.let(::sha1)
    override fun exists(url: String) = url in served
}

private class Fixture {
    val root: Path = Files.createTempDirectory("flatpak-sources-test")
    val shared: Path = root.resolve("shared").createDirectories()
    val bootstrap: Path = root.resolve("bootstrap").createDirectories()

    init {
        val cli = bootstrap.resolve("kotlin-cli-0.15.0/bin").createDirectories()
        bootstrap.resolve("kotlin-cli-0.15.0/.flag").writeText(CLI_SHA)
        cli.resolve("launcher.sh").writeText(LAUNCHER)
    }

    fun file(rel: String, text: String): Path = shared.resolve(rel).also { it.parent.createDirectories(); it.writeText(text) }

    fun input(remote: Remote, settings: GeneratorSettings = settings(), catalog: String? = null) =
        GeneratorInput(shared, bootstrap, WRAPPER, settings, remote, catalog)
}

private fun settings(
    repositories: List<String> = listOf(CENTRAL, GOOGLE),
    probe: Boolean = true,
    downloadUrls: Map<String, String> = emptyMap(),
    skipDownloads: List<String> = emptyList(),
) = GeneratorSettings(repositories, "cache", listOf("-sources.jar"), true, true, probe, 2, downloadUrls, skipDownloads)

class GeneratorTest {
    @Test
    fun `an artifact maps to the first repository whose published sha1 matches the local bytes`() {
        val f = Fixture()
        val bytes = "androidx".toByteArray()
        f.file(".m2.cache/androidx/core/core/1.0.0/core-1.0.0.aar", "androidx")
        f.file(".m2.cache/androidx/core/core/1.0.0/core-1.0.0.aar.sha1", sha1(bytes))
        // Central serves a different file at the same coordinates; Google serves ours.
        val remote = FakeRemote(
            mapOf(
                "$CENTRAL/androidx/core/core/1.0.0/core-1.0.0.aar" to "other".toByteArray(),
                "$GOOGLE/androidx/core/core/1.0.0/core-1.0.0.aar" to bytes,
            ),
        )
        val sources = generate(f.input(remote)).sources
        val file = sources.single { it.type == "file" }
        assertEquals("$GOOGLE/androidx/core/core/1.0.0/core-1.0.0.aar", file.url)
        assertEquals("cache/shared/.m2.cache/androidx/core/core/1.0.0", file.dest)
        assertEquals("core-1.0.0.aar", file.destFilename)
        assertEquals(MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }, file.sha256)
        assertTrue(sources.any { it.type == "inline" && it.destFilename == "core-1.0.0.aar.sha1" })
    }

    @Test
    fun `a Central artifact carries the Apache mirror and unpacked directories are not artifacts`() {
        val f = Fixture()
        val bytes = "jar".toByteArray()
        f.file(".m2.cache/org/x/lib/1.0/lib-1.0.jar", "jar")
        f.file(".m2.cache/org/x/lib/1.0/lib-1.0/res/values.xml", "<r/>")
        f.file(".m2.cache/org/x/lib/1.0/lib-1.0-sources.jar", "src")
        val sources = generate(f.input(FakeRemote(mapOf("$CENTRAL/org/x/lib/1.0/lib-1.0.jar" to bytes)))).sources
        val file = sources.single { it.type == "file" }
        assertEquals(listOf("https://repo.maven.apache.org/maven2/org/x/lib/1.0/lib-1.0.jar"), file.mirrorUrls)
    }

    @Test
    fun `an artifact no repository serves and a snapshot fail the run instead of shortening it`() {
        val f = Fixture()
        f.file(".m2.cache/org/x/lost/1.0/lost-1.0.jar", "x")
        f.file(".m2.cache/org/x/snap/1.0-SNAPSHOT/snap-1.0-SNAPSHOT.jar", "x")
        val served = mapOf("$CENTRAL/org/x/snap/1.0-SNAPSHOT/snap-1.0-SNAPSHOT.jar" to "x".toByteArray())
        val e = assertFailsWith<GenerationFailed> { generate(f.input(FakeRemote(served))) }
        assertEquals(2, e.problems.size)
        assertTrue(e.problems.any { "lost-1.0.jar" in it })
        assertTrue(e.problems.any { "SNAPSHOT" in it })
    }

    @Test
    fun `the CLI and both Linux JREs are archives extracted in place with their flag files`() {
        val f = Fixture()
        val sources = generate(f.input(FakeRemote(emptyMap()))).sources
        val cli = sources.single { it.type == "archive" && "kotlin-cli" in it.dest }
        assertEquals("https://packages.jetbrains.team/maven/p/amper/amper/org/jetbrains/kotlin/kotlin-cli/0.15.0/kotlin-cli-0.15.0-dist.tgz", cli.url)
        assertEquals(0, cli.stripComponents)
        assertEquals(CLI_SHA, sources.single { it.dest == cli.dest && it.destFilename == ".flag" }.contents)
        val jres = sources.filter { it.type == "archive" && "zulu" in it.dest }.associateBy { it.onlyArches.single() }
        assertEquals("https://cdn.azul.com/zulu/bin/zulu25.38.201-ca-jre25.0.5.1-linux_x64.tar.gz", jres.getValue("x86_64").url)
        assertEquals(ARM, jres.getValue("aarch64").sha256)
        assertEquals(0, jres.getValue("aarch64").stripComponents)
    }

    @Test
    fun `a cached CLI whose flag differs from the wrapper's checksum fails`() {
        val f = Fixture()
        f.bootstrap.resolve("kotlin-cli-0.15.0/.flag").writeText("0".repeat(64))
        assertFailsWith<GenerationFailed> { generate(f.input(FakeRemote(emptyMap()))) }
    }

    @Test
    fun `a downloaded JDK maps through the catalog by checksum and keeps its meta file`() {
        val f = Fixture()
        val body = "jdk-archive"
        f.file("download.cache/ab12-OpenJDK21U.tar.gz", body)
        f.file("download.cache/ab12-OpenJDK21U.tar.gz.meta", "size:11\nsha256:x\n")
        val sha = MessageDigest.getInstance("SHA-256").digest(body.toByteArray()).joinToString("") { "%02x".format(it) }
        val catalog = """{"url": "https://example.org/jdk.tar.gz", "package_type": "targz", "sha256": "$sha"}"""
        val sources = generate(f.input(FakeRemote(emptyMap()), catalog = catalog)).sources
        assertEquals("https://example.org/jdk.tar.gz", sources.single { it.type == "file" }.url)
        assertEquals("ab12-OpenJDK21U.tar.gz.meta", sources.single { it.destFilename?.endsWith(".meta") == true }.destFilename)
    }

    @Test
    fun `a download no rule maps fails unless it is skipped`() {
        val f = Fixture()
        f.file("download.cache/ab12-node-v1.tar.gz", "n")
        assertFailsWith<GenerationFailed> { generate(f.input(FakeRemote(emptyMap()))) }
        val skipped = generate(f.input(FakeRemote(emptyMap()), settings(skipDownloads = listOf("node-")))).sources
        assertTrue(skipped.none { it.destFilename?.contains("node") == true })
        val mapped = generate(f.input(FakeRemote(emptyMap()), settings(downloadUrls = mapOf("node-v1.tar.gz" to "https://n/x")))).sources
        assertEquals("https://n/x", mapped.single { it.type == "file" }.url)
    }

    @Test
    fun `maven metadata is reproduced inline at the same relative path`() {
        val f = Fixture()
        f.file("caches/maven-metadata/org/x/lib/1.0/maven-metadata.xml", "<metadata/>")
        val inline = generate(f.input(FakeRemote(emptyMap()))).sources.single { it.destFilename == "maven-metadata.xml" }
        assertEquals("cache/shared/caches/maven-metadata/org/x/lib/1.0", inline.dest)
        assertEquals("<metadata/>", inline.contents)
    }

    @Test
    fun `manifest json escapes contents and lists every field`() {
        val json = listOf(inlineSource("a\"b\n", "d", "f"), Source("archive", "e", url = "u", sha256 = "s", stripComponents = 0, onlyArches = listOf("x86_64"))).toManifestJson()
        assertNotNull(Regex("\"contents\": \"a\\\\\"b\\\\n\"").find(json))
        assertTrue("\"strip-components\": 0" in json && "\"only-arches\": [\"x86_64\"]" in json)
    }
}
