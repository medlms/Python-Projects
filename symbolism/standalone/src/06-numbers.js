/* Gematria and numerology. Lexicon values are computed from the spellings. */

(function () {
"use strict";
var S = window.SY;
var esc = S.esc, section = S.section, step = S.step;

var HEBREW = { "א":1,"ב":2,"ג":3,"ד":4,"ה":5,"ו":6,"ז":7,"ח":8,"ט":9,
  "י":10,"כ":20,"ך":20,"ל":30,"מ":40,"ם":40,"נ":50,"ן":50,"ס":60,"ע":70,
  "פ":80,"ף":80,"צ":90,"ץ":90,"ק":100,"ר":200,"ש":300,"ת":400 };
var HEBREW_GADOL = Object.assign({}, HEBREW, { "ך":500,"ם":600,"ן":700,"ף":800,"ץ":900 });
var GREEK = { "α":1,"β":2,"γ":3,"δ":4,"ε":5,"ϝ":6,"ζ":7,"η":8,"θ":9,"ι":10,"κ":20,
  "λ":30,"μ":40,"ν":50,"ξ":60,"ο":70,"π":80,"ϙ":90,"ρ":100,"σ":200,"ς":200,"τ":300,
  "υ":400,"φ":500,"χ":600,"ψ":700,"ω":800,"ϡ":900 };

var PYTHAGOREAN = {}, ORDINAL = {};
for (var i = 0; i < 26; i++) {
  var ch = String.fromCharCode(65 + i);
  PYTHAGOREAN[ch] = (i % 9) + 1;
  ORDINAL[ch] = i + 1;
}
var CHALDEAN_C = { A:1,B:2,C:3,D:4,E:5,F:8,G:3,H:5,I:1,J:1,K:2,L:3,M:4,N:5,
  O:7,P:8,Q:1,R:2,S:3,T:4,U:6,V:6,W:6,X:5,Y:1,Z:7 };

var CIPHERS = [
  ["hebrew", "Hebrew (mispar hechrachi)", "The standard Hebrew values. Finals count as their base letters."],
  ["hebrew_gadol", "Hebrew (mispar gadol)", "As above, but the five final forms take 500-900."],
  ["greek", "Greek isopsephy", "The same practice in Greek, and older in surviving use."],
  ["ordinal", "English ordinal", "A=1 to Z=26. Modern, and the plainest."],
  ["pythagorean", "Pythagorean", "The alphabet folded onto 1-9. The usual basis of name numerology."],
  ["chaldean", "Chaldean", "An older folding onto 1-8, with no nine — said to be too sacred to assign."]
];
var TABLES = { hebrew: HEBREW, hebrew_gadol: HEBREW_GADOL, greek: GREEK,
               ordinal: ORDINAL, pythagorean: PYTHAGOREAN, chaldean: CHALDEAN_C };
var LATIN = { ordinal: 1, pythagorean: 1, chaldean: 1 };

function stripMarks(text) {
  return (text || "").normalize("NFD").replace(/[̀-֑ͯ-ׇ]/g, "");
}
function value(text, cipher) {
  var table = TABLES[cipher];
  var s = stripMarks(text);
  s = LATIN[cipher] ? s.toUpperCase() : s.toLowerCase();
  var total = 0;
  for (var i = 0; i < s.length; i++) total += table[s[i]] || 0;
  return total;
}
var MASTERS = { 11: 1, 22: 1, 33: 1 };
function reduceNumber(n, keepMasters) {
  if (keepMasters === undefined) keepMasters = true;
  var steps = [n];
  while (n > 9) {
    if (keepMasters && MASTERS[n]) break;
    n = String(n).split("").reduce(function (a, d) { return a + (+d); }, 0);
    steps.push(n);
  }
  return { value: n, steps: steps };
}

var LIFE_PATH = {
  1: ["The Leader", "Initiative, independence, and the difficulty of taking direction."],
  2: ["The Diplomat", "Partnership, sensitivity, and a tendency to disappear into other people."],
  3: ["The Communicator", "Expression, sociability, and scattering effort across too much."],
  4: ["The Builder", "Order, endurance, and rigidity when the plan meets reality."],
  5: ["The Seeker", "Freedom, change, appetite — and restlessness as the standing cost."],
  6: ["The Carer", "Responsibility, harmony, and the martyrdom that can grow out of it."],
  7: ["The Hermit", "Analysis, solitude, and a distance from other people that is chosen."],
  8: ["The Executive", "Authority, material mastery, and the confusion of worth with wealth."],
  9: ["The Humanitarian", "Compassion, breadth, and difficulty letting anything conclude."],
  11: ["The Visionary", "A master number: the 2 raised. Intuition, tension, nervous strain."],
  22: ["The Master Builder", "A master number: the 4 raised. Large works, and their weight."],
  33: ["The Teacher", "A master number: the 6 raised. Rare, and usually claimed rather than earned."]
};

var HEBREW_WORDS = [
  ["יהוה","YHVH","The Tetragrammaton, the four-letter Name."],
  ["אלהים","Elohim","God, grammatically plural."],
  ["אדני","Adonai","'My Lord', spoken where the Name is written."],
  ["אהיה","Eheieh","'I shall be' — the name of Kether."],
  ["אחד","Echad","One. From the Shema: 'the Lord is one'."],
  ["אהבה","Ahavah","Love. Shares its value with Echad, which the tradition made much of."],
  ["חי","Chai","Life. Why eighteen is the lucky number in Jewish custom."],
  ["אמן","Amen","So be it."],
  ["שלום","Shalom","Peace, wholeness."],
  ["תורה","Torah","The Law."],
  ["אמת","Emet","Truth — first, middle and last letters of the alphabet."],
  ["נחש","Nachash","Serpent. Shares its value with Messiah, a coincidence much exploited."],
  ["משיח","Mashiach","Messiah, the anointed."],
  ["רוח","Ruach","Spirit, breath, wind."],
  ["נשמה","Neshamah","The higher soul."],
  ["כתר","Kether","Crown — the first sephira."],
  ["מלכות","Malkuth","Kingdom — the tenth sephira."],
  ["אור","Or","Light."],
  ["גולם","Golem","Unformed matter; the made man."]
];
var GREEK_WORDS = [
  ["ιησους","Iesous","Jesus. Its value, 888, was read against 666."],
  ["χριστος","Christos","The anointed."],
  ["λογος","Logos","Word, reason, account."],
  ["αγαπη","Agape","Love, in the sense of regard rather than desire."],
  ["σοφια","Sophia","Wisdom."],
  ["γνωσις","Gnosis","Knowledge, of the kind that is undergone."],
  ["ψυχη","Psyche","Soul, breath, butterfly."],
  ["κοσμος","Kosmos","Order; the ordered world."],
  ["αληθεια","Aletheia","Truth — literally, un-forgetting."],
  ["θεος","Theos","God."],
  ["αρχη","Arche","Beginning, first principle."],
  ["πυρ","Pyr","Fire."]
];

function lexicon() {
  var out = [];
  HEBREW_WORDS.forEach(function (w) {
    out.push({ spelling: w[0], name: w[1], note: w[2], script: "Hebrew", value: value(w[0], "hebrew") });
  });
  GREEK_WORDS.forEach(function (w) {
    out.push({ spelling: w[0], name: w[1], note: w[2], script: "Greek", value: value(w[0], "greek") });
  });
  return out;
}

S.views.numbers = function (params) {
  var word = params.word || "", name = params.name || "", birth = params.birth || "";
  var blocks = "";

  if (word) {
    var rows = "";
    CIPHERS.forEach(function (c) {
      var total = value(word, c[0]);
      if (!total) return;
      rows += "<tr><td>" + esc(c[1]) + '</td><td class="num">' + total + '</td><td class="num">' +
        reduceNumber(total).value + '</td><td class="src">' + esc(c[2]) + "</td></tr>";
    });
    if (rows) {
      var shared = "";
      ["hebrew", "greek", "ordinal"].forEach(function (cipher) {
        var total = value(word, cipher);
        if (!total) return;
        var script = cipher === "hebrew" ? "Hebrew" : (cipher === "greek" ? "Greek" : null);
        lexicon().forEach(function (entry) {
          if (entry.value !== total) return;
          if (script && entry.script !== script) return;
          if (stripMarks(entry.spelling) === stripMarks(word)) return;
          shared += "<li><b>" + total + "</b> " + esc(entry.name) + ' <span class="heb">' +
            esc(entry.spelling) + '</span> <span class="src">' + esc(entry.note) + "</span></li>";
        });
      });
      blocks += section("Gematria of “" + esc(word) + "”",
        '<div class="scroll"><table><tr><th>Cipher</th><th>Value</th><th>Reduced</th>' +
        "<th></th></tr>" + rows + "</table></div>" +
        (shared ? "<h3>Sharing a value</h3><ul class=\"shared\">" + shared + "</ul>" +
          '<p class="note">Equal value was traditionally read as a hidden relation. ' +
          "Whether that is discovery or coincidence is exactly the argument.</p>" : ""));
    } else {
      blocks += section("Gematria", '<p class="empty">No letters this app can count.</p>');
    }
  }

  if (name) {
    var letters = name.toUpperCase().replace(/[^A-Z]/g, "").split("");
    var vowels = letters.filter(function (c) { return "AEIOU".indexOf(c) >= 0; });
    var cons = letters.filter(function (c) { return "AEIOU".indexOf(c) < 0; });
    var labels = { expression: ["Expression", "every letter — what you do"],
                   soul: ["Soul urge", "the vowels — what you want"],
                   personality: ["Personality", "the consonants — what is seen"] };
    var sets = { expression: letters, soul: vowels, personality: cons };
    var nameRows = ["expression", "soul", "personality"].map(function (key) {
      var raw = value(sets[key].join(""), "pythagorean");
      return "<tr><td>" + labels[key][0] + '</td><td class="num">' + raw + '</td><td class="num">' +
        reduceNumber(raw).value + '</td><td class="src">' + labels[key][1] + "</td></tr>";
    }).join("");
    blocks += section("Numerology of “" + esc(name) + "”",
      '<div class="scroll"><table><tr><th>Number</th><th>Total</th><th>Reduced</th><th></th>' +
      "</tr>" + nameRows + "</table></div>",
      "Pythagorean cipher: the alphabet folded onto 1-9.");
  }

  if (birth) {
    var m = /^(\d{4})-(\d{1,2})-(\d{1,2})$/.exec(birth.trim());
    if (!m) {
      blocks += section("Life path", '<p class="empty">Give the date as YYYY-MM-DD.</p>');
    } else {
      var parts = [["Year", +m[1]], ["Month", +m[2]], ["Day", +m[3]]];
      var working = "", total = 0;
      parts.forEach(function (p) {
        var r = reduceNumber(p[1]);
        total += r.value;
        working += step(p[0], p[1] + " → " + r.steps.join(" → "));
      });
      var final = reduceNumber(total);
      working += step("Sum", final.steps.join(" → "), true);
      var meaning = LIFE_PATH[final.value] || ["", ""];
      blocks += section("Life path",
        '<div class="working">' + working + "</div>" +
        '<div class="feature"><span class="fg">' + final.value + "</span><span><strong>" +
        esc(meaning[0]) + "</strong><em>" + esc(meaning[1]) + "</em></span></div>",
        "Each part of the date is reduced first, then the three are summed and reduced " +
        "again. Master numbers 11, 22 and 33 are left standing.");
    }
  }

  var lex = lexicon().sort(function (a, b) {
    return a.script.localeCompare(b.script) || a.value - b.value;
  }).map(function (w) {
    return '<tr><td class="heb">' + esc(w.spelling) + "</td><td>" + esc(w.name) +
      '</td><td class="num">' + w.value + '</td><td class="src">' + esc(w.note) + "</td></tr>";
  }).join("");

  return "<h1>Numbers</h1><p class=\"lead\">Gematria in Hebrew, Greek and English; " +
    "numerology from a name or a birth date. The arithmetic is shown, so you can disagree " +
    "with it.</p>" +
    '<form id="numbers-form">' +
    '<label for="word">A word or phrase — Hebrew, Greek or Latin letters</label>' +
    '<input type="text" id="word" name="word" value="' + esc(word) +
    '" placeholder="אהבה, αγαπη, or love" autocomplete="off">' +
    '<label for="name">A name, for numerology</label>' +
    '<input type="text" id="name" name="name" value="' + esc(name) +
    '" placeholder="Ada Lovelace" autocomplete="off">' +
    '<label for="birth">A birth date, for the life path</label>' +
    '<input type="text" id="birth" name="birth" value="' + esc(birth) +
    '" placeholder="1815-12-10" autocomplete="off">' +
    "<button type=\"submit\">Count it</button></form>" + blocks +
    section("A short lexicon",
      '<div class="scroll"><table><tr><th>Word</th><th></th><th>Value</th><th></th></tr>' +
      lex + "</table></div>",
      "Every value is computed from the spelling when the page loads, not copied from a " +
      "table — so a misspelling shows up as a wrong number.");
};

S.numbers = { value: value, reduceNumber: reduceNumber, lexicon: lexicon, CIPHERS: CIPHERS };
})();
