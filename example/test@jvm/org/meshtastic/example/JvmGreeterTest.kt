// SPDX-License-Identifier: GPL-3.0-or-later
package org.meshtastic.example

import kotlin.test.Test
import kotlin.test.assertEquals

// detekt's defaults exempt tests from MagicNumber, and the JVM accepts commas in test names.
class JvmGreeterTest {
    @Test
    fun `greets a long name, on the JVM`() {
        assertEquals(48, Greeter().greet("x".repeat(40)).length)
    }
}
