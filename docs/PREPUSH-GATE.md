# The gate before every push

The owner set this rule on 20 December at 08:12 after four red runs in one day: no pass is pushed before the full suite
is green. The full suite cannot be run on the machine this review works on: it has 2 GB of memory, the build asks
Gradle for 2 GB by itself, and the Kotlin compiler dies before it finishes 438 files. The owner chose on 20 December at
08:37 to keep the review moving behind a gate instead of waiting for a bigger machine.

## The rule

1. Every change to a spoken sentence updates the tests that expect that sentence **in the same commit**.
2. Before the push, the gate runs. Exit status 1 means the push waits.
3. The review list the gate prints is read line by line against the change, before the push.
4. If CI still goes red, the rounds stop and the cause goes to the owner before anything else.

## What the gate checks

- **Sweep.** Every string literal and every small expression the change removes from `app/src/main` must be gone from
  `app/src/test`. A test still holding one fails the build. This is the class that produced three of the four red runs:
  a stale expectation, or a guard pinning an expression that moved.
- **Review list.** For every test line that asserts on an identifier the change touched, print it, so a composed
  sentence whose wording changed is read against the test before the push. This is the fourth red run's class.

## The script

Kept at `/downloads/tools/prepush-gate.py` on the working machine, and reproduced here so it can be rebuilt.

```python
#!/usr/bin/env python3
"""The gate before every push, after the local full suite turned out to be impossible on this machine.

Two checks, both from the working diff of the app sources:

1. SWEEP. Every string literal and every small expression the change removes must be gone from the test tree. A test
   still holding one will fail the build; this is the class of failure that produced three of today's four red runs.
2. REVIEW LIST. For every test file that mentions an identifier the change touched, print the assertion lines that hold
   a quoted sentence, so the changed sentences are read against the tests before the push. This is the class of failure
   where a test asserts a composed sentence whose wording changed.

Exit status 1 means: do not push.
"""
import re, subprocess, sys, pathlib

ROOT = pathlib.Path("/downloads/work/vr-git")
TESTS = ROOT / "app/src/test"
MAIN = ROOT / "app/src/main"

def diff(pathspec):
    out = subprocess.run(["git", "-C", str(ROOT), "diff", "--cached", "-U0", "--", pathspec],
                         capture_output=True, text=True).stdout
    if not out.strip():
        out = subprocess.run(["git", "-C", str(ROOT), "diff", "-U0", "--", pathspec],
                             capture_output=True, text=True).stdout
    return out.splitlines()

def removed_tokens(lines):
    lits, exprs, idents = set(), set(), set()
    for line in lines:
        if not line.startswith("-") or line.startswith("---"):
            continue
        body = line[1:]
        for m in re.finditer(r'"((?:[^"\\]|\\.){10,})"', body):
            lits.add(m.group(1))
        for m in re.finditer(r'\b([a-zA-Z_][\w.]*\([^()]{0,40}\))', body):
            exprs.add(m.group(1))
        for m in re.finditer(r'\b([a-z][A-Za-z0-9_]{4,})\b', body):
            idents.add(m.group(1))
    return lits, exprs, idents

def test_files():
    return sorted(TESTS.rglob("*.kt"))

def main():
    main_diff = diff("app/src/main")
    if not main_diff:
        print("gate: no app-source change staged or unstaged; nothing to check")
        return 0
    lits, exprs, idents = removed_tokens(main_diff)
    stale = []
    files = test_files()
    texts = {p: p.read_text(errors="ignore") for p in files}
    for lit in lits:
        for p, t in texts.items():
            if lit in t:
                stale.append((p.name, "literal", lit))
    for expr in exprs:
        for p, t in texts.items():
            if expr in t:
                stale.append((p.name, "expression", expr))
    if stale:
        print("SWEEP FAILED - a test still holds text this change removed:")
        for name, kind, token in sorted(set(stale)):
            print("  " + name + "  " + kind + ": " + token)
        print("update those tests in the same commit, then run the gate again")
        return 1
    print("sweep clean: " + str(len(lits)) + " literals and " + str(len(exprs)) + " expressions removed, none left in the tests")

    touched = [i for i in idents if len(i) > 5]
    print("review list: assertions that mention what this change touched")
    shown = 0
    for p, t in texts.items():
        for i, line in enumerate(t.splitlines(), 1):
            if not re.search(r'assert|contains\(', line):
                continue
            if not any(tok in line for tok in touched):
                continue
            if '"' not in line:
                continue
            print("  " + p.name + ":" + str(i) + "  " + line.strip()[:200])
            shown += 1
    print("review list: " + str(shown) + " assertion lines to read before pushing")
    return 0

if __name__ == "__main__":
    sys.exit(main())
```
