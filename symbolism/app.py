"""Symbolism - a cross-referenced reference to the symbols of the mystical traditions.

The dictionary is not the app; it is the substrate.  Every entry is a node in
one correspondence graph, and each section is a different view onto it.
"""

import os
import random
import sys

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from symbolism.core import db, seed
from symbolism.core.layout import chip, card, kind_label, page, section
from symbolism.core.web import Response, Router, esc, redirect, serve
from symbolism.modules import (almanac, geometry, iching, journal, numbers,
                               runes, sigil, tarot, tree)

router = Router()

STATIC = os.path.join(os.path.dirname(os.path.abspath(__file__)), "static")


def conn():
    return db.connect()


# --- home ------------------------------------------------------------------

@router.route("/")
def home(req):
    c = conn()
    counts = dict(db.kinds(c))
    total = sum(counts.values())

    daily = _symbol_of_the_day(c)
    daily_html = ""
    if daily:
        daily_html = """<a class="daily" href="/symbol/%s">
  <span class="daily-glyph">%s</span>
  <span class="daily-text"><strong>%s</strong><em>%s</em></span>
</a>""" % (esc(daily["id"]), esc(daily["glyph"] or "✧"),
           esc(daily["name"]), esc(daily["summary"] or ""))

    sections = "".join([
        card("/browse", "Dictionary", "☷", "%d entries across every system" % total),
        card("/tarot", "Tarot", "✡", "78 cards, spreads, and reversals"),
        card("/iching", "I Ching", "☲", "64 hexagrams and coin casting"),
        card("/runes", "Runes", "ᚱ", "The Elder Futhark, cast or looked up"),
        card("/tree", "Tree of Life", "✡", "Ten sephiroth and twenty-two paths"),
        card("/workshop/sigil", "Sigil workshop", "⚹", "Turn an intent into a drawn sigil"),
        card("/workshop/geometry", "Sacred geometry", "○", "Constructions, drawn step by step"),
        card("/numbers", "Numbers", "א", "Numerology and gematria"),
        card("/almanac", "Almanac", "☽", "Planetary hours and the moon"),
        card("/journal", "Journal", "✎", "Dreams and readings, cross-linked"),
    ])

    content = """<h1>Symbolism</h1>
<p class="lead">A cross-referenced reference to what the traditions have said
about their own symbols &mdash; and to where they disagree.</p>
%s
<div class="grid">%s</div>
%s""" % (daily_html, sections, _disagreement_teaser(c))
    return page("Home", content, active="/")


def _symbol_of_the_day(c):
    """Stable for the whole day, so it is worth coming back tomorrow."""
    import datetime
    rows = c.execute(
        "SELECT id, name, glyph, summary FROM nodes WHERE kind = 'symbol' ORDER BY id"
    ).fetchall()
    if not rows:
        return None
    ordinal = datetime.date.today().toordinal()
    return dict(rows[ordinal % len(rows)])


def _disagreement_teaser(c):
    """Surface a real contradiction between two sources, as a taste of the point."""
    row = c.execute(
        """
        SELECT a.src, n.name AS src_name, a.dst AS dst_a, b.dst AS dst_b,
               a.source AS src_a, b.source AS src_b
          FROM edges a
          JOIN edges b ON a.src = b.src AND a.relation = b.relation AND a.dst != b.dst
          JOIN nodes n ON n.id = a.src
          JOIN nodes na ON na.id = a.dst
          JOIN nodes nb ON nb.id = b.dst
         WHERE a.source != b.source
           AND na.kind = nb.kind
           AND n.kind = 'letter'
         ORDER BY a.src
         LIMIT 1
        """
    ).fetchone()
    if not row:
        return ""
    name_a = c.execute("SELECT name FROM nodes WHERE id = ?", (row["dst_a"],)).fetchone()[0]
    name_b = c.execute("SELECT name FROM nodes WHERE id = ?", (row["dst_b"],)).fetchone()[0]
    title_a = c.execute("SELECT title FROM sources WHERE id = ?", (row["src_a"],)).fetchone()[0]
    title_b = c.execute("SELECT title FROM sources WHERE id = ?", (row["src_b"],)).fetchone()[0]
    return section(
        "Where the sources disagree",
        """<p class="body-text">The letter <a href="/symbol/%s">%s</a> is given to
<strong>%s</strong> by <em>%s</em>, and to <strong>%s</strong> by <em>%s</em>.
Every correspondence in this app names the source that asserted it, because
tables like these are compiled, contested and often quite recent.
<a href="/sources">See the sources &rarr;</a></p>""" % (
            esc(row["src"]), esc(row["src_name"]), esc(name_a), esc(title_a),
            esc(name_b), esc(title_b)),
    )


