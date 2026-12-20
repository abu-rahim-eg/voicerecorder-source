# The gate before every push

The owner set this rule on 20 December at 08:12 after four red runs in one day: no pass is pushed before the full suite
is green. The full suite cannot be run on the machine this review works on: it has 2 GB of memory, the build asks
Gradle for 2 GB by itself, and the Kotlin compiler dies before it finishes 438 files. The owner chose on 20 December at
08:37 to keep the review moving behind a gate instead of waiting for a bigger machine.

## The rule

1. Every change to a spoken sentence updates the tests that expect that sentence **in the same commit**.
2. Before the push, the gate runs. Exit status 1 means the push waits.
3. The review list the gate prints is read line by line against the change, before the push.
4. No commit touches a file without passing the balance check: braces, brackets and parentheses must still match.
5. No text or block of code is edited without reading the whole file after the edit.
6. If CI still goes red, the rounds stop and the cause goes to the owner before anything else.
7. No test depends on how fast the runner is. Anything that would otherwise race gets a latch or a fixed seed:
   hold the other thread at a known point and wait on it, instead of sleeping and hoping the timing works out. A test
   whose name promises a branch must reach that branch.
8. No expectation holds a number that was guessed. If a test expects what a formatter says about a value, run that
   formatter on the actual values first, or work the arithmetic out and write it down, before writing the expectation.
   The gate cannot see a wrong number: it only checks removed text and balanced brackets. Every red from this class was a
   number written from the shape of the old text instead of computed.
11. Any change to a spoken line, one character included, reads the tests that name the same function before the push.
   The review list the gate prints is that reading: it collects every test line that names a file or a name the change
   touched, and prints the ones that pin a number or a unit first. The ninth red was a test holding contains("16000")
   against a refusal whose rate wording I changed to "16 kilohertz"; the old list skipped it because the identifier was
   too common and the literal too short to look like a sentence.
10. Every spoken unit is said in words, and an abbreviation is for the eye only. A level says "decibels", a true peak
   says "true peak decibels", a loudness says "loudness units", a length says "milliseconds", a rate says "hertz", a share
   says "percent", a ratio says "to 1". The letters dBFS, dBTP, LUFS, LU, ms, Hz and the percent sign stay in what is only
   read by eye, never in a string he hears. The owner set this on 20 December, after the same abbreviation was found
   spoken in three different screens.
9. No pass rewords a spoken line that already works. Before changing one, read the wording the app already uses and the
   tests that hold it, and change only the fault (a decimal, a dash, a unit read out as letters). Two of the eight reds
   came from rewriting working wording while fixing a fault inside it.

## What the gate checks

- **Sweep.** Every sentence-shaped string literal the change removes from `app/src/main` must be gone from
  `app/src/test`. A test still holding one fails the build. This is the class that produced three of the four red runs:
  a stale expectation, or a guard pinning an expression that moved. Only literals of twenty-four characters or more are
  swept: a unit suffix such as " milliseconds" or a field name such as "centre frequency" appears in dozens of tests
  that have nothing to do with the change, and sweeping those made the gate cry wolf.
- **Review list.** For every test line that asserts on an identifier the change touched, print it, so a composed
  sentence whose wording changed is read against the test before the push. This is the fourth red run's class.
- **Structure.** Every Kotlin file the change touches must still balance its braces, brackets and parentheses. This is
  the fifth red run's class: an edit that ate one closing brace, and the file no longer compiled.

## The script

Kept at `/downloads/tools/prepush-gate.py` on the working machine, and reproduced here so it can be rebuilt.

