#!/usr/bin/env bash
# Proves stable-mtimes.py against a real build of example-jvm: after a checkout resets every mtime, a stamped tree
# skips the compile, an unstamped one runs it, and a source edit runs it. Run from the repository root with
# KOTLIN_SHARED_CACHE_DIR set, as kotlin-toolchain-setup leaves it; it edits and restores a tracked source file.
set -euo pipefail
stamp="$(cd "$(dirname "$0")" && pwd)/stable-mtimes.py"
python=python3
command -v python3 >/dev/null || python=python
source=example-jvm/src/org/meshtastic/example/jvm/Shout.kt
failed=0

# A checkout writes every tracked file anew, so each gets the current time.
checkout() { git ls-files -z | xargs -0 touch; }
stamped() { "$python" "$stamp" "$KOTLIN_SHARED_CACHE_DIR" >/dev/null; }
# The build's debug log says, for each task, "[inc] building '<task>'" or "'<task>' is up-to-date".
build() {
  ./kotlin build -m example-jvm -p jvm >/dev/null
  local newest="" dir
  for dir in build/logs/*/; do
    if [ -z "$newest" ] || [ "$dir" -nt "$newest" ]; then newest=$dir; fi
  done
  log="${newest}debug.log"
}
compile_ran() { grep -c "\[inc\] building ':example-jvm:compileJvm'" "$log" || true; }

# expect <name> <ran|skipped>
expect() {
  local name="$1" want="$2" got=skipped
  [ "$(compile_ran)" != 0 ] && got=ran
  if [ "$got" = "$want" ]; then echo "ok   $name"; else echo "FAIL $name: the compile $got"; failed=1; fi
}

stamped
build
grep -q "':example-jvm:compileJvm'" "$log" || { echo "FAIL $log never mentions :example-jvm:compileJvm"; exit 1; }

checkout
stamped
build
expect "a stamped checkout skips the compile" skipped

checkout
build
expect "an unstamped checkout runs the compile" ran

cp "$source" "$source.bak"
trap 'mv "$source.bak" "$source"; git add "$source"' EXIT
stamped
build
printf '\n// edited\n' >> "$source"
git add "$source"
stamped
build
expect "an edited source runs the compile" ran

exit "$failed"
