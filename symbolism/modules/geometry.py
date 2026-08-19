"""Sacred geometry, constructed rather than drawn.

Every figure here is computed from its actual definition - the flower of life
really is circles at every vertex of a triangular lattice, Metatron's cube
really is every chord between the thirteen centres. Nothing is traced by hand,
so the constructions are checkable.
"""

import math

from ..core.layout import page, section
from ..core.web import esc

SIZE = 360
C = SIZE / 2.0


def _svg(inner, size=SIZE, extra=""):
    return """<svg viewBox="0 0 %d %d" class="geo%s" role="img">%s</svg>""" % (
        size, size, (" " + extra) if extra else "", inner)


def circle(x, y, r, cls="geo-circle"):
    return '<circle class="%s" cx="%.3f" cy="%.3f" r="%.3f"></circle>' % (cls, x, y, r)


def line(x1, y1, x2, y2, cls="geo-line"):
    return '<line class="%s" x1="%.3f" y1="%.3f" x2="%.3f" y2="%.3f"></line>' % (
        cls, x1, y1, x2, y2)


# --- constructions ---------------------------------------------------------

def vesica_piscis():
    r = SIZE * 0.24
    parts = [
        circle(C - r / 2, C, r),
        circle(C + r / 2, C, r),
        line(C - r / 2, C, C + r / 2, C, "geo-line faint"),
    ]
    # The two intersection points, and the equilateral triangle they make.
    h = math.sqrt(r * r - (r / 2) ** 2)
    parts.append(line(C, C - h, C, C + h, "geo-line accent"))
    parts.append(circle(C - r / 2, C, 2.2, "geo-dot"))
    parts.append(circle(C + r / 2, C, 2.2, "geo-dot"))
    parts.append(circle(C, C - h, 2.2, "geo-dot"))
    parts.append(circle(C, C + h, 2.2, "geo-dot"))
    return _svg("".join(parts))


def _hex_lattice(rings, r):
    """Centres of a triangular lattice out to `rings` rings from the origin."""
    centres = []
    for q in range(-rings, rings + 1):
        for s in range(-rings, rings + 1):
            t = -q - s
            if abs(t) > rings:
                continue
            x = C + r * (q + s / 2.0)
            y = C + r * (math.sqrt(3) / 2.0) * s
            centres.append((x, y))
    return centres


def seed_of_life():
    r = SIZE * 0.15
    parts = [circle(C, C, r, "geo-circle accent")]
    for i in range(6):
        angle = math.pi / 2 + i * math.pi / 3
        parts.append(circle(C + r * math.cos(angle), C + r * math.sin(angle), r))
    return _svg("".join(parts))


def flower_of_life(rings=3):
    r = SIZE * 0.088
    centres = _hex_lattice(rings, r)
    bound = r * (rings + 1)
    parts = [circle(C, C, bound, "geo-circle bound")]
    for x, y in centres:
        if math.hypot(x - C, y - C) <= bound - r + 0.001:
            parts.append(circle(x, y, r))
    return _svg("".join(parts))


def fruit_of_life():
    """The thirteen circles that Metatron's cube is drawn from."""
    r = SIZE * 0.1
    centres = _fruit_centres(r)
    parts = [circle(x, y, r, "geo-circle" + (" accent" if i == 0 else ""))
             for i, (x, y) in enumerate(centres)]
    return _svg("".join(parts))


def _fruit_centres(r):
    """Centre, an inner ring of six at 2r, an outer ring of six at 4r."""
    centres = [(C, C)]
    for i in range(6):
        angle = math.pi / 2 + i * math.pi / 3
        centres.append((C + 2 * r * math.cos(angle), C + 2 * r * math.sin(angle)))
    for i in range(6):
        angle = math.pi / 2 + i * math.pi / 3
        centres.append((C + 4 * r * math.cos(angle), C + 4 * r * math.sin(angle)))
    return centres


