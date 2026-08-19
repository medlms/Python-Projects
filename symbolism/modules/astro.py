"""Just enough positional astronomy for the almanac, in the standard library.

Low-precision solar and lunar formulae after Meeus, *Astronomical Algorithms*.
Good to roughly a minute for sunrise and sunset and a fraction of a degree for
the Moon - far better than the almanac needs, and honest about being an
approximation rather than an ephemeris.
"""

import datetime
import math

RAD = math.pi / 180.0


def julian_day(moment):
    """Julian Day from a UTC datetime."""
    year, month = moment.year, moment.month
    day = (moment.day + moment.hour / 24.0 + moment.minute / 1440.0
           + moment.second / 86400.0)
    if month <= 2:
        year -= 1
        month += 12
    a = year // 100
    b = 2 - a + a // 4
    return (math.floor(365.25 * (year + 4716)) + math.floor(30.6001 * (month + 1))
            + day + b - 1524.5)


def from_julian(jd):
    """UTC datetime from a Julian Day."""
    jd += 0.5
    z = math.floor(jd)
    f = jd - z
    if z < 2299161:
        a = z
    else:
        alpha = math.floor((z - 1867216.25) / 36524.25)
        a = z + 1 + alpha - math.floor(alpha / 4)
    b = a + 1524
    c = math.floor((b - 122.1) / 365.25)
    d = math.floor(365.25 * c)
    e = math.floor((b - d) / 30.6001)
    day = b - d - math.floor(30.6001 * e) + f
    month = e - 1 if e < 14 else e - 13
    year = c - 4716 if month > 2 else c - 4715
    whole = int(day)
    seconds = (day - whole) * 86400.0
    return (datetime.datetime(int(year), int(month), whole)
            + datetime.timedelta(seconds=seconds))


def centuries(jd):
    return (jd - 2451545.0) / 36525.0


# --- the Sun ---------------------------------------------------------------

def sun_longitude(jd):
    """Apparent ecliptic longitude of the Sun, in degrees."""
    t = centuries(jd)
    mean = 280.46646 + 36000.76983 * t + 0.0003032 * t * t
    anomaly = 357.52911 + 35999.05029 * t - 0.0001537 * t * t
    centre = ((1.914602 - 0.004817 * t - 0.000014 * t * t) * math.sin(anomaly * RAD)
              + (0.019993 - 0.000101 * t) * math.sin(2 * anomaly * RAD)
              + 0.000289 * math.sin(3 * anomaly * RAD))
    true_long = mean + centre
    omega = 125.04 - 1934.136 * t
    return (true_long - 0.00569 - 0.00478 * math.sin(omega * RAD)) % 360.0


def obliquity(jd):
    t = centuries(jd)
    return 23.439291 - 0.0130042 * t - 1.64e-7 * t * t + 5.04e-7 * t * t * t


def sun_declination(jd):
    lam = sun_longitude(jd) * RAD
    eps = obliquity(jd) * RAD
    return math.asin(math.sin(eps) * math.sin(lam)) / RAD


def equation_of_time(jd):
    """Apparent minus mean solar time, in minutes."""
    t = centuries(jd)
    eps = obliquity(jd) * RAD
    mean = (280.46646 + 36000.76983 * t) % 360.0
    anomaly = (357.52911 + 35999.05029 * t) % 360.0
    ecc = 0.016708634 - 0.000042037 * t
    y = math.tan(eps / 2) ** 2
    e = (y * math.sin(2 * mean * RAD)
         - 2 * ecc * math.sin(anomaly * RAD)
         + 4 * ecc * y * math.sin(anomaly * RAD) * math.cos(2 * mean * RAD)
         - 0.5 * y * y * math.sin(4 * mean * RAD)
         - 1.25 * ecc * ecc * math.sin(2 * anomaly * RAD))
    return 4 * e / RAD


ALWAYS_UP = "up"
ALWAYS_DOWN = "down"


def sun_events(date, latitude, longitude):
    """Sunrise and sunset as UTC datetimes for a calendar date.

    Returns (sunrise, sunset), or the string 'up'/'down' where the Sun does
    not rise or set at all that day.
    """
    jd = julian_day(datetime.datetime(date.year, date.month, date.day, 12)) \
        - longitude / 360.0
    decl = sun_declination(jd) * RAD
    lat = latitude * RAD
    # -0.833 degrees allows for refraction and the solar disc.
    cos_ha = ((math.sin(-0.833 * RAD) - math.sin(lat) * math.sin(decl))
              / (math.cos(lat) * math.cos(decl)))
    if cos_ha < -1:
        return ALWAYS_UP, ALWAYS_UP
    if cos_ha > 1:
        return ALWAYS_DOWN, ALWAYS_DOWN

    hour_angle = math.acos(cos_ha) / RAD
    noon = 720 - 4 * longitude - equation_of_time(jd)          # minutes UTC
    rise = noon - 4 * hour_angle
    setting = noon + 4 * hour_angle
    midnight = datetime.datetime(date.year, date.month, date.day)
    return (midnight + datetime.timedelta(minutes=rise),
            midnight + datetime.timedelta(minutes=setting))


