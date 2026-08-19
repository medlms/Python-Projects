"""Checks for the divination modules. Run with:
python3 -m symbolism.tests.test_divination"""

import os
import sys
import tempfile

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

from symbolism.core import db, seed
from symbolism.modules import iching, runes, tarot, tree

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
    seed.seed(conn, verbose=False)

    print("\ntarot")
    cards = tarot.deck(conn)
    check("78 cards", len(cards) == 78, "(%d)" % len(cards))
    majors = [c for c in cards if c["data"].get("arcana") == "major"]
    minors = [c for c in cards if c["data"].get("arcana") == "minor"]
    courts = [c for c in cards if c["data"].get("arcana") == "court"]
    check("22 majors, 40 minors, 16 courts",
          (len(majors), len(minors), len(courts)) == (22, 40, 16),
          "(%d/%d/%d)" % (len(majors), len(minors), len(courts)))
    check("every card has an upright meaning",
          all(c["data"].get("upright") for c in cards))
    for spread, (_, positions) in tarot.SPREADS.items():
        drawn = tarot.draw(conn, spread)
        ids = [d["card"]["id"] for d in drawn]
        check("spread %r draws %d distinct cards" % (spread, len(positions)),
              len(drawn) == len(positions) and len(set(ids)) == len(ids))

    print("\ni ching")
    hexes = db.nodes_of_kind(conn, "hexagram")
    check("64 hexagrams", len(hexes) == 64, "(%d)" % len(hexes))
    patterns = {tuple(h["data"]["lines"]) for h in hexes}
    check("all 64 line patterns distinct", len(patterns) == 64, "(%d)" % len(patterns))
    check("every 6-bit pattern is present", len(patterns) == 2 ** 6)

    for value in (6, 7, 8, 9):
        check("coin value %d is a known line" % value, value in iching.LINE_NAMES)
    values = [iching.cast_line() for _ in range(400)]
    check("coin casting stays in range 6-9", set(values) <= {6, 7, 8, 9})
    check("all four line types occur", set(values) == {6, 7, 8, 9})

    primary, resulting, changing = iching.resolve([7, 7, 7, 7, 7, 7])
    check("no moving lines gives no second hexagram", resulting is None and changing == [])
    primary, resulting, changing = iching.resolve([9, 7, 7, 7, 7, 7])
    check("old yang becomes yin", primary[0] == 1 and resulting[0] == 0 and changing == [0])
    primary, resulting, changing = iching.resolve([6, 7, 7, 7, 7, 7])
    check("old yin becomes yang", primary[0] == 0 and resulting[0] == 1)

    check("every cast resolves to a real hexagram",
          all(iching.by_lines(conn, iching.resolve(
              [iching.cast_line() for _ in range(6)])[0]) is not None
              for _ in range(50)))

    kun = iching.by_lines(conn, [0, 0, 0, 0, 0, 0])
    qian = iching.by_lines(conn, [1, 1, 1, 1, 1, 1])
    check("all-yin is The Receptive", kun and kun["data"]["number"] == 2)
    check("all-yang is The Creative", qian and qian["data"]["number"] == 1)

    print("\nrunes")
    row = runes.row(conn)
    check("24 runes", len(row) == 24, "(%d)" % len(row))
    fixed = [r for r in row if not r["data"].get("reversible", True)]
    check("8 symmetrical runes", len(fixed) == 8, "(%d)" % len(fixed))
    fixed_ids = {r["id"] for r in fixed}
    ever_reversed = set()
    for _ in range(300):
        for item in runes.cast(conn, "five"):
            if item["merkstave"]:
                ever_reversed.add(item["rune"]["id"])
    check("symmetrical runes never come up reversed",
          not (ever_reversed & fixed_ids), "(%s)" % sorted(ever_reversed & fixed_ids))
    check("reversible runes do come up reversed", len(ever_reversed) > 10)

    print("\ntree of life")
    spec = tree.paths()
    check("22 paths", len(spec["paths"]) == 22, "(%d)" % len(spec["paths"]))
    check("paths numbered 11-32",
          sorted(p["n"] for p in spec["paths"]) == list(range(11, 33)))
    check("each letter used once",
          len({p["letter"] for p in spec["paths"]}) == 22)
    check("each trump used once",
          len({p["tarot"] for p in spec["paths"]}) == 22)
    check("Daath carries no path",
          not any("daath" in (p["from"], p["to"]) for p in spec["paths"]))
    ids = {n["id"] for n in db.nodes_of_kind(conn, "letter")} | \
          {n["id"] for n in db.nodes_of_kind(conn, "tarot")} | \
          {n["id"] for n in db.nodes_of_kind(conn, "sephira")}
    referenced = set()
    for p in spec["paths"]:
        referenced |= {p["letter"], p["tarot"], p["from"], p["to"]}
    check("every path references real nodes", referenced <= ids,
          "(%s)" % sorted(referenced - ids))
    svg = tree.diagram(conn)
    check("diagram renders as svg", svg.startswith("<svg") and svg.count("<line") == 22)

    tav = db.correspondences(conn, "letter.tav")
    check("path edges reach the graph",
          any(r["id"] == "sephira.malkuth" for r in tav.get("sephira", [])))

    print()
    if FAILURES:
        print("%d failure(s): %s" % (len(FAILURES), ", ".join(FAILURES)))
        return 1
    print("all checks passed")
    return 0


if __name__ == "__main__":
    sys.exit(run())
