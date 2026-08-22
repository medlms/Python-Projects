/* Positional astronomy (Meeus, low precision), planetary hours, gematria. */

(function () {
"use strict";
var S = window.SY;
var esc = S.esc, section = S.section, step = S.step;
var RAD = Math.PI / 180;

/* --- astronomy ---------------------------------------------------------- */

function julianDay(d) {
  var year = d.getUTCFullYear(), month = d.getUTCMonth() + 1;
  var day = d.getUTCDate() + d.getUTCHours() / 24 + d.getUTCMinutes() / 1440 +
            d.getUTCSeconds() / 86400;
  if (month <= 2) { year -= 1; month += 12; }
  var a = Math.floor(year / 100), b = 2 - a + Math.floor(a / 4);
  return Math.floor(365.25 * (year + 4716)) + Math.floor(30.6001 * (month + 1)) +
         day + b - 1524.5;
}
function fromJulian(jd) { return new Date((jd - 2440587.5) * 86400000); }
function centuries(jd) { return (jd - 2451545.0) / 36525.0; }

function sunLongitude(jd) {
  var t = centuries(jd);
  var mean = 280.46646 + 36000.76983 * t + 0.0003032 * t * t;
  var anom = 357.52911 + 35999.05029 * t - 0.0001537 * t * t;
  var centre = (1.914602 - 0.004817 * t - 0.000014 * t * t) * Math.sin(anom * RAD) +
    (0.019993 - 0.000101 * t) * Math.sin(2 * anom * RAD) +
    0.000289 * Math.sin(3 * anom * RAD);
  var omega = 125.04 - 1934.136 * t;
  return ((mean + centre - 0.00569 - 0.00478 * Math.sin(omega * RAD)) % 360 + 360) % 360;
}
function obliquity(jd) {
  var t = centuries(jd);
  return 23.439291 - 0.0130042 * t - 1.64e-7 * t * t + 5.04e-7 * t * t * t;
}
function sunDeclination(jd) {
  return Math.asin(Math.sin(obliquity(jd) * RAD) * Math.sin(sunLongitude(jd) * RAD)) / RAD;
}
function equationOfTime(jd) {
  var t = centuries(jd), eps = obliquity(jd) * RAD;
  var mean = ((280.46646 + 36000.76983 * t) % 360 + 360) % 360;
  var anom = ((357.52911 + 35999.05029 * t) % 360 + 360) % 360;
  var ecc = 0.016708634 - 0.000042037 * t;
  var y = Math.pow(Math.tan(eps / 2), 2);
  var e = y * Math.sin(2 * mean * RAD) - 2 * ecc * Math.sin(anom * RAD) +
    4 * ecc * y * Math.sin(anom * RAD) * Math.cos(2 * mean * RAD) -
    0.5 * y * y * Math.sin(4 * mean * RAD) -
    1.25 * ecc * ecc * Math.sin(2 * anom * RAD);
  return 4 * e / RAD;
}

/* Sunrise and sunset in UTC, or 'up'/'down' where the Sun does neither. */
function sunEvents(date, lat, lon) {
  var noonUTC = Date.UTC(date.getUTCFullYear(), date.getUTCMonth(), date.getUTCDate(), 12);
  var jd = julianDay(new Date(noonUTC)) - lon / 360;
  var decl = sunDeclination(jd) * RAD, phi = lat * RAD;
  var cosHA = (Math.sin(-0.833 * RAD) - Math.sin(phi) * Math.sin(decl)) /
              (Math.cos(phi) * Math.cos(decl));
  if (cosHA < -1) return ["up", "up"];
  if (cosHA > 1) return ["down", "down"];
  var ha = Math.acos(cosHA) / RAD;
  var noon = 720 - 4 * lon - equationOfTime(jd);
  var midnight = Date.UTC(date.getUTCFullYear(), date.getUTCMonth(), date.getUTCDate());
  return [new Date(midnight + (noon - 4 * ha) * 60000),
          new Date(midnight + (noon + 4 * ha) * 60000)];
}

function moonLongitude(jd) {
  var t = centuries(jd);
  var mean = 218.3164477 + 481267.88123421 * t;
  var D = 297.8501921 + 445267.1114034 * t;
  var M = 357.5291092 + 35999.0502909 * t;
  var Mp = 134.9633964 + 477198.8675055 * t;
  var F = 93.272095 + 483202.0175233 * t;
  var lon = mean +
    6.289 * Math.sin(Mp * RAD) - 1.274 * Math.sin((2 * D - Mp) * RAD) +
    0.658 * Math.sin(2 * D * RAD) + 0.214 * Math.sin(2 * Mp * RAD) -
    0.186 * Math.sin(M * RAD) - 0.114 * Math.sin(2 * F * RAD) +
    0.059 * Math.sin((2 * D - 2 * Mp) * RAD) + 0.057 * Math.sin((2 * D - M - Mp) * RAD) +
    0.053 * Math.sin((2 * D + Mp) * RAD) + 0.046 * Math.sin((2 * D - M) * RAD) -
    0.041 * Math.sin((M - Mp) * RAD) - 0.035 * Math.sin(D * RAD) -
    0.031 * Math.sin((M + Mp) * RAD);
  return ((lon % 360) + 360) % 360;
}

var SYNODIC = 29.530588853;
var PHASES = [
  ["New Moon", "🌑", "The dark. Beginnings, and what has not been shown yet."],
  ["Waxing Crescent", "🌒", "The first sliver. Intention taking a shape."],
  ["First Quarter", "🌓", "Half lit and climbing. The point of commitment."],
  ["Waxing Gibbous", "🌔", "Nearly full. Refinement, and impatience."],
  ["Full Moon", "🌕", "Everything visible at once, including what you would rather not see."],
  ["Waning Gibbous", "🌖", "The turn. Sharing out what was gathered."],
  ["Last Quarter", "🌗", "Half lit and falling. Release, and reckoning."],
  ["Waning Crescent", "🌘", "The last light before the dark. Rest, and letting go."]
];

function moonPhase(when) {
  var jd = julianDay(when);
  var elong = ((moonLongitude(jd) - sunLongitude(jd)) % 360 + 360) % 360;
  var fraction = elong / 360;
  var idx = Math.floor((fraction * 8 + 0.5)) % 8;
  return {
    fraction: fraction,
    illumination: (1 - Math.cos(elong * RAD)) / 2,
    age: fraction * SYNODIC,
    name: PHASES[idx][0], glyph: PHASES[idx][1], reading: PHASES[idx][2]
  };
}

function solarCrossing(year, target) {
  var lo = julianDay(new Date(Date.UTC(year, 0, 1)));
  var hi = julianDay(new Date(Date.UTC(year + 1, 0, 1)));
  function offset(jd) { return ((sunLongitude(jd) - target + 180) % 360 + 360) % 360 - 180; }
  var prev = offset(lo), jd = lo + 1, found = false;
  while (jd < hi) {
    var cur = offset(jd);
    if (prev < 0 && cur >= 0) { lo = jd - 1; hi = jd; found = true; break; }
    prev = cur; jd += 1;
  }
  if (!found) return null;
  for (var i = 0; i < 60; i++) {
    var mid = (lo + hi) / 2;
    if (offset(mid) < 0) lo = mid; else hi = mid;
  }
  return fromJulian((lo + hi) / 2);
}

/* --- planetary hours ---------------------------------------------------- */

var CHALDEAN = ["saturn", "jupiter", "mars", "sun", "venus", "mercury", "moon"];
/* JS getUTCDay(): 0 = Sunday. */
var DAY_RULER = ["sun", "moon", "mars", "mercury", "jupiter", "venus", "saturn"];
var GLYPH = { saturn:"♄", jupiter:"♃", mars:"♂", sun:"☉", venus:"♀", mercury:"☿", moon:"☽" };
var GOOD_FOR = {
  saturn: "endings, boundaries, binding, patience, property, the dead",
  jupiter: "increase, patronage, law, generosity, study",
  mars: "cutting, contest, courage, surgery, defence",
  sun: "health, standing, clarity, dealings with authority",
  venus: "love, art, reconciliation, friendship, beauty",
  mercury: "speech, writing, trade, travel, negotiation",
  moon: "dreams, memory, the body, journeys by water, secrets"
};

function hoursFor(date, lat, lon) {
  var today = sunEvents(date, lat, lon);
  if (typeof today[0] === "string") return { polar: today[0] };
  var next = sunEvents(new Date(date.getTime() + 86400000), lat, lon);
  if (typeof next[0] === "string") return { polar: next[0] };

  var rise = today[0], set = today[1], nextRise = next[0];
  var dayBounds = [], nightBounds = [], i;
  for (i = 0; i < 12; i++) dayBounds.push(new Date(rise.getTime() + (set - rise) * i / 12));
  dayBounds.push(set);
  for (i = 0; i < 12; i++) nightBounds.push(new Date(set.getTime() + (nextRise - set) * i / 12));
  nightBounds.push(nextRise);

  var start = CHALDEAN.indexOf(DAY_RULER[date.getUTCDay()]);
  var hours = [];
  for (i = 0; i < 12; i++) {
    hours.push({ n: i + 1, phase: "day", from: dayBounds[i], to: dayBounds[i + 1],
                 planet: CHALDEAN[(start + i) % 7] });
  }
  for (i = 0; i < 12; i++) {
    hours.push({ n: i + 13, phase: "night", from: nightBounds[i], to: nightBounds[i + 1],
                 planet: CHALDEAN[(start + 12 + i) % 7] });
  }
  return { hours: hours, rise: rise, set: set };
}

var SABBATS = [
  ["Imbolc", [2, 1], null, "The first stirring under the ground. Brigid; lambs and milk."],
  ["Ostara", null, 0, "The spring equinox. Balance, tipping toward the light."],
  ["Beltane", [5, 1], null, "Fire and fertility. Cattle driven between two fires."],
  ["Litha", null, 90, "The summer solstice. The longest day, and the turn."],
  ["Lughnasadh", [8, 1], null, "First harvest. Lugh's games; the first loaf."],
  ["Mabon", null, 180, "The autumn equinox. Balance, tipping toward the dark."],
  ["Samhain", [11, 1], null, "The last harvest, and the year's hinge. The dead are close."],
  ["Yule", null, 270, "The winter solstice. The longest night, and the return."]
];

function hhmm(d) {
  return String(d.getUTCHours()).padStart(2, "0") + ":" + String(d.getUTCMinutes()).padStart(2, "0");
}

S.views.almanac = function (params) {
  var lat = parseFloat(params.lat), lon = parseFloat(params.lon);
  if (!isFinite(lat)) lat = 51.5074;
  if (!isFinite(lon)) lon = -0.1278;
  lat = Math.max(-89.9, Math.min(89.9, lat));
  lon = Math.max(-180, Math.min(180, lon));

  var now = new Date();
  var result = hoursFor(now, lat, lon);
  var moon = moonPhase(now);

  var nowHtml = "", sunHtml, table = "";
  if (result.polar) {
    sunHtml = '<p class="empty">At this latitude the Sun does not ' +
      (result.polar === "up" ? "set" : "rise") + " today, so the planetary hours have no " +
      "sunrise to start from. The classical scheme simply does not cover the polar day.</p>";
  } else {
    var current = null;
    result.hours.forEach(function (h) { if (now >= h.from && now < h.to) current = h; });
    if (current) {
      nowHtml = '<a class="feature" href="#/symbol/planet.' + current.planet + '">' +
        '<span class="fg">' + GLYPH[current.planet] + "</span><span><strong>Hour of " +
        current.planet.charAt(0).toUpperCase() + current.planet.slice(1) + "</strong><em>" +
        current.phase + " hour " + (current.n - (current.phase === "day" ? 0 : 12)) +
        " &mdash; good for " + esc(GOOD_FOR[current.planet]) + "</em></span></a>";
    }
    var dayMin = Math.round((result.set - result.rise) / 12 / 60000);
    sunHtml = '<div class="stats"><div><span>Sunrise</span><strong>' + hhmm(result.rise) +
      "</strong></div><div><span>Sunset</span><strong>" + hhmm(result.set) +
      "</strong></div><div><span>Daylight hour</span><strong>" + dayMin +
      " min</strong></div><div><span>Night hour</span><strong>" + (120 - dayMin) +
      " min</strong></div></div>";

    table = section("The twenty-four hours",
      '<div class="scroll"><table><tr><th>Hour</th><th>From</th><th>Ruler</th>' +
      "<th>Traditionally good for</th></tr>" +
      result.hours.map(function (h) {
        return "<tr" + (current && h.n === current.n ? ' class="on"' : "") + "><td>" + h.n +
          "</td><td>" + hhmm(h.from) + "&ndash;" + hhmm(h.to) +
          '</td><td><a href="#/symbol/planet.' + h.planet + '">' + GLYPH[h.planet] + " " +
          h.planet.charAt(0).toUpperCase() + h.planet.slice(1) + '</a></td><td class="src">' +
          esc(GOOD_FOR[h.planet]) + "</td></tr>";
      }).join("") + "</table></div>",
      "Unequal hours: daylight is divided into twelve and night into twelve, so the two " +
      "match only at the equinoxes. The first hour after sunrise belongs to the ruler of " +
      "the weekday, and the rest follow the Chaldean order.");
  }

  var moonHtml = '<a class="feature" href="#/symbol/planet.moon">' +
    '<span class="fg">' + moon.glyph + "</span><span><strong>" + esc(moon.name) +
    " &mdash; " + Math.round(moon.illumination * 100) + "% lit</strong><em>" +
    esc(moon.reading) + " Age " + moon.age.toFixed(1) + " days of " + SYNODIC.toFixed(2) +
    ".</em></span></a>";

  var year = now.getUTCFullYear();
  var sabbats = SABBATS.map(function (s) {
    var when = s[1] ? new Date(Date.UTC(year, s[1][0] - 1, s[1][1])) : solarCrossing(year, s[2]);
    return { name: s[0], when: when, exact: !s[1], note: s[3] };
  }).filter(function (s) { return s.when; })
    .sort(function (a, b) { return a.when - b.when; });
  var upcoming = sabbats.filter(function (s) { return s.when >= now; })[0] || sabbats[0];
  var MONTHS = ["Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec"];
  var sabRows = sabbats.map(function (s) {
    return "<tr" + (s === upcoming ? ' class="on"' : "") + "><td>" + esc(s.name) + "</td><td>" +
      s.when.getUTCDate() + " " + MONTHS[s.when.getUTCMonth()] +
      (s.exact ? " " + hhmm(s.when) : "") + '</td><td class="src">' + esc(s.note) +
      (s.exact ? "" : " (fixed date; some keep it at the cross-quarter instead)") + "</td></tr>";
  }).join("");

  return "<h1>Almanac</h1><p class=\"lead\">Where the Sun and Moon are now, and what the " +
    "hour belongs to.</p>" + nowHtml + moonHtml + sunHtml + table +
    section("The eight festivals of " + year,
      '<div class="scroll"><table><tr><th>Festival</th><th>Date</th><th>Note</th></tr>' +
      sabRows + "</table></div>",
      "Solstices and equinoxes are computed from the Sun's actual longitude. The four " +
      "cross-quarter days are given at their conventional fixed dates.") +
    section("Location and time",
      '<form id="almanac-form"><div class="row">' +
      '<div><label for="lat">Latitude</label><input type="text" id="lat" name="lat" value="' +
      lat.toFixed(4) + '"></div>' +
      '<div><label for="lon">Longitude</label><input type="text" id="lon" name="lon" value="' +
      lon.toFixed(4) + '"></div></div>' +
      '<div class="btnrow"><button type="submit">Recalculate</button>' +
      '<button type="button" id="locate" class="quiet">Use my location</button></div></form>',
      "All times are UTC. Positions use low-precision solar and lunar formulae after Meeus " +
      "— sunrise and sunset good to about a minute, the Moon's phase to a fraction of a " +
      "percent. Defaults to London.");
};

S.astro = { moonPhase: moonPhase, sunEvents: sunEvents, hoursFor: hoursFor,
            julianDay: julianDay, solarCrossing: solarCrossing, sunLongitude: sunLongitude,
            CHALDEAN: CHALDEAN, DAY_RULER: DAY_RULER };
})();