def metatrons_cube():
    r = SIZE * 0.082
    centres = _fruit_centres(r)
    parts = []
    for i in range(len(centres)):
        for j in range(i + 1, len(centres)):
            parts.append(line(centres[i][0], centres[i][1],
                              centres[j][0], centres[j][1], "geo-line thin"))
    for x, y in centres:
        parts.append(circle(x, y, r, "geo-circle faint"))
    return _svg("".join(parts)), len(centres) * (len(centres) - 1) // 2


def golden_spiral():
    """Nested golden rectangles, each cut into a square plus a smaller golden
    rectangle, with a quarter-arc through every square.

    Cutting left, top, right then bottom in turn makes each arc begin exactly
    where the last one ended, which is what makes the curve continuous."""
    phi = (1 + math.sqrt(5)) / 2
    w = SIZE * 0.76
    h = w / phi
    x, y = (SIZE - w) / 2, (SIZE - h) / 2

    rects, arcs = [], []
    for step in range(11):
        side = min(w, h)
        if side < 0.6:
            break
        rects.append((x, y, w, h))
        cut = step % 4
        if cut == 0:      # square on the left: bottom-left to top-right, about the top-left
            sq = (x, y, side, side)
            start_pt, end_pt, centre = (x, y + side), (x + side, y), (x, y)
            x, w = x + side, w - side
        elif cut == 1:    # square on top: top-left to bottom-right, about the top-right
            sq = (x, y, side, side)
            start_pt, end_pt, centre = (x, y), (x + side, y + side), (x + side, y)
            y, h = y + side, h - side
        elif cut == 2:    # square on the right: top-right to bottom-left, about bottom-right
            sq = (x + w - side, y, side, side)
            start_pt, end_pt, centre = (x + w, y), (x + w - side, y + side), (x + w, y + side)
            w = w - side
        else:             # square at the bottom: bottom-right to top-left, about bottom-left
            sq = (x, y + h - side, side, side)
            start_pt, end_pt, centre = (x + w, y + h), (x, y + h - side), (x, y + h)
            h = h - side
        arcs.append((start_pt, end_pt, centre, side, sq))

    parts = []
    for rx, ry, rw, rh in rects:
        parts.append('<rect class="geo-line thin" x="%.3f" y="%.3f" width="%.3f" height="%.3f" fill="none"></rect>'
                     % (rx, ry, rw, rh))
    for (sx, sy), (ex, ey), (cx, cy), radius, _sq in arcs:
        cross = (sx - cx) * (ey - cy) - (sy - cy) * (ex - cx)
        sweep = 1 if cross > 0 else 0
        parts.append('<path class="geo-line accent" d="M %.3f %.3f A %.3f %.3f 0 0 %d %.3f %.3f" fill="none"></path>'
                     % (sx, sy, radius, radius, sweep, ex, ey))
    return _svg("".join(parts))


def golden_spiral_arcs():
    """Exposed so the tests can check that the arcs actually join up."""
    import re as _re
    svg = golden_spiral()
    return _re.findall(r'd="M ([\d.]+) ([\d.]+) A [\d.]+ [\d.]+ 0 0 \d ([\d.]+) ([\d.]+)"', svg)


def pentagram():
    r = SIZE * 0.36
    pts = [(C + r * math.cos(-math.pi / 2 + i * 2 * math.pi / 5),
            C + r * math.sin(-math.pi / 2 + i * 2 * math.pi / 5)) for i in range(5)]
    parts = [circle(C, C, r, "geo-circle faint")]
    # The pentagon.
    parts.append('<polygon class="geo-line thin" points="%s" fill="none"></polygon>'
                 % " ".join("%.3f,%.3f" % p for p in pts))
    # The star: every second vertex.
    order = [pts[(i * 2) % 5] for i in range(6)]
    parts.append('<polyline class="geo-line accent" points="%s" fill="none"></polyline>'
                 % " ".join("%.3f,%.3f" % p for p in order))
    for x, y in pts:
        parts.append(circle(x, y, 2.6, "geo-dot"))
    return _svg("".join(parts))


