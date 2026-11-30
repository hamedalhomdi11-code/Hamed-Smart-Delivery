#!/usr/bin/env python3
"""Resolve conflicting source-backed brand links without inventing branch identities."""
import json, sqlite3, sys
from datetime import datetime, timezone

db_path, report_path = sys.argv[1], sys.argv[2]
con = sqlite3.connect(db_path)
con.row_factory = sqlite3.Row
con.execute("PRAGMA foreign_keys=ON")
conflicts = con.execute("""
    SELECT place_id, COUNT(DISTINCT brand_id) AS brand_count
    FROM brand_place_links
    GROUP BY place_id
    HAVING COUNT(DISTINCT brand_id) > 1
    ORDER BY place_id
""").fetchall()
resolved = ambiguous = removed = 0
examples = []
with con:
    for conflict in conflicts:
        place_id = conflict["place_id"]
        links = con.execute("""
            SELECT brand_id, match_method, match_confidence
            FROM brand_place_links WHERE place_id=?
            ORDER BY match_confidence DESC, brand_id
        """, (place_id,)).fetchall()
        authoritative = [x for x in links if x["match_method"] in ("manual_verified", "source_brand_name")]
        keep = authoritative[0] if len(authoritative) == 1 else None
        if keep:
            con.execute("DELETE FROM brand_place_links WHERE place_id=? AND brand_id<>?", (place_id, keep["brand_id"]))
            removed += len(links) - 1
            resolved += 1
            reason = "single_authoritative_source_brand_preferred"
            selected = keep["brand_id"]
        else:
            con.execute("DELETE FROM brand_place_links WHERE place_id=?", (place_id,))
            removed += len(links)
            ambiguous += 1
            reason = "conflicting_authoritative_matches" if len(authoritative) > 1 else "multiple_exact_alias_matches"
            selected = None
        if len(examples) < 100:
            examples.append({
                "place_id": place_id,
                "candidate_brands": [x["brand_id"] for x in links],
                "methods": [x["match_method"] for x in links],
                "selected_brand": selected,
                "reason": reason
            })
con.commit()
integrity = con.execute("PRAGMA integrity_check").fetchone()[0]
fk_errors = con.execute("PRAGMA foreign_key_check").fetchall()
remaining = con.execute("""
    SELECT COUNT(*) FROM (
      SELECT place_id FROM brand_place_links GROUP BY place_id HAVING COUNT(DISTINCT brand_id)>1
    )
""").fetchone()[0]
assert integrity == "ok", integrity
assert not fk_errors, fk_errors[:10]
assert remaining == 0, remaining
report = {
    "status": "success",
    "method": "prefer one authoritative manual/source-brand match; leave ambiguous branches unlinked",
    "conflict_places": len(conflicts),
    "resolved_by_authoritative_source": resolved,
    "ambiguous_places_left_unlinked": ambiguous,
    "links_removed": removed,
    "remaining_multi_brand_places": remaining,
    "examples_capped_at": 100,
    "examples": examples,
    "integrity": integrity,
    "foreign_key_errors": len(fk_errors),
    "created_at": datetime.now(timezone.utc).isoformat()
}
with open(report_path, "w", encoding="utf-8") as fp:
    json.dump(report, fp, ensure_ascii=False, indent=2)
print(json.dumps({k:v for k,v in report.items() if k!="examples"}, ensure_ascii=False))
con.close()
