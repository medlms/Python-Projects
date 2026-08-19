"""Numerology and gematria.

Gematria is only interesting if the arithmetic is real, so the ciphers here
are the actual historical ones and the lexicon values are computed from the
spellings rather than copied from a table - which means a wrong spelling shows
up as a wrong number instead of hiding.
"""

import datetime
import unicodedata

from ..core import db
from ..core.layout import chip, page, section
from ..core.web import esc

# --- ciphers ---------------------------------------------------------------

HEBREW = {
    "א": 1, "ב": 2, "ג": 3, "ד": 4, "ה": 5, "ו": 6, "ז": 7, "ח": 8, "ט": 9,
    "י": 10, "כ": 20, "ך": 20, "ל": 30, "מ": 40, "ם": 40, "נ": 50, "ן": 50,
    "ס": 60, "ע": 70, "פ": 80, "ף": 80, "צ": 90, "ץ": 90,
    "ק": 100, "ר": 200, "ש": 300, "ת": 400,
}

# Final forms take their high values in mispar gadol.
HEBREW_GADOL = dict(HEBREW)
HEBREW_GADOL.update({"ך": 500, "ם": 600, "ן": 700, "ף": 800, "ץ": 900})

GREEK = {
    "α": 1, "β": 2, "γ": 3, "δ": 4, "ε": 5, "ϝ": 6, "στ": 6, "ζ": 7, "η": 8, "θ": 9,
    "ι": 10, "κ": 20, "λ": 30, "μ": 40, "ν": 50, "ξ": 60, "ο": 70, "π": 80, "ϙ": 90,
    "ρ": 100, "σ": 200, "ς": 200, "τ": 300, "υ": 400, "φ": 500, "χ": 600, "ψ": 700,
    "ω": 800, "ϡ": 900,
}

# Pythagorean: the alphabet wrapped onto 1-9.
PYTHAGOREAN = {chr(65 + i): (i % 9) + 1 for i in range(26)}

# Chaldean: older, and deliberately has no 9.
CHALDEAN = {
    "A": 1, "B": 2, "C": 3, "D": 4, "E": 5, "F": 8, "G": 3, "H": 5, "I": 1,
    "J": 1, "K": 2, "L": 3, "M": 4, "N": 5, "O": 7, "P": 8, "Q": 1, "R": 2,
    "S": 3, "T": 4, "U": 6, "V": 6, "W": 6, "X": 5, "Y": 1, "Z": 7,
}

ORDINAL = {chr(65 + i): i + 1 for i in range(26)}

CIPHERS = [
    ("hebrew", "Hebrew (mispar hechrachi)", "The standard Hebrew values. Finals count as their base letters."),
    ("hebrew_gadol", "Hebrew (mispar gadol)", "As above, but the five final forms take 500-900."),
    ("greek", "Greek isopsephy", "The same practice in Greek, and older in surviving use."),
    ("ordinal", "English ordinal", "A=1 to Z=26. Modern, and the plainest."),
    ("pythagorean", "Pythagorean", "The alphabet folded onto 1-9. The usual basis of name numerology."),
    ("chaldean", "Chaldean", "An older folding onto 1-8, with no nine - said to be too sacred to assign."),
]

MASTER_NUMBERS = {11, 22, 33}


def strip_marks(text):
    """Drop Hebrew points and Greek breathings so spelling still counts."""
    return "".join(ch for ch in unicodedata.normalize("NFD", text)
                   if not unicodedata.combining(ch))


def value(text, cipher):
    """Total a string under one cipher, ignoring anything it has no letter for."""
    text = strip_marks(text)
    table = {
        "hebrew": HEBREW, "hebrew_gadol": HEBREW_GADOL, "greek": GREEK,
        "ordinal": ORDINAL, "pythagorean": PYTHAGOREAN, "chaldean": CHALDEAN,
    }[cipher]
    if cipher in ("ordinal", "pythagorean", "chaldean"):
        return sum(table.get(ch, 0) for ch in text.upper())
    return sum(table.get(ch, 0) for ch in text.lower())