# The five Platonic solids as vertex/edge lists, drawn in orthographic projection.
def _project(vertices, scale, tilt=0.55, turn=0.6):
    """Rotate about y then x, then drop z."""
    out = []
    for x, y, z in vertices:
        x1 = x * math.cos(turn) + z * math.sin(turn)
        z1 = -x * math.sin(turn) + z * math.cos(turn)
        y1 = y * math.cos(tilt) - z1 * math.sin(tilt)
        out.append((C + x1 * scale, C - y1 * scale))
    return out


PHI = (1 + math.sqrt(5)) / 2


def _solids():
    tet_v = [(1, 1, 1), (1, -1, -1), (-1, 1, -1), (-1, -1, 1)]
    tet_e = [(a, b) for a in range(4) for b in range(a + 1, 4)]

    cube_v = [(x, y, z) for x in (-1, 1) for y in (-1, 1) for z in (-1, 1)]
    cube_e = [(i, j) for i in range(8) for j in range(i + 1, 8)
              if sum(1 for a, b in zip(cube_v[i], cube_v[j]) if a != b) == 1]

    oct_v = [(1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)]
    oct_e = [(i, j) for i in range(6) for j in range(i + 1, 6)
             if not all(a == -b for a, b in zip(oct_v[i], oct_v[j]))]

    ico_v = []
    for s1 in (-1, 1):
        for s2 in (-1, 1):
            ico_v += [(0, s1 * 1, s2 * PHI), (s1 * 1, s2 * PHI, 0), (s2 * PHI, 0, s1 * 1)]
    ico_e = _edges_by_shortest(ico_v)

    dod_v = [(x, y, z) for x in (-1, 1) for y in (-1, 1) for z in (-1, 1)]
    for s1 in (-1, 1):
        for s2 in (-1, 1):
            dod_v += [(0, s1 / PHI, s2 * PHI), (s1 / PHI, s2 * PHI, 0), (s2 * PHI, 0, s1 / PHI)]
    dod_e = _edges_by_shortest(dod_v)

    return [
        ("Tetrahedron", "Fire", tet_v, tet_e, 4, 6, 4),
        ("Cube", "Earth", cube_v, cube_e, 8, 12, 6),
        ("Octahedron", "Air", oct_v, oct_e, 6, 12, 8),
        ("Icosahedron", "Water", ico_v, ico_e, 12, 30, 20),
        ("Dodecahedron", "Aether", dod_v, dod_e, 20, 30, 12),
    ]


def _edges_by_shortest(vertices, tolerance=1e-6):
    """Join every pair separated by the minimum distance - which is what an edge is."""
    best = None
    for i in range(len(vertices)):
        for j in range(i + 1, len(vertices)):
            d = math.dist(vertices[i], vertices[j])
            if best is None or d < best - tolerance:
                best = d
    return [(i, j) for i in range(len(vertices)) for j in range(i + 1, len(vertices))
            if abs(math.dist(vertices[i], vertices[j]) - best) < 1e-6]


def platonic_solids():
    out = []
    for name, element, vertices, edges, v, e, f in _solids():
        span = max(max(abs(c) for c in vertex) for vertex in vertices)
        pts = _project(vertices, (SIZE * 0.34) / span)
        parts = [line(pts[i][0], pts[i][1], pts[j][0], pts[j][1], "geo-line thin")
                 for i, j in edges]
        parts += [circle(x, y, 2.4, "geo-dot") for x, y in pts]
        out.append((name, element, _svg("".join(parts)), v, e, f))
    return out


