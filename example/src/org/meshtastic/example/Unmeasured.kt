// SPDX-License-Identifier: GPL-3.0-or-later
package org.meshtastic.example

/** No test calls this: Kover's `excludes` keeps it out of the report. */
internal object Unmeasured {
    fun value(name: String): Int = name.length * 2
}
