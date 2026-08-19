"""I Ching: three-coin casting, changing lines, and the resulting hexagram."""

import random

from ..core import db
from ..core.layout import page, section
from ..core.web import esc

RNG = random.SystemRandom()

# Three coins, heads = 3, tails = 2. The sum gives the line.
LINE_NAMES = {
    6: ("old yin", True, 0),      # changing: becomes yang
    7: ("young yang", False, 1),
    8: ("young yin", False, 0),
    9: ("old yang", True, 1),     # changing: becomes yin
}


def cast_line():
    return sum(RNG.choice((2, 3)) for _ in range(3))


def cast(lines=None):
    """Return the six cast values, bottom line first."""
    return lines if lines else [cast_line() for _ in range(6)]


def resolve(values):
    """Turn six cast values into a primary and (if any lines change) a resulting
    hexagram, as pairs of six bits bottom-to-top."""
    primary = [LINE_NAMES[v][2] for v in values]
    changing = [i for i, v in enumerate(values) if LINE_NAMES[v][1]]
    if not changing:
        return primary, None, changing
    resulting = list(primary)
    for i in changing:
        resulting[i] = 1 - resulting[i]
    return primary, resulting, changing


def by_lines(conn, bits):
    """Look a hexagram up by its six lines."""
    for node in db.nodes_of_kind(conn, "hexagram"):
        if node["data"].get("lines") == list(bits):
            return node
    return None


def render_lines(bits, changing=()):
    """Draw the hexagram top line first, the way it is conventionally shown."""
    out = []
    for index in range(5, -1, -1):
        solid = bits[index] == 1
        mark = "———————" if solid else "———   ———"
        if index in changing:
            symbol = " ○" if solid else " ×"
            out.append('<span class="changing">%s%s</span>' % (mark, symbol))
        else:
            out.append(mark)
    return '<div class="hex-lines">%s</div>' % "<br>".join(out)


# --- views -----------------------------------------------------------------

def register(router, conn_factory):
    @router.route("/iching")
    def iching_index(req):
        conn = conn_factory()
        hexagrams = db.nodes_of_kind(conn, "hexagram")

        cast_html = ""
        if req.get("cast"):
            cast_html = _cast_html(conn)

        table = "".join(
            '<a class="hexcell" href="/symbol/%s"><span class="hg">%s</span>'
            '<span class="hn">%s</span></a>' % (
                esc(h["id"]), esc(h["glyph"]), esc(h["name"]))
            for h in hexagrams
        )

        content = """<h1>I Ching</h1>
<p class="lead">Sixty-four hexagrams. Throw three coins six times, or read the
Book of Changes straight through.</p>
<p class="note"><a class="button" href="/iching?cast=1">Cast the coins</a></p>
%s
%s""" % (cast_html, section("The sixty-four", '<div class="hexgrid">%s</div>' % table))
        return page("I Ching", content, active="/iching")


def _cast_html(conn):
    values = cast()
    primary_bits, resulting_bits, changing = resolve(values)
    primary = by_lines(conn, primary_bits)
    resulting = by_lines(conn, resulting_bits) if resulting_bits else None

    parts = ["""<div class="draw">
  <div class="drawn">
    <div class="pos">Cast</div>
    %s
    <a class="nm" href="/symbol/%s">%s %s</a>
    <p>%s</p>
  </div>""" % (
        render_lines(primary_bits, changing),
        esc(primary["id"]), esc(primary["glyph"]), esc(primary["name"]),
        esc(primary["data"].get("judgement", "")),
    )]

    if resulting:
        parts.append("""<div class="drawn">
    <div class="pos">Changing into</div>
    %s
    <a class="nm" href="/symbol/%s">%s %s</a>
    <p>%s</p>
  </div>""" % (
            render_lines(resulting_bits),
            esc(resulting["id"]), esc(resulting["glyph"]), esc(resulting["name"]),
            esc(resulting["data"].get("judgement", "")),
        ))
    parts.append("</div>")

    if changing:
        note = ("Lines %s are moving, marked ○ for old yang and × for old yin. "
                "A moving line is read as the point of change, and the second "
                "hexagram is where the situation is going." %
                ", ".join(str(i + 1) for i in changing))
    else:
        note = ("No moving lines. The situation is stable and only the first "
                "hexagram is read.")

    body = "".join(parts)
    save = """<form method="post" action="/journal/save-reading" class="stack">
  <input type="hidden" name="kind" value="reading">
  <input type="hidden" name="title" value="%s">
  <input type="hidden" name="body" value="%s">
  <input type="hidden" name="nodes" value="%s">
  <button type="submit">Save to journal</button>
</form>""" % (
        esc("I Ching: %s" % primary["name"]),
        esc("Cast %s\n%s%s" % (
            " ".join(str(v) for v in values), primary["name"],
            " changing into %s" % resulting["name"] if resulting else "")),
        esc(",".join(filter(None, [primary["id"], resulting["id"] if resulting else ""]))),
    )
    return section("The cast", body + save, note=note)
