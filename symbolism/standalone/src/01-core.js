/* Symbolism — standalone. Everything the Python app does, in one page.
   Data is embedded below; the journal lives in localStorage. No network. */

(function () {
"use strict";

var DATA = JSON.parse(document.getElementById("symbolism-data").textContent);

var NODES = DATA.nodes;
var EDGES = DATA.edges;
var SOURCES = {};
DATA.sources.forEach(function (s) { SOURCES[s.id] = s; });
var PATHS = DATA.paths;

var BY_ID = {};
NODES.forEach(function (n) { BY_ID[n.id] = n; });

var BY_KIND = {};
NODES.forEach(function (n) { (BY_KIND[n.kind] = BY_KIND[n.kind] || []).push(n); });
Object.keys(BY_KIND).forEach(function (k) {
  BY_KIND[k].sort(function (a, b) { return (a.sort - b.sort) || a.name.localeCompare(b.name); });
});

/* Adjacency, built once: both directions, since a correspondence is mutual. */
var ADJ = {};
EDGES.forEach(function (e) {
  (ADJ[e.s] = ADJ[e.s] || []).push({ id: e.d, relation: e.r, source: e.src, note: e.n });
  (ADJ[e.d] = ADJ[e.d] || []).push({ id: e.s, relation: e.r, source: e.src, note: e.n });
});

var KIND_LABELS = {
  planet: "Planets", element: "Elements", sign: "Zodiac", sephira: "Sephiroth",
  letter: "Hebrew letters", tarot: "Tarot", rune: "Runes", hexagram: "Hexagrams",
  metal: "Metals", colour: "Colours", herb: "Plants", alchemy: "Alchemy",
  day: "Days", symbol: "Dictionary", direction: "Directions"
};
function kindLabel(k) { return KIND_LABELS[k] || k.charAt(0).toUpperCase() + k.slice(1); }

/* --- helpers ------------------------------------------------------------ */

function esc(v) {
  if (v === null || v === undefined) return "";
  return String(v).replace(/&/g, "&amp;").replace(/</g, "&lt;")
    .replace(/>/g, "&gt;").replace(/"/g, "&quot;").replace(/'/g, "&#39;");
}
function el(html) { var d = document.createElement("div"); d.innerHTML = html; return d; }
function paras(text) {
  return (text || "").split("\n\n").filter(function (p) { return p.trim(); })
    .map(function (p) { return "<p>" + esc(p) + "</p>"; }).join("");
}
function section(title, inner, note) {
  return "<h2>" + esc(title) + "</h2>" +
    (note ? '<p class="note">' + esc(note) + "</p>" : "") + inner;
}
function chip(node, count) {
  if (!node) return "";
  return '<a class="chip" href="#/symbol/' + esc(node.id) + '">' +
    (node.glyph ? '<span class="g">' + esc(node.glyph) + "</span>" : "") +
    "<span>" + esc(node.name) + "</span>" +
    (count ? '<span class="ct">' + count + "</span>" : "") + "</a>";
}
function card(href, title, glyph, body) {
  return '<a class="card" href="' + esc(href) + '">' +
    '<span class="cg">' + esc(glyph || "") + "</span><strong>" + esc(title) + "</strong>" +
    '<span class="cb">' + esc(body || "") + "</span></a>";
}
function rowItem(node) {
  return "<li><a href=\"#/symbol/" + esc(node.id) + '">' +
    '<span class="g">' + esc(node.glyph || "") + "</span>" +
    '<span><span class="n">' + esc(node.name) + "</span><br>" +
    '<span class="s">' + esc(node.summary || "") + "</span></span>" +
    '<span class="k">' + esc(kindLabel(node.kind)) + "</span></a></li>";
}
function pick(list) { return list[Math.floor(rnd() * list.length)]; }

/* crypto.getRandomValues where available: a draw should not be predictable. */
function rnd() {
  if (window.crypto && window.crypto.getRandomValues) {
    var a = new Uint32Array(1);
    window.crypto.getRandomValues(a);
    return a[0] / 4294967296;
  }
  return Math.random();
}
function sample(list, n) {
  var pool = list.slice(), out = [];
  for (var i = 0; i < n && pool.length; i++) {
    out.push(pool.splice(Math.floor(rnd() * pool.length), 1)[0]);
  }
  return out;
}

/* --- search ------------------------------------------------------------- */

var INDEX = NODES.map(function (n) {
  return {
    node: n,
    hay: (n.name + " " + (n.summary || "") + " " + (n.body || "") + " " +
          ((n.data && n.data.keywords) || "") + " " + (n.tradition || "")).toLowerCase(),
    name: n.name.toLowerCase()
  };
});

function search(query) {
  var q = (query || "").trim().toLowerCase();
  if (!q) return [];
  var words = q.split(/\s+/).filter(Boolean);
  var hits = [];
  INDEX.forEach(function (row) {
    var score = 0, all = true;
    words.forEach(function (w) {
      if (row.name === w) score += 100;
      else if (row.name.indexOf(w) === 0) score += 50;
      else if (row.name.indexOf(w) >= 0) score += 25;
      else if (row.hay.indexOf(w) >= 0) score += 5;
      else all = false;
    });
    if (all && score) hits.push({ node: row.node, score: score });
  });
  hits.sort(function (a, b) { return b.score - a.score || a.node.name.localeCompare(b.node.name); });
  return hits.slice(0, 80).map(function (h) { return h.node; });
}

/* --- the graph ---------------------------------------------------------- */

function correspondences(id) {
  var grouped = {};
  (ADJ[id] || []).forEach(function (link) {
    var other = BY_ID[link.id];
    if (!other) return;
    (grouped[other.kind] = grouped[other.kind] || []).push({ node: other, link: link });
  });
  return grouped;
}

function sharedWith(id, limit) {
  var direct = {}, counts = {};
  direct[id] = true;
  (ADJ[id] || []).forEach(function (l) { direct[l.id] = true; });
  Object.keys(direct).forEach(function (nb) {
    if (nb === id) return;
    (ADJ[nb] || []).forEach(function (l) {
      if (direct[l.id]) return;
      counts[l.id] = (counts[l.id] || 0) + 1;
    });
  });
  return Object.keys(counts)
    .sort(function (a, b) { return counts[b] - counts[a] || a.localeCompare(b); })
    .slice(0, limit || 8).map(function (k) { return BY_ID[k]; })
    .filter(Boolean);
}

/* Expose the pieces the later files build on. */
window.SY = {
  DATA: DATA, NODES: NODES, BY_ID: BY_ID, BY_KIND: BY_KIND, SOURCES: SOURCES,
  PATHS: PATHS, ADJ: ADJ, esc: esc, el: el, paras: paras, section: section,
  chip: chip, card: card, rowItem: rowItem, kindLabel: kindLabel, rnd: rnd,
  sample: sample, pick: pick, search: search, correspondences: correspondences,
  sharedWith: sharedWith, views: {}
};
})();
