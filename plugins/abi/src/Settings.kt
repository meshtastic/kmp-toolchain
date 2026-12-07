// SPDX-License-Identifier: GPL-3.0-or-later
package org.meshtastic.toolchain.abi

import org.jetbrains.amper.plugins.Configurable

@Configurable
interface Settings {
    /** Where the committed dumps live, relative to the module directory. */
    val apiDir: String get() = "api"

    /** Declarations annotated with any of these, by fully qualified name, stay out of the dumps. */
    val excludedAnnotations: List<String> get() = emptyList()
}
