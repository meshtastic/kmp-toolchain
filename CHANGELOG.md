# Changelog

All notable changes are documented here. The format is based on
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.2.1] - 2026-12-11

### Added

- The CI actions and reusable workflows the Kotlin libraries share (`actions/`, `.github/workflows/prepare-release.yml`,
  `toolchain-update.yml`, `toolchain-plugins-update.yml`) live in this repo, renamed from `meshtastic/toolchain-plugins`
  to `meshtastic/kmp-toolchain`.

### Changed

- `dokka` runs Dokka 2.3.1.

### Fixed

- `abi` with `additionsAllowed` expands a dump's target aliases (`// Alias: ios => [iosArm64, iosX64]`) before
  comparing, so a declaration that gains the rest of a group is no longer reported as removed.
- `changelog.sh next` takes the nearest stable tag as its API floor when the newest version is untagged, not a
  prerelease tag, and a fragment file name containing a newline is an error.

## [0.2.0] - 2026-12-10

### Breaking

- dokka: the module needs a JVM platform. Enabled on a module without one, every `./kotlin` command fails with
  `Dependencies for JVM are not calculated`.

### Added

- abi: `excludedNames` keeps classes out of the dumps by fully qualified name, with the wildcards of KGP's
  `filters.exclude.byNames` (`**.internal.**`).
- dokka: `includes` names the Markdown files whose `# Module` and `# Package` sections go on the module and
  package pages.
- sqldelight: a new plugin. It compiles a module's `.sq` files into its common sources, `./kotlin check sqldelight`
  verifies the `.sqm` migrations against the `.db` schema snapshots as the Gradle plugin does, and
  `./kotlin do generateSqlDelightSchema` writes a snapshot. It reads the SQLDelight compiler from the consumer's
  catalog, and not through SQLDelight's Gradle plugin artifact, so no Gradle dependency reaches the build.

### Fixed

- dokka: the sources are read against the module's JVM runtime classpath, so a type from a dependency or the
  standard library resolves and keeps its type arguments. `./kotlin do dokka` builds the module's JVM jar first.

## [0.1.2] - 2026-12-07

### Fixed

- detekt: with `formatting: true`, the formatting rules run again. They took no defaults, so none of them were active.
- abi: `updateAbi` refuses to run when nothing was dumped, instead of deleting the committed baselines; dropping a
  target now says to clean and rebuild first.
- kover: the report applies `includes` and `excludes`, so an excluded class no longer counts as uncovered.
- dokka: each run starts from an empty output directory, so pages of removed declarations go.
- detekt: `updateDetektBaseline` prints detekt's output when it fails, which names a bad config property.
- lint: a commented-out test name is no longer checked as a declaration.
- abi: with `additionsAllowed`, a `// Targets:` line on the first declaration no longer replaces the dump's targets.
- sync: `--check` rejects a symlinked sync script, as it does a symlinked plugin file.

## [0.1.1] - 2026-12-07

### Added

- detekt: `sourceSets` limits which directories it reads.

### Changed

- lint: the test-name check skips modules whose `product` declares no native platform.

## [0.1.0] - 2026-12-07

### Added

- `abi`: JVM and merged klib ABI dumps in KGP's layout, `./kotlin check abi` and `./kotlin do updateAbi`, with
  `apiDir`, `excludedAnnotations` and `additionsAllowed`.
- `lint`: ktlint, license headers and Kotlin/Native-safe test names; `./kotlin do lintFormat`.
- `kover`: JVM coverage through `./kotlin test --jvm-args`.
- `dokka`: HTML API docs per module.
- `detekt`: every source and test directory, opt-in formatting rules, `test@*` exemptions in the defaults.
- `scripts/sync-toolchain-plugins.sh`: vendors plugins at a tag with a lock; `--check` and `--verify`.

[Unreleased]: https://github.com/meshtastic/toolchain-plugins/compare/v0.2.1...HEAD
[0.2.1]: https://github.com/meshtastic/toolchain-plugins/compare/v0.2.0...v0.2.1
[0.2.0]: https://github.com/meshtastic/toolchain-plugins/compare/v0.1.2...v0.2.0
[0.1.2]: https://github.com/meshtastic/toolchain-plugins/compare/v0.1.1...v0.1.2
[0.1.1]: https://github.com/meshtastic/toolchain-plugins/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/meshtastic/toolchain-plugins/releases/tag/v0.1.0
