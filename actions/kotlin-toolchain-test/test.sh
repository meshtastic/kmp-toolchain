#!/usr/bin/env bash
# Cases for summarize.py's test output: each feeds it a teamcity stream and checks the log it prints.
# Run from anywhere: actions/kotlin-toolchain-test/test.sh
set -uo pipefail
script="$(cd "$(dirname "$0")" && pwd)/summarize.py"
python=python3
command -v python3 >/dev/null || python=python
failed=0

stream() {
  cat <<'EOF'
##teamcity[testSuiteStarted name='Suite']
##teamcity[testStdOut name='Suite' out='suite setup|n']
##teamcity[testStarted name='passes']
##teamcity[testStdOut name='passes' out='quiet line|n']
##teamcity[testFinished name='passes']
##teamcity[testStdOut name='passes' out='late quiet line|n']
##teamcity[testStarted name='fails']
##teamcity[testStdErr name='fails' out='before failure|n']
##teamcity[testFailed name='fails' message='boom']
##teamcity[testStdErr name='fails' out='after failure|n']
##teamcity[testFinished name='fails']
##teamcity[testStdErr name='fails' out='late failure line|n']
##teamcity[testStarted name='dies']
##teamcity[testStdOut name='dies' out='last words|n']
##teamcity[testSuiteFinished name='Suite']
##kotlin-test-exit 1
EOF
}

# expect <name> <OUTPUT> <grep -c pattern> <want count>
expect() {
  local name="$1" mode="$2" pattern="$3" want="$4" got
  got="$(stream | GITHUB_STEP_SUMMARY='' OUTPUT="$mode" "$python" "$script" | grep -c -- "$pattern")"
  if [ "$got" != "$want" ]; then
    echo "FAIL $name: '$pattern' printed $got times, want $want"
    failed=1
  else
    echo "ok   $name"
  fi
}

expect "a passing test's output is held" failures '^quiet line' 0
expect "the held output is counted" failures 'Hid 2 output blocks' 1
expect "a passed test's output after it finished is held" failures 'late quiet line' 0
expect "a failed test's output after it finished prints" failures 'late failure line' 1
expect "a failed test's earlier output prints" failures 'before failure' 1
expect "a failed test's later output prints" failures 'after failure' 1
expect "output outside a test prints" failures 'suite setup' 1
expect "a test that never finished shows its output" failures 'last words' 1
expect "all shows a passing test's output" all '^quiet line' 1

# The failed test's output follows its FAILED line, so the log reads in order.
order="$(stream | GITHUB_STEP_SUMMARY='' OUTPUT=failures "$python" "$script" | grep -E '^(FAILED fails|before failure)' | tr '\n' '|')"
if [ "$order" != "FAILED fails: boom|before failure|" ]; then
  echo "FAIL failed output order: $order"
  failed=1
else
  echo "ok   a failed test's output follows its FAILED line"
fi

# Two runs of one test at once, as on two platforms, keep their own output: each flowId is one run.
both="$(cat <<'EOF' | GITHUB_STEP_SUMMARY='' OUTPUT=failures "$python" "$script" | grep -E '^(FAILED|jvm line|android line)' | tr '\n' '|'
##teamcity[testStarted name='twice' flowId='jvm']
##teamcity[testStdOut name='twice' out='jvm line|n' flowId='jvm']
##teamcity[testStarted name='twice' flowId='android']
##teamcity[testStdOut name='twice' out='android line|n' flowId='android']
##teamcity[testFailed name='twice' message='boom' flowId='jvm']
##teamcity[testFinished name='twice' flowId='jvm']
##teamcity[testFinished name='twice' flowId='android']
##kotlin-test-exit 1
EOF
)"
if [ "$both" != "FAILED twice: boom|jvm line|" ]; then
  echo "FAIL overlapping runs of one test: $both"
  failed=1
else
  echo "ok   overlapping runs of one test keep their own output"
fi

exit "$failed"
