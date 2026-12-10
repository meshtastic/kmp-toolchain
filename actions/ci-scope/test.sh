#!/usr/bin/env bash
# Cases for scope.sh, one per rule in its header, against a scratch repo and a stand-in gh.
# Run from anywhere: actions/ci-scope/test.sh
set -uo pipefail
script="$(cd "$(dirname "$0")" && pwd)/scope.sh"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
failed=0
g() { git -C "$tmp/r" -c user.name=t -c user.email=t@example.invalid -c commit.gpgsign=false "$@"; }

mkdir -p "$tmp/r/src" "$tmp/r/docs" "$tmp/bin"
git -C "$tmp/r" init -q -b main
echo a >"$tmp/r/src/a.kt" && echo d >"$tmp/r/docs/d.md" && echo 'kotlin: 1' >"$tmp/r/project.yaml"
g add -A && g commit -qm base
base="$(g rev-parse HEAD)"

# The stand-in prints $GH_PASSED as the number of passed check runs, or fails when it is "error".
# shellcheck disable=SC2016 # the stand-in expands these, not this script
printf '#!/usr/bin/env bash\n[ "$GH_PASSED" != error ] || exit 1\necho "$GH_PASSED"\n' >"$tmp/bin/gh"
chmod +x "$tmp/bin/gh"

# case <name> <want> <event> <ref> <checks> <gh result> -- <commands that make the change>
case_() {
  local name="$1" want="$2" event="$3" ref="$4" checks="$5" passed="$6" got
  shift 7
  g checkout -q -B work "$base"
  (cd "$tmp/r" && eval "$*") >/dev/null 2>&1
  g add -A && g commit -qm change --allow-empty
  got="$(cd "$tmp/r" && PATH="$tmp/bin:$PATH" GH_PASSED="$passed" CHECKS="$checks" GITHUB_REPOSITORY=o/r \
    GITHUB_SHA="$(g rev-parse HEAD)" INERT='^(docs/|\.github/|([^/]+/)*[^/]+\.md$)' \
    GATING='^(\.github/workflows/ci\.yml$|\.github/actions/)' bash "$script" "$event" "$ref" main "${BASE-$base}" 2>/dev/null)"
  if [ "$got" = "run=$want" ]; then echo "ok   $name"; else echo "FAIL $name: expected run=$want, got '$got'"; failed=1; fi
}

case_ "a pull request that changes only docs skips" false pull_request refs/pull/1/merge "" 0 -- 'echo x >>docs/d.md'
case_ "a pull request that changes source runs" true pull_request refs/pull/1/merge "" 0 -- 'echo x >>src/a.kt'
case_ "a pull request that changes the workflow runs" true pull_request refs/pull/1/merge "" 0 -- \
  'mkdir -p .github/workflows && echo x >.github/workflows/ci.yml'
case_ "a pull request that moves source into docs runs" true pull_request refs/pull/1/merge "" 0 -- 'git mv src/a.kt docs/a.md'
case_ "a pull request that changes a non-ASCII docs path skips" false pull_request refs/pull/1/merge "" 0 -- 'echo x >docs/día.md'
BASE="" case_ "a pull request with no base runs" true pull_request refs/pull/1/merge "" 0 -- 'echo x >>docs/d.md'
case_ "the merge queue runs" true merge_group refs/heads/gh-readonly-queue/main/pr-1 "Tests" 1 -- 'echo x >>docs/d.md'
case_ "a push to another branch runs" true push refs/heads/feature "Tests" 1 -- 'echo x >>src/a.kt'
case_ "a push with no checks named runs" true push refs/heads/main "" 1 -- 'echo x >>src/a.kt'
case_ "a push whose checks passed on the commit skips" false push refs/heads/main "Tests" 1 -- 'echo x >>src/a.kt'
case_ "a push whose checks have not passed runs" true push refs/heads/main "Tests" 0 -- 'echo x >>src/a.kt'
case_ "a push whose check lookup fails runs" true push refs/heads/main "Tests" error -- 'echo x >>src/a.kt'
case_ "a push that changes a cache key input runs" true push refs/heads/main "Tests" 1 -- 'echo "kotlin: 2" >project.yaml'

exit "$failed"
