# Changelog

All notable changes are documented here. The format is based on
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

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

[Unreleased]: https://github.com/meshtastic/toolchain-plugins/compare/v0.1.2...HEAD
[0.1.2]: https://github.com/meshtastic/toolchain-plugins/compare/v0.1.1...v0.1.2
[0.1.1]: https://github.com/meshtastic/toolchain-plugins/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/meshtastic/toolchain-plugins/releases/tag/v0.1.0