def reduce_number(n, keep_masters=True):
    """Fold to a single digit, showing the working. Master numbers stop early."""
    steps = [n]
    while n > 9:
        if keep_masters and n in MASTER_NUMBERS:
            break
        n = sum(int(d) for d in str(n))
        steps.append(n)
    return n, steps


# --- numerology ------------------------------------------------------------

LIFE_PATH = {
    1: ("The Leader", "Initiative, independence, and the difficulty of taking direction."),
    2: ("The Diplomat", "Partnership, sensitivity, and a tendency to disappear into other people."),
    3: ("The Communicator", "Expression, sociability, and scattering effort across too much."),
    4: ("The Builder", "Order, endurance, and rigidity when the plan meets reality."),
    5: ("The Seeker", "Freedom, change, appetite - and restlessness as the standing cost."),
    6: ("The Carer", "Responsibility, harmony, and the martyrdom that can grow out of it."),
    7: ("The Hermit", "Analysis, solitude, and a distance from other people that is chosen."),
    8: ("The Executive", "Authority, material mastery, and the confusion of worth with wealth."),
    9: ("The Humanitarian", "Compassion, breadth, and difficulty letting anything conclude."),
    11: ("The Visionary", "A master number: the 2 raised. Intuition, tension, nervous strain."),
    22: ("The Master Builder", "A master number: the 4 raised. Large works, and the weight of them."),
    33: ("The Teacher", "A master number: the 6 raised. Rare, and usually claimed rather than earned."),
}

VOWELS = set("AEIOU")


def life_path(birthdate):
    """Sum the digits of the date, reducing each part first - the usual method."""
    parts = []
    for label, number in (("Year", birthdate.year), ("Month", birthdate.month),
                          ("Day", birthdate.day)):
        reduced, steps = reduce_number(number)
        parts.append((label, number, reduced, steps))
    total = sum(part[2] for part in parts)
    final, steps = reduce_number(total)
    return {"parts": parts, "total": total, "steps": steps, "number": final}


def name_numbers(name, cipher="pythagorean"):
    letters = [ch for ch in name.upper() if ch.isalpha()]
    vowels = [ch for ch in letters if ch in VOWELS]
    consonants = [ch for ch in letters if ch not in VOWELS]
    out = {}
    for label, subset in (("expression", letters), ("soul", vowels),
                          ("personality", consonants)):
        raw = value("".join(subset), cipher)
        final, steps = reduce_number(raw)
        out[label] = {"raw": raw, "number": final, "steps": steps}
    return out


# --- lexicon ---------------------------------------------------------------
# Values are computed from the spellings, never typed in.

HEBREW_WORDS = [
    ("יהוה", "YHVH", "The Tetragrammaton, the four-letter Name."),
    ("אלהים", "Elohim", "God, grammatically plural."),
    ("אדני", "Adonai", "'My Lord', spoken where the Name is written."),
    ("אהיה", "Eheieh", "'I shall be' - the name of Kether."),
    ("אחד", "Echad", "One. From the Shema: 'the Lord is one'."),
    ("אהבה", "Ahavah", "Love. Shares its value with Echad, which the tradition made much of."),
    ("חי", "Chai", "Life. Why eighteen is the lucky number in Jewish custom."),
    ("אמן", "Amen", "So be it."),
    ("שלום", "Shalom", "Peace, wholeness."),
    ("תורה", "Torah", "The Law."),
    ("אמת", "Emet", "Truth - first, middle and last letters of the alphabet."),
    ("נחש", "Nachash", "Serpent. Shares its value with Messiah, a coincidence much exploited."),
    ("משיח", "Mashiach", "Messiah, the anointed."),
    ("רוח", "Ruach", "Spirit, breath, wind."),
    ("נשמה", "Neshamah", "The higher soul."),
    ("כתר", "Kether", "Crown - the first sephira."),
    ("מלכות", "Malkuth", "Kingdom - the tenth sephira."),
    ("אור", "Or", "Light."),
    ("אין סוף", "Ein Sof", "The Limitless, before emanation."),
    ("גולם", "Golem", "Unformed matter; the made man."),
]

