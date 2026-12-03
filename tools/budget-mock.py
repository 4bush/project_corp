from http.server import BaseHTTPRequestHandler, HTTPServer


class BudgetMockHandler(BaseHTTPRequestHandler):
    def do_POST(self):
        if self.path != "/budget-checks":
            self.send_error(404)
            return

        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", "2")
        self.end_headers()
        self.wfile.write(b"{}")


if __name__ == "__main__":
    HTTPServer(("0.0.0.0", 9090), BudgetMockHandler).serve_forever()
