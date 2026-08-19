"""The sigil workshop.

Two methods, both of which actually compute something rather than decorate:

  Rose wheel   - the letters of the reduced intent placed round a circle and
                 joined in order. The modern chaos-magic method.
  Planetary    - Agrippa's kamea. Each planet has a magic square; the letters
  kamea          of the intent become numbers, the numbers become cells, and
                 the line traced between the cells is the sigil. This is the
                 method the grimoires actually describe.
"""

import math

from ..core.layout import page, section
from ..core.web import esc

VOWELS = set("AEIOU")

# Agrippa's magic squares of the planets, Three Books of Occult Philosophy II.22.
KAMEA = {
    "saturn": [[4, 9, 2], [3, 5, 7], [8, 1, 6]],
    "jupiter": [[4, 14, 15, 1], [9, 7, 6, 12], [5, 11, 10, 8], [16, 2, 3, 13]],
    "mars": [[11, 24, 7, 20, 3], [4, 12, 25, 8, 16], [17, 5, 13, 21, 9],
             [10, 18, 1, 14, 22], [23, 6, 19, 2, 15]],
    "sun": [[6, 32, 3, 34, 35, 1], [7, 11, 27, 28, 8, 30], [19, 14, 16, 15, 23, 24],
            [18, 20, 22, 21, 17, 13], [25, 29, 10, 9, 26, 12], [36, 5, 33, 4, 2, 31]],
    "venus": [[22, 47, 16, 41, 10, 35, 4], [5, 23, 48, 17, 42, 11, 29],
              [30, 6, 24, 49, 18, 36, 12], [13, 31, 7, 25, 43, 19, 37],
              [38, 14, 32, 1, 26, 44, 20], [21, 39, 8, 33, 2, 27, 45],
              [46, 15, 40, 9, 34, 3, 28]],
    "mercury": [[8, 58, 59, 5, 4, 62, 63, 1], [49, 15, 14, 52, 53, 11, 10, 56],
                [41, 23, 22, 44, 45, 19, 18, 48], [32, 34, 35, 29, 28, 38, 39, 25],
                [40, 26, 27, 37, 36, 30, 31, 33], [17, 47, 46, 20, 21, 43, 42, 24],
                [9, 55, 54, 12, 13, 51, 50, 16], [64, 2, 3, 61, 60, 6, 7, 57]],
    "moon": [[37, 78, 29, 70, 21, 62, 13, 54, 5], [6, 38, 79, 30, 71, 22, 63, 14, 46],
             [47, 7, 39, 80, 31, 72, 23, 55, 15], [16, 48, 8, 40, 81, 32, 64, 24, 56],
             [57, 17, 49, 9, 41, 73, 33, 65, 25], [26, 58, 18, 50, 1, 42, 74, 34, 66],
             [67, 27, 59, 10, 51, 2, 43, 75, 35], [36, 68, 19, 60, 11, 52, 3, 44, 76],
             [77, 28, 69, 20, 61, 12, 53, 4, 45]],
}

PLANET_ORDER = ["saturn", "jupiter", "mars", "sun", "venus", "mercury", "moon"]

PLANET_FOR = {
    "saturn": "limit, endings, binding, patience, property",
    "jupiter": "increase, fortune, patronage, law",
    "mars": "severance, courage, contest, surgery",
    "sun": "health, clarity, standing, the centre of a matter",
    "venus": "attraction, art, friendship, reconciliation",
    "mercury": "speech, learning, travel, negotiation",
    "moon": "dream, memory, tides, the body",
}


def magic_sum(square):
    return sum(square[0])


def verify(square):
    """A kamea that is not magic is a typo. Check every time."""
    n = len(square)
    target = magic_sum(square)
    lines = [row[:] for row in square]
    lines += [[square[r][c] for r in range(n)] for c in range(n)]
    lines.append([square[i][i] for i in range(n)])
    lines.append([square[i][n - 1 - i] for i in range(n)])
    if any(sum(line) != target for line in lines):
        return False
    flat = sorted(value for row in square for value in row)
    return flat == list(range(1, n * n + 1))


