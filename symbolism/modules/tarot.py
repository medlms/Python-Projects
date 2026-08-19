"""Tarot: the deck, the spreads, and the draw."""

import json
import random

from ..core import db
from ..core.layout import chip, page, section
from ..core.web import esc

RNG = random.SystemRandom()

SPREADS = {
    "one": ("One card", ["The card"]),
    "three": ("Three cards", ["Past", "Present", "Future"]),
    "situation": ("Situation", ["Situation", "Obstacle", "Advice"]),
    "horseshoe": ("Horseshoe", [
        "The past", "The present", "Hidden influences", "The querent",
        "Others involved", "What to do", "The outcome"]),
    "celtic": ("Celtic Cross", [
        "The heart of it", "What crosses it", "The root", "The recent past",
        "What is possible", "The near future", "Your own stance",
        "Others and surroundings", "Hopes and fears", "The outcome"]),
}


def deck(conn):
    return db.nodes_of_kind(conn, "tarot")


def draw(conn, spread="three", reversals=True):
    _, positions = SPREADS.get(spread, SPREADS["three"])
    cards = deck(conn)
    if len(cards) < len(positions):
        return []
    chosen = RNG.sample(cards, len(positions))
    return [
        {
            "position": position,
            "card": card,
            "reversed": bool(reversals and RNG.random() < 0.5),
        }
        for position, card in zip(positions, chosen)
    ]


def reading_text(drawn):
    """Plain-text form, for saving into the journal."""
    lines = []
    for item in drawn:
        lines.append("%s: %s%s" % (
            item["position"], item["card"]["name"],
            " (reversed)" if item["reversed"] else ""))
    return "\n".join(lines)


# --- views -----------------------------------------------------------------

def register(router, conn_factory):
    @router.route("/tarot")
    def tarot_index(req):
        conn = conn_factory()
        cards = deck(conn)
        majors = [c for c in cards if c["data"].get("arcana") == "major"]
        minors = [c for c in cards if c["data"].get("arcana") != "major"]

        spread = req.get("spread")
        drawn_html = ""
        if spread:
            drawn = draw(conn, spread, reversals=req.get("reversals", "1") != "0")
            drawn_html = _drawn_html(drawn, spread)

        options = "".join(
            '<a class="button" href="/tarot?spread=%s">%s</a> ' % (key, esc(label))
            for key, (label, _) in SPREADS.items()
        )

        by_suit = {}
        for card in minors:
            by_suit.setdefault(card["data"].get("suit_name", "Court"), []).append(card)

        listing = section(
            "Major arcana",
            '<div class="chips">%s</div>' % "".join(
                chip(c["id"], c["name"], c["glyph"] or "", "tarot") for c in majors),
            note="The twenty-two trumps, with their Golden Dawn attributions to the Hebrew letters.",
        )
        for suit in ["Wands", "Cups", "Swords", "Pentacles"]:
            if suit in by_suit:
                listing += section(
                    suit,
                    '<div class="chips">%s</div>' % "".join(
                        chip(c["id"], c["name"], "", "tarot") for c in by_suit[suit]),
                )

        content = """<h1>Tarot</h1>
<p class="lead">Seventy-eight cards. Draw one, or read the deck straight through.</p>
<p class="note">Spreads: %s</p>
%s
%s""" % (options, drawn_html, listing)
        return page("Tarot", content, active="/tarot")

    @router.route("/tarot/draw", methods=("POST",))
    def tarot_draw(req):
        from ..core.web import redirect
        return redirect("/tarot?spread=%s" % (req.form("spread") or "three"))


def _drawn_html(drawn, spread):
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
            esc(item["position"]), esc(item["card"]["id"]),
            esc(item["card"]["glyph"] or ""), esc(item["card"]["name"]),
            '<span class="rev">reversed</span>' if item["reversed"] else "",
            esc(_meaning(item)),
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
        esc("Tarot: %s" % label),
        esc(reading_text(drawn)),
        esc(",".join(item["card"]["id"] for item in drawn)),
    )
    return section(
        label,
        '<div class="draw">%s</div>%s' % (cards, save),
        note="Drawn just now. Reload for another.",
    )


def _meaning(item):
    data = item["card"]["data"]
    if item["reversed"]:
        return data.get("reversed") or data.get("upright") or ""
    return data.get("upright") or item["card"]["summary"] or ""
