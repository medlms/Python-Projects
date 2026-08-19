"""Smoke tests. Run with: python3 -m symbolism.tests.test_core"""

import os
import sys
import tempfile

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

from symbolism.core import db, seed

FAILURES = []


def check(label, condition, detail=""):
    if condition:
        print("  ok   %s" % label)
    else:
        print("  FAIL %s %s" % (label, detail))
        FAILURES.append(label)


def run():
    path = os.path.join(tempfile.mkdtemp(), "test.db")
    conn = db.connect(path)
    nodes, edges = seed.seed(conn, verbose=False)

    print("\ngraph")
    check("nodes seeded", nodes > 100, "(%d)" % nodes)
    check("edges seeded", edges > 100, "(%d)" % edges)

    mars = db.get_node(conn, "planet.mars")
    check("node lookup", mars is not None and mars["name"] == "Mars")

    corr = db.correspondences(conn, "planet.mars")
    check("mars rules iron", any(r["id"] == "metal.iron" for r in corr.get("metal", [])))
    check("mars correspondences are grouped by kind", len(corr) >= 5, "(%d kinds)" % len(corr))

    print("\nattribution")
    unsourced = conn.execute(
        "SELECT COUNT(*) FROM edges WHERE source IS NULL OR source = ''").fetchone()[0]
    check("every edge names a source", unsourced == 0, "(%d unsourced)" % unsourced)

    orphan = conn.execute(
        "SELECT COUNT(*) FROM edges e LEFT JOIN sources s ON s.id = e.source "
        "WHERE s.id IS NULL").fetchone()[0]
    check("every cited source exists", orphan == 0, "(%d orphaned)" % orphan)

    dangling = conn.execute(
        "SELECT COUNT(*) FROM edges e LEFT JOIN nodes n ON n.id = e.dst "
        "WHERE n.id IS NULL").fetchone()[0]
    check("no dangling edges", dangling == 0, "(%d dangling)" % dangling)

    print("\ndisagreement is preserved")
    beth = db.correspondences(conn, "letter.beth").get("planet", [])
    sources = {r["source"] for r in beth}
    check("beth carries two contradicting planetary attributions",
          len(sources) >= 2, "(%s)" % sorted(sources))

    print("\nsearch")
    check("finds by name", any(r["id"] == "symbol.serpent" for r in db.search(conn, "serpent")))
    check("finds by keyword", any(r["id"] == "symbol.serpent" for r in db.search(conn, "cobra")))
    check("finds by body text", len(db.search(conn, "kundalini")) > 0)
    check("prefix match", len(db.search(conn, "alch")) > 0)
    check("empty query is safe", db.search(conn, "   ") == [])
    check("punctuation is safe", isinstance(db.search(conn, '"; DROP TABLE nodes--'), list))

    print("\ntwo-hop relations")
    shared = db.related_by_shared(conn, "planet.mars")
    check("mars has indirect relations", len(shared) > 0, "(%d)" % len(shared))
    check("indirect excludes direct neighbours",
          all(r["id"] != "metal.iron" for r in shared))

    print("\nre-seeding")
    seed.seed(conn, verbose=False)
    again = conn.execute("SELECT COUNT(*) FROM nodes").fetchone()[0]
    check("re-seed is idempotent", again == nodes, "(%d vs %d)" % (again, nodes))

    conn.execute(
        "INSERT INTO journal (created_at, kind, title, body) VALUES ('2026-01-01','dream','t','b')")
    conn.commit()
    seed.seed(conn, verbose=False)
    kept = conn.execute("SELECT COUNT(*) FROM journal").fetchone()[0]
    check("re-seed preserves the journal", kept == 1)

    print()
    if FAILURES:
        print("%d failure(s): %s" % (len(FAILURES), ", ".join(FAILURES)))
        return 1
    print("all checks passed")
    return 0


if __name__ == "__main__":
    sys.exit(run())