GREEK_WORDS = [
    ("ιησους", "Iesous", "Jesus. Its value, 888, was read against 666."),
    ("χριστος", "Christos", "The anointed."),
    ("λογος", "Logos", "Word, reason, account."),
    ("αγαπη", "Agape", "Love, in the sense of regard rather than desire."),
    ("σοφια", "Sophia", "Wisdom."),
    ("γνωσις", "Gnosis", "Knowledge, of the kind that is undergone."),
    ("ψυχη", "Psyche", "Soul, breath, butterfly."),
    ("κοσμος", "Kosmos", "Order; the ordered world."),
    ("αληθεια", "Aletheia", "Truth - literally, un-forgetting."),
    ("θεος", "Theos", "God."),
    ("αρχη", "Arche", "Beginning, first principle."),
    ("πυρ", "Pyr", "Fire."),
]


def lexicon():
    out = []
    for spelling, name, note in HEBREW_WORDS:
        out.append({"spelling": spelling, "name": name, "note": note,
                    "script": "Hebrew", "cipher": "hebrew",
                    "value": value(spelling, "hebrew")})
    for spelling, name, note in GREEK_WORDS:
        out.append({"spelling": spelling, "name": name, "note": note,
                    "script": "Greek", "cipher": "greek",
                    "value": value(spelling, "greek")})
    return out


def matches(target, script=None):
    return [w for w in lexicon()
            if w["value"] == target and (script is None or w["script"] == script)]


# --- views -----------------------------------------------------------------

def register(router, conn_factory):
    @router.route("/numbers", methods=("GET", "POST"))
    def numbers_view(req):
        word = (req.form("word") or req.get("word") or "").strip()
        birth = (req.form("birth") or req.get("birth") or "").strip()
        name = (req.form("name") or req.get("name") or "").strip()

        blocks = []
        if word:
            blocks.append(_gematria_block(word, conn_factory()))
        if birth:
            blocks.append(_life_path_block(birth))
        if name:
            blocks.append(_name_block(name))

        content = """<h1>Numbers</h1>
<p class="lead">Gematria in Hebrew, Greek and English; numerology from a name
or a birth date. The arithmetic is shown, so you can disagree with it.</p>
<form class="stack" method="post" action="/numbers">
  <label for="word">A word or phrase &mdash; in Hebrew, Greek or the Latin alphabet</label>
  <input type="text" id="word" name="word" value="%s" placeholder="אהבה, αγαπη, or love" autocomplete="off">
  <label for="name">A name, for numerology</label>
  <input type="text" id="name" name="name" value="%s" placeholder="Ada Lovelace" autocomplete="off">
  <label for="birth">A birth date, for the life path</label>
  <input type="text" id="birth" name="birth" value="%s" placeholder="1815-12-10" autocomplete="off">
  <button type="submit">Count it</button>
</form>
%s
%s""" % (esc(word), esc(name), esc(birth), "".join(blocks), _lexicon_block())
        return page("Numbers", content, active="/numbers")


