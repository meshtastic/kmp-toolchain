# toolchain-plugins

[Kotlin Toolchain](https://github.com/JetBrains/kotlin-toolchain) plugins shared by Meshtastic's Kotlin repos. The
Toolchain cannot consume a published plugin yet ([KTC-4871](https://youtrack.jetbrains.com/issue/KTC-4871)), so a
project vendors the sources at a tag or commit and checks them against a lock file. Each release is tested with the
Toolchain version in this repo's `kotlin` wrapper and the Kotlin version in `example/module.yaml`.

| Plugin | What it adds |
|---|---|
| `abi` | `./kotlin check abi` compares the ABI dumps with the committed ones, in KGP's layout (`api/<module>.api`, or `api/jvm/` and `api/android/` when the module has both, and `api/<module>.klib.api` merged over every klib target); `./kotlin do updateAbi` writes them. Refuses to run when the build lacks a target the committed klib dump covers, since the Toolchain builds Apple targets only on macOS. With `additionsAllowed: true` the check fails only when a declaration is removed or changed, on any target, so added surface needs no update. It reads klibs from `build/tasks`, which keeps a removed target's output until `./kotlin clean`. |
| `lint` | `./kotlin check lint`: ktlint (reads `.editorconfig`), a license header every file must open with, and test names Kotlin/Native accepts. `./kotlin do lintFormat` fixes formatting and stamps missing headers. The test-name check skips `test@jvm`, `test@android` and web test directories, and modules whose `product` in `module.yaml` declares no native platform. |
| `kover` | JVM coverage: `./kotlin do koverAgent`, then `./kotlin test -p jvm --jvm-args="$(cat build/kover/<module>.jvm-args)"`, then `./kotlin do koverReport` writes `build/kover/<module>.xml` and an HTML report. `--jvm-args` applies to every module in the test run, so run one module at a time, from a path without spaces. |
| `dokka` | `./kotlin do dokka` writes HTML API docs for the module's common sources to `build/dokka/<module>`. |
| `detekt` | `./kotlin check detekt` over every `src*` and `test*` directory, so it needs no JVM target; `./kotlin do updateDetektBaseline`. Its defaults exempt `test@*` directories from the rules they exempt `test` from. With `formatting: true` it adds detekt's ktlint-based rules, an older ktlint than `lint` runs, and `./kotlin do detektFormat` applies their fixes. No type resolution: it would need each module's JVM compile first. Adapted from JetBrains' detekt plugin (Apache-2.0). |

`./kotlin check` with no names also runs the tests, so name the checks you want: `./kotlin check abi lint detekt`.

## Use

From the directory that holds your `project.yaml`, with `<tag>` the
[latest release](https://github.com/meshtastic/toolchain-plugins/tags):

```sh
curl -fsSLO https://raw.githubusercontent.com/meshtastic/toolchain-plugins/<tag>/scripts/sync-toolchain-plugins.sh
bash sync-toolchain-plugins.sh <tag> abi lint kover dokka detekt && rm sync-toolchain-plugins.sh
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
    additionsAllowed: false                      # the default
  lint:
    enabled: true
    licenseHeader: ../config/license-header.txt  # `$YEAR` matches any year
    excludes: [Generated.kt]                     # file names left out
  kover:
    enabled: true
  dokka:
    enabled: true
  detekt:
    enabled: true
    configFile: detekt/detekt.yml   # optional
    buildUponDefaultConfig: true
    baselineFile: detekt/baseline.xml  # the default, module-relative
    includeTests: true              # the default
    sourceSets: [src, src@jvm]      # only these directories; the default is all
    formatting: false               # the default
```

The `abi` plugin reads `abi-tools` and `abi-tools-api` from your `gradle/libs.versions.toml`, at your Kotlin version.

Later, `scripts/sync-toolchain-plugins.sh <tag> <plugins...>` updates the copies; the release it fetches does the
install, so the script and lock format move together. Name every vendored plugin; to drop one, delete its directory
first. In CI, `--check` fails when a vendored file is changed, added, missing or a symlink, with no network, and
`--verify` also checks the lock against the recorded commit upstream, which catches a lock edited to match. Hashes
ignore carriage returns. Change a plugin here, not in the vendored copy.

## Develop

`example/` enables every plugin and `example-jvm/` is a JVM-only module; CI runs them on Linux, including the `additionsAllowed` cases,
plus the sync script against a scratch project on Linux, macOS and Windows. Locally: `./kotlin build`, `./kotlin check -m example`, and the `kover` and `dokka` commands above.

## Contributing

See [`CONTRIBUTING.md`](CONTRIBUTING.md); releases follow [`RELEASING.md`](RELEASING.md).

## License

GPL-3.0-or-later, except `plugins/detekt`, adapted from JetBrains' Apache-2.0 plugin, which keeps that license.
