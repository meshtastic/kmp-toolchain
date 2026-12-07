// SPDX-License-Identifier: GPL-3.0-or-later
package org.meshtastic.example

import kotlin.test.Test
import kotlin.test.assertEquals

class GreeterTest {
    // A comma in a commented-out name, like fun `greets, politely`(), is not a declaration.
    @Test
    fun greetsByName() {
        assertEquals("Hello, Ada!", Greeter().greet("Ada"))
    }

    @Test
    fun blankNameGreetsTheWorld() {
        assertEquals("Hi, world!", Greeter("Hi").greet(" "))
    }
}
