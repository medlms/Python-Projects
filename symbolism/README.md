# Symbolism

A cross-referenced reference to the symbols of the mystical traditions — and to
where those traditions disagree with each other.

The dictionary is not the app; it is the substrate. Every entry — a planet, a
tarot card, a colour, a dream you wrote down — is a node in one correspondence
graph, and each section is a different view onto it. Open *Mars* and you get
iron, Tuesday, red, Geburah, Scorpio, nettle and the Tower, each one tappable,
each one carrying the name of the source that asserted it.

## Running it

```sh
python3 symbolism/app.py
```

Then open <http://127.0.0.1:8733>. No dependencies — standard library only, so it
runs anywhere `python3` does. The database is built on first launch.

```sh
python3 symbolism/app.py --reseed      # rebuild reference data after editing data/
python3 symbolism/app.py --port 9000   # serve somewhere else
python3 symbolism/app.py --lan         # reachable from a phone on the same wi-fi
python3 -m symbolism.tests.run_all     # run all 244 checks
```

Re-seeding rebuilds the reference tables only. It never touches your journal.

## On a phone

The app installs to a home screen as a normal-looking app — its own icon, no
address bar, and long-press shortcuts to a tarot draw, a coin cast, the journal
and the current planetary hour. It can run on the phone itself with no computer
involved. See **[INSTALL-ON-PHONE.md](INSTALL-ON-PHONE.md)**.

Binding beyond `127.0.0.1` needs a password, because the journal would otherwise
be readable by anyone who can reach the machine:

```sh
SYMBOLISM_PASSWORD=something-long python3 symbolism/app.py --lan
```

The app refuses to start on a public interface without one, unless you pass
`--i-know-this-is-public` to say you meant it. `SYMBOLISM_DB` points the database
at a persistent volume when deploying.

## What is in it

| Section | |
|---|---|
| **Dictionary** | 300 entries across twelve kinds, with universal search |
| **Tarot** | 78 cards, five spreads, reversals, Golden Dawn decan attributions |
| **I Ching** | 64 hexagrams, three-coin casting, moving lines resolving into the second hexagram |
| **Runes** | The Elder Futhark, four casts, readings from the rune poems |
| **Tree of Life** | Ten sephiroth and twenty-two paths as a clickable diagram |
| **Sigil workshop** | Intent → consonants → a rose-wheel sigil and Agrippa's kamea method |
| **Sacred geometry** | Vesica, flower of life, Metatron's cube, golden spiral, the five Platonic solids |
| **Numbers** | Hebrew and Greek gematria, three English ciphers, life path and name numerology |
| **Almanac** | Chaldean planetary hours, sunrise and sunset, moon phase, the eight festivals |
| **Journal** | Dreams and readings, auto-linked to the dictionary, with a recurring-symbol count |

## Two design rules

**Every correspondence names its source.** Agrippa, the Golden Dawn, *Liber 777*,
Culpeper and the Sepher Yetzirah do not agree, and an app that quietly blends
them is worse than no app. So the letter Beth is given to Mercury by the Golden
Dawn *and* to Saturn by the Gra recension, and both appear, attributed. Crowley's
"Tzaddi is not the Star" sits alongside the attribution it revises rather than
replacing it. The disagreements are the interesting part.

**Descriptive, not prescriptive.** This records what traditions have said about
their own symbols. It does not make claims on their behalf.

## Things that are computed, not tabulated

Anything the app can derive, it derives — which is why the tests can check it.

- Hexagram line patterns come from their trigram pairs. All 64 six-bit patterns
  are present and distinct.
- All seven of Agrippa's planetary magic squares are verified magic on every row,
  column and diagonal, so a transcription slip fails the suite instead of shipping.
- The Platonic solids are projected from real coordinates with edges found as the
  shortest vertex pairs, then checked against Euler's V−E+F=2.
- Metatron's cube is all 78 chords between the thirteen centres, not a stylised
  drawing. The golden spiral's arcs are checked for continuity.
- Solstices and equinoxes are found by bisecting the Sun's true longitude, and
  land within half an hour of published times. Polar day and night are reported
  rather than faked.
- Planetary hours are genuinely *unequal* — 72-minute day hours against 48-minute
  night hours in a London August. The suite checks the scheme's own signature:
  that the 25th hour lands on the next weekday's ruler.
- Gematria values in the lexicon are computed from the spellings at load, and
  verified against fifteen classic values including both famous collisions —
  Echad and Ahavah at 13, Nachash and Mashiach at 358.

## Your journal stays yours

Entries live in the same local SQLite file as everything else. Nothing is sent
anywhere, there is no account, and the app makes no outbound network calls at
all. Delete `symbolism/symbolism.db` and it is gone.

## Layout

```
symbolism/
  app.py              entry point, home, search, symbol pages
  core/
    db.py             schema, graph queries, full-text search
    seed.py           builds the database from data/
    web.py            routing and templating on http.server
    layout.py         shared page chrome
  data/
    sources.json          the works cited
    correspondences.json  the sourced edges
    paths.json            the 22 paths of the Tree
    nodes/*.json          the entries themselves
  modules/
    tarot.py iching.py runes.py tree.py
    sigil.py geometry.py
    astro.py almanac.py numbers.py
    journal.py
  tests/              244 checks in six suites
```

## Adding to the graph

Add an entry to any file in `data/nodes/`:

```json
{
  "id": "symbol.anchor", "kind": "symbol", "name": "Anchor",
  "summary": "Hope, and the weight that holds against a current.",
  "body": "...", "tradition": "Early Christian",
  "data": {"keywords": "ship sea hope"}
}
```

Then link it in `data/correspondences.json` under whichever source asserts the
link:

```json
{
  "source": "folk", "relation": "corresponds",
  "note": "Widely current, without a single traceable origin.",
  "links": {"symbol.anchor": ["element.water", "planet.saturn"]}
}
```

The seeder refuses to build if an edge cites a source that does not exist or
points at a node that does not exist, so a typo fails loudly. Re-run with
`--reseed`.

Keywords are aliases for the journal's symbol detection. Keep them specific —
generic words are filtered by a stop-list, because a keyword like "star" on the
hexagram entry will otherwise claim the word everywhere it appears.
