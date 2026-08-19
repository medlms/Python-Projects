"""SQLite storage for the correspondence graph.

Everything in the app - a planet, a tarot card, a colour, a dream-journal
entry - is a node.  Relationships between them are edges, and every edge
carries the source it came from.  Traditions disagree constantly, so an
unattributed correspondence is treated as a bug.
"""

import json
import os
import sqlite3

# SYMBOLISM_DB lets a deployment point the journal at a persistent volume,
# since a container's own disk is usually wiped on redeploy.
DB_PATH = os.environ.get(
    "SYMBOLISM_DB",
    os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "symbolism.db"),
)

SCHEMA = """
CREATE TABLE IF NOT EXISTS sources (
    id      TEXT PRIMARY KEY,
    title   TEXT NOT NULL,
    author  TEXT,
    year    TEXT,
    note    TEXT
);

CREATE TABLE IF NOT EXISTS nodes (
    id        TEXT PRIMARY KEY,   -- 'planet.mars', 'tarot.tower'
    kind      TEXT NOT NULL,      -- planet, element, sign, tarot, rune, ...
    name      TEXT NOT NULL,
    glyph     TEXT,               -- unicode sigil where one exists
    summary   TEXT,               -- one line, shown in search results
    body      TEXT,               -- the long entry
    tradition TEXT,               -- culture of origin
    sort      INTEGER DEFAULT 0,  -- ordering within a kind
    data      TEXT                -- json blob for kind-specific fields
);

CREATE TABLE IF NOT EXISTS edges (
    src      TEXT NOT NULL,
    dst      TEXT NOT NULL,
    relation TEXT NOT NULL,       -- corresponds, rules, attributed, path
    source   TEXT NOT NULL,       -- sources.id  - never blank
    note     TEXT,
    PRIMARY KEY (src, dst, relation, source)
);

CREATE INDEX IF NOT EXISTS idx_edges_src ON edges(src);
CREATE INDEX IF NOT EXISTS idx_edges_dst ON edges(dst);
CREATE INDEX IF NOT EXISTS idx_nodes_kind ON nodes(kind, sort);

CREATE VIRTUAL TABLE IF NOT EXISTS nodes_fts USING fts5(
    id UNINDEXED, name, summary, body, keywords,
    tokenize = 'unicode61'
);

CREATE TABLE IF NOT EXISTS journal (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    created_at TEXT NOT NULL,
    kind       TEXT NOT NULL,     -- dream, reading, note, ritual
    title      TEXT,
    body       TEXT,
    data       TEXT               -- json: cast results, spread positions, ...
);

CREATE TABLE IF NOT EXISTS journal_links (
    entry_id INTEGER NOT NULL,
    node_id  TEXT NOT NULL,
    auto     INTEGER NOT NULL DEFAULT 1,  -- 1 = detected, 0 = added by hand
    PRIMARY KEY (entry_id, node_id)
);

CREATE INDEX IF NOT EXISTS idx_links_node ON journal_links(node_id);
"""


def connect(path=None):
    conn = sqlite3.connect(path or DB_PATH)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA foreign_keys = ON")
    return conn


def init(conn):
    conn.executescript(SCHEMA)
    conn.commit()


# --- node access -----------------------------------------------------------

def get_node(conn, node_id):
    row = conn.execute("SELECT * FROM nodes WHERE id = ?", (node_id,)).fetchone()
    return _node(row) if row else None


def nodes_of_kind(conn, kind):
    rows = conn.execute(
        "SELECT * FROM nodes WHERE kind = ? ORDER BY sort, name", (kind,)
    ).fetchall()
    return [_node(r) for r in rows]


def kinds(conn):
    rows = conn.execute(
        "SELECT kind, COUNT(*) AS n FROM nodes GROUP BY kind ORDER BY kind"
    ).fetchall()
    return [(r["kind"], r["n"]) for r in rows]


def _node(row):
    node = dict(row)
    node["data"] = json.loads(node["data"]) if node.get("data") else {}
    return node


# --- the graph -------------------------------------------------------------

def correspondences(conn, node_id):
    """Every edge touching this node, in either direction.

    Returns rows of the *other* node plus the relation and the source that
    asserted it, grouped by the other node's kind so the symbol page can lay
    them out in bands.
    """
    rows = conn.execute(
        """
        SELECT n.id, n.kind, n.name, n.glyph, n.summary,
               e.relation, e.source, e.note, s.title AS source_title,
               s.author AS source_author, s.year AS source_year
          FROM edges e
          JOIN nodes n ON n.id = e.dst
          LEFT JOIN sources s ON s.id = e.source
         WHERE e.src = ?
        UNION ALL
        SELECT n.id, n.kind, n.name, n.glyph, n.summary,
               e.relation, e.source, e.note, s.title AS source_title,
               s.author AS source_author, s.year AS source_year
          FROM edges e
          JOIN nodes n ON n.id = e.src
          LEFT JOIN sources s ON s.id = e.source
         WHERE e.dst = ?
         ORDER BY kind, name
        """,
        (node_id, node_id),
    ).fetchall()

    grouped = {}
    for r in rows:
        grouped.setdefault(r["kind"], []).append(dict(r))
    return grouped


def related_by_shared(conn, node_id, limit=8):
    """Nodes reached in two hops - 'others that share a correspondence'."""
    rows = conn.execute(
        """
        WITH neighbours AS (
            SELECT dst AS id FROM edges WHERE src = ?
            UNION SELECT src FROM edges WHERE dst = ?
        ),
        second AS (
            SELECT e.dst AS id FROM edges e JOIN neighbours nb ON e.src = nb.id
            UNION ALL
            SELECT e.src AS id FROM edges e JOIN neighbours nb ON e.dst = nb.id
        )
        SELECT n.id, n.name, n.kind, n.glyph, COUNT(*) AS weight
          FROM second s JOIN nodes n ON n.id = s.id
         WHERE n.id != ?
           AND n.id NOT IN (SELECT id FROM neighbours)
         GROUP BY n.id
         ORDER BY weight DESC, n.name
         LIMIT ?
        """,
        (node_id, node_id, node_id, limit),
    ).fetchall()
    return [dict(r) for r in rows]


# --- search ----------------------------------------------------------------

def search(conn, query, limit=60):
    if not query or not query.strip():
        return []
    cleaned = " ".join(_fts_token(w) for w in query.split() if w.strip())
    if not cleaned:
        return []
    rows = conn.execute(
        """
        SELECT n.id, n.kind, n.name, n.glyph, n.summary, bm25(nodes_fts) AS rank
          FROM nodes_fts f JOIN nodes n ON n.id = f.id
         WHERE nodes_fts MATCH ?
         ORDER BY rank
         LIMIT ?
        """,
        (cleaned, limit),
    ).fetchall()
    return [dict(r) for r in rows]


def _fts_token(word):
    """Quote a user word for FTS5 and allow prefix matching."""
    safe = "".join(ch for ch in word if ch.isalnum() or ch in "-'")
    return '"%s"*' % safe if safe else ""
