#!/usr/bin/env bash
# Cases for release-checks.sh upload-bundles and rehearse-bundles, against the stand-in Portal and a local repo1.
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
rc="$here/release-checks.sh"
tmp="$(mktemp -d)"
repo1_pid=""
trap '[ -z "$repo1_pid" ] || { kill "$repo1_pid"; wait "$repo1_pid"; } 2>/dev/null || true; rm -rf "$tmp"' EXIT
fails=0

pass() { echo "ok   $1"; }
fail() { echo "FAIL $1"; fails=$((fails + 1)); }

# A Central bundle holding the given POM paths.
bundle() {
  local zip="$1" dir path
  shift
  dir="$(mktemp -d "$tmp/b.XXXXXX")"
  for path in "$@"; do
    mkdir -p "$dir/$(dirname "$path")"
    echo "<project/>" > "$dir/$path"
  done
  (cd "$dir" && zip -q -r "$zip" .)
}

bom="org/meshtastic/x-bom/1.0.0/x-bom-1.0.0.pom"
other="org/meshtastic/y-bom/1.0.0/y-bom-1.0.0.pom"
bundle "$tmp/bom.zip" "$bom"
bundle "$tmp/other.zip" "$other"
bundle "$tmp/two-poms.zip" "$bom" "$other"
bundle "$tmp/no-pom.zip" "org/meshtastic/x-bom/1.0.0/x-bom-1.0.0.jar"

if out="$(bash "$rc" rehearse-bundles "$tmp/bom.zip" "$tmp/other.zip" 2>&1)" && [[ "$out" == *"ok   2 extra bundle(s)"* ]]; then
  pass "rehearse-bundles uploads and publishes every bundle"
else
  fail "rehearse-bundles uploads and publishes every bundle: $out"
fi

for zip in two-poms no-pom; do
  if bash "$rc" rehearse-bundles "$tmp/$zip.zip" >/dev/null 2>&1; then fail "a bundle with $zip is refused"; else pass "a bundle with $zip is refused"; fi
done

# A local repo1 serving only the first bundle's POM: upload-bundles skips it and uploads the second.
mkdir -p "$tmp/repo1/$(dirname "$bom")"
echo "<project/>" > "$tmp/repo1/$bom"
python3 -I -u -m http.server 0 --bind 127.0.0.1 --directory "$tmp/repo1" > "$tmp/repo1.log" 2>&1 &
repo1_pid=$!
for _ in $(seq 100); do grep -q 'port' "$tmp/repo1.log" && break; sleep 0.1; done
port="$(grep -o 'port [0-9]*' "$tmp/repo1.log" | awk '{print $2}' || true)"
[ -n "$port" ] || { echo "the local repo1 did not start"; cat "$tmp/repo1.log"; exit 1; }
portal="$(mktemp -d "$tmp/portal.XXXXXX")"
python3 -I "$here/fake-central-portal.py" "$portal" > "$portal/portal.log" 2>&1 &
portal_pid=$!
for _ in $(seq 100); do [ -s "$portal/port" ] && break; sleep 0.1; done
ids="$(REPO1_URL="http://127.0.0.1:$port" PUBLISH_POLL=0.2 \
  KOTLIN_TOOLCHAIN_MAVEN_CENTRAL_API_URL="http://127.0.0.1:$(cat "$portal/port")/api/v1" \
  KOTLIN_TOOLCHAIN_MAVEN_CENTRAL_USERNAME=t KOTLIN_TOOLCHAIN_MAVEN_CENTRAL_PASSWORD=t \
  bash "$rc" upload-bundles "$tmp/bom.zip" "$tmp/other.zip" 2>/dev/null)" || ids="error"
# What the Toolchain's klibs.io notifier sends: a JSON POST with no token.
notify='{"groupId":"org.meshtastic","artifactId":"x","version":"1.0.0"}'
notified="$(curl -sS -o /dev/null -w '%{http_code}' -X POST -H 'Content-Type: application/json' --data "$notify" \
  "http://127.0.0.1:$(cat "$portal/port")/notify/artifacts" || echo 000)"
kill "$portal_pid" 2>/dev/null || true
wait "$portal_pid" 2>/dev/null || true
uploads="$(find "$portal" -name 'upload-*.zip' | wc -l | tr -d ' ')"
if [ "$(printf '%s\n' "$ids" | grep -c .)" = 1 ] && [ "$uploads" = 1 ] && cmp -s "$portal/upload-1.zip" "$tmp/other.zip"; then
  pass "upload-bundles skips a bundle repo1 serves and uploads the rest"
else
  fail "upload-bundles skips a bundle repo1 serves and uploads the rest (ids: $ids, uploads: $uploads)"
fi
if [ "$notified" = 200 ] && [ "$(cat "$portal/notify-1.json" 2>/dev/null)" = "$notify" ]; then
  pass "the stand-in keeps a klibs.io notification"
else
  fail "the stand-in keeps a klibs.io notification (HTTP $notified)"
fi

[ "$fails" = 0 ] || { echo "$fails case(s) failed"; exit 1; }
