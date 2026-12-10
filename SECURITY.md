# Security policy

## Reporting a vulnerability

**Do not open a public GitHub issue.** Instead:

- File a private [GitHub Security Advisory](https://github.com/meshtastic/kmp-toolchain/security/advisories/new)
  on this repo, or
- Email the Meshtastic security address (see [meshtastic.org](https://meshtastic.org)).

Maintainers aim to acknowledge reports within 5 business days and to ship a fix or mitigation within 90 days, depending on
severity. You'll be credited in the advisory unless you prefer to remain anonymous.

## Supported versions

Only the latest release tag receives fixes. Consumers pin a tag in `plugins/toolchain-plugins.lock` and move with
their nightly bump workflow.

## Scope

These plugins run at build time, in every consumer's CI. In scope:

- `scripts/sync-toolchain-plugins.sh`: what it downloads, what it writes, and whether `--check` and `--verify` can be
  made to pass on content that differs from the recorded release.
- The plugins' handling of the files they read and write, and the processes they start.
- The tool versions they resolve from Maven, and this repo's CI and release workflow.

Out of scope: vulnerabilities in the tools themselves (detekt, ktlint, Kover, Dokka, the Kotlin ABI tools); report
those upstream.

## Disclosure

After a fix ships, Meshtastic publishes the advisory with a CVE ID where applicable. Coordinated disclosure is preferred.
