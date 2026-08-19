"""Shared page chrome: the shell every view renders into."""

from .web import esc

NAV = [
    ("/", "Home"),
    ("/browse", "Dictionary"),
    ("/tarot", "Tarot"),
    ("/iching", "I Ching"),
    ("/runes", "Runes"),
    ("/tree", "Tree of Life"),
    ("/workshop/sigil", "Sigil"),
    ("/workshop/geometry", "Geometry"),
    ("/numbers", "Numbers"),
    ("/almanac", "Almanac"),
    ("/journal", "Journal"),
]


def page(title, content, active="", subtitle=""):
    nav = "".join(
        '<a class="%s" href="%s">%s</a>' % ("on" if href == active else "", esc(href), esc(label))
        for href, label in NAV
    )
    head = ""
    if subtitle:
        head = '<p class="page-sub">%s</p>' % esc(subtitle)
    return """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<title>%s &middot; Symbolism</title>
<link rel="stylesheet" href="/static/style.css">
<link rel="manifest" href="/static/manifest.webmanifest">
<meta name="theme-color" content="#12100e">
<meta name="description" content="A cross-referenced reference to the symbols of the mystical traditions, and to where they disagree.">
<link rel="icon" href="/static/icon-192.png" sizes="192x192" type="image/png">
<link rel="apple-touch-icon" href="/static/apple-touch-icon.png">
<meta name="apple-mobile-web-app-capable" content="yes">
<meta name="mobile-web-app-capable" content="yes">
<meta name="apple-mobile-web-app-status-bar-style" content="black-translucent">
<meta name="apple-mobile-web-app-title" content="Symbolism">
</head>
<body>
<header class="top">
  <a class="brand" href="/"><span class="brand-glyph">&#9737;</span> Symbolism</a>
  <form class="search" action="/search" method="get" role="search">
    <input type="search" name="q" placeholder="Search every system&hellip;" aria-label="Search" autocomplete="off">
  </form>
</header>
<nav class="nav">%s</nav>
<main>
%s
%s
</main>
<footer>
  <p>A reference to what traditions have said about their own symbols.
     Every correspondence names the source that asserted it &mdash; the systems
     disagree, and the disagreements are the interesting part.</p>
</footer>
<script>
// Only registers where the browser allows it - HTTPS, or localhost.
if ("serviceWorker" in navigator) {
  window.addEventListener("load", function () {
    navigator.serviceWorker.register("/sw.js", { scope: "/" });
  });
}
</script>
</body>
</html>""" % (esc(title), nav, head, content)


def chip(node_id, name, glyph="", kind=""):
    """A tappable link to a node - the basic unit of the whole interface."""
    mark = '<span class="chip-glyph">%s</span>' % esc(glyph) if glyph else ""
    return '<a class="chip" href="/symbol/%s" data-kind="%s">%s<span>%s</span></a>' % (
        esc(node_id),
        esc(kind),
        mark,
        esc(name),
    )


def card(href, title, glyph="", body=""):
    return """<a class="card" href="%s">
  <span class="card-glyph">%s</span>
  <strong>%s</strong>
  <span class="card-body">%s</span>
</a>""" % (esc(href), esc(glyph), esc(title), esc(body))


def section(title, inner, note=""):
    note_html = '<p class="note">%s</p>' % esc(note) if note else ""
    return '<section><h2>%s</h2>%s%s</section>' % (esc(title), note_html, inner)


KIND_LABELS = {
    "planet": "Planets",
    "element": "Elements",
    "sign": "Zodiac",
    "sephira": "Sephiroth",
    "letter": "Hebrew letters",
    "tarot": "Tarot",
    "rune": "Runes",
    "hexagram": "Hexagrams",
    "metal": "Metals",
    "colour": "Colours",
    "herb": "Plants",
    "stone": "Stones",
    "animal": "Animals",
    "alchemy": "Alchemy",
    "deity": "Deities",
    "day": "Days",
    "number": "Numbers",
    "symbol": "Dictionary",
    "direction": "Directions",
}


def kind_label(kind):
    return KIND_LABELS.get(kind, kind.replace("-", " ").title())