FIGURES = [
    ("vesica", "Vesica Piscis", vesica_piscis,
     "Two circles, each passing through the other's centre. The almond between "
     "them is the oldest generative figure in the tradition - every construction "
     "below can be built from it with nothing but compasses. Its intersections "
     "give an equilateral triangle for free, which is why it comes first."),
    ("seed", "Seed of Life", seed_of_life,
     "Six circles round a seventh, each centred on the ring of the one before. "
     "Six is the number of circles of equal size that touch a central one, which "
     "is a fact about the plane rather than a mystical claim - and is why the "
     "hexagon turns up everywhere from honeycomb to snowflakes."),
    ("flower", "Flower of Life", lambda: flower_of_life(3),
     "The seed extended across a triangular lattice and cropped to a circle. The "
     "pattern is incised into a granite column at the Osireion at Abydos and "
     "appears independently in Assyrian, Roman, Byzantine and Chinese ornament. "
     "It is drawn here from the lattice, not copied."),
    ("fruit", "Fruit of Life", fruit_of_life,
     "Thirteen circles taken out of the flower - the centre, a ring of six, and "
     "a ring of six further out. On its own it is quiet; its interest is what "
     "happens when the centres are joined."),
    ("metatron", "Metatron's Cube", lambda: metatrons_cube()[0],
     "Every chord between the thirteen centres of the Fruit of Life - seventy-eight "
     "lines in all. Drawn completely, the figure contains flattened projections of "
     "all five Platonic solids, which is the whole reason anyone cares about it."),
    ("pentagram", "Pentagram in the Pentagon", pentagram,
     "Join every second vertex of a regular pentagon and the star appears, with a "
     "smaller pentagon inside it, and so on without end. Every length in the figure "
     "stands to the next in the golden ratio - the fact that is said to have "
     "embarrassed the Pythagoreans, since it cannot be written as a fraction."),
    ("spiral", "Golden Spiral", golden_spiral,
     "A rectangle whose sides stand in the ratio 1:1.618. Cut a square from it and "
     "the remainder is the same shape again; quarter-arcs through the squares "
     "approximate the logarithmic spiral. Common in shells and sunflower heads, and "
     "claimed for a great deal of architecture on much thinner evidence."),
]


# --- views -----------------------------------------------------------------

def register(router, conn_factory):
    @router.route("/workshop/geometry")
    def geometry_view(req):
        figures = "".join(
            """<div class="geo-item">
  <figure>%s<figcaption>%s</figcaption></figure>
  <p class="body-text">%s</p>
</div>""" % (draw(), esc(title), esc(text))
            for _key, title, draw, text in FIGURES
        )

        solids = "".join(
            """<div class="geo-item small">
  <figure>%s<figcaption>%s &mdash; %s</figcaption></figure>
  <p class="note">%d vertices, %d edges, %d faces</p>
</div>""" % (svg, esc(name), esc(element), v, e, f)
            for name, element, svg, v, e, f in platonic_solids()
        )

        _cube, chords = metatrons_cube()

        content = """<h1>Sacred geometry</h1>
<p class="lead">Constructions, computed from their definitions rather than
traced. Every figure below is generated when the page loads.</p>
<div class="geo-grid">%s</div>
%s
%s""" % (
            figures,
            section(
                "The five Platonic solids",
                '<div class="geo-grid">%s</div>' % solids,
                note="The only five convex solids with identical regular faces meeting "
                     "identically at every vertex - a fact Euclid proves at the very end "
                     "of the Elements. Plato assigns four to the elements in the Timaeus "
                     "and the dodecahedron to the cosmos itself. Drawn from their "
                     "coordinates, with edges found as the shortest vertex pairs.",
            ),
            section("A note on the drawings",
                    '<p class="body-text">Metatron\'s cube here is all %d chords between '
                    'the thirteen centres, not a stylised version. The Platonic solids are '
                    'projected from real coordinates involving the golden ratio, which is '
                    'why the icosahedron and dodecahedron look slightly irregular from this '
                    'angle - they are, from this angle.</p>' % chords),
        )
        return page("Sacred geometry", content, active="/workshop/geometry")
