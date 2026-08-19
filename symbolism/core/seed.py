"""Build the database from the JSON data files.

Idempotent: it drops and rebuilds the reference tables every run, but never
touches the journal, so re-seeding after editing a data file cannot destroy
anything the user wrote.
"""

import glob
import json
import os

from . import db

DATA = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "data")


def load_json(path):
    with open(path, encoding="utf-8") as handle:
        return json.load(handle)


def seed(conn, verbose=True):
    db.init(conn)

    # Reference data is derived, so it is safe to rebuild wholesale.
    conn.execute("DELETE FROM edges")
    conn.execute("DELETE FROM nodes")
    conn.execute("DELETE FROM sources")
    conn.execute("DELETE FROM nodes_fts")

    for source in load_json(os.path.join(DATA, "sources.json")):
        conn.execute(
            "INSERT INTO sources (id, title, author, year, note) VALUES (?,?,?,?,?)",
            (source["id"], source["title"], source.get("author"),
             source.get("year"), source.get("note")),
        )

    node_count = 0
    for path in sorted(glob.glob(os.path.join(DATA, "nodes", "*.json"))):
        for node in load_json(path):
            add_node(conn, node)
            node_count += 1

    edge_count = _seed_edges(conn)
    edge_count += _seed_paths(conn)
    conn.commit()

    if verbose:
        print("  %3d nodes" % node_count)
        print("  %3d sourced correspondences" % edge_count)
    return node_count, edge_count


def add_node(conn, node):
    data = node.get("data") or {}
    conn.execute(
        """INSERT OR REPLACE INTO nodes
           (id, kind, name, glyph, summary, body, tradition, sort, data)
           VALUES (?,?,?,?,?,?,?,?,?)""",
        (
            node["id"], node["kind"], node["name"], node.get("glyph"),
            node.get("summary"), node.get("body"), node.get("tradition"),
            node.get("sort", 0), json.dumps(data, ensure_ascii=False),
        ),
    )
    conn.execute("DELETE FROM nodes_fts WHERE id = ?", (node["id"],))
    conn.execute(
        "INSERT INTO nodes_fts (id, name, summary, body, keywords) VALUES (?,?,?,?,?)",
        (
            node["id"], node["name"], node.get("summary") or "", node.get("body") or "",
            " ".join(filter(None, [
                data.get("keywords", ""),
                node.get("tradition") or "",
                node["kind"],
            ])),
        ),
    )


def add_edge(conn, src, dst, relation, source, note=None):
    conn.execute(
        "INSERT OR REPLACE INTO edges (src, dst, relation, source, note) VALUES (?,?,?,?,?)",
        (src, dst, relation, source, note),
    )


def _seed_edges(conn):
    known = {row[0] for row in conn.execute("SELECT id FROM nodes")}
    sources = {row[0] for row in conn.execute("SELECT id FROM sources")}
    count = 0
    missing = set()

    for group in load_json(os.path.join(DATA, "correspondences.json")):
        source = group["source"]
        if source not in sources:
            raise ValueError("correspondence cites unknown source %r" % source)
        relation = group.get("relation", "corresponds")
        note = group.get("note")
        for src, targets in group["links"].items():
            if src not in known:
                missing.add(src)
                continue
            for dst in targets:
                if dst not in known:
                    missing.add(dst)
                    continue
                add_edge(conn, src, dst, relation, source, note)
                count += 1

    if missing:
        raise ValueError(
            "correspondences point at %d node(s) that do not exist: %s"
            % (len(missing), ", ".join(sorted(missing)))
        )
    return count


def _seed_paths(conn):
    """The Tree of Life paths are edges too: each joins two sephiroth and
    carries a Hebrew letter and a tarot trump."""
    spec = load_json(os.path.join(DATA, "paths.json"))
    source = spec["source"]
    known = {row[0] for row in conn.execute("SELECT id FROM nodes")}
    count = 0
    for path in spec["paths"]:
        note = "Path %d of the Tree of Life." % path["n"]
        pairs = [
            (path["letter"], path["from"]), (path["letter"], path["to"]),
            (path["tarot"], path["from"]), (path["tarot"], path["to"]),
        ]
        for src, dst in pairs:
            if src in known and dst in known:
                add_edge(conn, src, dst, "path", source, note)
                count += 1
    return count


def build(path=None, verbose=True):
    conn = db.connect(path)
    seed(conn, verbose=verbose)
    return conn