def reduce_intent(text):
    """Strip to letters, drop vowels, then drop repeats - keeping first appearance."""
    letters = [ch for ch in text.upper() if ch.isalpha()]
    consonants = [ch for ch in letters if ch not in VOWELS]
    kept, seen = [], set()
    for ch in consonants:
        if ch not in seen:
            seen.add(ch)
            kept.append(ch)
    return {
        "letters": "".join(letters),
        "consonants": "".join(consonants),
        "reduced": "".join(kept),
    }


# --- rose wheel ------------------------------------------------------------

def rose_wheel(reduced, size=320):
    """Letters A-Z round a circle, joined in the order they appear."""
    if not reduced:
        return ""
    r_outer, r_letter, centre = size * 0.42, size * 0.36, size / 2.0
    marks, points = [], []

    for index, letter in enumerate("ABCDEFGHIJKLMNOPQRSTUVWXYZ"):
        angle = -math.pi / 2 + 2 * math.pi * index / 26.0
        lx = centre + r_letter * math.cos(angle)
        ly = centre + r_letter * math.sin(angle)
        used = letter in reduced
        marks.append(
            '<text class="wheel-letter%s" x="%.2f" y="%.2f">%s</text>'
            % (" used" if used else "", lx, ly + 4, letter)
        )

    for letter in reduced:
        index = ord(letter) - 65
        angle = -math.pi / 2 + 2 * math.pi * index / 26.0
        points.append((centre + r_letter * 0.82 * math.cos(angle),
                       centre + r_letter * 0.82 * math.sin(angle)))

    return _trace_svg(points, marks, size, centre, r_outer)


# --- planetary kamea -------------------------------------------------------

def kamea_positions(square):
    n = len(square)
    return {square[r][c]: (r, c) for r in range(n) for c in range(n)}


def letters_to_numbers(reduced, limit):
    """A=1..Z=26, folded to land inside the square."""
    numbers = []
    for letter in reduced:
        value = ord(letter) - 64
        while value > limit:
            value -= limit
        numbers.append(value)
    return numbers


def kamea_sigil(reduced, planet, size=320):
    square = KAMEA[planet]
    n = len(square)
    numbers = letters_to_numbers(reduced, n * n)
    positions = kamea_positions(square)

    pad = size * 0.09
    cell = (size - 2 * pad) / n
    marks = []
    for r in range(n):
        for c in range(n):
            x = pad + c * cell + cell / 2
            y = pad + r * cell + cell / 2
            marks.append('<rect class="kamea-cell" x="%.2f" y="%.2f" width="%.2f" height="%.2f"></rect>'
                         % (pad + c * cell, pad + r * cell, cell, cell))
            used = square[r][c] in numbers
            marks.append('<text class="kamea-num%s" x="%.2f" y="%.2f">%d</text>'
                         % (" used" if used else "", x, y + cell * 0.13, square[r][c]))

    points = []
    for value in numbers:
        r, c = positions[value]
        points.append((pad + c * cell + cell / 2, pad + r * cell + cell / 2))

    return _trace_svg(points, marks, size, None, None), numbers


# --- shared drawing --------------------------------------------------------

def _trace_svg(points, marks, size, centre=None, radius=None):
    frame = ""
    if centre is not None:
        frame = ('<circle class="wheel-ring" cx="%.2f" cy="%.2f" r="%.2f"></circle>'
                 '<circle class="wheel-ring inner" cx="%.2f" cy="%.2f" r="%.2f"></circle>'
                 % (centre, centre, radius, centre, centre, radius * 0.78))

    path = ""
    caps = ""
    if points:
        path = '<polyline class="sigil-line" points="%s"></polyline>' % " ".join(
            "%.2f,%.2f" % point for point in points)
        # A small circle marks the start, a crossbar the end - the grimoire convention.
        sx, sy = points[0]
        caps += '<circle class="sigil-start" cx="%.2f" cy="%.2f" r="5"></circle>' % (sx, sy)
        ex, ey = points[-1]
        if len(points) > 1:
            px, py = points[-2]
            angle = math.atan2(ey - py, ex - px) + math.pi / 2
        else:
            angle = 0
        dx, dy = 7 * math.cos(angle), 7 * math.sin(angle)
        caps += ('<line class="sigil-end" x1="%.2f" y1="%.2f" x2="%.2f" y2="%.2f"></line>'
                 % (ex - dx, ey - dy, ex + dx, ey + dy))

    return """<svg viewBox="0 0 %d %d" class="sigil" role="img" aria-label="Generated sigil">
  %s%s%s%s
</svg>""" % (size, size, frame, "".join(marks), path, caps)


