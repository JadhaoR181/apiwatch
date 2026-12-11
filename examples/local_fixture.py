"""Optional deterministic test target; run with Python 3, stop with Ctrl+C."""
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import time
from pathlib import Path
DRIFT_FLAG = Path(__file__).resolve().with_name("fixture-drift.flag")
WEBHOOK_FAIL_FLAG = Path(__file__).resolve().with_name("fixture-webhook-fail.flag")
DOWN_FLAG = Path(__file__).resolve().with_name("fixture-down.flag")

class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        if self.path != '/webhook':
            self.send_error(404); return
        n = int(self.headers.get('Content-Length', '0'))
        if n < 0 or n > 16384:
            self.send_error(413); return
        payload = self.rfile.read(n)
        if WEBHOOK_FAIL_FLAG.exists():
            self.send_response(503); self.end_headers(); return
        print('WEBHOOK RECEIVED:', payload.decode('utf-8', errors='replace'), flush=True)
        self.send_response(204); self.end_headers()
    def do_HEAD(self):
        self.respond(False)
    def do_GET(self):
        self.respond(True)
    def respond(self, send_body):
        path = self.path.split('?', 1)[0]
        status = 200 if path in ('/health', '/ready', '/slow-body', '/large') else 503 if path == '/failure' else 404
        body = b'{"status":"UP","data":{"ready":true}}' if path in ('/health', '/ready') else b'x' * 262145 if path == '/large' else b'ab' if path == '/slow-body' else b'{}'
        if path == '/private':
            status = 200 if self.headers.get('Authorization') == 'Bearer apiwatch-demo-token' else 401
            body = b'{"status":"UP"}' if status == 200 else b'{"status":"UNAUTHORIZED"}'
        if path == '/flaky':
            status = 503 if DOWN_FLAG.exists() else 200
            body = b'{"status":"DOWN"}' if status == 503 else b'{"status":"UP"}'
        if path == '/drift':
            status = 200
            body = b'{"id":"1","status":"UP"}' if DRIFT_FLAG.exists() else b'{"id":1,"status":"UP"}'
        self.send_response(status)
        self.send_header('Content-Type', 'application/json' if path != '/large' and path != '/slow-body' else 'application/octet-stream')
        self.send_header('Content-Length', str(len(body)))
        self.end_headers()
        if send_body:
            try:
                if path == '/slow-body':
                    self.wfile.write(body[:1]); self.wfile.flush(); time.sleep(3); self.wfile.write(body[1:])
                else:
                    self.wfile.write(body)
            except (BrokenPipeError, ConnectionResetError):
                pass

if __name__ == '__main__':
    with ThreadingHTTPServer(('127.0.0.1', 8765), Handler) as server:
        print('APIWatch fixture at http://127.0.0.1:8765/health', flush=True)
        try: server.serve_forever()
        except KeyboardInterrupt: pass