# --- the Moon --------------------------------------------------------------

def moon_longitude(jd):
    """Apparent ecliptic longitude of the Moon, principal terms only."""
    t = centuries(jd)
    mean = 218.3164477 + 481267.88123421 * t
    elong = 297.8501921 + 445267.1114034 * t          # mean elongation
    sun_anom = 357.5291092 + 35999.0502909 * t
    moon_anom = 134.9633964 + 477198.8675055 * t
    node = 93.272095 + 483202.0175233 * t             # argument of latitude

    lon = (mean
           + 6.289 * math.sin(moon_anom * RAD)
           - 1.274 * math.sin((2 * elong - moon_anom) * RAD)
           + 0.658 * math.sin(2 * elong * RAD)
           + 0.214 * math.sin(2 * moon_anom * RAD)
           - 0.186 * math.sin(sun_anom * RAD)
           - 0.114 * math.sin(2 * node * RAD)
           + 0.059 * math.sin((2 * elong - 2 * moon_anom) * RAD)
           + 0.057 * math.sin((2 * elong - sun_anom - moon_anom) * RAD)
           + 0.053 * math.sin((2 * elong + moon_anom) * RAD)
           + 0.046 * math.sin((2 * elong - sun_anom) * RAD)
           - 0.041 * math.sin((sun_anom - moon_anom) * RAD)
           - 0.035 * math.sin(elong * RAD)
           - 0.031 * math.sin((sun_anom + moon_anom) * RAD))
    return lon % 360.0


SYNODIC_MONTH = 29.530588853

PHASES = [
    (0.0, "New Moon", "🌑", "The dark. Beginnings, and what has not been shown yet."),
    (0.125, "Waxing Crescent", "🌒", "The first sliver. Intention taking a shape."),
    (0.25, "First Quarter", "🌓", "Half lit and climbing. The point of commitment."),
    (0.375, "Waxing Gibbous", "🌔", "Nearly full. Refinement, and impatience."),
    (0.5, "Full Moon", "🌕", "Everything visible at once, including what you would rather not see."),
    (0.625, "Waning Gibbous", "🌖", "The turn. Sharing out what was gathered."),
    (0.75, "Last Quarter", "🌗", "Half lit and falling. Release, and reckoning."),
    (0.875, "Waning Crescent", "🌘", "The last light before the dark. Rest, and letting go."),
]


def moon_phase(moment):
    """Phase as a fraction of the synodic month, plus illumination."""
    jd = julian_day(moment)
    elongation = (moon_longitude(jd) - sun_longitude(jd)) % 360.0
    fraction = elongation / 360.0
    illumination = (1 - math.cos(elongation * RAD)) / 2.0
    return {
        "fraction": fraction,
        "elongation": elongation,
        "illumination": illumination,
        "age_days": fraction * SYNODIC_MONTH,
        "name": phase_name(fraction)[0],
        "glyph": phase_name(fraction)[1],
        "reading": phase_name(fraction)[2],
    }


def phase_name(fraction):
    """Nearest of the eight named phases, each spanning an eighth of the cycle."""
    index = int((fraction * 8 + 0.5) % 8)
    return PHASES[index][1], PHASES[index][2], PHASES[index][3]


# --- solstices and equinoxes ----------------------------------------------

def solar_longitude_crossing(year, target):
    """When the Sun's longitude next reaches `target` degrees, by bisection."""
    start = julian_day(datetime.datetime(year, 1, 1))
    end = julian_day(datetime.datetime(year + 1, 1, 1))

    def offset(jd):
        return ((sun_longitude(jd) - target + 180.0) % 360.0) - 180.0

    lo, hi = start, end
    # Step through the year to bracket the crossing from below.
    step = 1.0
    previous = offset(lo)
    jd = lo + step
    while jd < hi:
        current = offset(jd)
        if previous < 0 <= current:
            lo, hi = jd - step, jd
            break
        previous = current
        jd += step
    for _ in range(60):
        mid = (lo + hi) / 2.0
        if offset(mid) < 0:
            lo = mid
        else:
            hi = mid
    return from_julian((lo + hi) / 2.0)
