#!/usr/bin/env python3
"""Integrity and provenance tests for the bilingual Riyadh restaurant priority directory."""
import sqlite3, sys

db = sys.argv[1]
con = sqlite3.connect(db)
con.row_factory = sqlite3.Row
assert con.execute("PRAGMA integrity_check").fetchone()[0] == "ok"
assert con.execute("PRAGMA foreign_key_check").fetchall() == []
cols = {r[1] for r in con.execute("PRAGMA table_info(brands)")}
assert {"priority_tier", "priority_note"} <= cols
assert con.execute("SELECT COUNT(*) FROM brands WHERE priority_note IS NULL OR trim(priority_note)=''").fetchone()[0] == 0
assert con.execute("SELECT COUNT(*) FROM brands WHERE category='restaurant' AND priority_tier=1").fetchone()[0] >= 8
assert con.execute("SELECT COUNT(*) FROM brands WHERE category='restaurant' AND priority_tier=2").fetchone()[0] >= 20
assert con.execute("SELECT COUNT(*) FROM brands WHERE category='restaurant' AND priority_tier=3").fetchone()[0] >= 10
# Required identity: Bayt Al Shawarma must remain its own top-tier brand.
bayt = con.execute("SELECT id, priority_tier FROM brands WHERE id='bayt_al_shawarma'").fetchone()
assert bayt and bayt["priority_tier"] == 1
bayt_branch_count = con.execute("SELECT COUNT(*) FROM brand_place_links WHERE brand_id='bayt_al_shawarma'").fetchone()[0]
assert bayt_branch_count >= 1, "Bayt Al Shawarma must retain at least one source-backed Riyadh branch"
assert con.execute("SELECT COUNT(*) FROM brands WHERE category='restaurant' AND (name_en IS NULL OR trim(name_en)='' OR name_ar IS NULL OR trim(name_ar)='')").fetchone()[0] == 0
# Similar names are not merged; Shawarma House is a separate directory identity.
house = con.execute("SELECT id FROM brands WHERE id='shawarma_house'").fetchone()
assert house and house["id"] != bayt["id"]
# No branch is invented by the directory. Every link must reference a real source POI
# and an exact/source-name matching method from the constrained schema.
bad = con.execute("""
 SELECT COUNT(*) FROM brand_place_links l
 LEFT JOIN places p ON p.id=l.place_id
 WHERE p.id IS NULL OR l.match_method NOT IN ('source_brand_name','exact_alias_name','manual_verified')
""").fetchone()[0]
assert bad == 0, f"invalid branch links: {bad}"
# Enforce uniqueness and valid tier range.
assert con.execute("""
 SELECT COUNT(*) FROM (
   SELECT place_id, COUNT(DISTINCT brand_id) n FROM brand_place_links GROUP BY place_id HAVING n > 1
 )
""").fetchone()[0] == 0
assert con.execute("SELECT COUNT(*) FROM brand_place_links").fetchone()[0] > 0
assert con.execute("SELECT COUNT(DISTINCT brand_id) FROM brand_place_links").fetchone()[0] >= 5
assert con.execute("SELECT COUNT(*) FROM brands WHERE priority_tier NOT BETWEEN 1 AND 3").fetchone()[0] == 0
print({
 "sqlite_integrity": "ok",
 "restaurant_brands": con.execute("SELECT COUNT(*) FROM brands WHERE category='restaurant'").fetchone()[0],
 "tier_counts": dict(con.execute("SELECT priority_tier, COUNT(*) FROM brands WHERE category='restaurant' GROUP BY priority_tier").fetchall()),
 "verified_source_branch_links": con.execute("SELECT COUNT(*) FROM brand_place_links").fetchone()[0],
 "bayt_al_shawarma_tier": bayt["priority_tier"],
 "bayt_al_shawarma_source_branches": bayt_branch_count,
 "shawarma_house_separate": True
})
con.close()
