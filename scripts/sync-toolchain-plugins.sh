#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Vendors plugins from meshtastic/toolchain-plugins into a Kotlin Toolchain project, or checks the vendored copies.
# Run it from the directory that holds project.yaml.
#
#   scripts/sync-toolchain-plugins.sh <tag|commit> <plugin>...
#       Replaces plugins/<plugin> with the copy at that tag or full commit SHA, copies this script to scripts/,
#       and writes plugins/toolchain-plugins.lock. Name every plugin you vendor: the lock lists only these.
#       Register each plugin in project.yaml yourself.
#   scripts/sync-toolchain-plugins.sh --check
#       Fails when a vendored file differs from the lock, or a file the lock does not list sits in a vendored
#       plugin. Needs no network.
set -euo pipefail

repo=meshtastic/toolchain-plugins
lock=plugins/toolchain-plugins.lock
self=scripts/sync-toolchain-plugins.sh

sha256() {
  if command -v sha256sum >/dev/null; then sha256sum "$@"; else shasum -a 256 "$@"; fi
}

die() {
  echo "sync-toolchain-plugins: $*" >&2
  exit 1
}

check() {
  [ -f "$lock" ] || die "no $lock: vendor plugins first"
  local bad=0 sum file listed actual extra
  while read -r sum file; do
    if [ ! -f "$file" ]; then
      echo "missing: $file" >&2
      bad=1
    elif [ "$(sha256 "$file" | cut -d' ' -f1)" != "$sum" ]; then
      echo "changed: $file" >&2
      bad=1
    fi
  done < <(grep -E '^[0-9a-f]{64}  ' "$lock")
  listed=$(grep -E '^[0-9a-f]{64}  ' "$lock" | cut -c67- | LC_ALL=C sort)
  actual=$({ grep '^plugin ' "$lock" | cut -d' ' -f2 | while read -r p; do find "plugins/$p" -type f; done; echo "$self"; } | LC_ALL=C sort)
  extra=$(LC_ALL=C comm -13 <(echo "$listed") <(echo "$actual"))
  if [ -n "$extra" ]; then
    echo "not in the lock: $extra" >&2
    bad=1
  fi
  [ "$bad" -eq 0 ] || die "vendored plugins differ from $lock: re-run the sync, or move local changes upstream"
  echo "ok   vendored plugins match $lock ($(grep '^ref ' "$lock" | cut -d' ' -f2))"
}

sync() {
  local ref=$1
  shift
  [ $# -gt 0 ] || die "name at least one plugin"
  local commit
  if [[ $ref =~ ^[0-9a-f]{40}$ ]]; then
    commit=$ref
  else
    # An annotated tag lists its commit on the ^{} line; a lightweight tag only has the plain line.
    commit=$(git ls-remote "https://github.com/$repo" "refs/tags/$ref" "refs/tags/$ref^{}" | sort -k2 | tail -1 | cut -f1)
    [ -n "$commit" ] || die "no tag $ref in $repo; pass a tag or a full commit SHA"
  fi
  local work
  work=$(mktemp -d)
  trap 'rm -rf "$work"' EXIT
  curl -fsSL "https://codeload.github.com/$repo/tar.gz/$commit" | tar -xz -C "$work" --strip-components=1
  for p in "$@"; do
    [ -f "$work/plugins/$p/plugin.yaml" ] || die "$repo has no plugin $p at $ref"
  done
  mkdir -p plugins scripts
  for p in "$@"; do
    rm -rf "plugins/$p"
    cp -R "$work/plugins/$p" "plugins/$p"
  done
  cp "$work/$self" "$self"
  chmod +x "$self"
  {
    echo "# Vendored from $repo by $self; check with \`$self --check\`."
    echo "ref $ref"
    echo "commit $commit"
    for p in "$@"; do echo "plugin $p"; done
    { for p in "$@"; do find "plugins/$p" -type f; done; echo "$self"; } | LC_ALL=C sort | while read -r f; do sha256 "$f"; done
  } > "$lock"
  echo "vendored $* from $repo at $ref ($commit)"
  for p in "$@"; do
    grep -q "\./plugins/$p\$" project.yaml || echo "  register it: add plugins/$p under modules and ./plugins/$p under plugins in project.yaml"
  done
}

case "${1:-}" in
  "" | -h | --help) sed -n '4,13p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
esac
[ -f project.yaml ] || die "run this from the directory that holds project.yaml"
case "$1" in
  --check) check ;;
  *) sync "$@" ;;
esac
