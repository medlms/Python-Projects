"""The almanac: planetary hours, the Moon, and the eight festivals.

The planetary hours are the classical Chaldean scheme, and they are *unequal*
hours: daylight is divided into twelve regardless of how long daylight is, so
a summer hour and a winter hour are different lengths. Getting that right is
the whole point of computing them rather than tabulating them.
"""

import datetime

from ..core.layout import page, section
from ..core.web import esc
from . import astro

# Chaldean order, slowest apparent motion first.
CHALDEAN = ["saturn", "jupiter", "mars", "sun", "venus", "mercury", "moon"]

# Monday is 0 in Python's weekday().
DAY_RULER = ["moon", "mars", "mercury", "jupiter", "venus", "saturn", "sun"]

GLYPH = {"saturn": "♄", "jupiter": "♃", "mars": "♂", "sun": "☉",
         "venus": "♀", "mercury": "☿", "moon": "☽"}

GOOD_FOR = {
    "saturn": "endings, boundaries, binding, patience, property, the dead",
    "jupiter": "increase, patronage, law, generosity, study",
    "mars": "cutting, contest, courage, surgery, defence",
    "sun": "health, standing, clarity, dealings with authority",
    "venus": "love, art, reconciliation, friendship, beauty",
    "mercury": "speech, writing, trade, travel, negotiation",
    "moon": "dreams, memory, the body, journeys by water, secrets",
}

SABBATS = [
    ("Imbolc", (2, 1), None, "The first stirring under the ground. Brigid; lambs and milk."),
    ("Ostara", None, 0, "The spring equinox. Balance, tipping toward the light."),
    ("Beltane", (5, 1), None, "Fire and fertility. Cattle driven between two fires."),
    ("Litha", None, 90, "The summer solstice. The longest day, and the turn."),
    ("Lughnasadh", (8, 1), None, "First harvest. Lugh's games; the first loaf."),
    ("Mabon", None, 180, "The autumn equinox. Balance, tipping toward the dark."),
    ("Samhain", (11, 1), None, "The last harvest, and the year's hinge. The dead are close."),
    ("Yule", None, 270, "The winter solstice. The longest night, and the return."),
]


def hours_for(date, latitude, longitude):
    """The twenty-four unequal planetary hours covering one sunrise-to-sunrise day."""
    rise, setting = astro.sun_events(date, latitude, longitude)
    if isinstance(rise, str):
        return None, rise
    next_rise, _ = astro.sun_events(date + datetime.timedelta(days=1), latitude, longitude)
    if isinstance(next_rise, str):
        return None, next_rise

    # Build the boundaries as a list with the true sunset and sunrise pinned at
    # the ends, so the twelfth hour closes exactly where the thirteenth opens
    # instead of a rounding-width gap opening at dusk.
    day_bounds = [rise + (setting - rise) * i / 12 for i in range(12)] + [setting]
    night_bounds = [setting + (next_rise - setting) * i / 12 for i in range(12)] + [next_rise]

    ruler = DAY_RULER[date.weekday()]
    start = CHALDEAN.index(ruler)

    hours = []
    for i in range(12):
        hours.append({
            "n": i + 1, "phase": "day",
            "from": day_bounds[i], "to": day_bounds[i + 1],
            "planet": CHALDEAN[(start + i) % 7],
        })
    for i in range(12):
        hours.append({
            "n": i + 13, "phase": "night",
            "from": night_bounds[i], "to": night_bounds[i + 1],
            "planet": CHALDEAN[(start + 12 + i) % 7],
        })
    return hours, None


def current_hour(hours, moment):
    for hour in hours or []:
        if hour["from"] <= moment < hour["to"]:
            return hour
    return None


def sabbats_for(year):
    out = []
    for name, fixed, degrees, note in SABBATS:
        if fixed:
            when = datetime.datetime(year, fixed[0], fixed[1])
            exact = False
        else:
            when = astro.solar_longitude_crossing(year, degrees)
            exact = True
        out.append({"name": name, "when": when, "exact": exact, "note": note})
    out.sort(key=lambda item: item["when"])
    return out


# --- views -----------------------------------------------------------------

DEFAULT_LAT, DEFAULT_LON, DEFAULT_PLACE = 51.5074, -0.1278, "London"


