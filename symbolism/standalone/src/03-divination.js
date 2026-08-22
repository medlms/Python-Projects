/* Tarot, I Ching, runes, Tree of Life. */

(function () {
"use strict";
var S = window.SY;
var esc = S.esc, section = S.section, chip = S.chip;

/* --- tarot -------------------------------------------------------------- */

var SPREADS = {
  one: ["One card", ["The card"]],
  three: ["Three cards", ["Past", "Present", "Future"]],
  situation: ["Situation", ["Situation", "Obstacle", "Advice"]],
  horseshoe: ["Horseshoe", ["The past", "The present", "Hidden influences",
    "The querent", "Others involved", "What to do", "The outcome"]],
  celtic: ["Celtic Cross", ["The heart of it", "What crosses it", "The root",
    "The recent past", "What is possible", "The near future", "Your own stance",
    "Others and surroundings", "Hopes and fears", "The outcome"]]
};

function drawTarot(spread) {
  var positions = (SPREADS[spread] || SPREADS.three)[1];
  var cards = S.sample(S.BY_KIND.tarot || [], positions.length);
  return cards.map(function (cardNode, i) {
    return { position: positions[i], card: cardNode, reversed: S.rnd() < 0.5 };
  });
}

function meaningOf(item) {
  var d = item.card.data || {};
  return item.reversed ? (d.reversed || d.upright || "") : (d.upright || item.card.summary || "");
}

S.views.tarot = function (params) {
  var spread = params.spread;
  var drawn = spread ? drawTarot(spread) : null;
  var drawnHtml = "";
  if (drawn) {
    drawnHtml = section((SPREADS[spread] || SPREADS.three)[0],
      '<div class="draw">' + drawn.map(function (item) {
        return '<div class="drawn"><div class="pos">' + esc(item.position) + "</div>" +
          '<a class="nm" href="#/symbol/' + esc(item.card.id) + '">' +
          esc(item.card.glyph || "") + " " + esc(item.card.name) + "</a>" +
          (item.reversed ? '<span class="rev">reversed</span>' : "") +
          "<p>" + esc(meaningOf(item)) + "</p></div>";
      }).join("") + "</div>" +
      saveButton("Tarot: " + (SPREADS[spread] || SPREADS.three)[0],
        drawn.map(function (i) {
          return i.position + ": " + i.card.name + (i.reversed ? " (reversed)" : "");
        }).join("\n"),
        drawn.map(function (i) { return i.card.id; })),
      "Drawn just now. Choose a spread again for another.");
  }

  var buttons = Object.keys(SPREADS).map(function (k) {
    return '<a class="btn" href="#/tarot?spread=' + k + '">' + esc(SPREADS[k][0]) + "</a>";
  }).join("");

  var cards = S.BY_KIND.tarot || [];
  var majors = cards.filter(function (c) { return (c.data || {}).arcana === "major"; });
  var listing = section("Major arcana",
    '<div class="chips">' + majors.map(function (c) { return chip(c); }).join("") + "</div>",
    "The twenty-two trumps, with their Golden Dawn attributions to the Hebrew letters.");
  ["Wands", "Cups", "Swords", "Pentacles"].forEach(function (suit) {
    var inSuit = cards.filter(function (c) { return (c.data || {}).suit_name === suit; });
    if (inSuit.length) {
      listing += section(suit, '<div class="chips">' +
        inSuit.map(function (c) { return chip(c); }).join("") + "</div>");
    }
  });

  return "<h1>Tarot</h1><p class=\"lead\">Seventy-eight cards. Draw one, or read the " +
    "deck straight through.</p>" +
    '<div class="btnrow">' + buttons + "</div>" + drawnHtml + listing;
};

/* --- I Ching ------------------------------------------------------------ */

var LINE = { 6: [true, 0], 7: [false, 1], 8: [false, 0], 9: [true, 1] };

function castLine() {
  var total = 0;
  for (var i = 0; i < 3; i++) total += (S.rnd() < 0.5 ? 2 : 3);
  return total;
}
function resolve(values) {
  var primary = values.map(function (v) { return LINE[v][1]; });
  var changing = [];
  values.forEach(function (v, i) { if (LINE[v][0]) changing.push(i); });
  if (!changing.length) return [primary, null, changing];
  var result = primary.slice();
  changing.forEach(function (i) { result[i] = 1 - result[i]; });
  return [primary, result, changing];
}
function hexByLines(bits) {
  var want = bits.join("");
  var list = S.BY_KIND.hexagram || [];
  for (var i = 0; i < list.length; i++) {
    if (list[i].data.lines.join("") === want) return list[i];
  }
  return null;
}
function renderLines(bits, changing) {
  changing = changing || [];
  var out = [];
  for (var i = 5; i >= 0; i--) {
    var solid = bits[i] === 1;
    var mark = solid ? "━━━━━━━" : "━━━  ━━━";
    if (changing.indexOf(i) >= 0) {
      out.push('<span class="ch">' + mark + (solid ? " ○" : " ×") + "</span>");
    } else out.push(mark);
  }
  return '<div class="hexlines">' + out.join("\n") + "</div>";
}

S.views.iching = function (params) {
  var castHtml = "";
  if (params.cast) {
    var values = [];
    for (var i = 0; i < 6; i++) values.push(castLine());
    var r = resolve(values), primaryBits = r[0], resultBits = r[1], changing = r[2];
    var primary = hexByLines(primaryBits);
    var result = resultBits ? hexByLines(resultBits) : null;

    var panels = '<div class="drawn"><div class="pos">Cast</div>' +
      renderLines(primaryBits, changing) +
      '<a class="nm" href="#/symbol/' + esc(primary.id) + '">' + esc(primary.glyph) + " " +
      esc(primary.name) + "</a><p>" + esc(primary.data.judgement) + "</p></div>";
    if (result) {
      panels += '<div class="drawn"><div class="pos">Changing into</div>' +
        renderLines(resultBits, []) +
        '<a class="nm" href="#/symbol/' + esc(result.id) + '">' + esc(result.glyph) + " " +
        esc(result.name) + "</a><p>" + esc(result.data.judgement) + "</p></div>";
    }

    var note = changing.length
      ? "Lines " + changing.map(function (i) { return i + 1; }).join(", ") +
        " are moving, marked ○ for old yang and × for old yin. A moving line is the " +
        "point of change, and the second hexagram is where the situation is going."
      : "No moving lines. The situation is stable and only the first hexagram is read.";

    castHtml = section("The cast", '<div class="draw">' + panels + "</div>" +
      saveButton("I Ching: " + primary.name,
        "Cast " + values.join(" ") + "\n" + primary.name +
        (result ? " changing into " + result.name : ""),
        result ? [primary.id, result.id] : [primary.id]), note);
  }

  var table = (S.BY_KIND.hexagram || []).map(function (h) {
    return '<a class="hexcell" href="#/symbol/' + esc(h.id) + '">' +
      '<span class="hg">' + esc(h.glyph) + '</span><span class="hn">' +
      esc(h.name) + "</span></a>";
  }).join("");

  return "<h1>I Ching</h1><p class=\"lead\">Sixty-four hexagrams. Throw three coins " +
    "six times, or read the Book of Changes straight through.</p>" +
    '<div class="btnrow"><a class="btn" href="#/iching?cast=1">Cast the coins</a></div>' +
    castHtml + section("The sixty-four", '<div class="hexgrid">' + table + "</div>");
};

/* --- runes -------------------------------------------------------------- */

var RUNE_SPREADS = {
  one: ["One rune", ["The rune"]],
  three: ["Three runes", ["What is behind", "What is now", "What is coming"]],
  norns: ["The Norns", ["Urd, what was laid down", "Verdandi, what is becoming",
    "Skuld, what is owed"]],
  five: ["Five runes", ["The matter", "The obstacle", "What helps",
    "What is asked of you", "The outcome"]]
};

S.views.runes = function (params) {
  var runes = S.BY_KIND.rune || [];
  var castHtml = "";
  if (params.spread) {
    var positions = (RUNE_SPREADS[params.spread] || RUNE_SPREADS.three)[1];
    var drawn = S.sample(runes, positions.length).map(function (rune, i) {
      var reversible = (rune.data || {}).reversible !== false;
      return { position: positions[i], rune: rune, merkstave: reversible && S.rnd() < 0.5 };
    });
    castHtml = section((RUNE_SPREADS[params.spread] || RUNE_SPREADS.three)[0],
      '<div class="draw">' + drawn.map(function (item) {
        var d = item.rune.data || {};
        return '<div class="drawn"><div class="pos">' + esc(item.position) + "</div>" +
          '<a class="nm" href="#/symbol/' + esc(item.rune.id) + '">' + esc(item.rune.glyph) +
          " " + esc(item.rune.name) + "</a>" +
          (item.merkstave ? '<span class="rev">merkstave</span>' : "") +
          "<p>" + esc(item.merkstave ? (d.merkstave || d.upright) : d.upright) + "</p></div>";
      }).join("") + "</div>" +
      saveButton("Runes: " + (RUNE_SPREADS[params.spread] || RUNE_SPREADS.three)[0],
        drawn.map(function (i) {
          return i.position + ": " + i.rune.name + (i.merkstave ? " (merkstave)" : "");
        }).join("\n"),
        drawn.map(function (i) { return i.rune.id; })),
      "Cast just now.");
  }

  var buttons = Object.keys(RUNE_SPREADS).map(function (k) {
    return '<a class="btn" href="#/runes?spread=' + k + '">' + esc(RUNE_SPREADS[k][0]) + "</a>";
  }).join("");

  var fixed = runes.filter(function (r) { return (r.data || {}).reversible === false; })
    .map(function (r) { return r.name; });
  var cells = runes.map(function (r) {
    return '<a class="runecell" href="#/symbol/' + esc(r.id) + '">' +
      '<span class="rg">' + esc(r.glyph) + '</span><span>' + esc(r.name) + "</span>" +
      '<span class="rs">' + esc((r.data || {}).letter || "") + "</span></a>";
  }).join("");

  return "<h1>Runes</h1><p class=\"lead\">The Elder Futhark: twenty-four staves, in " +
    "the order they were carved.</p>" +
    '<div class="btnrow">' + buttons + "</div>" + castHtml +
    section("The row", '<div class="runegrid">' + cells + "</div>",
      fixed.join(", ") + " are symmetrical and have no reversed form, so a cast never gives them one.");
};

/* --- Tree of Life ------------------------------------------------------- */

S.views.tree = function () {
  var layout = S.PATHS.layout, paths = S.PATHS.paths;
  var edges = "", labels = "", spheres = "";

  paths.forEach(function (p) {
    var a = layout[p.from], b = layout[p.to];
    var letter = S.BY_ID[p.letter], trump = S.BY_ID[p.tarot];
    var title = "Path " + p.n + " — " + (letter ? letter.name : "?") +
      " — " + (trump ? trump.name : "?");
    edges += '<a href="#/symbol/' + esc(p.letter) + '"><title>' + esc(title) + "</title>" +
      '<line class="path" x1="' + a[0] + '" y1="' + a[1] + '" x2="' + b[0] + '" y2="' + b[1] + '"></line></a>';
    var mx = (a[0] + b[0]) / 2, my = (a[1] + b[1]) / 2;
    labels += '<a href="#/symbol/' + esc(p.letter) + '"><title>' + esc(title) + "</title>" +
      '<circle class="pdot" cx="' + mx + '" cy="' + my + '" r="4.6"></circle>' +
      '<text class="pl" x="' + mx + '" y="' + (my + 1.9) + '">' +
      esc(letter ? letter.glyph : "") + "</text></a>";
  });

  Object.keys(layout).forEach(function (id) {
    var node = S.BY_ID[id];
    if (!node) return;
    var xy = layout[id];
    var isDaath = id.indexOf("daath") >= 0;
    spheres += '<a href="#/symbol/' + esc(id) + '"><title>' + esc(node.name) + " — " +
      esc(node.summary || "") + "</title>" +
      '<circle class="seph' + (isDaath ? " daath" : "") + '" cx="' + xy[0] + '" cy="' + xy[1] + '" r="9.5"></circle>' +
      '<text class="sn" x="' + xy[0] + '" y="' + (xy[1] + 1.4) + '">' + esc(node.glyph || "") + "</text>" +
      '<text class="sl" x="' + xy[0] + '" y="' + (xy[1] + 16.5) + '">' + esc(node.name) + "</text></a>";
  });

  var svg = '<svg viewBox="-8 0 116 196" class="tree" role="img" ' +
    'aria-label="The Tree of Life: ten sephiroth joined by twenty-two paths">' +
    '<g>' + edges + "</g><g>" + labels + "</g><g>" + spheres + "</g></svg>";

  var rows = paths.map(function (p) {
    var letter = S.BY_ID[p.letter], trump = S.BY_ID[p.tarot];
    return "<tr><td>" + p.n + '</td><td><a href="#/symbol/' + esc(p.letter) + '">' +
      esc(letter ? letter.glyph + " " + letter.name : "") + '</a></td><td><a href="#/symbol/' +
      esc(p.tarot) + '">' + esc(trump ? trump.name : "") + "</a></td><td>" +
      esc(p.from.split(".")[1]) + " &rarr; " + esc(p.to.split(".")[1]) + "</td></tr>";
  }).join("");

  return "<h1>Tree of Life</h1><p class=\"lead\">Ten sephiroth and twenty-two paths. " +
    "Every path carries a Hebrew letter and a tarot trump &mdash; which is why the Tree " +
    "is where the systems in this app actually meet.</p>" +
    "<figure>" + svg + "<figcaption>Tap any sphere or any path. Daath, dashed, is not " +
    "one of the ten.</figcaption></figure>" +
    section("The twenty-two paths",
      '<div class="scroll"><table><tr><th>Path</th><th>Letter</th><th>Trump</th>' +
      "<th>Joins</th></tr>" + rows + "</table></div>",
      "Golden Dawn arrangement. Crowley's revision swaps the Emperor and the Star " +
      "between paths 15 and 28; both attributions are recorded on those cards.");
};

/* Shared by every cast: offer to keep it. */
function saveButton(title, body, nodes) {
  return '<div class="btnrow"><button type="button" class="save-reading" ' +
    'data-title="' + esc(title) + '" data-body="' + esc(body) + '" ' +
    'data-nodes="' + esc(nodes.join(",")) + '">Save to journal</button></div>';
}
S.saveButton = saveButton;
})();
