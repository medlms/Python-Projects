# Symbolism, standalone

The whole app as one HTML file: no Python, no server, no install. Open it and
it works, including offline.

    symbolism.html    a complete document — download, open, done
    artifact.html     the same content without the document wrapper, for publishing

Both are generated. Do not edit them by hand:

    python3 tools/build_standalone.py

Sources live in `src/` — `style.css`, `shell.html`, and the numbered scripts,
which are concatenated in filename order. The data is read from
`symbolism/data/`, the same JSON the Python app seeds from, so the two versions
of the app cannot drift apart on content.

## What differs from the served app

Nothing in what it knows. The parity is checked: every gematria value, all 64
hexagram line patterns, the weekday planetary rulers, the unequal-hour lengths
and all four solstice times come out identical to the Python.

What differs is where things are kept:

- The journal is in `localStorage` rather than SQLite. It belongs to that one
  browser on that one device, survives reloads, and is erased by clearing site
  data. Nothing is sent anywhere — the page makes no network calls at all
  beyond the webfont.
- There is no password gate, because there is no server to reach.
- Google Fonts is the only external request. Blocked or offline, it falls back
  to the system serif and sans and everything still works.

## On a phone

Open it and use the browser's "Add to Home Screen". It then launches from its
own icon. This is the route that needs no terminal.
