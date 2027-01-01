"""Puts the pictures' language into a stopped server's data folder: the user's language and the names of the meals (both are set in
the web's Settings), and the Slovak names of the food databases' foods and of the activities.

   python3 dataset/language.py <data folder> <language> [folder of <database>.tsv and activity-names.json]

The names are what an administrator's translation of the databases writes (Admin -> Food databases); the TSV files (source_id, name,
translated name) are exported from a server that has them. They are public food names and are not in Git."""
import csv, gzip, json, shutil, sqlite3, sys
from pathlib import Path

data, lang = Path(sys.argv[1]), sys.argv[2]
names = Path(sys.argv[3]) if len(sys.argv) > 3 else None
MEALS = {'sk': ['Raňajky', 'Obed', 'Večera', 'Občerstvenie']}

db = sqlite3.connect(data / 'nomd.sqlite')
for row, blob in db.execute("SELECT id, extendedContent FROM settings WHERE DTYPE = 'UserSetting'").fetchall():
    content = json.loads(gzip.decompress(blob))
    content['language'] = lang
    if lang in MEALS:
        content['mealGroups'] = json.dumps([{'key': k, 'name': n} for k, n in zip(['Breakfast', 'Lunch', 'Dinner', 'Snacks'], MEALS[lang])], ensure_ascii=False)
    db.execute('UPDATE settings SET extendedContent = ? WHERE id = ?', (gzip.compress(json.dumps(content, ensure_ascii=False).encode()), row))
db.commit()
db.close()

if names:
    for file in sorted((data / 'reference').glob('*.sqlite')):
        tsv = names / (file.stem + '.tsv')
        if not tsv.exists():
            continue
        ref = sqlite3.connect(file)
        # the tables of ReferenceStore.TRANSLATION_TABLES
        ref.execute('CREATE TABLE IF NOT EXISTS translation (id INTEGER PRIMARY KEY, food_id INTEGER NOT NULL, lang TEXT NOT NULL, name TEXT NOT NULL, UNIQUE (food_id, lang))')
        ref.execute("CREATE VIRTUAL TABLE IF NOT EXISTS translation_fts USING fts5 (name, content = 'translation', content_rowid = 'id', tokenize = 'unicode61 remove_diacritics 2')")
        ids = dict(ref.execute('SELECT source_id, id FROM food'))
        with open(tsv, encoding='utf-8', newline='') as f:
            rows = [r for r in csv.reader(f, delimiter='\t', quoting=csv.QUOTE_NONE)][1:]
        written = [(ids[r[0]], lang, r[2].strip()) for r in rows if len(r) == 3 and r[0] in ids and r[2].strip()]
        ref.executemany('INSERT OR REPLACE INTO translation (food_id, lang, name) VALUES (?, ?, ?)', written)
        ref.execute("INSERT INTO translation_fts (translation_fts) VALUES ('rebuild')")
        ref.commit()
        ref.close()
        print(f'{file.name}: {len(written)} of {len(rows)} names')
    activities = names / 'activity-names.json'
    if activities.exists():
        shutil.copyfile(activities, data / 'reference' / 'activity-names.json')
