import json
import threading
import unittest
from http.client import HTTPConnection
from socketserver import TCPServer
from unittest.mock import patch
from dashboard.server import DashboardHandler


class DashboardTest(unittest.TestCase):
    def test_status_does_not_expose_sensitive_metadata_or_cors(self):
        with TCPServer(("127.0.0.1", 0), DashboardHandler) as server:
            port = server.server_address[1]
            thread = threading.Thread(target=server.serve_forever, daemon=True)
            thread.start()
            try:
                with patch("dashboard.server.PORT", port), patch("dashboard.server.get_git_info", return_value={"commit": "a", "branch": "b"}), patch("dashboard.server.parse_logs", return_value={"phases": [{"last_issue": "secret"}], "last_log_lines": ["secret"]}), patch("dashboard.server.check_builder_running", return_value=False):
                    conn = HTTPConnection("127.0.0.1", port)
                    conn.request("GET", "/api/status", headers={"Origin": "https://evil.example"})
                    response = conn.getresponse()
                    body = json.loads(response.read())
                    self.assertEqual(200, response.status)
                    self.assertIsNone(response.getheader("Access-Control-Allow-Origin"))
                    self.assertNotIn("secret", json.dumps(body))
                    self.assertNotIn("remote", body["git"])
                    conn.close()
                    conn = HTTPConnection("127.0.0.1", port)
                    conn.request("GET", "/api/status", headers={"Host": "evil.example"})
                    response = conn.getresponse()
                    self.assertEqual(403, response.status)
                    response.read()
                    conn.close()
            finally:
                server.shutdown()
                thread.join()

if __name__ == "__main__":
    unittest.main()
