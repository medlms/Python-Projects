"""The Tree of Life: ten sephiroth, twenty-two paths, drawn as one diagram.

Every path already carries a Hebrew letter and a tarot trump, which makes this
the natural hub of the whole correspondence system - clicking a path is
clicking an edge of the graph.
"""

import json
import os

from ..core import db
from ..core.layout import page, section
from ..core.web import esc

DATA = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "data")

_cache = None


def paths():
    global _cache
    if _cache is None:
        with open(os.path.join(DATA, "paths.json"), encoding="utf-8") as handle:
            _cache = json.load(handle)
    return _cache


def diagram(conn):
    """Build the Tree as inline SVG so every node and path is a real link."""
    spec = paths()
    layout = spec["layout"]
    names = {
        row["id"]: row for row in
        (db.get_node(conn, node_id) for node_id in layout)
        if row
    }
    letters = {n["id"]: n for n in db.nodes_of_kind(conn, "letter")}
    trumps = {n["id"]: n for n in db.nodes_of_kind(conn, "tarot")}

    edges, labels = [], []
    for path in spec["paths"]:
        x1, y1 = layout[path["from"]]
        x2, y2 = layout[path["to"]]
        letter = letters.get(path["letter"])
        trump = trumps.get(path["tarot"])
        title = "Path %d - %s - %s" % (
            path["n"],
            letter["name"] if letter else "?",
            trump["name"] if trump else "?",
        )
        edges.append(
            '<a href="/symbol/%s"><title>%s</title>'
            '<line class="path" x1="%s" y1="%s" x2="%s" y2="%s"></line></a>'
            % (esc(path["letter"]), esc(title), x1, y1, x2, y2)
        )
        mx, my = (x1 + x2) / 2.0, (y1 + y2) / 2.0
        labels.append(
            '<a href="/symbol/%s"><title>%s</title>'
            '<circle class="pathdot" cx="%s" cy="%s" r="4.6"></circle>'
            '<text class="pathletter" x="%s" y="%s">%s</text></a>'
            % (esc(path["letter"]), esc(title), mx, my, mx, my + 1.9,
               esc(letter["glyph"] if letter else ""))
        )

    circles = []
    for node_id, (x, y) in layout.items():
        node = names.get(node_id)
        if not node:
            continue
        is_daath = node_id.endswith("daath")
        circles.append(
            '<a href="/symbol/%s"><title>%s - %s</title>'
            '<circle class="seph%s" cx="%s" cy="%s" r="9.5"></circle>'
            '<text class="sephnum" x="%s" y="%s">%s</text>'
            '<text class="sephname" x="%s" y="%s">%s</text></a>'
            % (esc(node_id), esc(node["name"]), esc(node["summary"] or ""),
               " daath" if is_daath else "", x, y,
               x, y + 1.4, esc(node["glyph"] or ""),
               x, y + 16.5, esc(node["name"]))
        )

    return """<svg viewBox="-8 0 116 196" class="tree" role="img"
     aria-label="The Tree of Life: ten sephiroth joined by twenty-two paths">
  <g class="paths">%s</g>
  <g class="pathlabels">%s</g>
  <g class="sephiroth">%s</g>
</svg>""" % ("".join(edges), "".join(labels), "".join(circles))


def register(router, conn_factory):
    @router.route("/tree")
    def tree_view(req):
        conn = conn_factory()
        spec = paths()
        letters = {n["id"]: n for n in db.nodes_of_kind(conn, "letter")}
        trumps = {n["id"]: n for n in db.nodes_of_kind(conn, "tarot")}

        rows = "".join(
            """<tr>
  <td>%d</td>
  <td><a href="/symbol/%s">%s %s</a></td>
  <td><a href="/symbol/%s">%s</a></td>
  <td>%s &rarr; %s</td>
</tr>""" % (
                path["n"],
                esc(path["letter"]),
                esc(letters[path["letter"]]["glyph"]) if path["letter"] in letters else "",
                esc(letters[path["letter"]]["name"]) if path["letter"] in letters else "",
                esc(path["tarot"]),
                esc(trumps[path["tarot"]]["name"]) if path["tarot"] in trumps else "",
                esc(path["from"].split(".")[1].title()),
                esc(path["to"].split(".")[1].title()),
            )
            for path in spec["paths"]
        )

        table = """<table class="sourced">
<tr><th>Path</th><th>Letter</th><th>Trump</th><th>Joins</th></tr>%s</table>""" % rows

        content = """<h1>Tree of Life</h1>
<p class="lead">Ten sephiroth and twenty-two paths. Every path carries a Hebrew
letter and a tarot trump &mdash; which is why the Tree is where the systems in
this app actually meet.</p>
<figure>%s<figcaption>Click any sphere or any path. Daath, dashed, is not one of
the ten.</figcaption></figure>
%s""" % (diagram(conn), section("The twenty-two paths", table,
         note="Golden Dawn arrangement. Crowley's revision swaps the Emperor and "
              "the Star between paths 15 and 28; both attributions are recorded "
              "on those cards."))
        return page("Tree of Life", content, active="/tree")
