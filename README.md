# kmp-toolchain

[Kotlin Toolchain](https://github.com/JetBrains/kotlin-toolchain) plugins shared by Meshtastic's Kotlin repos. The
Toolchain can't consume a published plugin ([KTC-4871](https://youtrack.jetbrains.com/issue/KTC-4871)), so a
project vendors the sources at a tag or commit and checks them against a lock file. Each release is tested with the
Toolchain version in this repo's `kotlin` wrapper and the Kotlin version in `example/module.yaml`.

| Plugin | What it adds |
|---|---|
| `abi` | `./kotlin check abi` compares the ABI dumps with the committed ones, in KGP's layout (`api/<module>.api`, or `api/jvm/` and `api/android/` when the module has both, and `api/<module>.klib.api` merged over every klib target); `./kotlin do updateAbi` writes them. Refuses to run when the build lacks a target the committed klib dump covers, since the Toolchain builds Apple targets only on macOS. With `additionsAllowed: true` the check fails only when a declaration is removed or changed, on any target, so added surface needs no update. `excludedNames` keeps classes out of the dumps by name, with KGP's wildcards (`**.internal.**`; a root package named `internal` needs `internal.**`), and the klib dump also drops a top-level function whose qualified name matches. It reads klibs from `build/tasks`, which keeps a removed target's output until `./kotlin clean`. |
| `lint` | `./kotlin check lint`: ktlint (reads `.editorconfig`), a license header every file must open with, and test names Kotlin/Native accepts. `./kotlin do lintFormat` fixes formatting and stamps missing headers. The test-name check skips `test@jvm`, `test@android`, and web test directories, and modules whose `product` in `module.yaml` declares no native platform. |
| `kover` | JVM coverage: `./kotlin do koverAgent`, then `./kotlin test -p jvm --jvm-args="$(cat build/kover/<module>.jvm-args)"`, then `./kotlin do koverReport` writes `build/kover/<module>.xml` and an HTML report. `--jvm-args` applies to every module in the test run, so run one module at a time, from a path without spaces. |
| `dokka` | `./kotlin do dokka` writes HTML API docs for the module's common sources to `build/dokka/<module>`. It builds the module's JVM jar and reads the sources against its JVM runtime classpath, so types from dependencies and the standard library resolve, and the module needs a JVM platform: enabled on a module without one, every `./kotlin` command fails with `Dependencies for JVM are not calculated`. `includes` names the Markdown files whose `# Module` and `# Package` sections go on the module and package pages. |
| `sqldelight` | [SQLDelight](https://sqldelight.github.io/sqldelight/) for one database per module: compiles `<module>/sqldelight/**/*.sq` into the module's common sources on every build, `./kotlin check sqldelight` applies the `.sqm` migrations to each `.db` schema snapshot and fails when the result differs from the schema the `.sq` files declare or when a migration version is missing, and `./kotlin do generateSqlDelightSchema` writes the snapshot of the current schema. The check and the snapshot follow the Gradle plugin's `VerifyMigrationTask` and `GenerateSchemaTask`, and the generated code is the Gradle plugin's, byte for byte. |
| `detekt` | `./kotlin check detekt` over every `src*` and `test*` directory, so it needs no JVM target; `./kotlin do updateDetektBaseline`. Its defaults exempt `test@*` directories from the rules they exempt `test` from. With `formatting: true` it adds detekt's ktlint-based rules, an older ktlint than `lint` runs, and `./kotlin do detektFormat` applies their fixes. No type resolution: it would need each module's JVM compile first. Adapted from JetBrains' detekt plugin (Apache-2.0). |

`./kotlin check` with no names also runs the tests, so name the checks you want: `./kotlin check abi lint detekt`.

## Use

From the directory that holds your `project.yaml`, with `<TAG>` the
[latest release](https://github.com/meshtastic/kmp-toolchain/tags):

```shell
curl -fsSLO https://raw.githubusercontent.com/meshtastic/kmp-toolchain/<TAG>/scripts/sync-toolchain-plugins.sh
bash sync-toolchain-plugins.sh <TAG> abi lint kover dokka detekt sqldelight
rm sync-toolchain-plugins.sh
```

That copies each plugin into `plugins/`, the script into `scripts/`, and writes `plugins/toolchain-plugins.lock`.
Register each plugin in `project.yaml` (`plugins/<id>` under `modules`, `./plugins/<id>` under `plugins`) and enable
it in a module:

```yaml
plugins:
  abi:
    enabled: true
    apiDir: api                                  # the default, module-relative
    excludedAnnotations: [com.example.Internal]  # kept out of the dumps
    excludedNames: ["**.internal.**"]            # classes kept out by name; ** any run, * no dot, ? one character
    additionsAllowed: false                      # the default
  lint:
    enabled: true
    licenseHeader: ../config/license-header.txt  # `$YEAR` matches any year
    excludes: [Generated.kt]                     # file names left out
  kover:
    enabled: true
    includes: [com.example.*]        # classes measured; the default is every class
    excludes: [com.example.Generated]  # classes left out of the agent and the report
  dokka:
    enabled: true
    includes: [Module.md]            # the default is none; module-relative
  detekt:
    enabled: true
    configFile: detekt/detekt.yml   # optional
    buildUponDefaultConfig: true
    baselineFile: detekt/baseline.xml  # the default, module-relative
    includeTests: true              # the default
    sourceSets: [src, src@jvm]      # only these directories; the default is all
    formatting: false               # the default
  sqldelight:
    enabled: true
    databaseName: AppDatabase       # required: the generated class
    packageName: com.example.db     # required: its package, and the path of the .sq files under sqldelight/
    generateAsync: false            # the default; true for asynchronous drivers
    verifyMigrations: false         # the default; true compiles the .sqm files with the build and requires a snapshot
    verifyDefinitions: true         # the default
    deriveSchemaFromMigrations: false       # the default; true leaves the check and the snapshot nothing to do
    treatNullAsUnknownForEquality: false    # the default
    expandSelectStar: true                  # the default
    codegenExcludedColumns: []              # the default
    schemaOutputDir: sqldelight/databases   # the default, module-relative
```

The `abi` plugin reads `abi-tools` and `abi-tools-api` from your `gradle/libs.versions.toml`, at your Kotlin version.

The `sqldelight` plugin reads the SQLDelight compiler from the same catalog, at the version of the runtime your
module depends on: `sqldelight-compiler` (`app.cash.sqldelight:core`), `sqldelight-dialect` (the dialect the
compiler uses, such as `app.cash.sqldelight:sqlite-3-18-dialect`), `sqldelight-migrations`,
`sqldelight-migration-env`, `sqldelight-compiler-env`, and `sql-psi-environment` (`dev.lysine.sql-psi:environment`,
at the version that SQLDelight release builds against). This repo's catalog is a working set. Sources live in
`<module>/sqldelight/`: `.sq` files under the package path, and `.sqm` migrations and `.db` snapshots anywhere inside it.
It supports one database per module, with no dependencies on another module's database, and verifies migrations
for SQLite dialects only. With `deriveSchemaFromMigrations` the check and `generateSqlDelightSchema` have nothing
to compare, as in the Gradle plugin. The generated code needs `app.cash.sqldelight:runtime` in the module's
dependencies, `exported` when a public declaration exposes a generated type.

Later, `scripts/sync-toolchain-plugins.sh <TAG> <PLUGIN>...` updates the copies; the release it fetches does the
install, so the script and lock format move together. Name every vendored plugin; to drop one, delete its directory
first. In CI, `--check` fails when a vendored file is changed, added, missing, or a symlink, with no network, and
`--verify` also checks the lock against the recorded commit upstream, which catches a lock edited to match. Hashes
ignore carriage returns. Change a plugin here, not in the vendored copy.

## Shared CI

The Kotlin libraries (kzstd, kp1812, TAKPacket-SDK, the protobufs KMP package, and others) share their CI, release, and
update tooling from this repo. Pin every reference to a full commit SHA; each `action.yml` and workflow documents its
own inputs.

| Path | What it does |
| --- | --- |
| `actions/kotlin-toolchain-setup` | Restores the Toolchain and Kotlin/Native caches. |
| `actions/kotlin-toolchain-test` | Runs `./kotlin test`, annotates failures, and writes a job summary. |
| `actions/kotlin-toolchain-abi` | Compiles only the jars and klibs `./kotlin check abi` reads, then runs the check, so the macOS job needs no `./kotlin build` first. |
| `actions/ci-scope` | Decides whether the macOS and Windows jobs run: a pull request skips them when it changes only files they never read, a push to the default branch when they already passed on that commit. |
| `actions/changelog` | Checks the repo's `scripts/changelog.sh` equals the shared copy and validates `changelog.d` fragments; exports `CHANGELOG_SH`. |
| `actions/kotlin-toolchain-release` | Exports `RELEASE_CHECKS`, the release gates: green CI on the commit, no `-SNAPSHOT` dependency, wasm ids, Central bundle contents. |
| `actions/kotlin-toolchain-publish` | Stages and checks a release, uploads it with `publishingMode: manual`, compares the upload with the checked bundle and publishes through the Portal API. A dry run rehearses against a local stand-in Portal. |
| `.github/workflows/prepare-release.yml` | Opens a release PR that stamps the version (suggested by `changelog.sh next`) and cuts the changelog. Merging it runs the caller's `release.yml`. |
| `.github/workflows/toolchain-update.yml` | Opens a PR when `./kotlin update` moves the wrappers. |
| `.github/workflows/toolchain-plugins-update.yml` | Opens a PR when this repo tags a release. |

A caller of `prepare-release.yml`:

```yaml
on:
  workflow_dispatch:
    inputs:
      version:
        description: X.Y.Z, or empty to infer it from changelog.d
        required: false
jobs:
  prepare:
    permissions: { contents: write, pull-requests: write }
    uses: meshtastic/kmp-toolchain/.github/workflows/prepare-release.yml@<sha>
    with:
      version: ${{ inputs.version }}
      set-version: printf '%s\n' "$V" > VERSION
      app-client-id: ${{ vars.RELEASE_APP_CLIENT_ID }}
    secrets:
      APP_PRIVATE_KEY: ${{ secrets.RELEASE_APP_PRIVATE_KEY }}
```

Without the GitHub App, the release PR is opened with the workflow token and its checks don't start until it's closed
and reopened.

`changelog.sh` lives in `actions/changelog`; each repo keeps a byte-identical copy at `scripts/changelog.sh`, and a
change lands here first, then is synced with the new pin. The actions are used at a commit, not a release tag, so a
change to one needs no plugin release.

## Develop

`example/` enables every plugin and `example-jvm/` is a JVM-only module. CI runs them on Linux, including the
`additionsAllowed`, `excludedNames`, and broken-migration cases, and runs the sync script against a scratch project on
Linux, macOS, and Windows. Locally, run `./kotlin build`, `./kotlin check -m example`, and the `kover` and `dokka`
commands from the plugin table.

## Contributing

See [`CONTRIBUTING.md`](CONTRIBUTING.md); releases follow [`RELEASING.md`](RELEASING.md).

## License

GPL-3.0-or-later, except `plugins/detekt`, adapted from JetBrains' Apache-2.0 plugin, which keeps that license.
`plugins/sqldelight` follows two tasks of SQLDelight's Apache-2.0 Gradle plugin and carries its compiler
environment unchanged, under that license: see `plugins/sqldelight/THIRD_PARTY.md`.
