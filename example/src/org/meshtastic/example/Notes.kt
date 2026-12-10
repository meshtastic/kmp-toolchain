// SPDX-License-Identifier: GPL-3.0-or-later
package org.meshtastic.example

import org.meshtastic.example.internal.NoteDatabase

/** The schema version of the generated database: this compiles only when the sqldelight plugin's sources do. */
internal val noteSchemaVersion: Long get() = NoteDatabase.Schema.version
