"""Runes: the Elder Futhark, looked up or cast.

Eight of the twenty-four runes are symmetrical and have no reversed form.
Casting respects that rather than inventing a merkstave for them.
"""

import random

from ..core import db
from ..core.layout import page, section
from ..core.web import esc

RNG = random.SystemRandom()

SPREADS = {
    "one": ("One rune", ["The rune"]),
    "three": ("Three runes", ["What is behind", "What is now", "What is coming"]),
    "norns": ("The Norns", ["Urd, what was laid down", "Verdandi, what is becoming",
                            "Skuld, what is owed"]),
    "five": ("Five runes", ["The matter", "The obstacle", "What helps",
                            "What is asked of you", "The outcome"]),
}


def row(conn):
    return db.nodes_of_kind(conn, "rune")


def cast(conn, spread="three"):
    _, positions = SPREADS.get(spread, SPREADS["three"])
    runes = row(conn)
    if len(runes) < len(positions):
        return []
    chosen = RNG.sample(runes, len(positions))
    drawn = []
    for position, rune in zip(positions, chosen):
        reversible = rune["data"].get("reversible", True)
        drawn.append({
            "position": position,
            "rune": rune,
            "merkstave": bool(reversible and RNG.random() < 0.5),
        })
    return drawn


def meaning(item):
    data = item["rune"]["data"]
    if item["merkstave"]:
        return data.get("merkstave") or data.get("upright") or ""
    return data.get("upright") or ""


# --- views -----------------------------------------------------------------

def register(router, conn_factory):
    @router.route("/runes")
    def runes_index(req):
        conn = conn_factory()
        runes = row(conn)

        cast_html = ""
        spread = req.get("spread")
        if spread:
            cast_html = _cast_html(cast(conn, spread), spread)

        options = "".join(
            '<a class="button" href="/runes?spread=%s">%s</a> ' % (key, esc(label))
            for key, (label, _) in SPREADS.items()
        )

        cells = "".join(
            """<a class="runecell" href="/symbol/%s">
  <span class="rg">%s</span>
  <span class="rn">%s</span>
  <span class="rs">%s</span>
</a>""" % (esc(r["id"]), esc(r["glyph"]), esc(r["name"]), esc(r["data"].get("letter", "")))
            for r in runes
        )

        fixed = [r["name"] for r in runes if not r["data"].get("reversible", True)]
        content = """<h1>Runes</h1>
<p class="lead">The Elder Futhark: twenty-four staves, in the order they were carved.</p>
<p class="note">Casts: %s</p>
%s
%s""" % (options, cast_html, section(
            "The row",
            '<div class="runegrid">%s</div>' % cells,
            note="%s are symmetrical and have no reversed form, so a cast never "
                 "gives them one." % ", ".join(fixed),
        ))
        return page("Runes", content, active="/runes")


def _cast_html(drawn, spread):
    if not drawn:
        return ""
    label = SPREADS.get(spread, SPREADS["three"])[0]
    cards = "".join(
        """<div class="drawn">
  <div class="pos">%s</div>
  <a class="nm" href="/symbol/%s">%s %s</a>
  %s
  <p>%s</p>
</div>""" % (
            esc(item["position"]), esc(item["rune"]["id"]),
            esc(item["rune"]["glyph"]), esc(item["rune"]["name"]),
            '<span class="rev">merkstave</span>' if item["merkstave"] else "",
            esc(meaning(item)),
        )
        for item in drawn
    )
    save = """<form method="post" action="/journal/save-reading" class="stack">
  <input type="hidden" name="kind" value="reading">
  <input type="hidden" name="title" value="%s">
  <input type="hidden" name="body" value="%s">
  <input type="hidden" name="nodes" value="%s">
  <button type="submit">Save to journal</button>
</form>""" % (
        esc("Runes: %s" % label),
        esc("\n".join("%s: %s%s" % (i["position"], i["rune"]["name"],
                                    " (merkstave)" if i["merkstave"] else "")
                      for i in drawn)),
        esc(",".join(i["rune"]["id"] for i in drawn)),
    )
    return section(label, '<div class="draw">%s</div>%s' % (cards, save),
                   note="Cast just now. Reload for another.")
