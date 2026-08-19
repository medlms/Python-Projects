"""Checks for the serving layer: the password gate, HEAD, and the assets a
phone needs to install the app. Run with: python3 -m symbolism.tests.test_serving"""

import base64
import json
import os
import sys
import threading
import urllib.error
import urllib.request

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))

from symbolism import app as application
from symbolism.core import web

FAILURES = []


def check(label, condition, detail=""):
    if condition:
        print("  ok   %s" % label)
    else:
        print("  FAIL %s %s" % (label, detail))
        FAILURES.append(label)


def fetch(base, path, password=None, method="GET"):
    request = urllib.request.Request(base + path, method=method)
    if password:
        token = base64.b64encode(("user:%s" % password).encode()).decode()
        request.add_header("Authorization", "Basic " + token)
    try:
        with urllib.request.urlopen(request, timeout=10) as response:
            return response.status, response.read(), dict(response.headers)
    except urllib.error.HTTPError as error:
        return error.code, error.read(), dict(error.headers)


def serve_in_thread(port, password=None):
    from http.server import ThreadingHTTPServer
    holder = {}

    def start(host, p):
        holder["up"] = True

    thread = threading.Thread(
        target=web.serve,
        args=(application.router, application.not_found),
        kwargs={"host": "127.0.0.1", "port": port, "on_start": start, "password": password},
        daemon=True,
    )
    thread.start()
    for _ in range(200):
        if holder.get("up"):
            break
        threading.Event().wait(0.02)
    threading.Event().wait(0.2)
    return "http://127.0.0.1:%d" % port


def run():
    print("\nopen serving")
    base = serve_in_thread(8901)
    status, body, headers = fetch(base, "/")
    check("home is served", status == 200, "(%d)" % status)

    print("\nassets a phone needs to install the app")
    status, body, headers = fetch(base, "/manifest.webmanifest")
    check("manifest is served", status == 200)
    check("manifest has the right content type",
          "manifest+json" in headers.get("Content-Type", ""),
          "(%s)" % headers.get("Content-Type"))
    manifest = json.loads(body)
    check("manifest declares standalone display", manifest["display"] == "standalone")
    check("manifest has a start url", manifest["start_url"] == "/")
    check("manifest declares a maskable icon",
          any(i.get("purpose") == "maskable" for i in manifest["icons"]))
    for icon in manifest["icons"]:
        code, data, _ = fetch(base, icon["src"])
        check("icon %s exists and is a PNG" % icon["src"],
              code == 200 and data[:8] == b"\x89PNG\r\n\x1a\n", "(%d)" % code)

    status, body, headers = fetch(base, "/sw.js")
    check("service worker is served from the root", status == 200)
    check("worker may claim the whole scope",
          headers.get("Service-Worker-Allowed") == "/",
          "(%s)" % headers.get("Service-Worker-Allowed"))
    check("worker is javascript",
          "javascript" in headers.get("Content-Type", ""))

    status, body, _ = fetch(base, "/static/apple-touch-icon.png")
    check("apple touch icon exists", status == 200 and body[:8] == b"\x89PNG\r\n\x1a\n")
    status, body, _ = fetch(base, "/favicon.ico")
    check("favicon is served", status == 200)

    status, body, _ = fetch(base, "/")
    page = body.decode()
    for tag in ('rel="manifest"', 'rel="apple-touch-icon"', 'name="theme-color"',
                'apple-mobile-web-app-capable', 'serviceWorker'):
        check("page head carries %s" % tag, tag in page)

    print("\nHEAD")
    status, body, headers = fetch(base, "/", method="HEAD")
    check("HEAD on a page succeeds", status == 200, "(%d)" % status)
    check("HEAD returns no body", body == b"")
    status, _, _ = fetch(base, "/nope", method="HEAD")
    check("HEAD respects 404", status == 404, "(%d)" % status)

    print("\npassword gate")
    secret = "correct-horse-battery-staple"
    locked = serve_in_thread(8902, password=secret)
    status, _, headers = fetch(locked, "/")
    check("locked without credentials", status == 401, "(%d)" % status)
    check("sends a Basic challenge",
          "Basic" in headers.get("WWW-Authenticate", ""),
          "(%s)" % headers.get("WWW-Authenticate"))
    status, _, _ = fetch(locked, "/", password="wrong")
    check("wrong password is refused", status == 401, "(%d)" % status)
    status, _, _ = fetch(locked, "/", password=secret)
    check("right password is admitted", status == 200, "(%d)" % status)
    status, _, _ = fetch(locked, "/static/style.css")
    check("static assets are gated too", status == 401, "(%d)" % status)
    status, _, _ = fetch(locked, "/journal", password=secret)
    check("the journal opens once unlocked", status == 200, "(%d)" % status)
    status, _, _ = fetch(locked, "/", method="HEAD")
    check("HEAD is gated as well", status == 401, "(%d)" % status)

    print()
    if FAILURES:
        print("%d failure(s): %s" % (len(FAILURES), ", ".join(FAILURES)))
        return 1
    print("all checks passed")
    return 0


if __name__ == "__main__":
    sys.exit(run())