def register(router, conn_factory):
    @router.route("/almanac")
    def almanac_view(req):
        try:
            latitude = float(req.get("lat", DEFAULT_LAT))
            longitude = float(req.get("lon", DEFAULT_LON))
        except ValueError:
            latitude, longitude = DEFAULT_LAT, DEFAULT_LON
        latitude = max(-89.9, min(89.9, latitude))
        longitude = max(-180.0, min(180.0, longitude))

        now = datetime.datetime.utcnow()
        today = now.date()

        rise, setting = astro.sun_events(today, latitude, longitude)
        hours, polar = hours_for(today, latitude, longitude)
        current = current_hour(hours, now)
        moon = astro.moon_phase(now)

        if polar:
            sun_html = ('<p class="empty">At this latitude the Sun does not %s today, '
                        'so the planetary hours have no sunrise to start from. The '
                        'classical scheme simply does not cover the polar day.</p>'
                        % ("set" if polar == astro.ALWAYS_UP else "rise"))
        else:
            day_len = (setting - rise) / 12
            night_len = (datetime.timedelta(days=1) - (setting - rise)) / 12
            sun_html = """<div class="almanac-now">
  <div><span>Sunrise</span><strong>%s</strong></div>
  <div><span>Sunset</span><strong>%s</strong></div>
  <div><span>Daylight hour</span><strong>%d min</strong></div>
  <div><span>Night hour</span><strong>%d min</strong></div>
</div>""" % (rise.strftime("%H:%M"), setting.strftime("%H:%M"),
             round(day_len.total_seconds() / 60), round(night_len.total_seconds() / 60))

        now_html = ""
        if current:
            planet = current["planet"]
            now_html = """<a class="daily" href="/symbol/planet.%s">
  <span class="daily-glyph">%s</span>
  <span class="daily-text">
    <strong>Hour of %s</strong>
    <em>%s hour %d of the %s &mdash; good for %s</em>
  </span>
</a>""" % (esc(planet), esc(GLYPH[planet]), esc(planet.title()),
           current["phase"].title(), current["n"] - (0 if current["phase"] == "day" else 12),
           current["phase"], esc(GOOD_FOR[planet]))

        moon_html = """<a class="daily" href="/symbol/planet.moon">
  <span class="daily-glyph">%s</span>
  <span class="daily-text">
    <strong>%s &mdash; %.0f%% lit</strong>
    <em>%s Age %.1f days of %.2f.</em>
  </span>
</a>""" % (moon["glyph"], esc(moon["name"]), moon["illumination"] * 100,
           esc(moon["reading"]), moon["age_days"], astro.SYNODIC_MONTH)

        table = ""
        if hours:
            rows = "".join(
                """<tr class="%s%s">
  <td>%d</td><td>%s&ndash;%s</td>
  <td><a href="/symbol/planet.%s">%s %s</a></td>
  <td class="src">%s</td>
</tr>""" % (
                    hour["phase"],
                    " on" if current and hour["n"] == current["n"] else "",
                    hour["n"], hour["from"].strftime("%H:%M"), hour["to"].strftime("%H:%M"),
                    esc(hour["planet"]), esc(GLYPH[hour["planet"]]),
                    esc(hour["planet"].title()), esc(GOOD_FOR[hour["planet"]]),
                )
                for hour in hours
            )
            table = section(
                "The twenty-four hours",
                '<table class="sourced hours"><tr><th>Hour</th><th>From</th>'
                '<th>Ruler</th><th>Traditionally good for</th></tr>%s</table>' % rows,
                note="Unequal hours: daylight is divided into twelve and night into "
                     "twelve, so the two are the same length only at the equinoxes. "
                     "The first hour after sunrise belongs to the ruler of the "
                     "weekday, and the rest follow the Chaldean order.",
            )

        sab = sabbats_for(today.year)
        upcoming = [s for s in sab if s["when"].date() >= today] or sab
        sab_rows = "".join(
            """<tr%s><td>%s</td><td>%s</td><td class="src">%s%s</td></tr>""" % (
                ' class="on"' if s is upcoming[0] else "",
                esc(s["name"]), s["when"].strftime("%d %b" + (" %H:%M" if s["exact"] else "")),
                esc(s["note"]), "" if s["exact"] else " (fixed date; some keep it at the "
                                                      "cross-quarter instead)")
            for s in sab
        )

        content = """<h1>Almanac</h1>
<p class="lead">Where the Sun and Moon are now, and what the hour belongs to.</p>
%s
%s
%s
%s
%s
%s""" % (
            now_html, moon_html, sun_html, table,
            section("The eight festivals of %d" % today.year,
                    '<table class="sourced"><tr><th>Festival</th><th>Date</th>'
                    '<th>Note</th></tr>%s</table>' % sab_rows,
                    note="Solstices and equinoxes are computed from the Sun's actual "
                         "longitude. The four cross-quarter days are given at their "
                         "conventional fixed dates."),
            _location_form(latitude, longitude, now),
        )
        return page("Almanac", content, active="/almanac")


def _location_form(latitude, longitude, now):
    return section(
        "Location and time",
        """<form class="stack" method="get" action="/almanac">
  <div class="row">
    <div><label for="lat">Latitude</label>
      <input type="text" id="lat" name="lat" value="%.4f"></div>
    <div><label for="lon">Longitude</label>
      <input type="text" id="lon" name="lon" value="%.4f"></div>
  </div>
  <button type="submit">Recalculate</button>
</form>""" % (latitude, longitude),
        note="All times are UTC (currently %s). Positions use low-precision solar and "
             "lunar formulae after Meeus - sunrise and sunset are good to about a "
             "minute, the Moon's phase to a fraction of a percent. Defaults to %s."
             % (now.strftime("%H:%M on %d %B %Y"), DEFAULT_PLACE),
    )
