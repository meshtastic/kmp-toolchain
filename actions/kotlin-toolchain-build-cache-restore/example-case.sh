#!/usr/bin/env bash
# Proves stable-mtimes.py against a real build of example-jvm: after a checkout resets every mtime, a stamped tree
# recompiles nothing, an unstamped one recompiles, and a source edit recompiles. Run from the repository root with
# KOTLIN_SHARED_CACHE_DIR set, as kotlin-toolchain-setup leaves it; it edits and restores a tracked source file.
set -euo pipefail
stamp="$(cd "$(dirname "$0")" && pwd)/stable-mtimes.py"
python=python3
command -v python3 >/dev/null || python=python
source=example-jvm/src/org/meshtastic/example/jvm/Shout.kt
failed=0

# A checkout writes every tracked file anew, so each gets the current time.
checkout() { git ls-files -z | xargs -0 touch; }
build() { ./kotlin build -m example-jvm -p jvm >/dev/null; }
compiled_since() { find build -path '*/org/meshtastic/example/jvm/*' -name '*.class' -newer "$1" | wc -l | tr -d ' '; }

# expect <name> <got> <zero|nonzero>
expect() {
  local name="$1" got="$2" want="$3" ok=0
  case "$want" in
    zero) [ "$got" = 0 ] && ok=1 ;;
    nonzero) [ "$got" != 0 ] && ok=1 ;;
  esac
  if [ "$ok" = 1 ]; then echo "ok   $name ($got classes written)"; else echo "FAIL $name: $got classes written"; failed=1; fi
}

"$python" "$stamp" "$KOTLIN_SHARED_CACHE_DIR"
build
[ -n "$(find build -path '*/org/meshtastic/example/jvm/*' -name '*.class' | head -n 1)" ] || {
  echo "FAIL no example-jvm classes under build"
  exit 1
}

marker=$(mktemp)
sleep 1
checkout
"$python" "$stamp" "$KOTLIN_SHARED_CACHE_DIR"
build
expect "a stamped checkout recompiles nothing" "$(compiled_since "$marker")" zero

touch "$marker"
sleep 1
checkout
build
expect "an unstamped checkout recompiles" "$(compiled_since "$marker")" nonzero

cp "$source" "$source.bak"
trap 'mv "$source.bak" "$source"; git add "$source"' EXIT
printf '\n// edited\n' >> "$source"
git add "$source"
"$python" "$stamp" "$KOTLIN_SHARED_CACHE_DIR"
build
touch "$marker"
sleep 1
printf '\n// edited again\n' >> "$source"
git add "$source"
"$python" "$stamp" "$KOTLIN_SHARED_CACHE_DIR"
build
expect "an edited source recompiles" "$(compiled_since "$marker")" nonzero

exit "$failed"
