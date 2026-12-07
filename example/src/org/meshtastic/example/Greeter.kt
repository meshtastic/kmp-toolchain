// SPDX-License-Identifier: GPL-3.0-or-later
package org.meshtastic.example

/** Greets by name; the example the plugins check. */
public class Greeter(private val greeting: String = "Hello") {
    /** The greeting for [name], or for the world when [name] is blank. */
    public fun greet(name: String): String = "$greeting, ${name.ifBlank { "world" }}!"
}
