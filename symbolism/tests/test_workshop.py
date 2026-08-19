"""Checks for the sigil workshop and the geometry constructions. Run with:
python3 -m symbolism.tests.test_workshop"""

import math
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

from symbolism.modules import geometry, sigil

FAILURES = []


def check(label, condition, detail=""):
    if condition:
        print("  ok   %s" % label)
    else:
        print("  FAIL %s %s" % (label, detail))
        FAILURES.append(label)


def run():
    print("\nplanetary kameas")
    for name in sigil.PLANET_ORDER:
        square = sigil.KAMEA[name]
        check("%s is a true magic square (%dx%d, sum %d)"
              % (name, len(square), len(square), sigil.magic_sum(square)),
              sigil.verify(square))
    check("the seven squares are orders 3 to 9",
          [len(sigil.KAMEA[p]) for p in sigil.PLANET_ORDER] == [3, 4, 5, 6, 7, 8, 9])
    # A square with one digit wrong must fail the check, or the check is worthless.
    broken = [row[:] for row in sigil.KAMEA["saturn"]]
    broken[0][0] = 5
    check("verify() rejects a corrupted square", not sigil.verify(broken))

    print("\nintent reduction")
    parts = sigil.reduce_intent("It is my will to finish the work")
    check("letters only", parts["letters"] == "ITISMYWILLTOFINISHTHEWORK")
    check("vowels removed", not (set(parts["consonants"]) & sigil.VOWELS))
    check("repeats removed", len(set(parts["reduced"])) == len(parts["reduced"]))
    check("order of first appearance is kept", parts["reduced"] == "TSMYWLFNHRK")
    check("empty input is safe", sigil.reduce_intent("")["reduced"] == "")
    check("punctuation and digits are dropped",
          sigil.reduce_intent("b-3 c!")["reduced"] == "BC")
    check("an all-vowel statement reduces to nothing",
          sigil.reduce_intent("aeiou")["reduced"] == "")

    print("\nnumbers land inside the square")
    for name in sigil.PLANET_ORDER:
        limit = len(sigil.KAMEA[name]) ** 2
        numbers = sigil.letters_to_numbers("ABCDEFGHIJKLMNOPQRSTUVWXYZ", limit)
        check("%s: every letter folds into 1..%d" % (name, limit),
              all(1 <= n <= limit for n in numbers), "(%s)" % numbers)
    check("Z on Saturn's 3x3 folds to 8", sigil.letters_to_numbers("Z", 9) == [8])
    check("A is always 1", sigil.letters_to_numbers("A", 9) == [1])

    print("\nsigils draw")
    for name in sigil.PLANET_ORDER:
        svg, numbers = sigil.kamea_sigil("TSMYWLFNHRK", name)
        points = re.search(r'class="sigil-line" points="([^"]+)"', svg)
        drawn = len(points.group(1).split()) if points else 0
        check("%s sigil traces all %d letters" % (name, len(numbers)),
              drawn == len(numbers), "(drew %d)" % drawn)
    wheel = sigil.rose_wheel("TSMYWLFNHRK")
    check("rose wheel shows all 26 letters", wheel.count("wheel-letter") == 26)
    check("rose wheel highlights only the used ones",
          wheel.count("wheel-letter used") == 11)
    check("rose wheel marks a start and an end",
          "sigil-start" in wheel and "sigil-end" in wheel)
    check("a single-letter intent still draws",
          "sigil-line" in sigil.kamea_sigil("K", "saturn")[0])

    print("\nplatonic solids")
    for name, element, svg, v, e, f in geometry.platonic_solids():
        check("%s satisfies Euler V-E+F=2" % name, v - e + f == 2,
              "(%d-%d+%d)" % (v, e, f))
        check("%s draws exactly its %d edges" % (name, e), svg.count("<line") == e,
              "(drew %d)" % svg.count("<line"))
        check("%s draws exactly its %d vertices" % (name, v),
              svg.count("geo-dot") == v, "(drew %d)" % svg.count("geo-dot"))

    print("\nconstructions")
    _cube, chords = geometry.metatrons_cube()
    check("Metatron's cube draws all 78 chords of 13 points", chords == 78)
    check("the fruit of life has 13 circles",
          geometry.fruit_of_life().count("<circle") == 13)
    check("the seed of life has 7 circles",
          geometry.seed_of_life().count("<circle") == 7)

    arcs = geometry.golden_spiral_arcs()
    check("the spiral has arcs", len(arcs) > 6, "(%d)" % len(arcs))
    gaps = [
        math.hypot(float(arcs[i][2]) - float(arcs[i + 1][0]),
                   float(arcs[i][3]) - float(arcs[i + 1][1]))
        for i in range(len(arcs) - 1)
    ]
    check("every spiral arc begins where the last ended",
          all(gap < 0.01 for gap in gaps), "(largest gap %.4f)" % (max(gaps) if gaps else 0))

    for key, title, draw, _text in geometry.FIGURES:
        svg = draw()
        check("%s renders valid svg" % key,
              svg.startswith("<svg") and svg.endswith("</svg>") and len(svg) > 200)

    print()
    if FAILURES:
        print("%d failure(s): %s" % (len(FAILURES), ", ".join(FAILURES)))
        return 1
    print("all checks passed")
    return 0


if __name__ == "__main__":
    sys.exit(run())
