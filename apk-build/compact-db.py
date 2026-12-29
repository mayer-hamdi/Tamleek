#!/usr/bin/env python3
"""Compact bundled leads DB for APK size: dictionary-encode tier, drop
secondary indexes (recreated on device at seed), WITHOUT ROWID.
Lossless: MainActivity expands it back to the full schema on first seed.
Idempotent: already-compact DB is left untouched."""
import os, sqlite3, sys

path = sys.argv[1]
src = sqlite3.connect(path)
cols = [r[1] for r in src.execute("PRAGMA table_info(leads)")]
if "tier_id" in cols:
    n = src.execute("SELECT COUNT(*) FROM leads").fetchone()[0]
    print(f"datavip.db already compact: {n} leads")
    sys.exit(0)
rows = src.execute("SELECT number,name,tier,area,project FROM leads").fetchall()
src.close()
tiers = sorted({r[2] for r in rows})
tm = {t: i for i, t in enumerate(tiers)}
tmp = path + ".compact"
if os.path.exists(tmp):
    os.remove(tmp)
d = sqlite3.connect(tmp)
d.executescript(
    "CREATE TABLE android_metadata(locale TEXT);"
    "INSERT INTO android_metadata VALUES('en_US');"
    "CREATE TABLE tiers(id INTEGER PRIMARY KEY,tier TEXT);"
    "CREATE TABLE leads(number TEXT,name TEXT,tier_id INTEGER,area TEXT,project TEXT,"
    "PRIMARY KEY(number,tier_id)) WITHOUT ROWID;"
)
d.executemany("INSERT INTO tiers VALUES(?,?)", enumerate(tiers))
d.executemany(
    "INSERT INTO leads VALUES(?,?,?,?,?)",
    [(n, nm, tm[t], a, p) for n, nm, t, a, p in rows],
)
d.commit()
d.execute("VACUUM")
d.close()
# verify round-trip count before replacing
v = sqlite3.connect(tmp)
n = v.execute("SELECT COUNT(*) FROM leads").fetchone()[0]
assert n == len(rows), (n, len(rows))
assert v.execute("PRAGMA integrity_check").fetchone()[0] == "ok"
v.close()
os.replace(tmp, path)
print(f"datavip.db compacted: {n} leads, {len(tiers)} tiers, {os.path.getsize(path)} bytes")
