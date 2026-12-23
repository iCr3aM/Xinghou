#!/usr/bin/env python3
"""Replace the middle-dot character with spaces in all Markdown documents.
Also collapse accidental double spaces on the same line."""
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parent.parent
changed = []
for p in list(ROOT.glob('*.md')) + list(ROOT.glob('docs/**/*.md')):
    s = p.read_text(encoding='utf-8')
    if '\u00b7' in s:
        s2 = s.replace(' \u00b7 ', ' ').replace('\u00b7', ' ')
        s2 = re.sub(r' {2,}', ' ', s2)
        p.write_text(s2, encoding='utf-8')
        changed.append(str(p.relative_to(ROOT)))
print('changed files:', len(changed))
for c in changed:
    print(' ', c)
left = []
for p in list(ROOT.glob('*.md')) + list(ROOT.glob('docs/**/*.md')):
    if '\u00b7' in p.read_text(encoding='utf-8'):
        left.append(str(p))
print('remaining md with middle-dot:', left)