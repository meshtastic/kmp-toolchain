# AGENTS.md

Kotlin Toolchain (`./kotlin`) plugins that Meshtastic's Kotlin repos vendor, and the CI actions and reusable workflows
they pin by commit. Read the README first: it's the consumer contract.

## Layout

- `plugins/<ID>/`: one plugin each (`abi`, `aboutlibraries`, `lint`, `kover`, `dokka`, `detekt`, `sqldelight`,
  `flatpak-sources`). `detekt` is adapted from JetBrains' Apache-2.0 plugin and keeps that license; the rest are
  GPL-3.0-or-later, except the AboutLibraries-derived files `plugins/aboutlibraries/THIRD_PARTY.md` lists.
  `aboutlibraries` runs `./kotlin show dependencies` from inside its task, since the plugin API resolves no dependencies
  for a module's own platforms; its unit tests build fixture caches in a temp directory
  (`./kotlin test -p jvm -m aboutlibraries`).
  `plugins/sqldelight/src/app/cash/sqldelight/core/` is SQLDelight's own code, copied unchanged: never edit it, and
  copy it again when the catalog's `sqldelight` version moves (`plugins/sqldelight/THIRD_PARTY.md`).
  `flatpak-sources` has unit tests in `plugins/flatpak-sources/test/` over fixture cache trees built in a temp directory
  (`./kotlin test -p jvm -m flatpak-sources`); a fixture committed under a plugin ships to every consumer.
  `lint` has a unit test that can only fail on Linux (`./kotlin test -p jvm -m lint`).
- `example/` (KMP: jvm, linuxX64, wasmJs) and `example-jvm/` (JVM only): the modules CI runs every plugin against.
  `example/api/` holds the committed dumps and `example/sqldelight/` the database the `sqldelight` plugin compiles.
- `scripts/sync-toolchain-plugins.sh`: what consumers run to vendor plugins and check the lock.
- `kmp-library.json`: the Renovate preset the Kotlin repos extend. They read it from `main`, so a merge here reaches all of them at once.
- `actions/<NAME>/`: composite actions the Kotlin repos use at a pinned commit. `actions/changelog/changelog.sh` is the
  source of every repo's `scripts/changelog.sh`, this repo's included: change it there and copy it over.
- `.github/workflows/prepare-release.yml`, `toolchain-update.yml`, and `toolchain-plugins-update.yml` are reusable
  (`workflow_call`); `update-toolchain.yml` is this repo's own nightly caller.
- `.github/workflows/cut-release.yml` and `release.yml`: this repo's own release, through its reusable
  `prepare-release.yml`; see `RELEASING.md`.
- `.github/workflows/ci.yml`: the plugins against the examples, the action scripts' cases, and the sync script on
  Linux, macOS, and Windows. It uses the actions by local path, so a change to one is tested at head.

## Rules

- Consumers copy `plugins/<ID>/` byte for byte and verify it, so every file there ships. Nothing repo-specific
  goes in a plugin.
- A setting or command rename breaks consumers: keep the old one or record the break in a `breaking` fragment in `changelog.d/` (never edit `CHANGELOG.md` in a pull request).
- Plugin references expose no klib or Android artifacts, so `abi` reads the Toolchain's `build/tasks` directories;
  check its directory filters against a real build when the Toolchain changes.
- Prove a change with a case in an example module that fails without it.
- The sync script runs under bash 3.2 (macOS) and Git Bash (Windows): no bash 4 features, `shellcheck` clean.
- An action or reusable workflow is an interface too: consumers pin a commit, so a renamed input or output breaks them
  at their next pin bump. A script change gets a case in its `test.sh` that fails without it.
- Never move or delete a tag; see `RELEASING.md`.

## Commands

```shell
./kotlin build
./kotlin check abi lint detekt sqldelight aboutlibraries -m example -m example-jvm
./kotlin do updateAbi -m example      # after a deliberate change to the example's API
./kotlin do aboutLibraries -m example-jvm   # after a Kotlin bump: its committed list pins kotlin-stdlib
shellcheck actions/*/*.sh scripts/*.sh
actions/changelog/test.sh
actions/ci-scope/test.sh
actions/kotlin-toolchain-release/test.sh
actions/kotlin-toolchain-test/test.sh
```
