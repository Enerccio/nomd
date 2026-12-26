#!/usr/bin/env python3
"""Prints the image table of SCREENSHOTS.md: which flow takes which picture, on which state, and where the manual uses it."""
import glob, os, re, subprocess
root = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
repo = os.path.join(root, '..')
# the state a flow runs on: a chain flow starts from the step before it (bin/chain.txt), the shooting flows as bin/shoot-all.sh says
state = {'shoot-diary': '06-users', 'shoot-foods': '06-users', 'shoot-inventory': '06-users', 'shoot-settings': '06-users', 'shoot-phone': '06-users',
         'shoot-llm': 'a fresh 06-users, the fake model', 'shoot-receipts': 'a fresh 06-users, the fake model',
         'shoot-suggestions': 'a fresh 06-users, the fake model', 'shoot-cooking': 'a fresh 06-users',
         'shoot-shopping': 'a fresh 06-users'}
prev = '00-empty'
for line in open(os.path.join(root, 'bin', 'chain.txt'), encoding='utf-8'):
    if not line.strip() or line.startswith('#'): continue
    flow, step = line.split()
    state[os.path.splitext(flow)[0]] = prev
    prev = step
rows = {}
for flow in sorted(glob.glob(os.path.join(root, 'flows', '*.mjs'))):
    base = os.path.basename(flow)[:-4]
    src = open(flow, encoding='utf-8').read()
    for m in re.finditer(r"snap(?:Dialog|Element)?\(\s*page\s*,\s*'([^']+)'", src):
        if not m.group(1).startswith('_'): rows[m.group(1)] = base
    # pictures named in a loop: [label, 'name', ...]
    for n in re.findall(r"\['[^']+',\s*'([a-z]+-[a-z-]+)'", src):
        if not os.path.exists(os.path.join(root, 'assets', n + '.png')): rows.setdefault(n, base)
# the iPhone app's pictures are taken by hand in the iOS Simulator (SCREENSHOTS.md, The iPhone app)
for n in ('ios-login', 'ios-diary', 'ios-foods', 'ios-more', 'ios-apple-health',
          'android-diary', 'android-tablet-diary', 'android-tablet-recipe', 'android-tablet-inventory', 'android-shopping'):
    rows[n] = 'by hand'
state['by hand'] = 'the iOS Simulator on step 06-users'
def used(name):
    out = subprocess.run(['grep', '-rl', 'images/%s.png' % name, os.path.join(repo, 'manual'), '--include=*.md'],
                         capture_output=True, text=True).stdout.split()
    return ', '.join(sorted(os.path.relpath(p, os.path.join(repo, 'manual')) for p in out)) or '-'
print('| Picture | Flow | State | Used in |\n|---|---|---|---|')
for n in sorted(rows):
    print('| `%s.png` | `%s` | %s | %s |' % (n, rows[n], state.get(rows[n], ''), used(n)))