# --- search ----------------------------------------------------------------

@router.route("/search")
def search_view(req):
    query = req.get("q").strip()
    results = db.search(conn(), query) if query else []

    if not query:
        body = '<p class="empty">Type anything &mdash; a symbol, a planet, a mood, a dream.</p>'
    elif not results:
        body = '<p class="empty">Nothing found for &ldquo;%s&rdquo;.</p>' % esc(query)
    else:
        body = '<ul class="results">%s</ul>' % "".join(_result_row(r) for r in results)

    heading = "Search" if not query else "&ldquo;%s&rdquo;" % esc(query)
    count = "" if not query else "%d result%s" % (len(results), "" if len(results) == 1 else "s")
    return page("Search", "<h1>%s</h1><p class=\"page-sub\">%s</p>%s" % (heading, count, body))


def _result_row(row):
    return """<li><a href="/symbol/%s">
  <span class="g">%s</span>
  <span><span class="n">%s</span><br><span class="s">%s</span></span>
  <span class="k">%s</span>
</a></li>""" % (
        esc(row["id"]), esc(row["glyph"] or ""), esc(row["name"]),
        esc(row["summary"] or ""), esc(kind_label(row["kind"])),
    )


# --- the symbol page -------------------------------------------------------

@router.route("/symbol/<node_id>")
def symbol_view(req):
    c = conn()
    node = db.get_node(c, req.params["node_id"])
    if not node:
        return None

    body_html = "".join(
        "<p>%s</p>" % esc(para) for para in (node["body"] or "").split("\n\n") if para.strip()
    )

    grouped = db.correspondences(c, node["id"])
    bands = []
    for kind in sorted(grouped, key=lambda k: kind_label(k)):
        chips = "".join(
            chip(r["id"], r["name"], r["glyph"] or "", r["kind"]) for r in _dedupe(grouped[kind])
        )
        bands.append(
            '<div class="band"><div class="band-label">%s</div><div class="chips">%s</div></div>'
            % (esc(kind_label(kind)), chips)
        )

    corr_html = "".join(bands) or '<p class="empty">No correspondences recorded yet.</p>'

    attribution = _attribution_table(grouped)
    shared = db.related_by_shared(c, node["id"])
    shared_html = ""
    if shared:
        shared_html = section(
            "Shares correspondences with",
            '<div class="chips">%s</div>' % "".join(
                chip(r["id"], r["name"], r["glyph"] or "", r["kind"]) for r in shared),
            note="Reached in two steps through the graph, not asserted by any source.",
        )

    journal_html = _journal_appearances(c, node["id"])

    content = """<div class="symbol-head">
  <div class="symbol-glyph">%s</div>
  <div>
    <span class="kind-tag">%s</span>
    <h1>%s</h1>
    <p class="page-sub">%s</p>
  </div>
</div>
<div class="body-text">%s</div>
%s
%s
%s
%s
%s""" % (
        esc(node["glyph"] or ""), esc(kind_label(node["kind"])), esc(node["name"]),
        esc(node["summary"] or ""), body_html,
        ('<p class="note">Tradition: %s</p>' % esc(node["tradition"])) if node["tradition"] else "",
        section("Correspondences", corr_html),
        section("Attribution", attribution,
                note="Who said so. Rows from different sources may contradict each other."),
        shared_html,
        journal_html,
    )
    return page(node["name"], content)


def _dedupe(rows):
    """The same pair can be asserted by several sources; show the chip once."""
    seen, out = set(), []
    for row in rows:
        if row["id"] in seen:
            continue
        seen.add(row["id"])
        out.append(row)
    return out


def _attribution_table(grouped):
    rows = [r for group in grouped.values() for r in group]
    if not rows:
        return '<p class="empty">Nothing to attribute yet.</p>'
    rows.sort(key=lambda r: (r["source_title"] or "", r["name"]))
    cells = "".join(
        """<tr><td><a href="/symbol/%s">%s</a></td><td>%s</td>
           <td class="src">%s%s</td></tr>""" % (
            esc(r["id"]), esc(r["name"]), esc(r["relation"]),
            esc(r["source_title"] or r["source"]),
            (", %s" % esc(r["source_year"])) if r["source_year"] else "",
        )
        for r in rows
    )
    return """<table class="sourced">
<tr><th>Symbol</th><th>Relation</th><th>Asserted by</th></tr>%s</table>""" % cells