```python
#!/usr/bin/env python3
"""The gate before every push, after the local full suite turned out to be impossible on this machine.

Three checks, all from the working diff of the app sources (main and test, because a test-only change can unbalance a
file just as easily):

1. SWEEP. Every sentence-shaped string literal (twenty-four characters or more) the change removes must be gone from
   the test tree. A test
   still holding one will fail the build; this is the class of failure that produced three of today's four red runs.
2. STRUCTURE. Every Kotlin file the change touches must still balance its braces, brackets and parentheses, in main and
   in test alike.
3. REVIEW LIST. For every test file that mentions an identifier the change touched, print the assertion lines that hold
   a quoted sentence, so the changed sentences are read against the tests before the push.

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
            # Only sentence-shaped literals are swept. A unit suffix such as " milliseconds" or a field name such as
            # "centre frequency" appears in dozens of tests that have nothing to do with the change, and sweeping those
            # made the gate cry wolf. Every red this sweep has caught was a full sentence.
            if len(m.group(1)) >= 24:
                lits.add(m.group(1))
        for m in re.finditer(r'\b([a-z][A-Za-z0-9_]{4,})\b', body):
            idents.add(m.group(1))
    return lits, exprs, idents

def strip_literals(text):
    """Drop comments and string literals before counting brackets, so a bracket inside a message or a comment is not
    counted. A file that says substringBefore(" (") is balanced; a file that lost a closing brace is not."""
    out = re.sub(r"/\*.*?\*/", "", text, flags=re.S)
    out = re.sub(r"//[^\n]*", "", out)
    out = re.sub(r'""".*?"""', '""', out, flags=re.S)
    out = re.sub(r'"(?:[^"\\\n]|\\.)*"', '""', out)
    out = re.sub(r"'(?:[^'\\\n]|\\.)*'", "''", out)
    return out

def spacing_guard():
    """The spacing guard in SpokenSpacingTest pins a phrase in a named source file. Check every one of those pins
    against the source now: a pass that rewrites a pinned message without updating the pin fails the build, and the
    sweep cannot see it because the pinned phrase is not always a removed literal."""
    test = ROOT / "app/src/test/java/com/fathi/voicerecorder/SpokenSpacingTest.kt"
    if not test.is_file():
        return []
    entries = re.findall(r'fixed\("([^"]+)",\s*"((?:[^"\\]|\\.)*)",\s*"((?:[^"\\]|\\.)*)"\)',
                         test.read_text(errors="ignore"))
    problems = []
    for path, good, bad in entries:
        if "\\" in good or "\\" in bad:
            continue  # an interpolated phrase is Kotlin's to check, not ours
        f = MAIN / "java/com/fathi/voicerecorder" / path
        if not f.is_file():
            problems.append((path, "no such source file", good))
            continue
        text = f.read_text(errors="ignore")
        if good not in text:
            problems.append((path, "the pinned phrase is gone", good))
        if bad in text:
            problems.append((path, "the glued phrase is back", bad))
    return problems

def test_files():
    return sorted(TESTS.rglob("*.kt"))

def main():
    app_diff = diff("app/src")
    if not app_diff:
        print("gate: no app-source change staged or unstaged; nothing to check")
        return 0
    main_diff = diff("app/src/main") or []
    lits, exprs, idents = removed_tokens(main_diff)
    stale = []
    files = test_files()
    texts = {p: p.read_text(errors="ignore") for p in files}
    # A literal that still lives somewhere in main was not removed: the diff touched the line it sits on, and flagging
    # the tests for it made the gate cry wolf on a line that was only reworded in part.
    main_text = "\n".join(p.read_text(errors="ignore") for p in sorted(MAIN.rglob("*.kt")))
    lits = {lit for lit in lits if lit not in main_text}
    for lit in lits:
        for p, t in texts.items():
            if lit in t:
                stale.append((p.name, "literal", lit))
    if stale:
        print("SWEEP FAILED - a test still holds text this change removed:")
        for name, kind, token in sorted(set(stale)):
            print("  " + name + "  " + kind + ": " + token)
        print("update those tests in the same commit, then run the gate again")
        return 1
    print("sweep clean: " + str(len(lits)) + " literals removed, none left in the tests")

    # A file this change touched must still balance its braces and brackets. An edit that eats a closing brace compiles
    # to nothing but "Missing '}'", and that is how one red run started today.
    unbalanced = []
    changed_files = set()
    for line in app_diff:
        if line.startswith("+++") and line.endswith(".kt") and "/app/src/" in line:
            changed_files.add(line[6:].strip())
    for rel in changed_files:
        path = ROOT / rel
        if not path.exists():
            continue
        text = strip_literals(path.read_text(errors="ignore"))
        for opener, closer in (("{", "}"), ("(", ")"), ("[", "]")):
            if text.count(opener) != text.count(closer):
                unbalanced.append((path.name, opener + closer, text.count(opener) - text.count(closer)))
    if unbalanced:
        print("STRUCTURE FAILED - a touched file no longer balances:")
        for name, pair, delta in unbalanced:
            print("  " + name + "  " + pair + ": " + str(delta))
        return 1
    print("structure clean: " + str(len(changed_files)) + " touched files balance their braces and brackets")

    # The spacing guard pins phrases in named source files. Check every pin against the source before pushing.
    problems = spacing_guard()
    if problems:
        print("SPACING GUARD FAILED - a pinned phrase and its source disagree:")
        for path, why, phrase in problems:
            print("  " + path + "  " + why + ": " + phrase[:90])
        return 1
    print("spacing guard clean: every pinned phrase is still in its source file")

    # The tests that hold what this change touched, most likely to break first. The ninth red was a test asserting
    # contains("16000") on a line this list never printed: the identifier was too common and the literal too short.
    # Now every test line that names a file this change touched, or a name the change used, is collected, and the ones
    # that pin a number or a unit are printed first, because that is the text a wording change breaks.
    changed = set()
    main_touched = set()
    for line in main_diff:
        if line.startswith("+++") and line.endswith(".kt"):
            main_touched.add(pathlib.Path(line[6:].strip()).stem)
            continue
        if line.startswith("+++") or line.startswith("---"):
            continue
        for m in re.finditer(r'\b[a-z][A-Za-z0-9_]{6,}', line):
            if m.group(0) in ("asserttrue", "assertfalse", "assertequals", "contains", "lowercase", "replace"):
                continue
            changed.add(m.group(0))
    names = main_touched | changed
    unit = re.compile(r'(\d|dB|dBFS|dBTP|LUFS|\bms\b|Hz|percent|%|kilohertz|hertz)')
    rows = []
    for p, t in texts.items():
        for i, line in enumerate(t.splitlines(), 1):
            if not re.search(r'(assert|contains\()', line):
                continue
            if not any(n in line for n in names):
                continue
            quoted = re.findall(r'"([^"]+)"', line)
            if not quoted:
                continue
            best = 3 if any(unit.search(q) for q in quoted) else (2 if max(len(q) for q in quoted) <= 24 else 1)
            # A test that names the changed file itself comes before one that only shares a word with the change.
            near = 0 if any(stem in line for stem in main_touched) else 1
            rows.append((near, -best, p.name, i, line.strip()[:200]))
    rows.sort()
    shown = 0
    for near, neg, name, i, line in rows[:80]:
        print("  " + name + ":" + str(i) + "  " + line)
        shown += 1
    print("review list: " + str(shown) + " assertion lines to read before pushing, " + str(len(rows)) + " matched")
    return 0

if __name__ == "__main__":
    sys.exit(main())
```