def _gematria_block(word, conn):
    rows = []
    for key, label, note in CIPHERS:
        total = value(word, key)
        if not total:
            continue
        reduced, _steps = reduce_number(total)
        rows.append("""<tr><td>%s</td><td class="num">%d</td>
<td class="num">%d</td><td class="src">%s</td></tr>"""
                    % (esc(label), total, reduced, esc(note)))
    if not rows:
        return section("Gematria", '<p class="empty">No letters this app can count.</p>')

    table = ('<table class="sourced"><tr><th>Cipher</th><th>Value</th>'
             '<th>Reduced</th><th></th></tr>%s</table>' % "".join(rows))

    # Anything in the lexicon sharing a value is the whole point of the exercise.
    shared = []
    for key in ("hebrew", "greek", "ordinal"):
        total = value(word, key)
        if not total:
            continue
        script = {"hebrew": "Hebrew", "greek": "Greek"}.get(key)
        for hit in matches(total, script):
            if strip_marks(hit["spelling"]) != strip_marks(word):
                shared.append((total, hit))
    shared_html = ""
    if shared:
        items = "".join(
            '<li><strong>%d</strong> &mdash; %s <span class="heb">%s</span> '
            '<span class="src">%s</span></li>' % (
                total, esc(hit["name"]), esc(hit["spelling"]), esc(hit["note"]))
            for total, hit in shared
        )
        shared_html = ('<h3>Sharing a value</h3><ul class="shared">%s</ul>'
                       '<p class="note">Equal value was traditionally read as a hidden '
                       'relation. Whether that is discovery or coincidence is exactly '
                       'the argument.</p>' % items)

    return section("Gematria of &ldquo;%s&rdquo;" % esc(word), table + shared_html)


def _life_path_block(birth):
    try:
        date = datetime.date.fromisoformat(birth)
    except ValueError:
        return section("Life path",
                       '<p class="empty">Give the date as YYYY-MM-DD.</p>')
    result = life_path(date)
    title, meaning = LIFE_PATH.get(result["number"], ("", ""))
    working = "".join(
        '<div class="work-step"><span>%s</span><code>%d &rarr; %s</code></div>'
        % (esc(label), raw, " &rarr; ".join(str(s) for s in steps))
        for label, raw, _reduced, steps in result["parts"]
    )
    working += ('<div class="work-step"><span>Sum</span><code class="final">%s</code></div>'
                % " &rarr; ".join(str(s) for s in result["steps"]))
    return section(
        "Life path",
        """<div class="working">%s</div>
<a class="daily" href="/numbers?word=%d">
  <span class="daily-glyph">%d</span>
  <span class="daily-text"><strong>%s</strong><em>%s</em></span>
</a>""" % (working, result["number"], result["number"], esc(title), esc(meaning)),
        note="Each part of the date is reduced first, then the three are summed and "
             "reduced again. Master numbers 11, 22 and 33 are left standing.",
    )


def _name_block(name):
    numbers = name_numbers(name)
    labels = {
        "expression": ("Expression", "every letter - what you do"),
        "soul": ("Soul urge", "the vowels - what you want"),
        "personality": ("Personality", "the consonants - what is seen"),
    }
    rows = "".join(
        """<tr><td>%s</td><td class="num">%d</td><td class="num">%d</td>
<td class="src">%s</td></tr>""" % (
            esc(labels[key][0]), numbers[key]["raw"], numbers[key]["number"],
            esc(labels[key][1]))
        for key in ("expression", "soul", "personality")
    )
    return section(
        "Numerology of &ldquo;%s&rdquo;" % esc(name),
        '<table class="sourced"><tr><th>Number</th><th>Total</th><th>Reduced</th>'
        '<th></th></tr>%s</table>' % rows,
        note="Pythagorean cipher: the alphabet folded onto 1-9.",
    )


def _lexicon_block():
    words = sorted(lexicon(), key=lambda w: (w["script"], w["value"]))
    rows = "".join(
        """<tr><td class="heb">%s</td><td>%s</td><td class="num">%d</td>
<td class="src">%s</td></tr>""" % (
            esc(w["spelling"]), esc(w["name"]), w["value"], esc(w["note"]))
        for w in words
    )
    return section(
        "A short lexicon",
        '<table class="sourced"><tr><th>Word</th><th></th><th>Value</th><th></th>'
        '</tr>%s</table>' % rows,
        note="Every value here is computed from the spelling when the page loads, "
             "not copied from a table - so a misspelling shows up as a wrong number.",
    )
