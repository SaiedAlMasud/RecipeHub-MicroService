#!/usr/bin/env python3
"""Tiny local stub upstreams for gateway smoke tests (ports 8081-8083)."""
import json
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

SERVICES = {
    8081: "auth-service",
    8082: "recipe-service",
    8083: "interaction-service",
}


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
