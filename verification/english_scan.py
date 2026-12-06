"""The text a reader of the interface can see: comments removed, string literals and code kept.

A comment is not interface text, so an Arabic word inside a comment is not a finding and must not fail the
English-source check: a check that fails on a comment fails for ever and hides a real Arabic string later.
The opposite mistake is worse than the bug it fixes, so this does not strip from the first // on a line: that
would cut a line at the // inside a string such as "http://..." and hide an Arabic string after it on the same
line. It walks the file instead, so a // or /* inside a string is part of the string and a string inside a
comment is part of the comment.
"""

ARABIC = '[\u0600-\u06ff]'


def visible_text(name, text):
    """Return the source with comments removed and everything else, string literals included, kept."""
    if name.endswith('.xml'):
        out = []
        i = 0
        while True:
            start = text.find('<!--', i)
            if start < 0:
                out.append(text[i:])
                return ''.join(out)
            out.append(text[i:start])
            end = text.find('-->', start + 4)
            i = len(text) if end < 0 else end + 3
    out = []
    i = 0
    n = len(text)
    while i < n:
        if text.startswith('//', i):
            end = text.find('\n', i)
            i = n if end < 0 else end
        elif text.startswith('/*', i):
            depth = 1
            i += 2
            while i < n and depth:
                if text.startswith('/*', i):
                    depth += 1
                    i += 2
                elif text.startswith('*/', i):
                    depth -= 1
                    i += 2
                else:
                    i += 1
        elif text.startswith('"""', i):
            end = text.find('"""', i + 3)
            end = n if end < 0 else end + 3
            out.append(text[i:end])
            i = end
        elif text[i] == '"':
            j = i + 1
            while j < n:
                if text[j] == '\\':
                    j += 2
                    continue
                if text[j] == '"':
                    j += 1
                    break
                j += 1
            out.append(text[i:j])
            i = j
        elif text[i] == "'" and _char_literal_end(text, i) > 0:
            j = _char_literal_end(text, i)
            out.append(text[i:j])
            i = j
        else:
            out.append(text[i])
            i += 1
    return ''.join(out)


def _char_literal_end(text, i):
    """End of a Kotlin character literal that starts at i, or 0 when this apostrophe is not one."""
    j = i + 1
    if j < len(text) and text[j] == '\\':
        j += 1
        if j < len(text):
            j += 1
            if j < len(text) and text[j] in 'u':
                j += 5
    elif j < len(text) and text[j] not in "'\n":
        j += 1
    return j + 1 if j < len(text) and text[j] == "'" else 0
