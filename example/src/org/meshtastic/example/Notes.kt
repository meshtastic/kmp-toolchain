// SPDX-License-Identifier: GPL-3.0-or-later
package org.meshtastic.example

import app.cash.sqldelight.db.SqlDriver
import org.meshtastic.example.internal.NoteDatabase

/** The schema version of the generated database: this compiles only when the sqldelight plugin's sources do. */
internal val noteSchemaVersion: Long get() = NoteDatabase.Schema.version

/** Creates the note tables through [driver]: a type from a dependency, which the dokka plugin has to resolve. */
public fun createNoteSchema(driver: SqlDriver) {
    NoteDatabase.Schema.create(driver)
}