# --- views -----------------------------------------------------------------

def register(router, conn_factory):
    @router.route("/workshop/sigil", methods=("GET", "POST"))
    def sigil_view(req):
        intent = (req.form("intent") or req.get("intent") or "").strip()
        planet = (req.form("planet") or req.get("planet") or "mars").lower()
        if planet not in KAMEA:
            planet = "mars"

        result = ""
        if intent:
            parts = reduce_intent(intent)
            reduced = parts["reduced"]
            if reduced:
                wheel = rose_wheel(reduced)
                kamea_svg, numbers = kamea_sigil(reduced, planet)
                square = KAMEA[planet]
                result = """<div class="working">
  <div class="work-step"><span>Statement</span><code>%s</code></div>
  <div class="work-step"><span>Letters only</span><code>%s</code></div>
  <div class="work-step"><span>Vowels removed</span><code>%s</code></div>
  <div class="work-step"><span>Repeats removed</span><code class="final">%s</code></div>
  <div class="work-step"><span>As numbers on the %s square</span><code>%s</code></div>
</div>
<div class="sigil-pair">
  <figure>%s<figcaption>Rose wheel &mdash; the letters joined in order</figcaption></figure>
  <figure>%s<figcaption>Kamea of %s &mdash; %d&times;%d, magic sum %d</figcaption></figure>
</div>
<p class="note">Right-click either sigil and choose &ldquo;Save image&rdquo;, or
screenshot it. What you do with it afterwards is the tradition's business, not
this app's.</p>""" % (
                    esc(intent), esc(parts["letters"]), esc(parts["consonants"]),
                    esc(reduced), esc(planet.title()),
                    esc(" ".join(str(n) for n in numbers)),
                    wheel, kamea_svg, esc(planet.title()), len(square), len(square),
                    magic_sum(square),
                )
                result = section("Your sigil", result)
            else:
                result = '<p class="empty">That statement has no consonants to work with.</p>'

        options = "".join(
            '<option value="%s"%s>%s &mdash; %s</option>' % (
                key, " selected" if key == planet else "", key.title(), esc(PLANET_FOR[key]))
            for key in PLANET_ORDER
        )

        content = """<h1>Sigil workshop</h1>
<p class="lead">Write what you want as a single present-tense sentence. The
workshop strips it to consonants and traces what is left &mdash; once round a
rose wheel, and once across the magic square of a planet.</p>
<form class="stack" method="post" action="/workshop/sigil">
  <label for="intent">Statement of intent</label>
  <input type="text" id="intent" name="intent" value="%s"
         placeholder="It is my will to finish the work" autocomplete="off">
  <label for="planet">Planet</label>
  <select id="planet" name="planet">%s</select>
  <button type="submit">Draw the sigil</button>
</form>
%s
%s""" % (esc(intent), options, result, _explainer())
        return page("Sigil workshop", content, active="/workshop/sigil")


def _explainer():
    return section(
        "How the kamea method works",
        """<div class="body-text">
<p>Agrippa gives each of the seven planets a magic square &mdash; a grid in which
every row, column and diagonal sums to the same number. Saturn's is three by
three and sums to fifteen; the Moon's is nine by nine and sums to 369.</p>
<p>To make a sigil, the letters of a name or an intent are turned into numbers,
each number is found on the square, and a line is drawn from cell to cell in
order. A small circle marks where the line begins and a crossbar where it ends.
The resulting figure is the name written in the handwriting of that planet.</p>
<p>Traditionally the letters are Hebrew and the values are gematria. This
workshop uses the Latin alphabet with A=1, folding values that overshoot back
into the square, which keeps the method honest for English while remaining
exactly the same operation.</p>
</div>""",
        note="Agrippa, Three Books of Occult Philosophy II.22 (1533).",
    )
