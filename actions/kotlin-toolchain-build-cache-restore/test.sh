#!/usr/bin/env bash
# Cases for stable-mtimes.py: each stamps a scratch repository and shared cache and checks the mtimes it leaves.
# Run from anywhere: actions/kotlin-toolchain-build-cache-restore/test.sh
set -uo pipefail
script="$(cd "$(dirname "$0")" && pwd)/stable-mtimes.py"
python=python3
command -v python3 >/dev/null || python=python
failed=0
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

mtime() { "$python" -c 'import os, sys; print(int(os.lstat(sys.argv[1]).st_mtime))' "$1"; }

# expect <name> <got> <op: eq|ne> <want>
expect() {
  local name="$1" got="$2" op="$3" want="$4" ok=0
  case "$op" in
    eq) [ "$got" = "$want" ] && ok=1 ;;
    ne) [ "$got" != "$want" ] && ok=1 ;;
  esac
  if [ "$ok" = 1 ]; then echo "ok   $name"; else echo "FAIL $name: got $got, $op $want"; failed=1; fi
}

stamp() { (cd "$1" && "$python" "$script" "$2" >/dev/null); }

repo() { # dir: a repository with one committed source, a symlink to it, and an untracked file
  git init -q "$1"
  mkdir -p "$1/src"
  echo 'fun a() = 1' > "$1/src/A.kt"
  ln -s A.kt "$1/src/Link.kt"
  git -C "$1" add src
  git -C "$1" -c user.name=t -c user.email=t@t commit -q -m init
  echo untracked > "$1/src/Untracked.kt"
}

shared="$work/shared"
mkdir -p "$shared/.m2.cache/org/x/1.0" "$shared/.m2.cache/org/x/1.0-SNAPSHOT" "$shared/extract.cache/k1" \
  "$shared/extract.cache/k2" "$shared/other"
for f in .m2.cache/org/x/1.0/x.jar .m2.cache/org/x/1.0-SNAPSHOT/x.jar extract.cache/k1/f.class \
  extract.cache/k2/f.class extract.cache/k2/extracted-files.txt .m2.cache/org/x/1.0/x.kar other/f.bin; do
  echo data > "$shared/$f"
done

repo "$work/a"
repo "$work/b"
touch -t 202201010000 "$work/b/src/A.kt"
stamp "$work/a" "$shared"
stamp "$work/b" "$shared"
first=$(mtime "$work/a/src/A.kt")
blob=$(git -C "$work/a" rev-parse HEAD:src/A.kt)
# 946684800 is the script's base, 2000-01-01; a symlink restamping its target would leave the link's blob here.
expect "a tracked file's mtime comes from its own blob" "$first" eq "$((946684800 + 16#${blob:0:7}))"
expect "the same content in two checkouts gets the same mtime" "$(mtime "$work/b/src/A.kt")" eq "$first"
touch "$work/a/src/A.kt"
stamp "$work/a" "$shared"
expect "a touched file gets its mtime back" "$(mtime "$work/a/src/A.kt")" eq "$first"

echo 'fun a() = 2' > "$work/b/src/A.kt"
git -C "$work/b" add src/A.kt
stamp "$work/b" "$shared"
expect "changed content gets another mtime" "$(mtime "$work/b/src/A.kt")" ne "$first"

touch -t 202201010000 "$work/a/src/Untracked.kt"
stamp "$work/a" "$shared"
expect "an untracked file keeps its mtime" "$(mtime "$work/a/src/Untracked.kt")" eq "$(date -j -f %Y%m%d%H%M 202201010000 +%s 2>/dev/null || date -d '2022-01-01 00:00' +%s)"

jar=$(mtime "$shared/.m2.cache/org/x/1.0/x.jar")
expect "a released artifact in the shared cache is stamped" "$jar" ne "$(mtime "$shared/other/f.bin")"
cp -p "$shared/.m2.cache/org/x/1.0/x.jar" "$work/x.jar"
touch "$shared/.m2.cache/org/x/1.0/x.jar"
stamp "$work/a" "$shared"
expect "a released artifact gets its mtime back" "$(mtime "$shared/.m2.cache/org/x/1.0/x.jar")" eq "$jar"

for f in .m2.cache/org/x/1.0-SNAPSHOT/x.jar extract.cache/k2/f.class .m2.cache/org/x/1.0/x.kar other/f.bin; do
  touch -t 202201010000 "$shared/$f"
done
stamp "$work/a" "$shared"
epoch=$(mtime "$shared/other/f.bin")
expect "a snapshot artifact keeps its mtime" "$(mtime "$shared/.m2.cache/org/x/1.0-SNAPSHOT/x.jar")" eq "$epoch"
expect "a Kotlin Archive extraction keeps its mtime" "$(mtime "$shared/extract.cache/k2/f.class")" eq "$epoch"
expect "a .kar keeps its mtime" "$(mtime "$shared/.m2.cache/org/x/1.0/x.kar")" eq "$epoch"
expect "a plain extract is stamped" "$(mtime "$shared/extract.cache/k1/f.class")" ne "$epoch"

exit "$failed"
