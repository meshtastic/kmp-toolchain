/*
 * Copyright 2000-2025 JetBrains s.r.o. and contributors. Use of this source code is governed by the Apache 2.0 license.
 * Modified for meshtastic/toolchain-plugins: scans every src and test directory, optional formatting rules.
 */
package org.jetbrains.amper.plugins.detekt

import org.jetbrains.amper.plugins.Classpath
import org.jetbrains.amper.plugins.ExecutionAvoidance
import org.jetbrains.amper.plugins.Input
import org.jetbrains.amper.plugins.Output
import org.jetbrains.amper.plugins.TaskAction
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Path
import kotlin.concurrent.thread
import kotlin.io.path.createParentDirectories
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.pathString

private enum class Mode { Check, Baseline, Format }

// Paths inside the module dir are plain strings: the Toolchain refuses nested task input and output paths.
@TaskAction(executionAvoidance = ExecutionAvoidance.Disabled)
fun runDetectForOutput(
    @Input settings: Settings,
    moduleDir: String,
    @Input detektClasspath: Classpath,
    @Output outputXmlReport: Path,
) = runDetekt(settings, Path.of(moduleDir), detektClasspath, outputXmlReport, Mode.Check)

@TaskAction(executionAvoidance = ExecutionAvoidance.Disabled)
fun runDetectForBaseline(@Input settings: Settings, moduleDir: String, @Input detektClasspath: Classpath) =
    runDetekt(settings, Path.of(moduleDir), detektClasspath, null, Mode.Baseline)

/** Rewrites the sources with the formatting rules' fixes; what it cannot fix it prints. */
@TaskAction(executionAvoidance = ExecutionAvoidance.Disabled)
fun runDetectForFormat(
    @Input settings: Settings,
    moduleDir: String,
    @Input detektClasspath: Classpath,
    @Output outputXmlReport: Path,
) {
    check(settings.formatting) { "detektFormat applies detekt's formatting rules: set formatting: true first" }
    runDetekt(settings, Path.of(moduleDir), detektClasspath, outputXmlReport, Mode.Format)
}

private fun sourceDirs(moduleDir: Path, includeTests: Boolean): List<Path> = moduleDir.listDirectoryEntries()
    .filter { dir ->
        dir.isDirectory() && listOfNotNull("src", "test".takeIf { includeTests })
            .any { dir.name == it || dir.name.startsWith("$it@") }
    }
    .sorted()

private fun runDetekt(
    settings: Settings,
    moduleDir: Path,
    detektClasspath: Classpath,
    outputXmlReport: Path?,
    mode: Mode,
) {
    val dirs = sourceDirs(moduleDir, settings.includeTests)
    if (dirs.isEmpty()) return
    outputXmlReport?.createParentDirectories()
    val baselineFile = moduleDir.resolve(settings.baselineFile)

    val args = buildList {
        add(DETEKT_MAIN_CLASS)
        add("--input")
        add(dirs.joinToString(",")) // detekt's --input is comma-separated
        settings.configFile?.let { add("--config"); add(it.pathString) }
        if (settings.buildUponDefaultConfig) add("--build-upon-default-config")
        if (mode == Mode.Baseline) {
            baselineFile.createParentDirectories()
            add("--create-baseline"); add("--baseline"); add(baselineFile.pathString)
        } else if (baselineFile.isRegularFile()) {
            add("--baseline"); add(baselineFile.pathString)
        }
        if (mode == Mode.Format) add("--auto-correct")
        if (outputXmlReport != null) { add("--report"); add("xml:$outputXmlReport") }
    }

    // The formatting jar enables its rule set just by being on the classpath, so it is left off unless asked for.
    val classpath = detektClasspath.resolvedFiles
        .filter { settings.formatting || !it.fileName.toString().startsWith("detekt-formatting") }
    val commandLine = buildList {
        add(ProcessHandle.current().info().command().orElse("java"))
        add("-cp")
        add(classpath.joinToString(File.pathSeparator))
        addAll(args)
    }
    val quiet = mode == Mode.Baseline
    val process = ProcessBuilder(commandLine)
        // detekt prints deprecated-JVM-feature warnings on this JRE, so stderr is shown only when detekt itself fails.
        .redirectOutput(if (quiet) ProcessBuilder.Redirect.DISCARD else ProcessBuilder.Redirect.PIPE)
        .start()
    val stderr = ByteArrayOutputStream()
    val errCapture = thread { process.errorStream.copyTo(stderr) }
    val capture = if (!quiet) thread { process.inputStream.copyTo(System.out) } else null
    val exitCode = process.waitFor()
    capture?.join()
    errCapture.join()

    // Exit code 2 means findings, already printed; anything else nonzero is detekt failing to run.
    if (exitCode != 0 && exitCode != 2) System.err.write(stderr.toByteArray())
    if (mode == Mode.Check) {
        check(exitCode == 0) { "Detekt terminated with code = $exitCode. See the log above for details." }
    } else {
        check(exitCode == 0 || exitCode == 2) { "Detekt terminated with code = $exitCode." }
    }
}

private const val DETEKT_MAIN_CLASS = "io.gitlab.arturbosch.detekt.cli.Main"
