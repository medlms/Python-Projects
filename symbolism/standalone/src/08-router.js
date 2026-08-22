/* Routing, theme, and the handful of forms. */

(function () {
"use strict";
var S = window.SY;
var esc = S.esc;

var NAV = [
  ["#/", "Home"], ["#/browse", "Dictionary"], ["#/tarot", "Tarot"],
  ["#/iching", "I Ching"], ["#/runes", "Runes"], ["#/tree", "Tree of Life"],
  ["#/sigil", "Sigil"], ["#/geometry", "Geometry"], ["#/numbers", "Numbers"],
  ["#/almanac", "Almanac"], ["#/journal", "Journal"]
];

var ROUTES = [
  [/^\/?$/, function () { return { view: "home", params: {} }; }],
  [/^\/search$/, function (_, q) { return { view: "search", params: q }; }],
  [/^\/symbol\/(.+)$/, function (m) { return { view: "symbol", params: { id: m[1] } }; }],
  [/^\/browse$/, function () { return { view: "browse", params: {} }; }],
  [/^\/browse\/(.+)$/, function (m) { return { view: "browseKind", params: { kind: m[1] } }; }],
  [/^\/sources$/, function () { return { view: "sources", params: {} }; }],
  [/^\/tarot$/, function (_, q) { return { view: "tarot", params: q }; }],
  [/^\/iching$/, function (_, q) { return { view: "iching", params: q }; }],
  [/^\/runes$/, function (_, q) { return { view: "runes", params: q }; }],
  [/^\/tree$/, function () { return { view: "tree", params: {} }; }],
  [/^\/sigil$/, function (_, q) { return { view: "sigil", params: q }; }],
  [/^\/geometry$/, function () { return { view: "geometry", params: {} }; }],
  [/^\/numbers$/, function (_, q) { return { view: "numbers", params: q }; }],
  [/^\/almanac$/, function (_, q) { return { view: "almanac", params: q }; }],
  [/^\/journal$/, function () { return { view: "journal", params: {} }; }],
  [/^\/journal\/(\d+)$/, function (m) { return { view: "journalEntry", params: { id: m[1] } }; }]
];

function parseHash() {
  var raw = (location.hash || "#/").slice(1);
  var qi = raw.indexOf("?");
  var path = qi < 0 ? raw : raw.slice(0, qi);
  var query = {};
  if (qi >= 0) {
    raw.slice(qi + 1).split("&").forEach(function (pair) {
      if (!pair) return;
      var kv = pair.split("=");
      query[decodeURIComponent(kv[0])] = decodeURIComponent((kv[1] || "").replace(/\+/g, " "));
    });
  }
  path = decodeURIComponent(path);
  for (var i = 0; i < ROUTES.length; i++) {
    var m = ROUTES[i][0].exec(path);
    if (m) return ROUTES[i][1](m, query);
  }
  return null;
}

var main = document.getElementById("main");
var navEl = document.getElementById("nav");

function renderNav(active) {
  navEl.innerHTML = NAV.map(function (item) {
    var on = item[0] === active || (active && active.indexOf(item[0]) === 0 && item[0] !== "#/");
    return '<a href="' + item[0] + '"' + (on ? ' aria-current="page"' : "") + ">" +
      esc(item[1]) + "</a>";
  }).join("");
  var current = navEl.querySelector('[aria-current="page"]');
  if (current && current.scrollIntoView) {
    current.scrollIntoView({ block: "nearest", inline: "center" });
  }
}

var TITLES = {
  home: "Symbolism", search: "Search", browse: "Dictionary", sources: "Sources",
  tarot: "Tarot", iching: "I Ching", runes: "Runes", tree: "Tree of Life",
  sigil: "Sigil workshop", geometry: "Sacred geometry", numbers: "Numbers",
  almanac: "Almanac", journal: "Journal"
};

function render() {
  var route = parseHash();
  var html = null;
  if (route && S.views[route.view]) {
    try {
      html = S.views[route.view](route.params);
    } catch (err) {
      html = "<h1>Something broke</h1><div class=\"prose\"><p>That page failed to draw. " +
        "The error was:</p><pre>" + esc(err && err.message) + "</pre>" +
        '<p><a href="#/">Back to the beginning</a></p></div>';
    }
  }
  if (html === null || html === undefined) {
    html = '<h1>Not found</h1><p class="empty">No such page. ' +
      '<a href="#/">Back to the beginning.</a></p>';
  }
  main.innerHTML = html;

  var base = route ? "#/" + (route.view === "home" ? "" : hashBase(route.view)) : "#/";
  renderNav(base);
  document.title = (route && TITLES[route.view] ? TITLES[route.view] : "Symbolism") +
    (route && route.view !== "home" ? " · Symbolism" : "");
  window.scrollTo(0, 0);
}

function hashBase(view) {
  if (view === "browseKind") return "browse";
  if (view === "journalEntry") return "journal";
  if (view === "symbol") return "";
  return view;
}

window.addEventListener("hashchange", render);

/* --- forms -------------------------------------------------------------- */

function query(obj) {
  return Object.keys(obj).filter(function (k) { return obj[k]; })
    .map(function (k) { return encodeURIComponent(k) + "=" + encodeURIComponent(obj[k]); })
    .join("&");
}

document.addEventListener("submit", function (event) {
  var form = event.target;
  if (form.id === "search-form") {
    event.preventDefault();
    location.hash = "#/search?q=" + encodeURIComponent(form.q.value);
  } else if (form.id === "sigil-form") {
    event.preventDefault();
    location.hash = "#/sigil?" + query({ intent: form.intent.value, planet: form.planet.value });
  } else if (form.id === "numbers-form") {
    event.preventDefault();
    location.hash = "#/numbers?" + query({
      word: form.word.value, name: form.name.value, birth: form.birth.value });
  } else if (form.id === "almanac-form") {
    event.preventDefault();
    location.hash = "#/almanac?" + query({ lat: form.lat.value, lon: form.lon.value });
  } else if (form.id === "journal-form") {
    event.preventDefault();
    if (!form.title.value.trim() && !form.body.value.trim()) return;
    var id = S.journal.addEntry(form.kind.value, form.title.value.trim(), form.body.value.trim());
    location.hash = "#/journal/" + id;
  } else if (form.id === "link-form") {
    event.preventDefault();
    var q = form.node.value.trim();
    if (q) S.journal.linkNode(form.dataset.entry, q);
    render();
  }
});

document.addEventListener("click", function (event) {
  var save = event.target.closest && event.target.closest(".save-reading");
  if (save) {
    var id = S.journal.addEntry("reading", save.dataset.title, save.dataset.body,
      (save.dataset.nodes || "").split(",").filter(Boolean));
    location.hash = "#/journal/" + id;
    return;
  }
  var del = event.target.closest && event.target.closest("#delete-entry");
  if (del) {
    S.journal.removeEntry(del.dataset.entry);
    location.hash = "#/journal";
    return;
  }
  var locate = event.target.closest && event.target.closest("#locate");
  if (locate && navigator.geolocation) {
    locate.textContent = "Locating…";
    navigator.geolocation.getCurrentPosition(function (pos) {
      location.hash = "#/almanac?lat=" + pos.coords.latitude.toFixed(4) +
        "&lon=" + pos.coords.longitude.toFixed(4);
    }, function () {
      locate.textContent = "Location unavailable";
    }, { timeout: 10000 });
  }
});

/* --- theme -------------------------------------------------------------- */

var THEME_KEY = "symbolism.theme";
function applyTheme(value) {
  if (value === "light" || value === "dark") {
    document.documentElement.setAttribute("data-theme", value);
  } else {
    document.documentElement.removeAttribute("data-theme");
  }
  var btn = document.getElementById("themer");
  if (btn) {
    btn.textContent = value === "light" ? "☀" : (value === "dark" ? "☾" : "◐");
    btn.setAttribute("aria-label", "Theme: " + (value || "system") + ". Tap to change.");
  }
}
try { applyTheme(window.localStorage.getItem(THEME_KEY)); } catch (e) { applyTheme(null); }

document.getElementById("themer").addEventListener("click", function () {
  var order = [null, "light", "dark"];
  var current = null;
  try { current = window.localStorage.getItem(THEME_KEY); } catch (e) {}
  var next = order[(order.indexOf(current) + 1) % order.length];
  try {
    if (next) window.localStorage.setItem(THEME_KEY, next);
    else window.localStorage.removeItem(THEME_KEY);
  } catch (e) {}
  applyTheme(next);
});

if (!location.hash) location.hash = "#/";
render();
})();
