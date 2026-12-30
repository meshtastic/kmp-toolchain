# kmp-toolchain

[Kotlin Toolchain](https://github.com/JetBrains/kotlin-toolchain) plugins shared by Meshtastic's Kotlin repos, and the
CI actions and reusable workflows those repos pin. The Toolchain can't consume a published plugin
([KTC-4871](https://youtrack.jetbrains.com/issue/KTC-4871)), so a project vendors the plugin sources at a tag or commit
and checks them against a lock file. Each release is tested with the Toolchain version in this repo's `kotlin` wrapper
and the Kotlin version in `example/module.yaml`.

| Plugin | What it adds |
| --- | --- |
| [`abi`](#abi) | ABI dumps in the Kotlin Gradle plugin's layout, and a check against the committed ones |
| [`aboutlibraries`](#aboutlibraries) | The `aboutlibraries.json` an AboutLibraries screen reads, and a check against the committed one |
| [`detekt`](#detekt) | detekt over every source and test directory |
| [`dokka`](#dokka) | HTML API docs for the common sources |
| [`flatpak-sources`](#flatpak-sources) | A flatpak-builder sources file that rebuilds the Toolchain's caches with no network |
| [`kover`](#kover) | JVM test coverage reports |
| [`lint`](#lint) | ktlint, license headers, and test names Kotlin/Native accepts |
| [`sqldelight`](#sqldelight) | SQLDelight code generation and migration checks |

`./kotlin check` with no names also runs the tests, so name the checks you want, as in `./kotlin check abi lint detekt`.

## Install

Run these steps from the directory that holds your `project.yaml`.

1. Vendor the plugins you want, with `<TAG>` the [latest release](https://github.com/meshtastic/kmp-toolchain/tags):

   ```shell
   curl -fsSLO https://raw.githubusercontent.com/meshtastic/kmp-toolchain/<TAG>/scripts/sync-toolchain-plugins.sh
   bash sync-toolchain-plugins.sh <TAG> abi aboutlibraries detekt dokka flatpak-sources kover lint sqldelight
   rm sync-toolchain-plugins.sh
   ```

   The script copies each plugin into `plugins/`, copies itself into `scripts/`, and writes
   `plugins/toolchain-plugins.lock`.

2. In `project.yaml`, list each plugin under `modules` and under `plugins`, next to your own entries:

   ```yaml
   modules:
     - plugins/abi
   plugins:
     - ./plugins/abi
   ```

3. In the `module.yaml` of each module that uses a plugin, enable it:

   ```yaml
   plugins:
     abi:
       enabled: true
   ```

4. Run `./kotlin show checks` and `./kotlin show commands`. Each vendored plugin's checks and commands are listed
   against its id.

A plugin's settings go under its id, next to `enabled`. Each plugin's section lists them with their defaults. A
module-relative path resolves against the directory that holds `module.yaml`.

### Update the vendored plugins

`scripts/sync-toolchain-plugins.sh <TAG> <PLUGIN>...` replaces the copies with those at another tag or full commit SHA.
The release it fetches does the install, so the script and the lock format move together. Name every plugin you
vendor. To drop one, delete its directory first. Change a plugin in this repo, never in the vendored copy.

### Check the vendored plugins in CI

| Command | Fails when | Network |
| --- | --- | --- |
| `scripts/sync-toolchain-plugins.sh --check` | A vendored file differs from the lock, is a symlink, or isn't listed in it | Not needed |
| `scripts/sync-toolchain-plugins.sh --verify` | `--check` fails, or the lock doesn't match the recorded commit upstream | Needed |

`--verify` catches a lock edited to match changed files. Hashes ignore carriage returns.

## Plugins

### abi

`./kotlin check abi` compares the module's ABI dumps with the committed ones, and `./kotlin do updateAbi` writes them.
Both read what `./kotlin build` left in `build/tasks`, so run the build first. The dumps follow the Kotlin Gradle
plugin's layout:

- `api/<MODULE>.api` for the JVM jar, or `api/jvm/<MODULE>.api` and `api/android/<MODULE>.api` when the module has both.
- `api/<MODULE>.klib.api` for the klibs, merged over every klib target.

| Setting | Values | Default | Effect |
| --- | --- | --- | --- |
| `additionsAllowed` | `true`, `false` | `false` | The check fails only when a declaration is removed or changed. |
| `apiDir` | Module-relative path | `api` | Where the committed dumps live. |
| `excludedAnnotations` | Fully qualified annotation names | None | Declarations carrying any of them stay out of the dumps. |
| `excludedNames` | Class-name wildcards | None | Classes whose fully qualified name matches stay out of the dumps. |

```yaml
plugins:
  abi:
    enabled: true
    additionsAllowed: true
    excludedAnnotations: [com.example.InternalApi]
    excludedNames: ["**.internal.**"]
```

`additionsAllowed` suits generated APIs such as protobuf models, where a new field is routine. Added surface then
passes without an `updateAbi`, while a removal on any target still fails.

`excludedNames` takes the wildcards of the Kotlin Gradle plugin's `filters.exclude.byNames`. `**` matches any run of
characters, `*` any run without a dot, and `?` one character. `**.internal.**` drops every class in an `internal`
package below another package, and a root package named `internal` needs `internal.**`. The klib dump also drops a
top-level function whose qualified name matches. Quote a wildcard that starts with `*`, since YAML reads a leading `*`
as an alias.

The check refuses to run when the build lacks a target the committed klib dump covers. The Toolchain builds Apple
targets only on macOS, so on Linux that refusal stops a module with Apple targets. `build/tasks` keeps a removed
target's output until `./kotlin clean`.

The plugin reads `abi-tools` and `abi-tools-api` (`org.jetbrains.kotlin`) from your `gradle/libs.versions.toml`, at
your Kotlin version.

### aboutlibraries

[AboutLibraries](https://github.com/mikepenz/AboutLibraries) generates its library list with a Gradle plugin, so a
Toolchain app commits the `aboutlibraries.json` its screen loads. `./kotlin do aboutLibraries -m <MODULE>` writes it:
the task runs `./kotlin show dependencies` for the module's `platform` at runtime scope, reads each library's POM and
its parents from the Toolchain's Maven cache, fetching a library's own POM the cache lacks from `repositories`, and maps a platform
artifact such as `-android` or `-jvm` to its multiplatform root. The output matches what AboutLibraries 15.3.0's Gradle
plugin wrote in offline mode. `./kotlin check aboutlibraries -m <MODULE>` fails when the committed file differs, so run
the command after a dependency change and commit the result.

```shell
./kotlin build -m <MODULE>
./kotlin do aboutLibraries -m <MODULE>
```

Build first, so the cache holds the POMs. A library whose POMs name no license fails the run; give it a definition in
`configDir`, in AboutLibraries' format: `libraries/*.json` (an `::regex` suffix on `uniqueId` matches many) and
`licenses/*.json`, the latter also for a license whose text the run warns it lacks. The cache is
`KOTLIN_SHARED_CACHE_DIR`, or the Toolchain's default on macOS and Linux; on Windows set the variable.

| Setting | Values | Default | Effect |
| --- | --- | --- | --- |
| `configDir` | Project-relative path | None | Library and license definitions merged into the output; the run fails when it names no directory. |
| `outputFile` | Module-relative path | `resources/aboutlibraries.json` | Where the list goes. |
| `platform` | A `-p` platform name | `jvm` | Whose runtime dependencies are listed, such as `android` or `wasmJs`. |
| `repositories` | Maven repository URLs | Central, Google | Where a POM missing from the cache is fetched, in order, after `KOTLIN_DEFAULT_MAVEN_CENTRAL_URL` when set. |

### detekt

`./kotlin check detekt` runs detekt over every `src*` and `test*` directory, so the module needs no JVM target.
`./kotlin do updateDetektBaseline` writes the baseline. The plugin has no type resolution, which would need each
module's JVM compile first. It's adapted from JetBrains' detekt plugin, under Apache-2.0.

| Setting | Values | Default | Effect |
| --- | --- | --- | --- |
| `baselineFile` | Module-relative path | `detekt/baseline.xml` | The baseline the check reads when it exists. |
| `buildUponDefaultConfig` | `true`, `false` | `false` | Layers `configFile` on detekt's default config. |
| `composeRules` | `true`, `false` | `false` | Adds the [Compose rules](https://mrmans0n.github.io/compose-rules/), configured under `Compose:` in `configFile`. |
| `configFile` | Module-relative path | None | The detekt config. |
| `formatting` | `true`, `false` | `false` | Adds detekt's ktlint-based rules and the `detektFormat` command. |
| `includeTests` | `true`, `false` | `true` | Analyzes `test` and `test@*` directories (`src/test*` in a maven-like module, which `layout: maven-like` in its own `module.yaml` marks) as well as `src` and `src@*`. |
| `sourceSets` | Directory names, such as `[src, src@jvm, test]` | Every directory | Limits the analysis to these top-level directories; absent ones are skipped. In a maven-like module `src` covers `src/main` and `src/test`. |

```yaml
plugins:
  detekt:
    enabled: true
    configFile: detekt/detekt.yml
    buildUponDefaultConfig: true
```

detekt's default config exempts `test` directories from some rules. The plugin uses its own copy of that config, which
exempts `test@*` directories as well, when `configFile` is unset or `buildUponDefaultConfig` is `true`.

The plugin runs detekt 2, whose rule and config names differ from 1.x, so a config written for 1.x needs updating
and a baseline is rewritten with `./kotlin do updateDetektBaseline`.

With `formatting: true`, `./kotlin do detektFormat` applies the formatting rules' fixes. Those rules come from a different
ktlint than the one `lint` runs.

### dokka

`./kotlin do dokka` writes HTML API docs for the module's common sources to `build/dokka/<MODULE>`. Each run replaces
that directory, so pages of removed declarations don't linger.

| Setting | Values | Default | Effect |
| --- | --- | --- | --- |
| `includes` | Module-relative Markdown files | None | Their `# Module` and `# Package` sections go on the module and package pages. |
| `moduleName` | Any name | The module's name | The name the pages show, and the one `# Module <name>` must match. It also names the pages' top directory. |
| `sourceUrl` | The web URL of the module's `src` directory | None | Each declaration links to its line there. |

```yaml
plugins:
  dokka:
    enabled: true
    includes: [Module.md]
    moduleName: Example API
    sourceUrl: https://github.com/meshtastic/kmp-toolchain/blob/main/example/src
```

The plugin builds the module's JVM jar and reads the sources against its JVM runtime classpath, so types from
dependencies and the standard library resolve. The module needs a JVM platform. On a module without one, every
`./kotlin` command fails with `Dependencies for JVM are not calculated`.

### flatpak-sources

Flathub builds with no network, so a Toolchain app needs every download staged first. `./kotlin do flatpakSources` reads
the two directories the Toolchain keeps its downloads in and writes the `sources` file `flatpak-builder` consumes, the
Toolchain's counterpart to [gradle-flatpak-sources](https://github.com/meshtastic/gradle-flatpak-sources). Only what a
build downloaded is in them, so generate from a warm build against two empty directories, on Linux (the command fails
anywhere else). `JAVA_HOME` must name a JDK of the module's major version, such as the one from the
`org.freedesktop.Sdk.Extension.openjdk25` Flatpak SDK extension: the Toolchain only downloads its JDK feed and a JDK when
`JAVA_HOME` doesn't match, and an offline build can't. The module must not set `jdk.distributions`: that extension
reports its vendor as `Flathub`, which the Toolchain doesn't recognize, so it would provision a JDK instead.

```shell
export JAVA_HOME=/usr/lib/sdk/openjdk25/jvm/openjdk-25
export KOTLIN_CLI_BOOTSTRAP_CACHE_DIR="$(mktemp -d)" KOTLIN_SHARED_CACHE_DIR="$(mktemp -d)"
./kotlin package -m <MODULE> -f executable-jar
./kotlin do flatpakSources -m <MODULE>
```

It writes `build/flatpak-sources.json` and `build/flatpak-sources.env.sh`, and fails, listing every problem, rather than
write a short file. It reproduces:

- The Kotlin CLI distribution and the CLI's JRE for `x86_64` and `aarch64`, as `archive` sources with the `.flag` the
  wrapper checks. Their URLs and checksums come from the project's `kotlin` wrapper and the distribution's `launcher.sh`.
- Every artifact in `.m2.cache` as a `file` source at its cache path. The cache doesn't record where a file came from,
  so each is mapped to the first repository in `repositories` whose published `.sha1` matches the cached bytes. Files
  the Toolchain unpacks itself (aar contents) are skipped, a `SNAPSHOT` fails the run, and Central artifacts also get
  the `repo.maven.apache.org` mirror.
- The checksum sidecars next to each artifact, as `inline` sources: the Toolchain verifies against them and re-downloads
  an artifact that has none.
- `download.cache` entries (the JUnit console) with their `.meta` files. Anything else needs a `downloadUrls` entry or a
  `skipDownloads` prefix, and each URL must hash to the entry's name prefix, `sha256(url + "V1")`, or the run fails. A
  JDK or JDK feed in the cache fails the run: the warm build ran without a matching `JAVA_HOME`.

The artifacts are the ones the generating host resolved. A project whose dependencies select a per-architecture runtime
artifact needs one run on each architecture, with the two sources files merged.

| Setting | Values | Default | Effect |
| --- | --- | --- | --- |
| `repositories` | Maven repository URLs | Central, Google, JetBrains Compose dev, the Toolchain's own (plugin API) | The project's repositories in resolution order; add any other one the project resolves from, such as JitPack. |
| `outputFile` | Project-relative path | `build/flatpak-sources.json` | Where the sources file goes; the snippet is written beside it as `<name>.env.sh`. |
| `destPrefix` | Path | `toolchain-cache` | Where the two caches are staged, relative to the flatpak-builder module's source directory. |
| `javaHome` | Path | `/usr/lib/sdk/openjdk25/jvm/openjdk-25` | The `JAVA_HOME` the snippet exports in the sandbox. |
| `excludeSuffixes` | File-name suffixes | None | Artifacts left out; the Toolchain itself reads kotlin-stdlib's `-sources.jar`, so exclude only what the build is known not to read. |
| `probe` | `true`, `false` | `true` | `false` skips the repository checks and maps everything to the first repository. |
| `concurrency` | Number | `16` | Parallel repository checks. |
| `downloadUrls` | `<file name>=<url>` | None | URL for a `download.cache` entry nothing else maps. |
| `skipDownloads` | File-name prefixes | None | `download.cache` entries left out. |

`KOTLIN_CLI_BOOTSTRAP_CACHE_DIR` and `KOTLIN_SHARED_CACHE_DIR` must be set when the command runs.

Copy `build/flatpak-sources.json` and `build/flatpak-sources.env.sh` next to the Flatpak manifest. In the manifest, add
the JDK extension, list the sources file under a module, and source the snippet before the packaging command, which then
finds everything in the staged directories:

```yaml
sdk-extensions:
  - org.freedesktop.Sdk.Extension.openjdk25
modules:
  - name: app
    buildsystem: simple
    sources:
      - flatpak-sources.json
      - type: file
        path: flatpak-sources.env.sh
      - type: dir
        path: .
    build-commands:
      - . ./flatpak-sources.env.sh && ./kotlin package -m <MODULE> -f executable-jar
```

The Toolchain has no offline switch: the build is offline because the sandbox has no network and the caches are warm.

### kover

Kover measures JVM test coverage for one module at a time, with `<MODULE>` the module's name:

```shell
./kotlin do koverAgent -m <MODULE>
./kotlin test -m <MODULE> -p jvm --jvm-args="$(cat build/kover/<MODULE>.jvm-args)"
./kotlin do koverReport -m <MODULE>
```

1. `koverAgent` writes the agent's JVM argument to `build/kover/<MODULE>.jvm-args`.
2. The test run loads the agent, which records coverage.
3. `koverReport` writes `build/kover/<MODULE>.xml` and an HTML report, and prints both paths. It fails when no test run
   recorded coverage.

| Setting | Values | Default | Effect |
| --- | --- | --- | --- |
| `excludes` | Kover class-name wildcards | None | Classes left out of the recording and the report. |
| `includes` | Kover class-name wildcards | Every class | The classes measured. |

```yaml
plugins:
  kover:
    enabled: true
    includes: [com.example.*]
    excludes: [com.example.Generated]
```

`--jvm-args` applies to every module in the test run, which is why the test command names one. It also splits on
spaces, and the agent's argument holds the checkout's path, so that path can't contain a space.

### lint

`./kotlin check lint` runs three checks over the module's `src*` and `test*` directories:

- ktlint, with the rules in `.editorconfig`, after ktfmt when `ktfmt` is set.
- The license header every Kotlin file opens with, when `licenseHeader` is set.
- Test names Kotlin/Native accepts: a backticked test name can't contain a comma or a parenthesis.

`./kotlin do lintFormat` fixes formatting and stamps missing headers.

| Setting | Values | Default | Effect |
| --- | --- | --- | --- |
| `excludes` | File names | None | Files left out of lint, such as generated sources their generator already formats. |
| `ktfmt` | `kotlinlang`, `google`, `meta` | None | Formats with ktfmt in that style before ktlint, as Spotless chains them. |
| `ktrs` | `true`, `false` | `false` | Runs ktlint and ktfmt through [ktrs](https://github.com/Hexay/ktrs), their native port, instead of on the JVM. |
| `licenseHeader` | Module-relative path | None | The header file. `$YEAR` in it matches any year, and `lintFormat` stamps the current one. |

```yaml
plugins:
  lint:
    enabled: true
    licenseHeader: ../config/license-header.txt
    excludes: [Generated.kt]
```

ktfmt reads `max_line_length` and indents from `.editorconfig`, like ktlint. ktlint can change what ktfmt wrote, such as
the import order or a call chained after a lambda, so with `ktfmt` set the pair runs on copies of the sources until each
file stops changing or repeats, as Spotless does. A file that flips between states settles on the shortest. The check
reports each file whose settled text differs, and `lintFormat` writes it. The copies sit under the task's build
directory with every `.editorconfig` above their originals, so a module's own file and sections anchored to a module
path reach them.

ktrs formats as the pinned ktfmt does and applies the pinned ktlint's rules, so the setting changes how long lint takes, not
what it reports. Its binary comes from the `io.github.hexay:ktrs` jar and is unpacked into `build/ktrs`. It covers Linux,
macOS, and Windows on x86-64 and ARM.

The test-name check skips `test@jvm`, `test@android`, and web test directories. It also skips a module whose `product`
in `module.yaml` declares no native platform.

### sqldelight

The plugin runs [SQLDelight](https://sqldelight.github.io/sqldelight/) for one database per module:

- Every build compiles `<MODULE>/sqldelight/**/*.sq` into the module's common sources.
- `./kotlin check sqldelight` applies the `.sqm` migrations to each `.db` schema snapshot. It fails when the result
  differs from the schema the `.sq` files declare, or when a migration version is missing.
- `./kotlin do generateSqlDelightSchema` writes the snapshot of the current schema.

The generated code is the Gradle plugin's, byte for byte. The check and the snapshot follow the Gradle plugin's
`VerifyMigrationTask` and `GenerateSchemaTask`.

| Setting | Values | Default | Effect |
| --- | --- | --- | --- |
| `codegenExcludedColumns` | `table.column` names | None | Columns left out of generated data classes and `SELECT *` expansions. |
| `databaseName` | Class name, such as `AppDatabase` | Required | The generated database class. |
| `deriveSchemaFromMigrations` | `true`, `false` | `false` | Takes the schema from the `.sqm` migrations instead of `CREATE` statements in `.sq` files. |
| `expandSelectStar` | `true`, `false` | `true` | Rewrites `SELECT *` to name each column it returns. |
| `generateAsync` | `true`, `false` | `false` | Generates suspending queries, for asynchronous drivers. |
| `packageName` | Package name | Required | The generated database class's package. |
| `schemaOutputDir` | Module-relative path | `sqldelight/databases` | Where `generateSqlDelightSchema` writes the `.db` snapshot. |
| `treatNullAsUnknownForEquality` | `true`, `false` | `false` | Keeps `=` for a comparison with a nullable value instead of rewriting it to `IS`. |
| `verifyDefinitions` | `true`, `false` | `true` | Compares view, trigger, and index definitions as well as tables. |
| `verifyMigrations` | `true`, `false` | `false` | Compiles the `.sqm` migrations with the build, and fails the check when no `.db` snapshot exists. |

```yaml
plugins:
  sqldelight:
    enabled: true
    databaseName: AppDatabase
    packageName: com.example.db
    verifyMigrations: true
```

The `.sq` files sit under the path of `packageName` in `<MODULE>/sqldelight/`. The `.sqm` migrations and `.db`
snapshots can be anywhere inside it. The check compares every snapshot it finds, whether or not `verifyMigrations` is
set. With `deriveSchemaFromMigrations`, the check and `generateSqlDelightSchema` have nothing to compare, as in the
Gradle plugin.

The plugin supports one database per module, with no dependencies on another module's database. It verifies
migrations for SQLite dialects only. The generated code needs `app.cash.sqldelight:runtime` in the module's
dependencies, marked `exported` when a public declaration exposes a generated type.

The plugin reads the SQLDelight compiler from your `gradle/libs.versions.toml`, at the version of the runtime your
module depends on. This repo's catalog is a working example.

| Catalog key | Artifact |
| --- | --- |
| `sqldelight-compiler` | `app.cash.sqldelight:core` |
| `sqldelight-dialect` | The dialect the compiler uses, such as `app.cash.sqldelight:sqlite-3-18-dialect` |
| `sqldelight-migrations` | `app.cash.sqldelight:migrations` |
| `sqldelight-migration-env` | `app.cash.sqldelight:migration-env` |
| `sqldelight-compiler-env` | `app.cash.sqldelight:compiler-env` |
| `sql-psi-environment` | `dev.lysine.sql-psi:environment`, at the version that SQLDelight release builds against |

## Shared CI

The Kotlin libraries (kzstd, kp1812, TAKPacket-SDK, the protobufs KMP package, and others) share their CI, release, and
update tooling from this repo. Pin every reference to a full commit SHA. Each `action.yml` and workflow documents its
own inputs.

| Path | What it does |
| --- | --- |
| `kmp-library.json` | The Renovate preset the libraries extend with `"extends": ["local>meshtastic/kmp-toolchain:kmp-library"]`. It's read from `main`, not pinned, and its `description` fields explain each policy. |
| `actions/changelog` | Checks that the repo's `scripts/changelog.sh` equals the shared copy, validates `changelog.d` fragments, and exports `CHANGELOG_SH`. |
| `actions/ci-scope` | Decides whether the macOS and Windows jobs run, skipping them when a change can't affect them or they already passed on the commit. |
| `actions/kotlin-toolchain-abi` | Compiles only the jars and klibs `./kotlin check abi` reads, then runs the check, so the macOS job needs no `./kotlin build`. |
| `actions/kotlin-toolchain-publish` | Stages, checks, uploads, and publishes a release through the Central Portal API, or rehearses it against a local stand-in Portal. |
| `actions/kotlin-toolchain-release` | Exports `RELEASE_CHECKS`, the release gates: green CI on the commit, no `-SNAPSHOT` dependency, wasm ids, and the Central bundle contents. |
| `actions/kotlin-toolchain-build-cache-restore` | Restores `build/` from the newest cache of the job and gives build inputs content-derived mtimes, so unchanged modules don't recompile. |
| `actions/kotlin-toolchain-build-cache-save` | Saves `build/` once a day from the default branch, under the key the restore computed. Never in a job that writes a secret under `build/`. |
| `actions/kotlin-toolchain-setup` | Restores the Toolchain and Kotlin/Native caches, and resolves from a Maven Central mirror. |
| `actions/prune-caches` | Deletes the Toolchain caches a newer save superseded, and any left unread for two days, so they don't crowd the repository's cache quota. |
| `actions/kotlin-toolchain-test` | Runs `./kotlin test`, annotates failures, and writes a job summary. The log shows a test's own output only when it fails (`test-output: all` shows every test's). |
| `.github/workflows/prepare-release.yml` | Opens a release pull request that stamps the version suggested by `changelog.sh next` and cuts the changelog. |
| `.github/workflows/toolchain-plugins-update.yml` | Opens a pull request when this repo tags a release. |
| `.github/workflows/toolchain-update.yml` | Opens a pull request when `./kotlin update` moves the wrappers. |

The build cache wraps a job's build steps. `build/` is reusable only on the same OS, runner image and checkout path,
which a hosted runner's checkout always is, and only pays off when the dependency cache also hits, so run
`prune-caches` after the jobs that save, in a job that checks out nothing, with `actions: write`:

```yaml
- uses: meshtastic/kmp-toolchain/actions/kotlin-toolchain-setup@<sha>
- id: build-cache
  uses: meshtastic/kmp-toolchain/actions/kotlin-toolchain-build-cache-restore@<sha>
- run: ./kotlin build
- uses: meshtastic/kmp-toolchain/actions/kotlin-toolchain-build-cache-save@<sha>
  with:
    key: ${{ steps.build-cache.outputs.key }}
    cache-hit: ${{ steps.build-cache.outputs.cache-hit }}
```

`kotlin-toolchain-setup` points the Toolchain at Google's Maven Central mirror (`maven-central-mirror`; `central`
turns it off), because Maven Central answers hosted runners' shared egress with 429. The mirror syncs daily, so a
project lists Maven Central as a fallback for artifacts published since, in a template every module applies or in
each `module.yaml`:

```yaml
repositories:
  - id: central-direct
    url: https://repo.maven.apache.org/maven2
```

The fallback covers dependencies only. A plugin's tools, such as detekt's or dokka's, resolve through the
repositories of the module that enables the plugin, so that module lists the fallback too. The Kotlin compiler and
Kotlin/Native come from the mirror alone, so a job that builds with a Kotlin release newer than the mirror's last sync
sets `maven-central-mirror: central`.

`ci-scope` skips the jobs on a pull request that changes only files they never read, and on a push to the default
branch when they already passed on that commit. `kotlin-toolchain-publish` uploads with `publishingMode: manual` and
compares the upload with the checked bundle before it publishes. Its `extra-bundles` input takes signed bundles the
Toolchain does not build, such as a BOM, and publishes them with the modules, so a release needs no hand upload.
Merging the release pull request from `prepare-release.yml` runs
the caller's `release.yml`.

A caller of `prepare-release.yml`, with `<SHA>` the commit of this repo it pins:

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
    uses: meshtastic/kmp-toolchain/.github/workflows/prepare-release.yml@<SHA>
    with:
      version: ${{ inputs.version }}
      set-version: printf '%s\n' "$V" > VERSION
      app-client-id: ${{ vars.RELEASE_APP_CLIENT_ID }}
    secrets:
      APP_PRIVATE_KEY: ${{ secrets.RELEASE_APP_PRIVATE_KEY }}
      TOKEN: ${{ secrets.TOOLCHAIN_UPDATE_TOKEN }}
```

The pull request is opened with the GitHub App, or else the `TOKEN` secret, or else the workflow token. A pull request
the workflow token opens starts no checks until someone approves them or closes and reopens it.
`toolchain-plugins-update.yml` and `toolchain-update.yml` take the same `TOKEN` secret. `TOOLCHAIN_UPDATE_TOKEN` is a
fine-grained personal access token with Contents and Pull requests read and write on the repo.

`changelog.sh` lives in `actions/changelog`. Each repo keeps a byte-identical copy at `scripts/changelog.sh`, so a
change lands here first and reaches each repo with its next pin bump. The actions are used at a commit, not a release
tag, so a change to one needs no plugin release.

## Develop

`example/` enables every plugin, and `example-jvm/` is a JVM-only module. CI runs them on Linux, including the
`additionsAllowed`, `excludedNames`, and broken-migration cases. It also runs the sync script against a scratch project
on Linux, macOS, and Windows. [`CONTRIBUTING.md`](CONTRIBUTING.md) lists the commands to run locally.

## Contributing

See [`CONTRIBUTING.md`](CONTRIBUTING.md). Releases follow [`RELEASING.md`](RELEASING.md).

## License

GPL-3.0-or-later, with three exceptions under Apache-2.0. `plugins/detekt` is adapted from JetBrains' Apache-2.0 plugin
and keeps that license. `plugins/sqldelight` follows two tasks of SQLDelight's Gradle plugin and carries its compiler
environment unchanged under that license, as `plugins/sqldelight/THIRD_PARTY.md` describes. `plugins/aboutlibraries`
carries four files adapted from AboutLibraries' Gradle plugin under that license, as
`plugins/aboutlibraries/THIRD_PARTY.md` describes.
