# Contributing

## Changing a plugin

Plugins live in `plugins/<id>/`: `module.yaml`, `plugin.yaml` and `src/`. Consumers vendor them unchanged, so a
plugin must work for any consumer, not one repo.

- Keep settings backward compatible within a minor release. A renamed or removed setting or command is a breaking
  change: say so in `CHANGELOG.md`.
- Give `example/` (a KMP module with jvm, linuxX64 and wasmJs) or `example-jvm/` (a JVM-only module) a case that
  fails without the change, or add one to CI's steps.
- Document a new setting or command in the README, with its default.
- Tool versions in `plugin.yaml` are bumped by Renovate. Tool jars are resolved from Maven, never committed.

Run the checks locally:

```sh
./kotlin build
./kotlin check abi lint detekt -m example -m example-jvm
./kotlin do koverAgent -m example
./kotlin test -m example -p jvm --jvm-args="$(cat build/kover/example.jvm-args)"
./kotlin do koverReport -m example
./kotlin do dokka -m example
```

`./kotlin check` with no names also runs the tests. The sync script is tested in CI on Linux, macOS and Windows;
`shellcheck scripts/sync-toolchain-plugins.sh` covers it locally.

## Commits and pull requests

Conventional Commits (`fix(abi): ...`, `feat(lint): ...`). Pull requests squash into `main` through the merge queue
once CI passes. Add an entry under `## [Unreleased]` in `CHANGELOG.md` for anything a consumer notices.

## Releasing

See [`RELEASING.md`](RELEASING.md).
