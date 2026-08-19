# Symbolism

A cross-referenced reference to the symbols of the mystical traditions — and to
where those traditions disagree with each other.

The dictionary is not the app; it is the substrate. Every entry — a planet, a
tarot card, a colour, a dream you wrote down — is a node in one correspondence
graph, and each section is a different view onto it. Open *Mars* and you see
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
python3 -m symbolism.tests.test_core   # run the checks
```

Re-seeding rebuilds the reference tables only. It never touches the journal.

## Two design rules

**Every correspondence names its source.** Agrippa, the Golden Dawn, *Liber 777*,
Culpeper and the Sepher Yetzirah do not agree, and an app that quietly blends
them is worse than no app. So the letter Beth is given to Mercury by the Golden
Dawn *and* to Saturn by the Gra recension, and both appear, attributed. The
disagreements are the interesting part.

**Descriptive, not prescriptive.** This records what traditions have said about
their own symbols. It does not make claims on their behalf.

## Layout

```
symbolism/
  app.py              entry point and routes
  core/
    db.py             schema, graph queries, full-text search
    seed.py           builds the database from data/
    web.py            routing and templating on http.server
    layout.py         shared page chrome
  data/
    sources.json          the works cited
    correspondences.json  the sourced edges
    nodes/*.json          the entries themselves
  modules/            tarot, I Ching, runes, sigils, geometry, almanac
  tests/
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
link — the seeder refuses to build if an edge cites a source that does not exist
or points at a node that does not exist. Re-run with `--reseed`.
