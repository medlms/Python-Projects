"""A very small web layer built on http.server.

Enough routing, escaping and form handling to serve the app, and nothing
more.  Keeping this dependency-free means the whole project runs with a
bare `python3` on any machine.
"""

import html as _html
import json
import re
import traceback
import urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


def esc(value):
    """Escape for HTML text and attribute contexts."""
    if value is None:
        return ""
    return _html.escape(str(value), quote=True)


class Response:
    def __init__(self, body, status=200, content_type="text/html; charset=utf-8", headers=None):
        self.body = body.encode("utf-8") if isinstance(body, str) else body
        self.status = status
        self.content_type = content_type
        self.headers = headers or {}


def redirect(location):
    return Response("", status=303, headers={"Location": location})


def svg(markup):
    return Response(markup, content_type="image/svg+xml; charset=utf-8")


class Request:
    def __init__(self, method, path, query, params, body):
        self.method = method
        self.path = path
        self.query = query        # dict of parsed query string
        self.params = params      # dict of path placeholders
        self.body = body          # dict of parsed form fields

    def get(self, key, default=""):
        return self.query.get(key, [default])[0]

    def form(self, key, default=""):
        return self.body.get(key, [default])[0]


class Router:
    def __init__(self):
        self.routes = []

    def route(self, pattern, methods=("GET",)):
        regex = re.compile("^" + re.sub(r"<(\w+)>", r"(?P<\1>[^/]+)", pattern) + "$")

        def decorator(fn):
            self.routes.append((regex, set(methods), fn))
            return fn

        return decorator

    def dispatch(self, method, raw_path, body_bytes):
        parsed = urllib.parse.urlparse(raw_path)
        path = urllib.parse.unquote(parsed.path)
        query = urllib.parse.parse_qs(parsed.query)
        body = urllib.parse.parse_qs(body_bytes.decode("utf-8")) if body_bytes else {}

        allowed = False
        for regex, methods, fn in self.routes:
            match = regex.match(path)
            if not match:
                continue
            if method not in methods:
                allowed = True
                continue
            params = {k: urllib.parse.unquote(v) for k, v in match.groupdict().items()}
            return fn(Request(method, path, query, params, body))

        if allowed:
            return Response("Method not allowed", status=405, content_type="text/plain")
        return None


def serve(router, not_found, host="127.0.0.1", port=8733, on_start=None):
    class Handler(BaseHTTPRequestHandler):
        server_version = "Symbolism"

        def _run(self, method):
            length = int(self.headers.get("Content-Length") or 0)
            raw = self.rfile.read(length) if length else b""
            try:
                result = router.dispatch(method, self.path, raw)
            except Exception:
                traceback.print_exc()
                result = Response(
                    "<h1>500</h1><pre>%s</pre>" % esc(traceback.format_exc()), status=500
                )
            if result is None:
                result = not_found()
            if isinstance(result, str):
                result = Response(result)

            self.send_response(result.status)
            self.send_header("Content-Type", result.content_type)
            self.send_header("Content-Length", str(len(result.body)))
            for key, value in result.headers.items():
                self.send_header(key, value)
            self.end_headers()
            if method != "HEAD":
                self.wfile.write(result.body)

        def do_GET(self):
            self._run("GET")

        def do_POST(self):
            self._run("POST")

        def log_message(self, fmt, *args):
            pass  # the console is for the app, not the access log

    httpd = ThreadingHTTPServer((host, port), Handler)
    if on_start:
        on_start(host, port)
    try:
        httpd.serve_forever()
    except KeyboardInterrupt:
        print("\nClosing the book.")
    finally:
        httpd.server_close()


def json_response(payload):
    return Response(json.dumps(payload, indent=2), content_type="application/json")
