/* Home, search, symbol pages, browse, sources. */

(function () {
"use strict";
var S = window.SY;
var esc = S.esc, section = S.section, chip = S.chip, card = S.card;

S.views.home = function () {
  var counts = {}, total = 0;
  Object.keys(S.BY_KIND).forEach(function (k) { counts[k] = S.BY_KIND[k].length; total += counts[k]; });

  var dict = S.BY_KIND.symbol || [];
  var day = Math.floor(Date.now() / 86400000);
  var daily = dict[day % dict.length];

  var cards = [
    card("#/browse", "Dictionary", "☷", total + " entries, every system"),
    card("#/tarot", "Tarot", "✡", "78 cards, five spreads"),
    card("#/iching", "I Ching", "☲", "64 hexagrams, coin casting"),
    card("#/runes", "Runes", "ᚱ", "The Elder Futhark"),
    card("#/tree", "Tree of Life", "✵", "Ten spheres, twenty-two paths"),
    card("#/sigil", "Sigil workshop", "✹", "Turn an intent into a drawn sigil"),
    card("#/geometry", "Sacred geometry", "○", "Constructions, computed"),
    card("#/numbers", "Numbers", "א", "Gematria and numerology"),
    card("#/almanac", "Almanac", "☽", "Planetary hours and the moon"),
    card("#/journal", "Journal", "✎", "Dreams, cross-linked")
  ].join("");

  return "<h1>Symbolism</h1>" +
    '<p class="lead">A cross-referenced reference to what the traditions have said ' +
    "about their own symbols &mdash; and to where they disagree.</p>" +
    (daily ? '<a class="feature" href="#/symbol/' + esc(daily.id) + '">' +
      '<span class="fg">' + esc(daily.glyph || "✧") + "</span>" +
      "<span><strong>" + esc(daily.name) + "</strong><em>" + esc(daily.summary || "") +
      "</em></span></a>" : "") +
    '<div class="grid">' + cards + "</div>" +
    disagreement();
};

/* The point of the whole app, stated with a real example rather than asserted. */
function disagreement() {
  var beth = S.BY_ID["letter.beth"];
  if (!beth) return "";
  var planets = (S.ADJ["letter.beth"] || []).filter(function (l) {
    var n = S.BY_ID[l.id];
    return n && n.kind === "planet";
  });
  if (planets.length < 2) return "";
  var a = planets[0], b = planets[1];
  return section("Where the sources disagree",
    '<div class="prose"><p>The letter <a href="#/symbol/letter.beth">Beth</a> is given to <strong>' +
    esc(S.BY_ID[a.id].name) + "</strong> by <em>" + esc((S.SOURCES[a.source] || {}).title || a.source) +
    "</em>, and to <strong>" + esc(S.BY_ID[b.id].name) + "</strong> by <em>" +
    esc((S.SOURCES[b.source] || {}).title || b.source) + "</em>.</p>" +
    "<p>Every correspondence here names the source that asserted it, because tables " +
    "like these are compiled, contested, and often quite recent. " +
    '<a href="#/sources">See the sources &rarr;</a></p></div>');
}

S.views.search = function (params) {
  var q = params.q || "";
  var hits = S.search(q);
  var body;
  if (!q) body = '<p class="empty">Type anything &mdash; a symbol, a planet, a mood, a dream.</p>';
  else if (!hits.length) body = '<p class="empty">Nothing found for &ldquo;' + esc(q) + "&rdquo;.</p>";
  else body = '<ul class="rows">' + hits.map(S.rowItem).join("") + "</ul>";
  return "<h1>" + (q ? "&ldquo;" + esc(q) + "&rdquo;" : "Search") + "</h1>" +
    '<p class="note">' + (q ? hits.length + " result" + (hits.length === 1 ? "" : "s") : "") + "</p>" + body;
};

S.views.symbol = function (params) {
  var node = S.BY_ID[params.id];
  if (!node) return null;

  var grouped = S.correspondences(node.id);
  var bands = Object.keys(grouped).sort(function (a, b) {
    return S.kindLabel(a).localeCompare(S.kindLabel(b));
  }).map(function (kind) {
    var seen = {}, chips = "";
    grouped[kind].forEach(function (item) {
      if (seen[item.node.id]) return;
      seen[item.node.id] = true;
      chips += chip(item.node);
    });
    return '<div class="band"><div class="band-label">' + esc(S.kindLabel(kind)) +
      '</div><div class="chips">' + chips + "</div></div>";
  }).join("");

  var all = [];
  Object.keys(grouped).forEach(function (k) { all = all.concat(grouped[k]); });
  all.sort(function (a, b) {
    var sa = (S.SOURCES[a.link.source] || {}).title || "";
    var sb = (S.SOURCES[b.link.source] || {}).title || "";
    return sa.localeCompare(sb) || a.node.name.localeCompare(b.node.name);
  });
  var attribution = all.length
    ? '<div class="scroll"><table><tr><th>Symbol</th><th>Relation</th><th>Asserted by</th></tr>' +
      all.map(function (item) {
        var src = S.SOURCES[item.link.source] || {};
        return '<tr><td><a href="#/symbol/' + esc(item.node.id) + '">' + esc(item.node.name) +
          "</a></td><td>" + esc(item.link.relation) + '</td><td class="src">' +
          esc(src.title || item.link.source) + (src.year ? ", " + esc(src.year) : "") +
          "</td></tr>";
      }).join("") + "</table></div>"
    : '<p class="empty">Nothing to attribute yet.</p>';

  var shared = S.sharedWith(node.id);
  var sharedHtml = shared.length ? section("Shares correspondences with",
    '<div class="chips">' + shared.map(function (n) { return chip(n); }).join("") + "</div>",
    "Reached in two steps through the graph, not asserted by any source.") : "";

  var appearances = S.journalMentions ? S.journalMentions(node.id) : "";

  return '<div class="symbol-head"><div class="symbol-glyph">' + esc(node.glyph || "") + "</div>" +
    '<div><span class="kind-tag">' + esc(S.kindLabel(node.kind)) + "</span>" +
    "<h1>" + esc(node.name) + "</h1>" +
    '<p class="lead">' + esc(node.summary || "") + "</p></div></div>" +
    '<div class="prose">' + S.paras(node.body) + "</div>" +
    (node.tradition ? '<p class="note">Tradition: ' + esc(node.tradition) + "</p>" : "") +
    section("Correspondences", bands || '<p class="empty">No correspondences recorded yet.</p>') +
    section("Attribution", attribution,
      "Who said so. Rows from different sources may contradict each other.") +
    sharedHtml + appearances;
};

S.views.browse = function () {
  var cards = Object.keys(S.BY_KIND).sort().map(function (k) {
    return card("#/browse/" + k, S.kindLabel(k), "", S.BY_KIND[k].length + " entries");
  }).join("");
  return "<h1>Dictionary</h1><p class=\"lead\">Everything in the graph, by kind.</p>" +
    '<div class="grid">' + cards + "</div>";
};

S.views.browseKind = function (params) {
  var list = S.BY_KIND[params.kind];
  if (!list) return null;
  return "<h1>" + esc(S.kindLabel(params.kind)) + "</h1>" +
    '<p class="note">' + list.length + " entries</p>" +
    '<ul class="rows">' + list.map(S.rowItem).join("") + "</ul>";
};

S.views.sources = function () {
  var counts = {};
  S.DATA.edges.forEach(function (e) { counts[e.src] = (counts[e.src] || 0) + 1; });
  var items = S.DATA.sources.slice().sort(function (a, b) {
    return String(a.year).localeCompare(String(b.year));
  }).map(function (s) {
    return '<div class="band"><h3>' + esc(s.title) + "</h3>" +
      '<p class="note">' + esc(s.author || "") + (s.year ? ", " + esc(s.year) : "") +
      " &mdash; " + (counts[s.id] || 0) + " correspondences here</p>" +
      '<div class="prose"><p>' + esc(s.note || "") + "</p></div></div>";
  }).join("");
  return "<h1>Sources</h1><div class=\"prose\"><p>Correspondence tables are compiled " +
    "documents. They borrow, contradict and invent, and several of the most " +
    "confident-looking ones are barely a century old. Every link in this app names " +
    "the source that asserted it, so you can weigh it yourself.</p></div>" + items;
};
})();
