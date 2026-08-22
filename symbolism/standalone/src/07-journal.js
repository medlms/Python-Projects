/* The journal. Entries live in this browser's localStorage and go nowhere else. */

(function () {
"use strict";
var S = window.SY;
var esc = S.esc, section = S.section, chip = S.chip;

var KEY = "symbolism.journal.v1";

var NOT_AUTO = { day:1, letter:1, sephira:1, hexagram:1, tarot:1 };
var PRIORITY = ["symbol","animal","planet","element","sign","rune","herb","colour",
                "metal","alchemy","stone","direction"];
var STOPLIST = {};
("star water fire earth air light dark night day sun moon sea tree god man men work path " +
 "road source sight evil black white change wild still great high deep open close hold " +
 "line form body").split(" ").forEach(function (w) { STOPLIST[w] = 1; });

/* localStorage throws in some contexts; never let that break the page. */
function load() {
  try {
    var raw = window.localStorage.getItem(KEY);
    return raw ? JSON.parse(raw) : [];
  } catch (e) { return []; }
}
function save(entries) {
  try {
    window.localStorage.setItem(KEY, JSON.stringify(entries));
    return true;
  } catch (e) { return false; }
}

var INDEX = null;
function termIndex() {
  if (INDEX) return INDEX;
  var candidates = {};
  S.NODES.forEach(function (node) {
    if (NOT_AUTO[node.kind]) return;
    var terms = [node.name];
    var bare = node.name.replace(/\s*\([^)]*\)\s*/g, "").trim();
    if (bare && bare !== node.name) terms.push(bare);
    ((node.data && node.data.keywords) || "").split(/\s+/).forEach(function (w) {
      if (w.length > 3 && !STOPLIST[w.toLowerCase()]) terms.push(w);
    });
    terms.forEach(function (term) {
      term = term.toLowerCase().trim();
      if (term.length < 3) return;
      (candidates[term] = candidates[term] || []).push(node);
    });
  });
  INDEX = {};
  Object.keys(candidates).forEach(function (term) {
    candidates[term].sort(function (a, b) {
      var pa = PRIORITY.indexOf(a.kind), pb = PRIORITY.indexOf(b.kind);
      return (pa < 0 ? 99 : pa) - (pb < 0 ? 99 : pb) || a.id.localeCompare(b.id);
    });
    INDEX[term] = candidates[term][0].id;
  });
  return INDEX;
}

function detect(text) {
  if (!text) return [];
  var index = termIndex();
  var lowered = text.toLowerCase();
  var terms = Object.keys(index).sort(function (a, b) { return b.length - a.length; });
  var claimed = [], found = [], seen = {};
  terms.forEach(function (term) {
    var re = new RegExp("\\b" + term.replace(/[.*+?^${}()|[\]\\]/g, "\\$&") + "\\b", "g");
    var m;
    while ((m = re.exec(lowered))) {
      var start = m.index, end = start + term.length;
      var overlaps = claimed.some(function (c) { return start < c[1] && c[0] < end; });
      if (overlaps) continue;
      claimed.push([start, end]);
      if (!seen[index[term]]) { seen[index[term]] = 1; found.push(index[term]); }
      break;
    }
  });
  return found;
}

function addEntry(kind, title, body, extraNodes) {
  var entries = load();
  var id = entries.reduce(function (max, e) { return Math.max(max, e.id); }, 0) + 1;
  var auto = detect((title || "") + "\n" + (body || ""));
  var manual = (extraNodes || []).filter(function (n) { return n && S.BY_ID[n]; });
  entries.push({
    id: id, at: new Date().toISOString(), kind: kind || "note",
    title: title || "", body: body || "", auto: auto, manual: manual
  });
  save(entries);
  return id;
}
function getEntry(id) {
  return load().filter(function (e) { return e.id === +id; })[0] || null;
}
function removeEntry(id) {
  save(load().filter(function (e) { return e.id !== +id; }));
}
function linkNode(id, query) {
  var entries = load();
  entries.forEach(function (e) {
    if (e.id !== +id) return;
    var target = S.BY_ID[query] ? query : (S.search(query)[0] || {}).id;
    if (target && e.manual.indexOf(target) < 0 && e.auto.indexOf(target) < 0) {
      e.manual.push(target);
    }
  });
  save(entries);
}

function recurring() {
  var counts = {};
  load().forEach(function (e) {
    var seen = {};
    e.auto.concat(e.manual).forEach(function (n) {
      if (seen[n]) return;
      seen[n] = 1;
      counts[n] = (counts[n] || 0) + 1;
    });
  });
  return Object.keys(counts).filter(function (n) { return counts[n] > 1; })
    .sort(function (a, b) { return counts[b] - counts[a] || a.localeCompare(b); })
    .slice(0, 24).map(function (n) { return { node: S.BY_ID[n], count: counts[n] }; })
    .filter(function (r) { return r.node; });
}

/* Shown on any symbol page the journal mentions. */
S.journalMentions = function (nodeId) {
  var hits = load().filter(function (e) {
    return e.auto.indexOf(nodeId) >= 0 || e.manual.indexOf(nodeId) >= 0;
  }).reverse().slice(0, 10);
  if (!hits.length) return "";
  return section("In your journal", "<ul class=\"rows\">" + hits.map(function (e) {
    return '<li><a href="#/journal/' + e.id + '"><span><span class="n">' +
      esc(e.title || "Untitled") + '</span><br><span class="s">' +
      esc(e.at.slice(0, 10)) + "</span></span></a></li>";
  }).join("") + "</ul>");
};

var KINDS = [["dream","Dream"],["reading","Reading"],["note","Note"],["ritual","Working"]];

S.views.journal = function () {
  var entries = load().slice().reverse();
  var repeats = recurring();

  var listing = entries.length
    ? '<ul class="rows">' + entries.map(function (e) {
        var n = e.auto.length + e.manual.length;
        return '<li><a href="#/journal/' + e.id + '"><span><span class="n">' +
          esc(e.title || "Untitled") + '</span><br><span class="s">' +
          esc((e.body || "").replace(/\n/g, " ").slice(0, 100)) + '</span></span>' +
          '<span class="k">' + esc(e.at.slice(0, 10)) + " · " + n + " symbol" +
          (n === 1 ? "" : "s") + "</span></a></li>";
      }).join("") + "</ul>"
    : '<p class="empty">Nothing written yet. Dreams, readings and workings all go here, ' +
      "and the page links whatever symbols it recognises.</p>";

  var repeatHtml = repeats.length ? section("What keeps coming back",
    '<div class="chips">' + repeats.map(function (r) {
      return chip(r.node, r.count);
    }).join("") + "</div>",
    "Symbols appearing in more than one entry, commonest first. This is the part a paper " +
    "notebook cannot do for you.") : "";

  return "<h1>Journal</h1><p class=\"lead\">Write it down and the page reads it back " +
    "against the dictionary.</p>" +
    '<p class="note">Entries are stored in this browser only. They are never sent ' +
    "anywhere, and clearing the site's data erases them.</p>" +
    '<form id="journal-form"><div class="row">' +
    '<div><label for="jtitle">Title</label><input type="text" id="jtitle" name="title" ' +
    'placeholder="The house with the flooded stair"></div>' +
    '<div><label for="jkind">Kind</label><select id="jkind" name="kind">' +
    KINDS.map(function (k) { return '<option value="' + k[0] + '">' + k[1] + "</option>"; }).join("") +
    "</select></div></div>" +
    '<label for="jbody">What happened</label>' +
    '<textarea id="jbody" name="body" placeholder="I was standing at a crossroads at dusk, ' +
    'and a raven…"></textarea>' +
    "<button type=\"submit\">Save entry</button></form>" +
    repeatHtml + section("Entries", listing);
};

S.views.journalEntry = function (params) {
  var entry = getEntry(params.id);
  if (!entry) return null;

  var autoChips = entry.auto.map(function (n) { return chip(S.BY_ID[n]); }).join("");
  var manualChips = entry.manual.map(function (n) { return chip(S.BY_ID[n]); }).join("");
  var bands = "";
  if (autoChips) bands += '<div class="band"><div class="band-label">Recognised in the text' +
    '</div><div class="chips">' + autoChips + "</div></div>";
  if (manualChips) bands += '<div class="band"><div class="band-label">Added by hand</div>' +
    '<div class="chips">' + manualChips + "</div></div>";
  if (!bands) bands = '<p class="empty">No symbols recognised. You can add one below.</p>';

  var kindLabel = (KINDS.filter(function (k) { return k[0] === entry.kind; })[0] || ["", entry.kind])[1];

  return '<span class="kind-tag">' + esc(kindLabel) + " · " + esc(entry.at.slice(0, 16).replace("T", " ")) +
    "</span><h1>" + esc(entry.title || "Untitled") + "</h1>" +
    '<div class="prose">' + (entry.body || "").split("\n").filter(function (p) { return p.trim(); })
      .map(function (p) { return "<p>" + esc(p) + "</p>"; }).join("") + "</div>" +
    section("Symbols", bands,
      "Matched against the dictionary by name and keyword. Where a word could mean several " +
      "things the dictionary entry wins.") +
    '<form id="link-form" data-entry="' + entry.id + '">' +
    '<label for="linknode">Link another symbol</label>' +
    '<div class="row"><div><input type="text" id="linknode" name="node" ' +
    'placeholder="serpent, mars, the tower" autocomplete="off"></div>' +
    '<div style="flex:0 0 auto"><button type="submit">Link</button></div></div></form>' +
    '<div class="btnrow"><button type="button" class="quiet" id="delete-entry" ' +
    'data-entry="' + entry.id + '">Delete this entry</button></div>';
};

S.journal = { addEntry: addEntry, load: load, detect: detect, removeEntry: removeEntry,
              linkNode: linkNode, recurring: recurring, termIndex: termIndex };
})();
