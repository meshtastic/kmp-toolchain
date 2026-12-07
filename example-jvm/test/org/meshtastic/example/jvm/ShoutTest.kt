// SPDX-License-Identifier: GPL-3.0-or-later
package org.meshtastic.example.jvm

import kotlin.test.Test
import kotlin.test.assertEquals

class ShoutTest {
    @Test
    fun `shouts in capitals, with a bang`() {
        assertEquals("HI!", shout("hi"))
    }
}
