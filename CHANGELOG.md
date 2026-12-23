# Changelog

All notable changes are documented here. The format is based on
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.3.6] - 2026-12-23

### Added

- `lint` takes `ktrs: true`, which runs ktlint and ktfmt through [ktrs](https://github.com/Hexay/ktrs)'s native binary
  instead of on the JVM. It is off by default and changes neither the findings nor the formatting.

### Changed

- `lint` with `ktfmt` set runs ktfmt 0.65.1 instead of 0.64, which breaks some chained calls onto new lines and adds a
  trailing comma after a single argument on its own line. Run `./kotlin do lintFormat` after syncing.
- `lint` runs ktlint 2.0.0 instead of 1.8.0. It adds findings, mostly for `class-signature`, `function-signature` and
  `when-entry-bracing`. Run `./kotlin do lintFormat` after syncing.

### Fixed

- `aboutlibraries` reads a dependency with a classifier (`group:artifact:version:natives-linux`) at its version.
  It took the classifier for the version and failed with "no POM".
- `toolchain-update.yml` opens a pull request only when the Kotlin Toolchain version changes. An edited comment in a
  wrapper opened one every night at the version already in use.

## [0.3.5] - 2026-12-17

### Added

- `aboutlibraries` is a new plugin: `./kotlin do aboutLibraries` writes a module's `aboutlibraries.json` from its
  runtime dependencies and their POMs, and `./kotlin check aboutlibraries` fails when the committed file differs.
- `actions/kotlin-toolchain-build-cache-restore` and `-save` cache a job's `build/` from the default branch once a
  day and give build inputs content-derived mtimes, so a pull request recompiles only what it changed.
  `actions/prune-caches` deletes the Toolchain caches a newer save superseded.

## [0.3.4] - 2026-12-16

### Fixed

- `lint` with `ktfmt` set formats its copies with the same `.editorconfig` settings as the sources, so a
  module's own `.editorconfig`, or a section anchored to a module path, no longer reports formatted files.

## [0.3.3] - 2026-12-16

### Added

- `flatpak-sources` is a new plugin: `./kotlin do flatpakSources` turns the Toolchain's CLI and Maven caches into a
  flatpak-builder sources file, so a Toolchain app builds on Flathub with no network. The build uses the JDK from a
  Flatpak SDK extension through `JAVA_HOME`, so no JDK is downloaded.

## [0.3.2] - 2026-12-15

### Fixed

- `kotlin-toolchain-test` also holds what a passing test prints after it finishes, as its coroutines wind down.

## [0.3.1] - 2026-12-15

### Changed

- `kotlin-toolchain-test` holds each test's stdout and stderr and prints it only when the test fails, after its
  `FAILED` line, as Gradle's test logging did; `test-output: all` prints every test's output as before.

## [0.3.0] - 2026-12-15

### Breaking

- `detekt` runs detekt 2.0.0-alpha.8 instead of 1.23.8. Rule and config names changed: a config written for 1.x
  needs updating, and a baseline is rewritten with `./kotlin do updateDetektBaseline`.

### Added

- `detekt` takes `composeRules: true`, which adds the Compose rules (io.nlopez.compose.rules).
- `dokka` takes `moduleName`, the name the pages show and `# Module` matches, and `sourceUrl`, which links each
  declaration to its line in the repository.
- `kotlin-toolchain-publish` takes `extra-bundles`: signed Central bundles the Toolchain does not build, such as a
  BOM, which it uploads and publishes with the modules, rehearses on a dry run, and uploads on a retry when repo1
  does not serve them yet.
- `lint` takes `ktfmt: kotlinlang | google | meta`, which formats with ktfmt before ktlint and checks the pair's output.

### Changed

- `kotlin-toolchain-setup` resolves from Google's Maven Central mirror, since Maven Central answers runners with
  429; `maven-central-mirror` sets another one, or `central` turns it off. List Maven Central as a repository for
  artifacts newer than the mirror's daily sync.
- `kotlin-toolchain-publish` builds the Central bundles with one documented
  `kotlin package --format=maven-central-bundle` instead of a `./kotlin task` per module; the bundle paths and
  every input and output are unchanged.

### Fixed

- `detekt` with `includeTests: false` skips the `src/test*` source sets of a `layout: maven-like` module, as it skips `test` directories.
- `kotlin-toolchain-setup` caches the Gradle the Toolchain runs for Android builds in `~/kotlin-cache/gradle` and
  retries a Maven Central 429 for up to 62s, so a short rate limit no longer fails an Android build.
- A release dry run's rehearsal sends the klibs.io notification of a module with `notifyKlibsIo` to the stand-in
  Portal instead of klibs.io, so a rehearsal never lists a version that was not released.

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

[Unreleased]: https://github.com/meshtastic/toolchain-plugins/compare/v0.3.6...HEAD
[0.3.6]: https://github.com/meshtastic/toolchain-plugins/compare/v0.3.5...v0.3.6
[0.3.5]: https://github.com/meshtastic/toolchain-plugins/compare/v0.3.4...v0.3.5
[0.3.4]: https://github.com/meshtastic/toolchain-plugins/compare/v0.3.3...v0.3.4
[0.3.3]: https://github.com/meshtastic/toolchain-plugins/compare/v0.3.2...v0.3.3
[0.3.2]: https://github.com/meshtastic/toolchain-plugins/compare/v0.3.1...v0.3.2
[0.3.1]: https://github.com/meshtastic/toolchain-plugins/compare/v0.3.0...v0.3.1
[0.3.0]: https://github.com/meshtastic/toolchain-plugins/compare/v0.2.1...v0.3.0
[0.2.1]: https://github.com/meshtastic/toolchain-plugins/compare/v0.2.0...v0.2.1
[0.2.0]: https://github.com/meshtastic/toolchain-plugins/compare/v0.1.2...v0.2.0
[0.1.2]: https://github.com/meshtastic/toolchain-plugins/compare/v0.1.1...v0.1.2
[0.1.1]: https://github.com/meshtastic/toolchain-plugins/compare/v0.1.0...v0.1.1
[0.1.0]: https://github.com/meshtastic/toolchain-plugins/releases/tag/v0.1.0
