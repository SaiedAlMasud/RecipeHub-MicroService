#!/usr/bin/env python3
"""Tiny local stub upstreams for gateway smoke tests (ports 8081-8083)."""
import json
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

SERVICES = {
    8081: "auth-service",
    8082: "recipe-service",
    8083: "interaction-service",
}

AUTH_PATH_PREFIXES = ("/api/v1/auth/", "/api/v1/users/", "/.well-known/")


def make_handler(service_name):
    class Handler(BaseHTTPRequestHandler):
        def do_GET(self):
            self._respond()

        def do_POST(self):
            self._respond()

        def do_PUT(self):
            self._respond()

        def do_PATCH(self):
            self._respond()

        def do_DELETE(self):
            self._respond()

        def _respond(self):
            if self.path.startswith("/api/v1/auth/slow"):
                time.sleep(1)

            body = json.dumps(
                {
                    "service": service_name,
                    "path": self.path,
                    "headers": {k.lower(): v for k, v in self.headers.items()},
                }
            ).encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body)))

            # Simulate upstream headers that the gateway owns and must not duplicate.
            self.send_header("X-Request-Id", "upstream-request-id")
            self.send_header("X-Content-Type-Options", "sniffed")
            self.send_header("Referrer-Policy", "unsafe-url")
            self.send_header("X-Frame-Options", "ALLOWALL")
            self.send_header("Access-Control-Allow-Origin", "http://evil.example")
            self.send_header("Vary", "Accept-Encoding")
            if self.path.startswith(AUTH_PATH_PREFIXES):
                self.send_header("Cache-Control", "no-store")

            self.end_headers()
            self.wfile.write(body)

        def log_message(self, fmt, *args):
            pass

    return Handler


def main():
    servers = []
    threads = []
    for port, service in SERVICES.items():
        server = ThreadingHTTPServer(("127.0.0.1", port), make_handler(service))
        servers.append(server)
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        threads.append(thread)
    try:
        for thread in threads:
            thread.join()
    except KeyboardInterrupt:
        for server in servers:
            server.shutdown()


if __name__ == "__main__":
    main()
