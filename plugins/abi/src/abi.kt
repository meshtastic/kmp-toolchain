// SPDX-License-Identifier: GPL-3.0-or-later
package org.meshtastic.toolchain.abi

import org.jetbrains.amper.plugins.ExecutionAvoidance
import org.jetbrains.amper.plugins.Input
import org.jetbrains.amper.plugins.Output
import org.jetbrains.amper.plugins.TaskAction
import org.jetbrains.kotlin.abi.tools.AbiFilters
import org.jetbrains.kotlin.abi.tools.AbiTools
import org.jetbrains.kotlin.abi.tools.KlibTarget
import java.nio.file.Path
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.relativeTo
import kotlin.io.path.useLines
import kotlin.io.path.walk
import kotlin.io.path.writeText

private val tools: AbiTools by lazy { AbiTools.getInstance(AbiTools::class.java.classLoader) }

private const val TARGETS_PREFIX = "// Targets: ["

/** The targets a committed klib dump covers, from its `// Targets: [a, b]` header; empty when there is no dump. */
internal fun baselineTargets(klibDump: Path): Set<String> {
    if (!klibDump.exists()) return emptySet()
    val header = klibDump.useLines { lines -> lines.firstOrNull { it.startsWith(TARGETS_PREFIX) } } ?: return emptySet()
    return header.removePrefix(TARGETS_PREFIX).substringBefore(']').split(',').map { it.trim() }.filter { it.isNotEmpty() }
        .toSet()
}

private fun apiDir(settings: Settings, moduleDir: String): Path = Path.of(moduleDir).resolve(settings.apiDir).normalize()

/**
 * Plugin references expose no Android or klib artifacts, so this reads the Toolchain's task directories. The Toolchain
 * builds Apple targets only on a Mac and skips them silently elsewhere, so a build that lacks a target the committed
 * klib dump covers is refused rather than dumped as if that target's API were removed.
 */
@TaskAction(executionAvoidance = ExecutionAvoidance.Disabled)
fun dumpAbi(
    settings: Settings,
    @Input(inferTaskDependency = false) buildTasksDir: Path,
    moduleName: String,
    moduleDir: String,
    @Output outDir: Path,
) {
    if (outDir.exists()) outDir.deleteRecursively()
    outDir.createDirectories()
    val filters = AbiFilters(emptySet(), emptySet(), emptySet(), settings.excludedAnnotations.toSet())

    fun jar(task: String): Path? = buildTasksDir.resolve("_${moduleName}_$task").takeIf { it.isDirectory() }
        ?.listDirectoryEntries("*.jar")?.singleOrNull()

    fun dumpJvm(jarFile: Path, to: Path) {
        to.parent.createDirectories()
        to.writeText(StringBuilder().also { tools.printJvmDump(it, listOf(jarFile.toFile()), filters) }.toString())
    }
    val jvm = jar("jarJvm")
    val android = jar("jarAndroidDebug")
    if (jvm != null) dumpJvm(jvm, outDir.resolve(if (android != null) "jvm/$moduleName.api" else "$moduleName.api"))
    if (android != null) dumpJvm(android, outDir.resolve("android/$moduleName.api"))

    val prefix = "_${moduleName}_compile"
    val klibs = if (!buildTasksDir.isDirectory()) emptyList() else buildTasksDir.listDirectoryEntries()
        .filter { it.isDirectory() && it.name.startsWith(prefix) && "Test" !in it.name && !it.name.endsWith("Release") }
        .mapNotNull { dir ->
            dir.resolve("$moduleName.klib").takeIf { it.exists() }
                ?.let { dir.name.removePrefix(prefix).removeSuffix("Debug").replaceFirstChar(Char::lowercase) to it }
        }
        .filter { (name, _) -> name != "jvm" && name != "android" && !name.startsWith("metadata") }
        .sortedBy { it.first }

    val klibName = "$moduleName.klib.api"
    val missing = baselineTargets(apiDir(settings, moduleDir).resolve(klibName)) - klibs.map { it.first }.toSet()
    check(missing.isEmpty()) {
        "the build has no klib for ${missing.sorted().joinToString()}, which $klibName covers. Run `./kotlin build` on " +
            "macOS first; to drop a target on purpose, delete $klibName and run `./kotlin do updateAbi`."
    }
    if (klibs.isNotEmpty()) {
        val merged = tools.createKlibDump()
        klibs.forEach { (name, klib) -> merged.merge(tools.extractKlibAbi(klib.toFile(), KlibTarget(name), filters)) }
        outDir.resolve(klibName).writeText(merged.print(StringBuilder()).toString())
    }
    println("dumped the ABI of $moduleName (${listOfNotNull(jvm, android).size} jar(s), ${klibs.size} klib targets)")
}

private fun dumps(root: Path): Map<String, Path> =
    if (!root.isDirectory()) emptyMap()
    else root.walk().filter { it.isRegularFile() && it.name.endsWith(".api") }
        .associateBy { it.relativeTo(root).toString().replace('\\', '/') }

/**
 * Fails when a built dump differs from the committed one, when a committed dump has no built counterpart, or when
 * built surface has no committed dump.
 */
@TaskAction(executionAvoidance = ExecutionAvoidance.Disabled)
fun checkAbi(settings: Settings, @Input builtDir: Path, moduleDir: String) {
    val built = dumps(builtDir)
    val baseline = dumps(apiDir(settings, moduleDir))
    // A published module always has surface, so an empty check is a module nothing was built for.
    check(built.isNotEmpty() || baseline.isNotEmpty()) { "nothing was built for this module: run `./kotlin build` first" }
    val problems = (built.keys + baseline.keys).sorted().mapNotNull { name ->
        val b = built[name]
        val c = baseline[name]
        when {
            b == null -> "$name is committed but was not built: run `./kotlin build` first, on a Mac for Apple targets"
            c == null -> "$name was built but is not committed"
            b.readText() != c.readText() -> "ABI changed in $name:\n" + tools.filesDiff(c.toFile(), b.toFile())
            else -> null
        }
    }
    check(problems.isEmpty()) { problems.joinToString("\n") + "\nrun `./kotlin do updateAbi` if the change is intended" }
    println("ABI matches ${baseline.size} committed dump(s)")
}

@TaskAction(executionAvoidance = ExecutionAvoidance.Disabled)
fun updateAbi(settings: Settings, @Input builtDir: Path, moduleDir: String) {
    val apiDir = apiDir(settings, moduleDir)
    dumps(apiDir).values.forEach { it.deleteIfExists() }
    dumps(builtDir).forEach { (name, file) ->
        val target = apiDir.resolve(name)
        target.parent.createDirectories()
        file.copyTo(target, overwrite = true)
    }
    println("wrote ${dumps(builtDir).keys.sorted().joinToString { "${apiDir.fileName}/$it" }}")
}