def _journal_appearances(c, node_id):
    rows = c.execute(
        """SELECT j.id, j.created_at, j.kind, j.title
             FROM journal_links l JOIN journal j ON j.id = l.entry_id
            WHERE l.node_id = ? ORDER BY j.created_at DESC LIMIT 10""",
        (node_id,),
    ).fetchall()
    if not rows:
        return ""
    items = "".join(
        '<li><a href="/journal/%d">%s &mdash; %s</a></li>' % (
            r["id"], esc(r["created_at"][:10]), esc(r["title"] or r["kind"]))
        for r in rows
    )
    return section("In your journal", "<ul>%s</ul>" % items)


# --- browse ----------------------------------------------------------------

@router.route("/browse")
def browse(req):
    c = conn()
    cards = "".join(
        card("/browse/%s" % kind, kind_label(kind), "", "%d entries" % count)
        for kind, count in db.kinds(c)
    )
    return page("Dictionary", "<h1>Dictionary</h1><p class=\"page-sub\">Everything in the graph, by kind.</p><div class=\"grid\">%s</div>" % cards, active="/browse")


@router.route("/browse/<kind>")
def browse_kind(req):
    c = conn()
    nodes = db.nodes_of_kind(c, req.params["kind"])
    if not nodes:
        return None
    rows = "".join(_result_row(n) for n in nodes)
    return page(
        kind_label(req.params["kind"]),
        "<h1>%s</h1><p class=\"page-sub\">%d entries</p><ul class=\"results\">%s</ul>"
        % (esc(kind_label(req.params["kind"])), len(nodes), rows),
        active="/browse",
    )


# --- sources ---------------------------------------------------------------

@router.route("/sources")
def sources_view(req):
    c = conn()
    rows = c.execute(
        """SELECT s.*, (SELECT COUNT(*) FROM edges e WHERE e.source = s.id) AS n
             FROM sources s ORDER BY s.year""").fetchall()
    items = "".join(
        """<div class="band">
  <h3>%s</h3>
  <p class="note">%s%s &mdash; %d correspondences in this app</p>
  <p class="body-text">%s</p>
</div>""" % (
            esc(r["title"]), esc(r["author"] or ""),
            (", %s" % esc(r["year"])) if r["year"] else "", r["n"], esc(r["note"] or ""))
        for r in rows
    )
    intro = """<p class="body-text">Correspondence tables are compiled documents. They
borrow, contradict and invent, and several of the most confident-looking ones are
barely a century old. Every link in this app names the source that asserted it so
you can weigh it yourself.</p>"""
    return page("Sources", "<h1>Sources</h1>%s%s" % (intro, items))


# --- static ----------------------------------------------------------------

@router.route("/static/<name>")
def static_file(req):
    name = os.path.basename(req.params["name"])
    path = os.path.join(STATIC, name)
    if not os.path.isfile(path):
        return None
    types = {".css": "text/css", ".svg": "image/svg+xml", ".js": "text/javascript"}
    ctype = types.get(os.path.splitext(name)[1], "application/octet-stream")
    with open(path, "rb") as handle:
        return Response(handle.read(), content_type="%s; charset=utf-8" % ctype)


for module in (tarot, iching, runes, tree, sigil, geometry, almanac, numbers,
               journal):
    module.register(router, conn)


def not_found():
    return Response(
        page("Not found", '<h1>Not found</h1><p class="empty">No such page. '
             '<a href="/">Back to the beginning.</a></p>'),
        status=404,
    )


def main():
    fresh = not os.path.exists(db.DB_PATH)
    c = db.connect()
    if fresh or "--reseed" in sys.argv:
        print("Building the book:")
        seed.seed(c)
    c.close()

    port = 8733
    for i, arg in enumerate(sys.argv):
        if arg == "--port" and i + 1 < len(sys.argv):
            port = int(sys.argv[i + 1])

    def announce(host, p):
        print("\n  ☉  Symbolism is open at http://%s:%d" % (host, p))
        print("     Ctrl-C to close the book.\n")

    serve(router, not_found, port=port, on_start=announce)


if __name__ == "__main__":
    main()
