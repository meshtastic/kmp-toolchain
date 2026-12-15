"""Reads ./kotlin test --format=teamcity output on stdin: echoes the plain lines, prints one line per failed test,
annotates each failure and appends a results table to $GITHUB_STEP_SUMMARY. A test's own output is held until it
finishes and printed only if it failed, unless $OUTPUT is "all"; output outside a running test always prints."""

import html
import os
import re
import sys

EVENT = re.compile(r"##teamcity\[(\w+)((?:\s+\w+='(?:[^'|]|\|.)*')*)\s*\]")
ATTR = re.compile(r"(\w+)='((?:[^'|]|\|.)*)'")
UNESCAPE = {"n": "\n", "r": "\r", "'": "'", "|": "|", "[": "[", "]": "]"}


def unescape(value):
    out, i = [], 0
    while i < len(value):
        if value[i] == "|" and i + 1 < len(value):
            nxt = value[i + 1]
            if nxt == "0" and value[i + 2:i + 3] == "x":
                out.append(chr(int(value[i + 3:i + 7], 16)))
                i += 7
                continue
            out.append(UNESCAPE.get(nxt, nxt))
            i += 2
        else:
            out.append(value[i])
            i += 1
    return "".join(out)


def command(text):
    # Workflow commands treat %, CR and LF specially in their data.
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def prop(text):
    # A property value also ends at a comma, and a colon would split it.
    return command(text).replace(":", "%3A").replace(",", "%2C")


def main():
    # Windows runners default to cp1252, which cannot print every character a test writes.
    sys.stdin.reconfigure(encoding="utf-8", errors="replace")
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    finished = failed = ignored = 0
    skipped = set()
    exit_status = None
    failures = []
    show_all = os.environ.get("OUTPUT", "failures") == "all"
    held = {}  # a running test's output, by flowId: one test can run twice at once, as on two platforms
    failing = set()
    passed_keys = set()  # finished tests that passed: what their coroutines print after the end is theirs too
    hidden = 0
    for raw in sys.stdin:
        line = raw.rstrip("\n")
        if line.startswith("##kotlin-test-exit "):
            exit_status = int(line.split()[1])
            continue
        match = EVENT.search(line)
        if not match:
            print(line, flush=True)
            continue
        kind = match.group(1)
        attrs = {k: unescape(v) for k, v in ATTR.findall(match.group(2))}
        name = attrs.get("name", "?")
        key = attrs.get("flowId", name)
        if kind == "testStarted":
            held[key] = []
        elif kind == "testFinished":
            lines = held.pop(key, [])
            if key in failing:
                failing.discard(key)
            else:
                hidden += len(lines)
                passed_keys.add(key)
            # A skipped test also finishes: count it once, as skipped.
            if name in skipped:
                skipped.discard(name)
            else:
                finished += 1
        elif kind == "testIgnored":
            ignored += 1
            skipped.add(name)
        elif kind == "testFailed":
            failed += 1
            message = attrs.get("message", "").strip()
            failures.append((name, message, attrs.get("details", "").strip()))
            print(f"FAILED {name}: {message.splitlines()[0] if message else ''}", flush=True)
            print(f"::error title={prop('Test failed: ' + name)}::{command(message or name)}", flush=True)
            failing.add(key)
            for out in held.get(key, []):
                print(out, flush=True)
            held[key] = []
        elif kind in ("testStdOut", "testStdErr") and attrs.get("out"):
            out = attrs["out"].rstrip()
            if not show_all and key in passed_keys:
                hidden += 1
            elif show_all or key not in held or key in failing:
                print(out, flush=True)
            else:
                held[key].append(out)

    # A test that never finished, as when its JVM dies, shows what it printed.
    for out in (line for lines in held.values() for line in lines):
        print(out, flush=True)
    if hidden:
        print(f"Hid {hidden} output blocks from passing tests; test-output: all shows them.", flush=True)

    passed = finished - failed
    if finished + ignored == 0:
        print("::warning title=No tests ran::./kotlin test reported no tests", flush=True)
    broken = failed > 0 or (exit_status or 0) != 0
    verdict = "failed" if broken else "passed"
    print(f"tests {verdict}: {passed} passed, {failed} failed, {ignored} skipped", flush=True)
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if not summary:
        return
    with open(summary, "a", encoding="utf-8") as out:
        title = os.environ.get("TITLE") or "Tests"
        mark = ":x:" if broken else ":white_check_mark:"
        out.write(f"### {mark} {title}\n\n| Passed | Failed | Skipped |\n|---:|---:|---:|\n")
        out.write(f"| {passed} | {failed} | {ignored} |\n\n")
        if exit_status and not failed:
            out.write(f"`./kotlin test` exited with {exit_status} without a failed test: see the log.\n\n")
        for name, message, details in failures:
            first = html.escape(message.splitlines()[0]) if message else ""
            out.write(f"<details><summary><code>{html.escape(name)}</code>: {first}</summary>\n\n")
            out.write("```\n" + "\n".join((details or message).splitlines()[:40]) + "\n```\n</details>\n\n")


if __name__ == "__main__":
    main()
