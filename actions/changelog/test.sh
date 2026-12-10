#!/usr/bin/env bash
# Cases for changelog.sh that need a scratch git repo or an odd file name. Run from anywhere: actions/changelog/test.sh
set -uo pipefail
script="$(cd "$(dirname "$0")" && pwd)/changelog.sh"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
failed=0
expect() {
  if [ "$2" = "$3" ]; then echo "ok   $1"; else echo "FAIL $1: expected '$2', got '$3'"; failed=1; fi
}
g() { git -C "$tmp/r" -c user.name=t -c user.email=t@example.invalid -c commit.gpgsign=false -c tag.gpgsign=false "$@"; }
next() { CHANGELOG_ROOT="$tmp/r" bash "$script" next 2>/dev/null; }

# 0.2.1 is cut but untagged, and [Unreleased] holds a fix. v0.2.0 is the stable tag; v0.3.0-rc1 added fun b().
mkdir -p "$tmp/r/changelog.d"
git -C "$tmp/r" init -q
printf '# Changelog\n\n## [Unreleased]\n\n### Fixed\n\n- a fix\n\n## [0.2.1] - 2026-01-02\n\n### Fixed\n\n- x\n' >"$tmp/r/CHANGELOG.md"
printf 'fun a()\n' >"$tmp/r/lib.api"
g add -A && g commit -qm stable && g tag v0.2.0
printf 'fun a()\nfun b()\n' >"$tmp/r/lib.api"
g commit -qam rc && g tag v0.3.0-rc1
printf 'fun a()\n' >"$tmp/r/lib.api"
g commit -qam revert
expect "an API a prerelease added and HEAD dropped is no change since the stable tag" 0.2.2 "$(next)"
printf 'fun c()\n' >"$tmp/r/lib.api"
g commit -qam break
expect "an API removed since the stable tag bumps the minor before 1.0" 0.3.0 "$(next)"

# One listing line per fragment, so a newline in a name must not read as a second fragment.
mkdir -p "$tmp/n/changelog.d"
printf '# Changelog\n\n## [Unreleased]\n' >"$tmp/n/CHANGELOG.md"
printf -- '- the fix\n' >"$tmp/n/changelog.d/123.fixed.md"
out="$(CHANGELOG_ROOT="$tmp/n" bash "$script" preview 2>/dev/null)"
expect "one fragment previews its bullet once" 1 "$(grep -c '^- the fix' <<<"$out")"
printf -- '- the fix\n' >"$tmp/n/changelog.d/"$'123.fixed.md\n'
CHANGELOG_ROOT="$tmp/n" bash "$script" preview >/dev/null 2>&1
expect "a file name with a newline is refused" 1 "$?"

exit "$failed"
