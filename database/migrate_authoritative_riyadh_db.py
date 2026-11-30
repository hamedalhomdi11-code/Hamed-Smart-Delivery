#!/usr/bin/env python3
"""Incrementally seed bilingual restaurant priority tiers into the authoritative Riyadh DB."""
import csv, hashlib, json, re, sqlite3, sys, unicodedata
from datetime import datetime, timezone
from pathlib import Path

db_path, csv_path, report_path = sys.argv[1:4]
con = sqlite3.connect(db_path)
con.row_factory = sqlite3.Row
con.execute("PRAGMA foreign_keys=ON")

def count(sql):
    return con.execute(sql).fetchone()[0]

baseline = {
    "active_places": count("SELECT COUNT(*) FROM places WHERE is_active=1"),
    "active_restaurants": count("SELECT COUNT(*) FROM places WHERE is_active=1 AND category='restaurant'"),
    "restaurant_hotspots_v3": count("SELECT COUNT(*) FROM food_density_clusters_v3 WHERE category='restaurant'")
}

columns = {row[1] for row in con.execute("PRAGMA table_info(brands)")}
if "priority_tier" not in columns:
    con.execute("ALTER TABLE brands ADD COLUMN priority_tier INTEGER NOT NULL DEFAULT 3 CHECK(priority_tier BETWEEN 1 AND 3)")
if "priority_note" not in columns:
    con.execute("ALTER TABLE brands ADD COLUMN priority_note TEXT NOT NULL DEFAULT 'Initial directory tier; not live demand'")

def norm_brand(value):
    if value is None:
        return ""
    s = unicodedata.normalize("NFKC", str(value)).casefold().strip()
    s = re.sub(r"[\u064B-\u065F\u0670]", "", s)
    s = s.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا").replace("ى", "ي")
    return re.sub(r"[^\w]", "", s, flags=re.UNICODE)

added_brands = updated_brands = added_aliases = 0
with open(csv_path, newline="", encoding="utf-8-sig") as fp, con:
    for item in csv.DictReader(fp):
        tier = int(item.get("priority_tier") or 3)
        if tier not in (1,2,3):
            raise ValueError(f"Invalid priority tier for {item['brand_id']}: {tier}")
        exists = con.execute("SELECT 1 FROM brands WHERE id=?", (item["brand_id"],)).fetchone()
        con.execute("""
          INSERT INTO brands(id,name_en,name_ar,category,priority_tier,priority_note)
          VALUES (?,?,?,?,?,?)
          ON CONFLICT(id) DO UPDATE SET
            name_en=excluded.name_en,name_ar=excluded.name_ar,category=excluded.category,
            priority_tier=excluded.priority_tier,priority_note=excluded.priority_note
        """, (item["brand_id"],item["name_en"],item["name_ar"],item["category"],tier,
              item.get("priority_note") or "Initial directory tier; not live demand"))
        if exists: updated_brands += 1
        else: added_brands += 1
        for alias in item["aliases"].split("|"):
            normalized = norm_brand(alias)
            if not normalized:
                continue
            con.execute("""
              INSERT OR IGNORE INTO brand_aliases(brand_id,alias,normalized_alias)
              VALUES (?,?,?)
            """, (item["brand_id"],alias,normalized))
            added_aliases += con.execute("SELECT changes()").fetchone()[0]

alias_map = {}
for normalized, brand_id in con.execute("SELECT normalized_alias,brand_id FROM brand_aliases"):
    alias_map.setdefault(normalized,set()).add(brand_id)

matched = ambiguous_aliases = 0
for place_id, place_name, source_brand in con.execute(
    "SELECT id,name,brand FROM places WHERE is_active=1"
).fetchall():
    use_source = bool(source_brand and str(source_brand).strip())
    key = norm_brand(source_brand) if use_source else norm_brand(place_name)
    candidates = alias_map.get(key,set())
    if len(candidates) != 1:
        if len(candidates) > 1:
            ambiguous_aliases += 1
        continue
    brand_id = next(iter(candidates))
    method = "source_brand_name" if use_source else "exact_alias_name"
    confidence = 0.95 if use_source else 0.85
    con.execute("""
      INSERT OR IGNORE INTO brand_place_links(brand_id,place_id,match_method,match_confidence)
      VALUES (?,?,?,?)
    """, (brand_id,place_id,method,confidence))
    matched += con.execute("SELECT changes()").fetchone()[0]

con.commit()
after = {
    "active_places": count("SELECT COUNT(*) FROM places WHERE is_active=1"),
    "active_restaurants": count("SELECT COUNT(*) FROM places WHERE is_active=1 AND category='restaurant'"),
    "restaurant_hotspots_v3": count("SELECT COUNT(*) FROM food_density_clusters_v3 WHERE category='restaurant'")
}
assert after == baseline, (baseline,after)
assert con.execute("PRAGMA integrity_check").fetchone()[0] == "ok"
assert not con.execute("PRAGMA foreign_key_check").fetchall()
report = {
    "status":"success",
    "method":"incremental migration of the already-published authoritative SQLite; exact normalized source-brand or full-name aliases only",
    "baseline_counts_preserved":baseline,
    "added_brands":added_brands,
    "updated_brands":updated_brands,
    "added_aliases":added_aliases,
    "new_exact_branch_links":matched,
    "ambiguous_alias_candidates_skipped":ambiguous_aliases,
    "total_brands":count("SELECT COUNT(*) FROM brands"),
    "total_brand_place_links":count("SELECT COUNT(*) FROM brand_place_links"),
    "created_at":datetime.now(timezone.utc).isoformat()
}
Path(report_path).write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf-8")
print(json.dumps(report,ensure_ascii=False))
con.close()
