#!/usr/bin/env bash
# Cases for prune.sh's selection: each feeds it a cache listing and checks which caches it deletes.
# Run from anywhere: actions/prune-caches/test.sh
set -uo pipefail
script="$(cd "$(dirname "$0")" && pwd)/prune.sh"
failed=0
now=$(date -u +%Y-%m-%dT%H:%M:%SZ)
old=2020-01-01T00:00:00Z

entry() { # id key created_at last_accessed_at
  printf '{"id":%s,"key":"%s","created_at":"%s","last_accessed_at":"%s"}' "$1" "$2" "$3" "$4"
}

# Two pages, as gh api --paginate --slurp writes them.
listing() {
  printf '[{"actions_caches":[%s,%s,%s,%s]},{"actions_caches":[%s,%s,%s,%s,%s,%s]}]' \
    "$(entry 1 kotlin-Linux-X64-m1a2b3c4d-00112233aabbccdd 2026-12-01T00:00:00Z "$now")" \
    "$(entry 2 kotlin-Linux-X64-m1a2b3c4d-44556677eeff0011 2026-12-02T00:00:00Z "$now")" \
    "$(entry 3 konan-Linux-X64-m1a2b3c4d-00112233aabbccdd 2026-12-01T00:00:00Z "$now")" \
    "$(entry 4 ktc-build-Linux-X64-ubuntu24-jvm-0123456789ab-2026-12-01 2026-12-01T00:00:00Z "$now")" \
    "$(entry 5 ktc-build-Linux-X64-ubuntu24-jvm-0123456789ab-2026-12-02 2026-12-02T00:00:00Z "$now")" \
    "$(entry 6 ktc-build-Linux-X64-ubuntu24-ios-0123456789ab-2026-12-01 2026-12-01T00:00:00Z "$now")" \
    "$(entry 7 ktc-build-macOS-ARM64-macos15-lint-ba9876543210-2026-11-01 2026-11-01T00:00:00Z "$old")" \
    "$(entry 8 setup-node-Linux-x64-abcdef 2026-11-01T00:00:00Z "$old")" \
    "$(entry 9 kotlin-Linux-X64-m9f9f9f9f-00112233aabbccdd 2026-12-01T00:00:00Z "$now")" \
    "$(entry 10 konan-Linux-X64-m1a2b3c4d-44556677eeff0011 2026-11-30T00:00:00Z "$now")"
}

picked="$(listing | bash "$script" select 172800 | cut -d' ' -f1 | sort -n | tr '\n' ' ')"

# expect <name> <id> <deleted|kept>
expect() {
  local name="$1" id="$2" want="$3" got=kept
  case " $picked" in *" $id "*) got=deleted ;; esac
  if [ "$got" != "$want" ]; then
    echo "FAIL $name: cache $id $got, want $want"
    failed=1
  else
    echo "ok   $name"
  fi
}

expect "an older dependency cache another hash superseded goes" 1 deleted
expect "the newest dependency cache stays" 2 kept
expect "an older Kotlin/Native cache another hash superseded goes" 10 deleted
expect "the newest Kotlin/Native cache stays" 3 kept
expect "an older day's build cache goes" 4 deleted
expect "the newest day's build cache stays" 5 kept
expect "another job's build cache is its own family" 6 kept
expect "a newest entry unread past the stale age goes" 7 deleted
expect "a cache another action wrote stays" 8 kept
expect "another mirror's dependency cache is its own family" 9 kept

exit "$failed"
