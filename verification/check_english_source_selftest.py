"""Cases for the comment-aware scan: comments skipped, strings and identifiers still checked."""
from english_scan import visible_text

CASES = [
    ('comment only', 'a.kt', '// \u0639\u0631\u0628\u064a\nval x = 1', False),
    ('block comment', 'a.kt', '/* \u0639\u0631\u0628\u064a */ val x = 1', False),
    ('nested block comment', 'a.kt', '/* a /* \u0639\u0631\u0628\u064a */ b */ val x = 1', False),
    ('string literal', 'a.kt', 'val s = "\u0639\u0631\u0628\u064a"', True),
    ('raw string', 'a.kt', 'val s = """\u0639\u0631\u0628\u064a"""', True),
    ('char literal', 'a.kt', "val c = '\u0639'", True),
    ('url then comment', 'a.kt', 'val u = "http://x" // \u0639\u0631\u0628\u064a', False),
    ('url then arabic string on the same line', 'a.kt', 'val u = "http://" + "\u0639\u0631\u0628\u064a"', True),
    ('slashes inside a string do not open a comment', 'a.kt', 'val s = "a//\u0639\u0631\u0628\u064a"', True),
    ('comment marker inside a string does not hide the next line', 'a.kt', 'val s = "/*"\nval t = "\u0639\u0631\u0628\u064a"', True),
    ('xml comment', 'a.xml', '<a><!-- \u0639\u0631\u0628\u064a --></a>', False),
    ('xml text', 'a.xml', '<a>\u0639\u0631\u0628\u064a</a>', True),
    ('xml attribute', 'a.xml', '<a name="\u0639\u0631\u0628\u064a" />', True),
]

failed = 0
for label, name, source, expected in CASES:
    got = bool(__import__('re').search('[\u0600-\u06ff]', visible_text(name, source)))
    if got != expected:
        failed += 1
        print('FAIL: ' + label + ' expected ' + str(expected) + ' got ' + str(got))
print(('PASS' if not failed else 'FAIL') + ': ' + str(len(CASES) - failed) + ' of ' + str(len(CASES)) + ' scan cases')
raise SystemExit(1 if failed else 0)
