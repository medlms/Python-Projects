"""The journal and grimoire.

Write a dream down and the app reads it back against the dictionary, linking
whatever symbols it recognises. Over months that turns a pile of entries into
something a plain notebook cannot give you: a count of what keeps coming back.

Entries live in the same local SQLite file as everything else and are never
sent anywhere. Re-seeding the reference data does not touch them.
"""

import datetime
import json
import re

from ..core import db
from ..core.layout import chip, page, section
from ..core.web import esc, redirect

KINDS = [
    ("dream", "Dream"),
    ("reading", "Reading"),
    ("note", "Note"),
    ("ritual", "Working"),
]

# Kinds whose names are ordinary English and would match constantly, or whose
# names are not words at all. Readings link these explicitly instead.
NOT_AUTO_DETECTED = {"day", "letter", "sephira", "hexagram", "tarot"}

# When a word matches several entries, the dictionary wins - a dream about the
# moon means the moon, not the Moon card.
KIND_PRIORITY = ["symbol", "animal", "planet", "element", "sign", "rune",
                 "herb", "colour", "metal", "alchemy", "stone", "direction"]

# Words too common in ordinary prose to be used as an alias for one entry.
# They apply to keywords only: an entry's own name always counts, so "Water"
# still finds the element, it just no longer drags in everything that happens
# to list water among its keywords.
KEYWORD_STOPLIST = {
    "star", "water", "fire", "earth", "air", "light", "dark", "night", "day",
    "sun", "moon", "sea", "tree", "god", "man", "men", "work", "path", "road",
    "source", "sight", "evil", "black", "white", "change", "wild", "still",
    "great", "high", "deep", "open", "close", "hold", "line", "form", "body",
}

_index_cache = None


def term_index(conn, rebuild=False):
    """Map every searchable term to the one node that should claim it."""
    global _index_cache
    if _index_cache is not None and not rebuild:
        return _index_cache

    candidates = {}
    rows = conn.execute("SELECT id, kind, name, data FROM nodes").fetchall()
    for row in rows:
        if row["kind"] in NOT_AUTO_DETECTED:
            continue
        data = json.loads(row["data"]) if row["data"] else {}
        terms = [row["name"]]
        # "Salt (folk)" should be found as "salt".
        bare = re.sub(r"\s*\([^)]*\)\s*", "", row["name"]).strip()
        if bare and bare != row["name"]:
            terms.append(bare)
        terms += [word for word in (data.get("keywords") or "").split()
                  if len(word) > 3 and word.lower() not in KEYWORD_STOPLIST]
        for term in terms:
            term = term.lower().strip()
            if len(term) < 3:
                continue
            candidates.setdefault(term, []).append((row["kind"], row["id"]))

    index = {}
    for term, hits in candidates.items():
        hits.sort(key=lambda hit: (KIND_PRIORITY.index(hit[0])
                                   if hit[0] in KIND_PRIORITY else 99, hit[1]))
        index[term] = hits[0][1]
    _index_cache = index
    return index


def detect(conn, text):
    """Symbols mentioned in a piece of writing, longest term first so that
    'wheel of fortune' is not swallowed by 'wheel'."""
    if not text:
        return []
    index = term_index(conn)
    lowered = text.lower()
    found, claimed = [], []

    for term in sorted(index, key=len, reverse=True):
        for match in re.finditer(r"\b%s\b" % re.escape(term), lowered):
            span = (match.start(), match.end())
            if any(span[0] < end and start < span[1] for start, end in claimed):
                continue
            claimed.append(span)
            if index[term] not in found:
                found.append(index[term])
            break
    return found


# --- storage ---------------------------------------------------------------

def add_entry(conn, kind, title, body, extra_nodes=(), data=None):
    now = datetime.datetime.now().replace(microsecond=0).isoformat(" ")
    cursor = conn.execute(
        "INSERT INTO journal (created_at, kind, title, body, data) VALUES (?,?,?,?,?)",
        (now, kind, title or None, body or "", json.dumps(data or {})),
    )
    entry_id = cursor.lastrowid

    for node_id in detect(conn, "%s\n%s" % (title or "", body or "")):
        conn.execute(
            "INSERT OR IGNORE INTO journal_links (entry_id, node_id, auto) VALUES (?,?,1)",
            (entry_id, node_id),
        )
    for node_id in extra_nodes:
        if node_id and db.get_node(conn, node_id):
            conn.execute(
                "INSERT OR REPLACE INTO journal_links (entry_id, node_id, auto) VALUES (?,?,0)",
                (entry_id, node_id),
            )
    conn.commit()
    return entry_id


