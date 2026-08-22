"""Fuse the data files, stylesheet and scripts into one self-contained page.

Emits two files from one source, so there is nothing to keep in sync:

  symbolism.html   a complete document, for downloading and opening offline
  artifact.html    the same content without the document wrapper, for publishing

The data is the same JSON the Python app seeds from, so the two versions of the
app can never drift apart on content.
"""

import glob
import json
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA = os.path.join(ROOT, "symbolism", "data")
SRC = os.path.join(ROOT, "symbolism", "standalone", "src")
OUT = os.path.join(ROOT, "symbolism", "standalone")


def load(path):
    with open(path, encoding="utf-8") as handle:
        return json.load(handle)


def build_data():
    nodes = []
    for path in sorted(glob.glob(os.path.join(DATA, "nodes", "*.json"))):
        nodes.extend(load(path))
    nodes.sort(key=lambda n: (n["kind"], n.get("sort", 0), n["name"]))

    known = {n["id"] for n in nodes}
    sources = load(os.path.join(DATA, "sources.json"))
    source_ids = {s["id"] for s in sources}

    # Short keys: this ships to a phone, and the edge list is the bulk of it.
    edges = []
    for group in load(os.path.join(DATA, "correspondences.json")):
        source = group["source"]
        if source not in source_ids:
            raise ValueError("unknown source %r" % source)
        relation = group.get("relation", "corresponds")
        for src, targets in group["links"].items():
            if src not in known:
                raise ValueError("edge from missing node %r" % src)
            for dst in targets:
                if dst not in known:
                    raise ValueError("edge to missing node %r" % dst)
                edges.append({"s": src, "d": dst, "r": relation, "src": source})

    paths = load(os.path.join(DATA, "paths.json"))
    for path in paths["paths"]:
        for key in ("letter", "tarot", "from", "to"):
            if path[key] not in known:
                raise ValueError("path %d points at missing node %r" % (path["n"], path[key]))
        edges.append({"s": path["letter"], "d": path["from"], "r": "path", "src": paths["source"]})
        edges.append({"s": path["letter"], "d": path["to"], "r": "path", "src": paths["source"]})
        edges.append({"s": path["tarot"], "d": path["from"], "r": "path", "src": paths["source"]})
        edges.append({"s": path["tarot"], "d": path["to"], "r": "path", "src": paths["source"]})

    slim = []
    for node in nodes:
        item = {"id": node["id"], "kind": node["kind"], "name": node["name"],
                "sort": node.get("sort", 0)}
        for key in ("glyph", "summary", "body", "tradition"):
            if node.get(key):
                item[key] = node[key]
        if node.get("data"):
            item["data"] = node["data"]
        slim.append(item)

    return {"nodes": slim, "edges": edges, "sources": sources, "paths": paths}


def main():
    payload = build_data()
    blob = json.dumps(payload, ensure_ascii=False, separators=(",", ":"))
    # The JSON sits inside a <script> block; only "</" could end it early.
    blob = blob.replace("</", "<\\/")

    with open(os.path.join(SRC, "style.css"), encoding="utf-8") as handle:
        css = handle.read()

    scripts = []
    for path in sorted(glob.glob(os.path.join(SRC, "*.js"))):
        with open(path, encoding="utf-8") as handle:
            scripts.append("/* --- %s --- */\n%s" % (os.path.basename(path), handle.read()))
    js = "\n".join(scripts)

    with open(os.path.join(SRC, "shell.html"), encoding="utf-8") as handle:
        shell = handle.read()

    body = (shell.replace("/*__CSS__*/", css)
                 .replace("/*__DATA__*/", blob)
                 .replace("/*__JS__*/", js))

    artifact = os.path.join(OUT, "artifact.html")
    with open(artifact, "w", encoding="utf-8") as handle:
        handle.write(body)

    document = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<meta name="theme-color" content="#12100e">
<meta name="description" content="A cross-referenced reference to the symbols of the mystical traditions, and to where they disagree.">
<meta name="apple-mobile-web-app-capable" content="yes">
<meta name="mobile-web-app-capable" content="yes">
<meta name="apple-mobile-web-app-title" content="Symbolism">
%s
</head>
<body>
%s
</body>
</html>
""" % (
        "\n".join(line for line in body.splitlines()
                  if line.startswith("<title") or line.startswith("<link")),
        "\n".join(line for line in body.splitlines()
                  if not (line.startswith("<title") or line.startswith("<link"))),
    )
    standalone = os.path.join(OUT, "symbolism.html")
    with open(standalone, "w", encoding="utf-8") as handle:
        handle.write(document)

    for label, path in (("artifact.html", artifact), ("symbolism.html", standalone)):
        print("  %-18s %7.1f kB" % (label, os.path.getsize(path) / 1024.0))
    print("  %d nodes, %d edges, %d sources"
          % (len(payload["nodes"]), len(payload["edges"]), len(payload["sources"])))


if __name__ == "__main__":
    main()
