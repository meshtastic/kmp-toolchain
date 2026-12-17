# Contributing

## Changing a plugin

Plugins live in `plugins/<ID>/`: `module.yaml`, `plugin.yaml`, and `src/`. Consumers vendor them unchanged, so a
plugin must work for any consumer, not one repo.

- Keep settings backward compatible within a minor release. A renamed or removed setting or command is a breaking
  change: say so in a `breaking` changelog fragment.
- Give `example/` (a KMP module with jvm, linuxX64, and wasmJs) or `example-jvm/` (a JVM-only module) a case that
  fails without the change, or add one to CI's steps.
- Document a new setting in the plugin's settings table in the README, in alphabetical order with its values and
  default, and a new command in the plugin's section.
- Tool versions in `plugin.yaml` are bumped by Renovate. Tool jars are resolved from Maven, never committed.

Run the checks locally:

```shell
./kotlin build
./kotlin check abi lint detekt sqldelight aboutlibraries -m example -m example-jvm
./kotlin do koverAgent -m example
./kotlin test -m example -p jvm --jvm-args="$(cat build/kover/example.jvm-args)"
./kotlin do koverReport -m example
./kotlin do dokka -m example
```

`./kotlin check` with no names also runs the tests. The sync script is tested in CI on Linux, macOS, and Windows;
`shellcheck scripts/sync-toolchain-plugins.sh` covers it locally.

## Commits and pull requests

Conventional Commits (`fix(abi): ...`, `feat(lint): ...`). Pull requests squash into `main` through the merge queue
once CI passes. For anything a consumer notices, add a `changelog.d/<NAME>.<SECTION>.md` fragment and never edit
`CHANGELOG.md`. `<NAME>` is the pull request number or a short slug, and `<SECTION>` is `breaking`, `added`, `changed`, `deprecated`, `removed`, `fixed`, or `security`.
[`changelog.d/README.md`](changelog.d/README.md) has the format, and `scripts/changelog.sh check|preview|fold`
validate, show, and apply the fragments.

## Releasing

See [`RELEASING.md`](RELEASING.md).
