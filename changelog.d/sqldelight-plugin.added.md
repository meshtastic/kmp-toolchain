- sqldelight: a new plugin. It compiles a module's `.sq` files into its common sources, `./kotlin check sqldelight`
  verifies the `.sqm` migrations against the `.db` schema snapshots as the Gradle plugin does, and
  `./kotlin do generateSqlDelightSchema` writes a snapshot. It reads the SQLDelight compiler from the consumer's
  catalog, and not through SQLDelight's Gradle plugin artifact, so no Gradle dependency reaches the build.
