// SPDX-License-Identifier: GPL-3.0-or-later
package org.meshtastic.toolchain.lint

import java.nio.file.StandardOpenOption
import kotlin.concurrent.thread
import kotlin.io.path.createTempFile
import kotlin.io.path.deleteIfExists
import kotlin.io.path.outputStream
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals

class StartWhenNotBusyTest {
    // Only Linux refuses to run a file open for writing; on macOS the first start succeeds.
    @Test
    fun `a program still open for writing starts once it is closed`() {
        if (System.getProperty("os.name").startsWith("Windows")) return
        val script = createTempFile("busy", ".sh")
        try {
            script.writeText("#!/bin/sh\nexit 7\n")
            script.toFile().setExecutable(true)
            val writer = script.outputStream(StandardOpenOption.APPEND)
            val closer = thread {
                Thread.sleep(200)
                writer.close()
            }
            val exit = ProcessBuilder(script.toString()).startWhenNotBusy().waitFor()
            closer.join()
            assertEquals(7, exit)
        } finally {
            script.deleteIfExists()
        }
    }
}
