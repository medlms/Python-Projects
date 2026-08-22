/* The sigil workshop and the geometry constructions, computed in the browser. */

(function () {
"use strict";
var S = window.SY;
var esc = S.esc, section = S.section;

/* --- sigils ------------------------------------------------------------- */

var VOWELS = "AEIOU";

/* Agrippa's magic squares of the planets, Three Books II.22. */
var KAMEA = {
  saturn: [[4,9,2],[3,5,7],[8,1,6]],
  jupiter: [[4,14,15,1],[9,7,6,12],[5,11,10,8],[16,2,3,13]],
  mars: [[11,24,7,20,3],[4,12,25,8,16],[17,5,13,21,9],[10,18,1,14,22],[23,6,19,2,15]],
  sun: [[6,32,3,34,35,1],[7,11,27,28,8,30],[19,14,16,15,23,24],[18,20,22,21,17,13],
        [25,29,10,9,26,12],[36,5,33,4,2,31]],
  venus: [[22,47,16,41,10,35,4],[5,23,48,17,42,11,29],[30,6,24,49,18,36,12],
          [13,31,7,25,43,19,37],[38,14,32,1,26,44,20],[21,39,8,33,2,27,45],
          [46,15,40,9,34,3,28]],
  mercury: [[8,58,59,5,4,62,63,1],[49,15,14,52,53,11,10,56],[41,23,22,44,45,19,18,48],
            [32,34,35,29,28,38,39,25],[40,26,27,37,36,30,31,33],[17,47,46,20,21,43,42,24],
            [9,55,54,12,13,51,50,16],[64,2,3,61,60,6,7,57]],
  moon: [[37,78,29,70,21,62,13,54,5],[6,38,79,30,71,22,63,14,46],[47,7,39,80,31,72,23,55,15],
         [16,48,8,40,81,32,64,24,56],[57,17,49,9,41,73,33,65,25],[26,58,18,50,1,42,74,34,66],
         [67,27,59,10,51,2,43,75,35],[36,68,19,60,11,52,3,44,76],[77,28,69,20,61,12,53,4,45]]
};
var PLANET_ORDER = ["saturn","jupiter","mars","sun","venus","mercury","moon"];
var PLANET_FOR = {
  saturn: "limit, endings, binding, patience, property",
  jupiter: "increase, fortune, patronage, law",
  mars: "severance, courage, contest, surgery",
  sun: "health, clarity, standing, the centre of a matter",
  venus: "attraction, art, friendship, reconciliation",
  mercury: "speech, learning, travel, negotiation",
  moon: "dream, memory, tides, the body"
};
function magicSum(sq) { return sq[0].reduce(function (a, b) { return a + b; }, 0); }

function reduceIntent(text) {
  var letters = (text || "").toUpperCase().replace(/[^A-Z]/g, "");
  var consonants = letters.split("").filter(function (c) { return VOWELS.indexOf(c) < 0; });
  var seen = {}, kept = [];
  consonants.forEach(function (c) { if (!seen[c]) { seen[c] = 1; kept.push(c); } });
  return { letters: letters, consonants: consonants.join(""), reduced: kept.join("") };
}

function traceSvg(points, marks, size, centre, radius) {
  var frame = "";
  if (centre !== null && centre !== undefined) {
    frame = '<circle class="ring" cx="' + centre + '" cy="' + centre + '" r="' + radius + '"></circle>' +
      '<circle class="ring" cx="' + centre + '" cy="' + centre + '" r="' + (radius * 0.78) + '"></circle>';
  }
  var path = "", caps = "";
  if (points.length) {
    path = '<polyline class="trace" points="' + points.map(function (p) {
      return p[0].toFixed(2) + "," + p[1].toFixed(2);
    }).join(" ") + '"></polyline>';
    caps += '<circle class="start" cx="' + points[0][0].toFixed(2) + '" cy="' +
      points[0][1].toFixed(2) + '" r="5"></circle>';
    var last = points[points.length - 1], angle = 0;
    if (points.length > 1) {
      var prev = points[points.length - 2];
      angle = Math.atan2(last[1] - prev[1], last[0] - prev[0]) + Math.PI / 2;
    }
    var dx = 7 * Math.cos(angle), dy = 7 * Math.sin(angle);
    caps += '<line class="end" x1="' + (last[0] - dx).toFixed(2) + '" y1="' + (last[1] - dy).toFixed(2) +
      '" x2="' + (last[0] + dx).toFixed(2) + '" y2="' + (last[1] + dy).toFixed(2) + '"></line>';
  }
  return '<svg viewBox="0 0 ' + size + " " + size + '" class="plate sigil" role="img" ' +
    'aria-label="Generated sigil">' + frame + marks.join("") + path + caps + "</svg>";
}

function roseWheel(reduced, size) {
  size = size || 320;
  var centre = size / 2, rLetter = size * 0.36, rOuter = size * 0.42;
  var marks = [], points = [];
  "ABCDEFGHIJKLMNOPQRSTUVWXYZ".split("").forEach(function (letter, i) {
    var a = -Math.PI / 2 + 2 * Math.PI * i / 26;
    var x = centre + rLetter * Math.cos(a), y = centre + rLetter * Math.sin(a);
    marks.push('<text class="wl' + (reduced.indexOf(letter) >= 0 ? " on" : "") + '" x="' +
      x.toFixed(2) + '" y="' + (y + 4).toFixed(2) + '">' + letter + "</text>");
  });
  reduced.split("").forEach(function (letter) {
    var a = -Math.PI / 2 + 2 * Math.PI * (letter.charCodeAt(0) - 65) / 26;
    points.push([centre + rLetter * 0.82 * Math.cos(a), centre + rLetter * 0.82 * Math.sin(a)]);
  });
  return traceSvg(points, marks, size, centre, rOuter);
}

function lettersToNumbers(reduced, limit) {
  return reduced.split("").map(function (letter) {
    var v = letter.charCodeAt(0) - 64;
    while (v > limit) v -= limit;
    return v;
  });
}

function kameaSigil(reduced, planet, size) {
  size = size || 320;
  var square = KAMEA[planet], n = square.length;
  var numbers = lettersToNumbers(reduced, n * n);
  var pos = {};
  for (var r = 0; r < n; r++) for (var c = 0; c < n; c++) pos[square[r][c]] = [r, c];

  var pad = size * 0.09, cell = (size - 2 * pad) / n, marks = [];
  for (r = 0; r < n; r++) {
    for (c = 0; c < n; c++) {
      var x = pad + c * cell, y = pad + r * cell;
      marks.push('<rect class="cell" x="' + x.toFixed(2) + '" y="' + y.toFixed(2) +
        '" width="' + cell.toFixed(2) + '" height="' + cell.toFixed(2) + '"></rect>');
      marks.push('<text class="kn' + (numbers.indexOf(square[r][c]) >= 0 ? " on" : "") +
        '" x="' + (x + cell / 2).toFixed(2) + '" y="' + (y + cell / 2 + cell * 0.13).toFixed(2) +
        '">' + square[r][c] + "</text>");
    }
  }
  var points = numbers.map(function (v) {
    var rc = pos[v];
    return [pad + rc[1] * cell + cell / 2, pad + rc[0] * cell + cell / 2];
  });
  return { svg: traceSvg(points, marks, size, null, null), numbers: numbers };
}

S.views.sigil = function (params) {
  var intent = params.intent || "";
  var planet = KAMEA[params.planet] ? params.planet : "mars";
  var result = "";

  if (intent) {
    var parts = reduceIntent(intent);
    if (parts.reduced) {
      var k = kameaSigil(parts.reduced, planet);
      var square = KAMEA[planet];
      result = section("Your sigil",
        '<div class="working">' +
        step("Statement", intent) + step("Letters only", parts.letters) +
        step("Vowels removed", parts.consonants) +
        step("Repeats removed", parts.reduced, true) +
        step("On the " + planet + " square", k.numbers.join(" ")) +
        "</div>" +
        '<div class="geopair"><figure>' + roseWheel(parts.reduced) +
        "<figcaption>Rose wheel &mdash; the letters joined in order</figcaption></figure>" +
        "<figure>" + k.svg + "<figcaption>Kamea of " + esc(planet) + " &mdash; " +
        square.length + "&times;" + square.length + ", magic sum " + magicSum(square) +
        "</figcaption></figure></div>" +
        '<p class="note">Press and hold either sigil to save the image.</p>');
    } else {
      result = '<p class="empty">That statement has no consonants to work with.</p>';
    }
  }

  var options = PLANET_ORDER.map(function (p) {
    return '<option value="' + p + '"' + (p === planet ? " selected" : "") + ">" +
      p.charAt(0).toUpperCase() + p.slice(1) + " &mdash; " + esc(PLANET_FOR[p]) + "</option>";
  }).join("");

  return "<h1>Sigil workshop</h1><p class=\"lead\">Write what you want as a single " +
    "present-tense sentence. The workshop strips it to consonants and traces what is " +
    "left &mdash; once round a rose wheel, and once across the magic square of a planet.</p>" +
    '<form id="sigil-form">' +
    '<label for="intent">Statement of intent</label>' +
    '<input type="text" id="intent" name="intent" value="' + esc(intent) +
    '" placeholder="It is my will to finish the work" autocomplete="off">' +
    '<label for="planet">Planet</label><select id="planet" name="planet">' + options + "</select>" +
    "<button type=\"submit\">Draw the sigil</button></form>" + result +
    section("How the kamea method works",
      '<div class="prose"><p>Agrippa gives each of the seven planets a magic square ' +
      "&mdash; a grid in which every row, column and diagonal sums to the same number. " +
      "Saturn's is three by three and sums to fifteen; the Moon's is nine by nine and " +
      "sums to 369.</p><p>To make a sigil, the letters of an intent become numbers, each " +
      "number is found on the square, and a line is drawn from cell to cell in order. A " +
      "small circle marks where the line begins and a crossbar where it ends. The figure " +
      "is the name written in the handwriting of that planet.</p><p>Traditionally the " +
      "letters are Hebrew and the values are gematria. This uses the Latin alphabet with " +
      "A=1, folding values that overshoot back into the square &mdash; the same operation, " +
      "kept honest for English.</p></div>",
      "Agrippa, Three Books of Occult Philosophy II.22 (1533).");
};

function step(label, value, final) {
  return '<div class="step"><span class="lbl">' + esc(label) + '</span><code' +
    (final ? ' class="final"' : "") + ">" + esc(value) + "</code></div>";
}
S.step = step;

/* --- geometry ----------------------------------------------------------- */

var SIZE = 360, C = SIZE / 2, PHI = (1 + Math.sqrt(5)) / 2;

function circle(x, y, r, cls) {
  return '<circle class="' + (cls || "c") + '" cx="' + x.toFixed(3) + '" cy="' +
    y.toFixed(3) + '" r="' + r.toFixed(3) + '"></circle>';
}
function line(x1, y1, x2, y2, cls) {
  return '<line class="' + (cls || "l") + '" x1="' + x1.toFixed(3) + '" y1="' + y1.toFixed(3) +
    '" x2="' + x2.toFixed(3) + '" y2="' + y2.toFixed(3) + '"></line>';
}
function plate(inner) {
  return '<svg viewBox="0 0 ' + SIZE + " " + SIZE + '" class="plate geo" role="img">' + inner + "</svg>";
}

function vesica() {
  var r = SIZE * 0.24, h = Math.sqrt(r * r - (r / 2) * (r / 2));
  return plate(circle(C - r / 2, C, r) + circle(C + r / 2, C, r) +
    line(C - r / 2, C, C + r / 2, C, "l thin") + line(C, C - h, C, C + h, "l hi") +
    circle(C - r / 2, C, 2.2, "d") + circle(C + r / 2, C, 2.2, "d") +
    circle(C, C - h, 2.2, "d") + circle(C, C + h, 2.2, "d"));
}
function seed() {
  var r = SIZE * 0.15, out = circle(C, C, r, "c hi");
  for (var i = 0; i < 6; i++) {
    var a = Math.PI / 2 + i * Math.PI / 3;
    out += circle(C + r * Math.cos(a), C + r * Math.sin(a), r);
  }
  return plate(out);
}
function flower(rings) {
  var r = SIZE * 0.088, bound = r * (rings + 1), out = circle(C, C, bound, "c dim");
  for (var q = -rings; q <= rings; q++) {
    for (var s = -rings; s <= rings; s++) {
      if (Math.abs(-q - s) > rings) continue;
      var x = C + r * (q + s / 2), y = C + r * (Math.sqrt(3) / 2) * s;
      if (Math.hypot(x - C, y - C) <= bound - r + 0.001) out += circle(x, y, r);
    }
  }
  return plate(out);
}
function fruitCentres(r) {
  var out = [[C, C]], i, a;
  for (i = 0; i < 6; i++) { a = Math.PI / 2 + i * Math.PI / 3; out.push([C + 2 * r * Math.cos(a), C + 2 * r * Math.sin(a)]); }
  for (i = 0; i < 6; i++) { a = Math.PI / 2 + i * Math.PI / 3; out.push([C + 4 * r * Math.cos(a), C + 4 * r * Math.sin(a)]); }
  return out;
}
function fruit() {
  var r = SIZE * 0.1;
  return plate(fruitCentres(r).map(function (p, i) {
    return circle(p[0], p[1], r, i === 0 ? "c hi" : "c");
  }).join(""));
}
function metatron() {
  var r = SIZE * 0.082, centres = fruitCentres(r), out = "", chords = 0;
  for (var i = 0; i < centres.length; i++) {
    for (var j = i + 1; j < centres.length; j++) {
      out += line(centres[i][0], centres[i][1], centres[j][0], centres[j][1], "l thin");
      chords++;
    }
  }
  centres.forEach(function (p) { out += circle(p[0], p[1], r, "c dim"); });
  return { svg: plate(out), chords: chords };
}
function pentagram() {
  var r = SIZE * 0.36, pts = [];
  for (var i = 0; i < 5; i++) {
    var a = -Math.PI / 2 + i * 2 * Math.PI / 5;
    pts.push([C + r * Math.cos(a), C + r * Math.sin(a)]);
  }
  var out = circle(C, C, r, "c dim");
  out += '<polygon class="l thin" points="' + pts.map(function (p) {
    return p[0].toFixed(3) + "," + p[1].toFixed(3);
  }).join(" ") + '" fill="none"></polygon>';
  var order = [];
  for (i = 0; i < 6; i++) order.push(pts[(i * 2) % 5]);
  out += '<polyline class="l hi" points="' + order.map(function (p) {
    return p[0].toFixed(3) + "," + p[1].toFixed(3);
  }).join(" ") + '" fill="none"></polyline>';
  pts.forEach(function (p) { out += circle(p[0], p[1], 2.6, "d"); });
  return plate(out);
}
function spiral() {
  var w = SIZE * 0.76, h = w / PHI, x = (SIZE - w) / 2, y = (SIZE - h) / 2;
  var rects = [], arcs = [];
  for (var stepN = 0; stepN < 11; stepN++) {
    var side = Math.min(w, h);
    if (side < 0.6) break;
    rects.push([x, y, w, h]);
    var cut = stepN % 4, start, end, centre;
    if (cut === 0) { start = [x, y + side]; end = [x + side, y]; centre = [x, y]; x += side; w -= side; }
    else if (cut === 1) { start = [x, y]; end = [x + side, y + side]; centre = [x + side, y]; y += side; h -= side; }
    else if (cut === 2) { start = [x + w, y]; end = [x + w - side, y + side]; centre = [x + w, y + side]; w -= side; }
    else { start = [x + w, y + h]; end = [x, y + h - side]; centre = [x, y + h]; h -= side; }
    arcs.push([start, end, centre, side]);
  }
  var out = rects.map(function (r) {
    return '<rect class="l thin" x="' + r[0].toFixed(3) + '" y="' + r[1].toFixed(3) +
      '" width="' + r[2].toFixed(3) + '" height="' + r[3].toFixed(3) + '" fill="none"></rect>';
  }).join("");
  out += arcs.map(function (a) {
    var s = a[0], e = a[1], c = a[2], r = a[3];
    var cross = (s[0] - c[0]) * (e[1] - c[1]) - (s[1] - c[1]) * (e[0] - c[0]);
    return '<path class="l hi" d="M ' + s[0].toFixed(3) + " " + s[1].toFixed(3) + " A " +
      r.toFixed(3) + " " + r.toFixed(3) + " 0 0 " + (cross > 0 ? 1 : 0) + " " +
      e[0].toFixed(3) + " " + e[1].toFixed(3) + '" fill="none"></path>';
  }).join("");
  return plate(out);
}

/* The five solids, projected from real coordinates; edges are the shortest pairs. */
function edgesByShortest(verts) {
  var best = Infinity, i, j, d;
  for (i = 0; i < verts.length; i++) {
    for (j = i + 1; j < verts.length; j++) {
      d = dist(verts[i], verts[j]);
      if (d < best - 1e-6) best = d;
    }
  }
  var out = [];
  for (i = 0; i < verts.length; i++) {
    for (j = i + 1; j < verts.length; j++) {
      if (Math.abs(dist(verts[i], verts[j]) - best) < 1e-6) out.push([i, j]);
    }
  }
  return out;
}
function dist(a, b) {
  return Math.sqrt(Math.pow(a[0]-b[0],2) + Math.pow(a[1]-b[1],2) + Math.pow(a[2]-b[2],2));
}
function project(verts, scale) {
  var tilt = 0.55, turn = 0.6;
  return verts.map(function (v) {
    var x1 = v[0] * Math.cos(turn) + v[2] * Math.sin(turn);
    var z1 = -v[0] * Math.sin(turn) + v[2] * Math.cos(turn);
    var y1 = v[1] * Math.cos(tilt) - z1 * Math.sin(tilt);
    return [C + x1 * scale, C - y1 * scale];
  });
}
function solids() {
  var tet = [[1,1,1],[1,-1,-1],[-1,1,-1],[-1,-1,1]];
  var tetE = [];
  for (var a = 0; a < 4; a++) for (var b = a + 1; b < 4; b++) tetE.push([a, b]);

  var cube = [];
  [-1,1].forEach(function (x) { [-1,1].forEach(function (y) { [-1,1].forEach(function (z) { cube.push([x,y,z]); }); }); });
  var cubeE = [];
  for (a = 0; a < 8; a++) for (b = a + 1; b < 8; b++) {
    var diff = 0;
    for (var k = 0; k < 3; k++) if (cube[a][k] !== cube[b][k]) diff++;
    if (diff === 1) cubeE.push([a, b]);
  }

  var oct = [[1,0,0],[-1,0,0],[0,1,0],[0,-1,0],[0,0,1],[0,0,-1]];
  var octE = [];
  for (a = 0; a < 6; a++) for (b = a + 1; b < 6; b++) {
    if (!(oct[a][0] === -oct[b][0] && oct[a][1] === -oct[b][1] && oct[a][2] === -oct[b][2])) octE.push([a, b]);
  }

  var ico = [];
  [-1,1].forEach(function (s1) { [-1,1].forEach(function (s2) {
    ico.push([0, s1, s2 * PHI]); ico.push([s1, s2 * PHI, 0]); ico.push([s2 * PHI, 0, s1]);
  }); });

  var dod = cube.slice();
  [-1,1].forEach(function (s1) { [-1,1].forEach(function (s2) {
    dod.push([0, s1 / PHI, s2 * PHI]); dod.push([s1 / PHI, s2 * PHI, 0]); dod.push([s2 * PHI, 0, s1 / PHI]);
  }); });

  return [
    ["Tetrahedron", "Fire", tet, tetE, 4, 6, 4],
    ["Cube", "Earth", cube, cubeE, 8, 12, 6],
    ["Octahedron", "Air", oct, octE, 6, 12, 8],
    ["Icosahedron", "Water", ico, edgesByShortest(ico), 12, 30, 20],
    ["Dodecahedron", "Aether", dod, edgesByShortest(dod), 20, 30, 12]
  ];
}

var FIGURES = [
  ["Vesica Piscis", vesica,
   "Two circles, each passing through the other's centre. The almond between them is the " +
   "oldest generative figure in the tradition, and every construction below can be built " +
   "from it with nothing but compasses. Its intersections give an equilateral triangle for free."],
  ["Seed of Life", seed,
   "Six circles round a seventh, each centred on the ring of the one before. Six is the " +
   "number of equal circles that touch a central one &mdash; a fact about the plane rather " +
   "than a mystical claim, and why the hexagon turns up from honeycomb to snowflakes."],
  ["Flower of Life", function () { return flower(3); },
   "The seed extended across a triangular lattice and cropped to a circle. Incised into a " +
   "granite column at the Osireion at Abydos, and found independently in Assyrian, Roman, " +
   "Byzantine and Chinese ornament. Drawn here from the lattice, not copied."],
  ["Fruit of Life", fruit,
   "Thirteen circles taken out of the flower &mdash; the centre, a ring of six, and a ring " +
   "of six further out. Quiet on its own; its interest is what happens when the centres are joined."],
  ["Metatron's Cube", function () { return metatron().svg; },
   "Every chord between those thirteen centres: seventy-eight lines. Drawn completely, the " +
   "figure contains flattened projections of all five Platonic solids, which is the whole " +
   "reason anyone cares about it."],
  ["Pentagram in the Pentagon", pentagram,
   "Join every second vertex of a regular pentagon and the star appears, with a smaller " +
   "pentagon inside it, and so on without end. Every length stands to the next in the golden " +
   "ratio &mdash; the fact said to have embarrassed the Pythagoreans, since it cannot be " +
   "written as a fraction."],
  ["Golden Spiral", spiral,
   "A rectangle whose sides stand in the ratio 1:1.618. Cut a square from it and the remainder " +
   "is the same shape again; quarter-arcs through the squares approximate the logarithmic " +
   "spiral. Common in shells and seed heads, and claimed for a great deal of architecture on " +
   "much thinner evidence."]
];

S.views.geometry = function () {
  var figures = FIGURES.map(function (f) {
    return '<div><figure>' + f[1]() + "<figcaption>" + esc(f[0]) + "</figcaption></figure>" +
      '<p class="note">' + f[2] + "</p></div>";
  }).join("");

  var solidHtml = solids().map(function (s) {
    var name = s[0], element = s[1], verts = s[2], edges = s[3];
    var span = 0;
    verts.forEach(function (v) { v.forEach(function (c) { span = Math.max(span, Math.abs(c)); }); });
    var pts = project(verts, (SIZE * 0.34) / span);
    var out = edges.map(function (e) {
      return line(pts[e[0]][0], pts[e[0]][1], pts[e[1]][0], pts[e[1]][1], "l thin");
    }).join("");
    pts.forEach(function (p) { out += circle(p[0], p[1], 2.4, "d"); });
    return '<div><figure>' + plate(out) + "<figcaption>" + esc(name) + " &mdash; " +
      esc(element) + '</figcaption></figure><p class="note">' + s[4] + " vertices, " +
      s[5] + " edges, " + s[6] + " faces</p></div>";
  }).join("");

  return "<h1>Sacred geometry</h1><p class=\"lead\">Constructions, computed from their " +
    "definitions rather than traced. Every figure is generated when the page loads.</p>" +
    '<div class="geopair">' + figures + "</div>" +
    section("The five Platonic solids", '<div class="geopair">' + solidHtml + "</div>",
      "The only five convex solids with identical regular faces meeting identically at every " +
      "vertex, which Euclid proves at the very end of the Elements. Plato assigns four to the " +
      "elements in the Timaeus and the dodecahedron to the cosmos itself.");
};
})();
