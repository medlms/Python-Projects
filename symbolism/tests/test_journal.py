"""Checks for the journal and its symbol detection.
Run with: python3 -m symbolism.tests.test_journal"""

import os
import sys
import tempfile

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

from symbolism.core import db, seed
from symbolism.modules import journal

FAILURES = []


def check(label, condition, detail=""):
    if condition:
        print("  ok   %s" % label)
    else:
        print("  FAIL %s %s" % (label, detail))
        FAILURES.append(label)


DREAM = ("I was standing at a crossroads at dusk when a raven landed on the "
         "well. It had a key in its beak. The tree was burning but the fire "
         "was cold, and my mother held a mirror.")

SECOND = ("A raven again. An iron gate at the threshold of a mountain, and "
          "salt poured across the doorway. I could not find the key.")


def run():
    path = os.path.join(tempfile.mkdtemp(), "test.db")
    conn = db.connect(path)
    seed.seed(conn, verbose=False)
    journal.term_index(conn, rebuild=True)

    print("\ndetection")
    found = journal.detect(conn, DREAM)
    for expected in ("symbol.crossroads", "symbol.raven", "symbol.well",
                     "symbol.key", "symbol.tree", "symbol.mirror",
                     "symbol.threshold", "element.fire"):
        check("finds %s" % expected, expected in found, "(found %s)" % found)
    check("empty text finds nothing", journal.detect(conn, "") == [])
    check("unrelated text finds nothing",
          journal.detect(conn, "I bought a sandwich and caught the 47 bus.") == [])

    print("\nno false positives")
    reading = journal.detect(conn, "Past: The Tower. Present: Ace of Cups. Future: The Star.")
    check("'star' no longer drags in the hexagram",
          "symbol.hexagram-figure" not in reading, "(found %s)" % reading)
    check("tarot names are not auto-detected - readings link them explicitly",
          not any(node.startswith("tarot.") for node in reading), "(found %s)" % reading)
    for kind in journal.NOT_AUTO_DETECTED:
        nodes = db.nodes_of_kind(conn, kind)
        if not nodes:
            continue
        hits = journal.detect(conn, nodes[0]["name"])
        check("%s names are excluded from detection" % kind,
              not any(h.startswith(kind + ".") for h in hits), "(%s)" % hits)

    print("\nword boundaries")
    check("a word inside another word does not match",
          "symbol.key" not in journal.detect(conn, "He was a monkey."))
    check("case does not matter",
          journal.detect(conn, "A RAVEN") == journal.detect(conn, "a raven"))
    check("punctuation does not block a match",
          "symbol.raven" in journal.detect(conn, "a raven, again."))

    print("\nlonger terms win")
    index = journal.term_index(conn)
    check("multi-word terms are indexed",
          any(" " in term for term in index), "(none found)")

    print("\nentries")
    first = journal.add_entry(conn, "dream", "The flooded stair", DREAM)
    second = journal.add_entry(conn, "dream", "Iron gate", SECOND)
    check("entries get ids", first and second and first != second)
    check("entry is retrievable", journal.get_entry(conn, first)["title"] == "The flooded stair")
    check("both entries listed", len(journal.entries(conn)) == 2)
    links = journal.entry_links(conn, first)
    check("links were recorded", len(links) >= 6, "(%d)" % len(links))
    check("auto links are flagged as automatic", all(l["auto"] == 1 for l in links))

    print("\nrecurring symbols")
    repeats = {r["id"]: r["n_entries"] for r in journal.recurring(conn)}
    check("raven recurs across both entries", repeats.get("symbol.raven") == 2,
          "(%s)" % repeats.get("symbol.raven"))
    check("key recurs across both entries", repeats.get("symbol.key") == 2)
    check("a symbol in only one entry is not listed as recurring",
          "symbol.mirror" not in repeats)

    print("\nreadings")
    third = journal.add_entry(conn, "reading", "Tarot", "Past: The Tower",
                              extra_nodes=["tarot.16", "tarot.17"])
    manual = [l for l in journal.entry_links(conn, third) if not l["auto"]]
    check("explicit nodes are stored as manual links", len(manual) == 2,
          "(%d)" % len(manual))
    check("a bad node id is ignored, not stored",
          journal.add_entry(conn, "note", "x", "y", extra_nodes=["nope.nothing"]) and
          journal.entry_links(conn, 4) == [])

    print("\nthe journal survives a reseed")
    before = len(journal.entries(conn))
    links_before = conn.execute("SELECT COUNT(*) FROM journal_links").fetchone()[0]
    seed.seed(conn, verbose=False)
    check("entries survive", len(journal.entries(conn)) == before)
    check("links survive",
          conn.execute("SELECT COUNT(*) FROM journal_links").fetchone()[0] == links_before)

    print("\ndeletion")
    journal.delete_entry(conn, second)
    check("entry is gone", journal.get_entry(conn, second) is None)
    check("its links are gone too",
          conn.execute("SELECT COUNT(*) FROM journal_links WHERE entry_id = ?",
                       (second,)).fetchone()[0] == 0)
    check("other entries are untouched", journal.get_entry(conn, first) is not None)

    print()
    if FAILURES:
        print("%d failure(s): %s" % (len(FAILURES), ", ".join(FAILURES)))
        return 1
    print("all checks passed")
    return 0


if __name__ == "__main__":
    sys.exit(run())