def get_entry(conn, entry_id):
    row = conn.execute("SELECT * FROM journal WHERE id = ?", (entry_id,)).fetchone()
    return dict(row) if row else None


def entry_links(conn, entry_id):
    rows = conn.execute(
        """SELECT n.id, n.name, n.glyph, n.kind, l.auto
             FROM journal_links l JOIN nodes n ON n.id = l.node_id
            WHERE l.entry_id = ? ORDER BY l.auto, n.kind, n.name""",
        (entry_id,),
    ).fetchall()
    return [dict(r) for r in rows]


def entries(conn, limit=200):
    rows = conn.execute(
        """SELECT j.*, (SELECT COUNT(*) FROM journal_links l WHERE l.entry_id = j.id) AS links
             FROM journal j ORDER BY j.created_at DESC, j.id DESC LIMIT ?""",
        (limit,),
    ).fetchall()
    return [dict(r) for r in rows]


def recurring(conn, limit=24):
    rows = conn.execute(
        """SELECT n.id, n.name, n.glyph, n.kind, COUNT(*) AS n_entries,
                  MAX(j.created_at) AS last_seen
             FROM journal_links l
             JOIN nodes n ON n.id = l.node_id
             JOIN journal j ON j.id = l.entry_id
            GROUP BY n.id
           HAVING n_entries > 1
            ORDER BY n_entries DESC, last_seen DESC
            LIMIT ?""",
        (limit,),
    ).fetchall()
    return [dict(r) for r in rows]


def delete_entry(conn, entry_id):
    conn.execute("DELETE FROM journal_links WHERE entry_id = ?", (entry_id,))
    conn.execute("DELETE FROM journal WHERE id = ?", (entry_id,))
    conn.commit()


# --- views -----------------------------------------------------------------

