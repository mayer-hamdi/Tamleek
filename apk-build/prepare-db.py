#!/usr/bin/env python3
"""Prebuild the bundled leads DB fully expanded in the APK: leads_compact
+ indexes + tier_order counts + leads view + user_version=1 (matching the
LeadsDb SQLiteOpenHelper version). Seeding on the phone is then a plain
file copy. Before this, the phone built indexes over 1,045,787 rows at
first open and the DB kept user_version=0, so the helper ran onCreate on
the full DB, CREATE TABLE leads threw, and every open threw forever:
tiers stayed [] and the sender sat on "الداتا بتجهز" (v4.44/v4.45).
Idempotent: an already-prebuilt DB is only re-verified."""
import os, sqlite3, sys
path = sys.argv[1]
d = sqlite3.connect(path)
tables = {r[0] for r in d.execute("SELECT name FROM sqlite_master WHERE type='table'")}
if "leads_compact" not in tables:
    assert "leads" in tables, tables
    d.executescript("""
    PRAGMA journal_mode=OFF; PRAGMA synchronous=OFF;
    BEGIN;
    CREATE TABLE IF NOT EXISTS tier_order(tier TEXT PRIMARY KEY,ord INTEGER,cnt INTEGER);
    DELETE FROM tier_order;
    INSERT INTO tier_order(tier,ord,cnt)
      SELECT t.tier,t.id,COUNT(*) FROM leads l JOIN tiers t ON t.id=l.tier_id GROUP BY t.id;
    ALTER TABLE leads RENAME TO leads_compact;
    CREATE INDEX IF NOT EXISTS i_lc_tier ON leads_compact(tier_id,number);
    CREATE INDEX IF NOT EXISTS i_lc_project ON leads_compact(project_id,number);
    CREATE INDEX IF NOT EXISTS i_lc_area ON leads_compact(area_id,number);
    CREATE INDEX IF NOT EXISTS i_tiers_tier ON tiers(tier);
    CREATE INDEX IF NOT EXISTS i_projects_project ON projects(project);
    CREATE INDEX IF NOT EXISTS i_areas_area ON areas(area);
    CREATE VIEW IF NOT EXISTS leads AS
      SELECT CAST(l.number AS TEXT) AS number,n.name AS name,t.tier AS tier,
             a.area AS area,p.project AS project
      FROM leads_compact l JOIN tiers t ON t.id=l.tier_id
      JOIN names n ON n.id=l.name_id JOIN areas a ON a.id=l.area_id
      JOIN projects p ON p.id=l.project_id;
    COMMIT;
    """)
d.execute("PRAGMA user_version=1")
d.commit()
n = d.execute("SELECT COUNT(*) FROM leads_compact").fetchone()[0]
tiers = d.execute("SELECT COUNT(*) FROM tier_order WHERE cnt>0").fetchone()[0]
total_cnt = d.execute("SELECT COALESCE(SUM(cnt),0) FROM tier_order").fetchone()[0]
assert n > 0 and tiers >= 100 and total_cnt == n, (n, tiers, total_cnt)
assert d.execute("PRAGMA user_version").fetchone()[0] == 1
assert d.execute("PRAGMA integrity_check").fetchone()[0] == "ok"
d.close()
print(f"datavip.db prebuilt: {n} leads, {tiers} tiers, user_version=1, {os.path.getsize(path)} bytes")
