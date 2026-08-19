"""Checks for the astronomy, the planetary hours, and the number ciphers.
Run with: python3 -m symbolism.tests.test_almanac"""

import datetime
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

from symbolism.modules import almanac, astro, numbers

FAILURES = []


def check(label, condition, detail=""):
    if condition:
        print("  ok   %s" % label)
    else:
        print("  FAIL %s %s" % (label, detail))
        FAILURES.append(label)


def near(a, b, tolerance):
    return abs(a - b) <= tolerance


def run():
    print("\njulian day")
    check("J2000.0 is JD 2451545.0",
          astro.julian_day(datetime.datetime(2000, 1, 1, 12)) == 2451545.0)
    for moment in (datetime.datetime(1969, 7, 20, 20, 17),
                   datetime.datetime(2026, 8, 19, 7, 30),
                   datetime.datetime(1899, 12, 31, 23, 59)):
        back = astro.from_julian(astro.julian_day(moment))
        check("round-trips %s" % moment.date(),
              abs((back - moment).total_seconds()) < 1)

    print("\nsolstices and equinoxes (published times for 2026, UTC)")
    published = {
        0: datetime.datetime(2026, 3, 20, 14, 46),
        90: datetime.datetime(2026, 6, 21, 8, 24),
        180: datetime.datetime(2026, 9, 23, 0, 5),
        270: datetime.datetime(2026, 12, 21, 20, 50),
    }
    for degrees, expected in published.items():
        got = astro.solar_longitude_crossing(2026, degrees)
        drift = abs((got - expected).total_seconds()) / 60.0
        check("longitude %3d within 30 min of published" % degrees, drift < 30,
              "(%s, off by %.0f min)" % (got.strftime("%d %b %H:%M"), drift))

    print("\nsunrise and sunset")
    rise, setting = astro.sun_events(datetime.date(2026, 6, 21), 51.5074, -0.1278)
    check("London midsummer sunrise near 03:43 UTC",
          near(rise.hour * 60 + rise.minute, 223, 8), "(%s)" % rise.strftime("%H:%M"))
    check("London midsummer sunset near 20:21 UTC",
          near(setting.hour * 60 + setting.minute, 1221, 8), "(%s)" % setting.strftime("%H:%M"))
    check("sunset follows sunrise", setting > rise)

    equinox_rise, equinox_set = astro.sun_events(datetime.date(2026, 3, 20), 0.0, 0.0)
    length = (equinox_set - equinox_rise).total_seconds() / 3600.0
    check("equator at the equinox gives ~12 hours of day", near(length, 12.1, 0.2),
          "(%.2f h)" % length)

    check("polar day is reported, not faked",
          astro.sun_events(datetime.date(2026, 6, 21), 78.0, 15.0)[0] == astro.ALWAYS_UP)
    check("polar night is reported, not faked",
          astro.sun_events(datetime.date(2026, 12, 21), 78.0, 15.0)[0] == astro.ALWAYS_DOWN)

    print("\nthe moon")
    phases = [astro.moon_phase(datetime.datetime(2026, 1, 1)
                               + datetime.timedelta(days=d)) for d in range(0, 60)]
    check("illumination stays within 0-1",
          all(0 <= p["illumination"] <= 1 for p in phases))
    check("phase fraction stays within 0-1",
          all(0 <= p["fraction"] < 1 for p in phases))
    names = {p["name"] for p in phases}
    check("all eight phases occur over two months", len(names) == 8, "(%d)" % len(names))
    new_moons = []
    previous = None
    moment = datetime.datetime(2026, 1, 1)
    while moment < datetime.datetime(2027, 1, 1):
        elongation = astro.moon_phase(moment)["elongation"]
        if previous is not None and elongation < previous:
            new_moons.append(moment)
        previous = elongation
        moment += datetime.timedelta(hours=1)
    check("twelve or thirteen new moons in a year",
          12 <= len(new_moons) <= 13, "(%d)" % len(new_moons))
    gaps = [(new_moons[i + 1] - new_moons[i]).total_seconds() / 86400.0
            for i in range(len(new_moons) - 1)]
    check("successive new moons are about a synodic month apart",
          all(28.5 < gap < 30.5 for gap in gaps),
          "(%.2f to %.2f days)" % (min(gaps), max(gaps)))

    print("\nplanetary hours")
    for offset in range(7):
        day = datetime.date(2026, 8, 16) + datetime.timedelta(days=offset)
        hours, _ = almanac.hours_for(day, 51.5, -0.13)
        expected = almanac.DAY_RULER[day.weekday()]
        check("%s's first hour belongs to %s" % (day.strftime("%A"), expected),
              hours[0]["planet"] == expected, "(got %s)" % hours[0]["planet"])

    day = datetime.date(2026, 8, 19)
    hours, _ = almanac.hours_for(day, 51.5, -0.13)
    check("twenty-four hours", len(hours) == 24, "(%d)" % len(hours))
    check("twelve of day and twelve of night",
          sum(1 for h in hours if h["phase"] == "day") == 12
          and sum(1 for h in hours if h["phase"] == "night") == 12)
    check("hours are contiguous",
          all(hours[i]["to"] == hours[i + 1]["from"] for i in range(23)))
    check("hours run in Chaldean order",
          all(almanac.CHALDEAN[(almanac.CHALDEAN.index(hours[0]["planet"]) + i) % 7]
              == hours[i]["planet"] for i in range(24)))
    # The scheme's own proof: the 25th hour starts the next weekday's ruler.
    start = almanac.CHALDEAN.index(hours[0]["planet"])
    twenty_fifth = almanac.CHALDEAN[(start + 24) % 7]
    tomorrow = almanac.DAY_RULER[(day + datetime.timedelta(days=1)).weekday()]
    check("the 25th hour is tomorrow's ruler - which is why the week is ordered as it is",
          twenty_fifth == tomorrow, "(%s vs %s)" % (twenty_fifth, tomorrow))

    summer, _ = almanac.hours_for(datetime.date(2026, 6, 21), 51.5, -0.13)
    winter, _ = almanac.hours_for(datetime.date(2026, 12, 21), 51.5, -0.13)
    summer_day = (summer[0]["to"] - summer[0]["from"]).total_seconds()
    winter_day = (winter[0]["to"] - winter[0]["from"]).total_seconds()
    check("summer daylight hours are longer than winter ones - they are unequal hours",
          summer_day > winter_day * 1.5,
          "(%.0f vs %.0f min)" % (summer_day / 60, winter_day / 60))

    print("\nfestivals")
    sabbats = almanac.sabbats_for(2026)
    check("eight festivals", len(sabbats) == 8, "(%d)" % len(sabbats))
    check("they are in date order",
          all(sabbats[i]["when"] <= sabbats[i + 1]["when"] for i in range(7)))
    check("four are computed from the Sun",
          sum(1 for s in sabbats if s["exact"]) == 4)

    print("\ngematria")
    classics = [
        ("יהוה", "hebrew", 26, "YHVH"), ("אלהים", "hebrew", 86, "Elohim"),
        ("אדני", "hebrew", 65, "Adonai"), ("אחד", "hebrew", 13, "Echad"),
        ("אהבה", "hebrew", 13, "Ahavah"), ("חי", "hebrew", 18, "Chai"),
        ("נחש", "hebrew", 358, "Nachash"), ("משיח", "hebrew", 358, "Mashiach"),
        ("אמת", "hebrew", 441, "Emet"),
        ("ιησους", "greek", 888, "Iesous"), ("χριστος", "greek", 1480, "Christos"),
        ("λογος", "greek", 373, "Logos"), ("αγαπη", "greek", 93, "Agape"),
    ]
    for spelling, cipher, expected, label in classics:
        got = numbers.value(spelling, cipher)
        check("%s = %d" % (label, expected), got == expected, "(got %d)" % got)
    check("Echad and Ahavah share 13 - the classic identity",
          numbers.value("אחד", "hebrew") == numbers.value("אהבה", "hebrew") == 13)
    check("Nachash and Mashiach share 358",
          numbers.value("נחש", "hebrew") == numbers.value("משיח", "hebrew") == 358)
    check("mispar gadol raises the finals",
          numbers.value("אלהים", "hebrew_gadol") > numbers.value("אלהים", "hebrew"))
    check("vowel points do not change the value",
          numbers.value("אֱלֹהִים", "hebrew") == numbers.value("אלהים", "hebrew"))
    check("unknown letters are ignored, not counted",
          numbers.value("love!", "ordinal") == numbers.value("love", "ordinal"))
    check("English ordinal: love = 54", numbers.value("love", "ordinal") == 54)
    check("every lexicon entry computes a value",
          all(w["value"] > 0 for w in numbers.lexicon()))

    print("\nnumerology")
    check("2026 reduces to 1", numbers.reduce_number(2026)[0] == 1)
    check("master 11 is kept", numbers.reduce_number(11)[0] == 11)
    check("master 11 folds to 2 when asked",
          numbers.reduce_number(11, keep_masters=False)[0] == 2)
    check("reduction shows its working", numbers.reduce_number(2026)[1] == [2026, 10, 1])
    check("single digits are left alone", numbers.reduce_number(7) == (7, [7]))
    for year in range(1900, 2030, 7):
        result = numbers.life_path(datetime.date(year, 6, 15))
        check_ok = result["number"] in numbers.LIFE_PATH
        if not check_ok:
            check("life path for %d is a known number" % year, False,
                  "(%s)" % result["number"])
    check("every life path lands on a described number",
          all(numbers.life_path(datetime.date(y, m, 15))["number"] in numbers.LIFE_PATH
              for y in range(1950, 2030, 3) for m in (1, 6, 12)))
    parts = numbers.name_numbers("Ada Lovelace")
    check("soul plus personality equals expression before reduction",
          parts["soul"]["raw"] + parts["personality"]["raw"] == parts["expression"]["raw"])

    print()
    if FAILURES:
        print("%d failure(s): %s" % (len(FAILURES), ", ".join(FAILURES)))
        return 1
    print("all checks passed")
    return 0


if __name__ == "__main__":
    sys.exit(run())