def register(router, conn_factory):
    @router.route("/journal")
    def journal_index(req):
        conn = conn_factory()
        rows = entries(conn)
        repeats = recurring(conn)

        if rows:
            items = "".join(
                """<li><a href="/journal/%d">
  <span><span class="n">%s</span><br><span class="s">%s</span></span>
  <span class="k">%s &middot; %d symbol%s</span>
</a></li>""" % (
                    row["id"], esc(row["title"] or "Untitled"),
                    esc((row["body"] or "").strip().replace("\n", " ")[:110]),
                    esc(row["created_at"][:10]), row["links"],
                    "" if row["links"] == 1 else "s")
                for row in rows
            )
            listing = '<ul class="results">%s</ul>' % items
        else:
            listing = ('<p class="empty">Nothing written yet. Dreams, readings and '
                       'workings all go here, and the app links whatever symbols it '
                       'recognises.</p>')

        repeat_html = ""
        if repeats:
            repeat_html = section(
                "What keeps coming back",
                '<div class="chips">%s</div>' % "".join(
                    '<a class="chip" href="/symbol/%s"><span class="chip-glyph">%s</span>'
                    '<span>%s</span><span class="chip-count">%d</span></a>' % (
                        esc(r["id"]), esc(r["glyph"] or "·"), esc(r["name"]), r["n_entries"])
                    for r in repeats),
                note="Symbols appearing in more than one entry, commonest first. "
                     "This is the part a paper notebook cannot do for you.",
            )

        options = "".join('<option value="%s">%s</option>' % (key, esc(label))
                          for key, label in KINDS)

        content = """<h1>Journal</h1>
<p class="lead">Write it down and the app reads it back against the dictionary.
Everything stays in the local database file; nothing is sent anywhere.</p>
<form class="stack" method="post" action="/journal/new">
  <div class="row">
    <div><label for="title">Title</label>
      <input type="text" id="title" name="title" placeholder="The house with the flooded stair"></div>
    <div><label for="kind">Kind</label><select id="kind" name="kind">%s</select></div>
  </div>
  <label for="body">What happened</label>
  <textarea id="body" name="body" placeholder="I was standing at a crossroads at dusk, and a raven&hellip;"></textarea>
  <button type="submit">Save entry</button>
</form>
%s
%s""" % (options, repeat_html, section("Entries", listing))
        return page("Journal", content, active="/journal")

    @router.route("/journal/new", methods=("POST",))
    def journal_new(req):
        conn = conn_factory()
        body = req.form("body").strip()
        title = req.form("title").strip()
        if not body and not title:
            return redirect("/journal")
        entry_id = add_entry(conn, req.form("kind") or "note", title, body)
        return redirect("/journal/%d" % entry_id)

    @router.route("/journal/save-reading", methods=("POST",))
    def journal_save_reading(req):
        conn = conn_factory()
        nodes = [n for n in req.form("nodes").split(",") if n]
        entry_id = add_entry(conn, req.form("kind") or "reading",
                             req.form("title"), req.form("body"), extra_nodes=nodes)
        return redirect("/journal/%d" % entry_id)

    @router.route("/journal/<entry_id>")
    def journal_entry(req):
        conn = conn_factory()
        try:
            entry_id = int(req.params["entry_id"])
        except ValueError:
            return None
        entry = get_entry(conn, entry_id)
        if not entry:
            return None

        links = entry_links(conn, entry_id)
        auto = [l for l in links if l["auto"]]
        manual = [l for l in links if not l["auto"]]

        bands = ""
        if auto:
            bands += ('<div class="band"><div class="band-label">Recognised in the text'
                      '</div><div class="chips">%s</div></div>' % "".join(
                          chip(l["id"], l["name"], l["glyph"] or "", l["kind"])
                          for l in auto))
        if manual:
            bands += ('<div class="band"><div class="band-label">Added by hand</div>'
                      '<div class="chips">%s</div></div>' % "".join(
                          chip(l["id"], l["name"], l["glyph"] or "", l["kind"])
                          for l in manual))
        if not bands:
            bands = ('<p class="empty">No symbols recognised. You can add one below.</p>')

        paragraphs = "".join(
            "<p>%s</p>" % esc(para) for para in (entry["body"] or "").split("\n")
            if para.strip())

        kind_label = dict(KINDS).get(entry["kind"], entry["kind"].title())
        content = """<span class="kind-tag">%s &middot; %s</span>
<h1>%s</h1>
<div class="body-text">%s</div>
%s
<form class="stack inline" method="post" action="/journal/%d/link">
  <label for="node">Link another symbol</label>
  <div class="row">
    <div><input type="text" id="node" name="node" placeholder="serpent, mars, the tower" autocomplete="off"></div>
    <div style="flex:0 0 auto"><button type="submit">Link</button></div>
  </div>
</form>
<form method="post" action="/journal/%d/delete" class="stack">
  <button type="submit" class="danger">Delete this entry</button>
</form>""" % (
            esc(kind_label), esc(entry["created_at"][:16]),
            esc(entry["title"] or "Untitled"), paragraphs,
            section("Symbols", bands,
                    note="Matched against the dictionary by name and keyword. Where a "
                         "word could mean several things the dictionary entry wins."),
            entry_id, entry_id,
        )
        return page(entry["title"] or "Journal entry", content, active="/journal")

    @router.route("/journal/<entry_id>/link", methods=("POST",))
    def journal_link(req):
        conn = conn_factory()
        try:
            entry_id = int(req.params["entry_id"])
        except ValueError:
            return None
        query = req.form("node").strip()
        if query:
            node_id = None
            if db.get_node(conn, query):
                node_id = query
            else:
                hits = db.search(conn, query, limit=1)
                if hits:
                    node_id = hits[0]["id"]
            if node_id:
                conn.execute(
                    "INSERT OR REPLACE INTO journal_links (entry_id, node_id, auto) "
                    "VALUES (?,?,0)", (entry_id, node_id))
                conn.commit()
        return redirect("/journal/%d" % entry_id)

    @router.route("/journal/<entry_id>/delete", methods=("POST",))
    def journal_delete(req):
        conn = conn_factory()
        try:
            entry_id = int(req.params["entry_id"])
        except ValueError:
            return None
        delete_entry(conn, entry_id)
        return redirect("/journal")
