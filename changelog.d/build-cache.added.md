- `actions/kotlin-toolchain-build-cache-restore` and `-save` cache a job's `build/` from the default branch once a
  day and give build inputs content-derived mtimes, so a pull request recompiles only what it changed.
  `actions/prune-caches` deletes the Toolchain caches a newer save superseded.
