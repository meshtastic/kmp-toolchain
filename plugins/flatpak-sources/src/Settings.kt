// SPDX-License-Identifier: GPL-3.0-or-later
package org.meshtastic.toolchain.flatpak

import org.jetbrains.amper.plugins.Configurable

@Configurable
interface Settings {
    /** Maven repositories in the order the project resolves from; an artifact maps to the first that serves it. */
    val repositories: List<String>
        get() = listOf(
            "https://repo1.maven.org/maven2",
            "https://dl.google.com/dl/android/maven2",
            "https://packages.jetbrains.team/maven/p/cmp/dev",
        )

    /** Output file, relative to the project root. The snippet is written next to it as `<name>.env.sh`. */
    val outputFile: String get() = "build/flatpak-sources.json"

    /** Directory in the build sandbox that holds the two caches, relative to the module's source root. */
    val destPrefix: String get() = "toolchain-cache"

    /** Artifact file-name suffixes left out; the offline build never reads them. */
    val excludeSuffixes: List<String> get() = listOf("-sources.jar", "-javadoc.jar")

    /** Whether the checksum sidecars the Toolchain wrote next to each artifact are reproduced. */
    val includeSidecars: Boolean get() = true

    /** Whether the Toolchain's `caches/maven-metadata` files are reproduced as inline sources. */
    val includeMetadata: Boolean get() = true

    /** When false every artifact maps to the first repository without asking it; use only for a dry look. */
    val probe: Boolean get() = true

    /** Concurrent repository probes. */
    val concurrency: Int get() = 16

    /** `<file name>=<url>` for a `download.cache` entry no built-in rule or JDK catalog entry maps. */
    val downloadUrls: List<String> get() = emptyList()

    /** File-name prefixes of `download.cache` entries the offline build does not need (node, xcbeautify, ...). */
    val skipDownloads: List<String> get() = emptyList()
}
