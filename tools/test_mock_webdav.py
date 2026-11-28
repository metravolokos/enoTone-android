import http.client
import threading
import unittest
from http.server import ThreadingHTTPServer

from mock_webdav import Handler

class MockWebDavTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()
        cls.thread.join()

    def call(self, method, path, headers=None):
        conn = http.client.HTTPConnection("127.0.0.1", self.server.server_port, timeout=3)
        try:
            conn.request(method, path, headers=headers or {})
            res = conn.getresponse()
            return res.status, dict(res.getheaders()), res.read()
        finally:
            conn.close()

    def test_multistatus(self):
        self.assertEqual(207, self.call("PROPFIND", "/AllMusic", {"Depth": "1"})[0])

    def test_no_infinity(self):
        self.assertEqual(403, self.call("PROPFIND", "/AllMusic", {"Depth": "infinity"})[0])

    def test_partial_range(self):
        status, headers, data = self.call("GET", "/AllMusic/test.wav", {"Range": "bytes=0-0"})
        self.assertEqual(206, status)
        self.assertEqual(b"R", data)
        self.assertEqual("bytes", headers["Accept-Ranges"])

    def test_error_codes(self):
        for code in (401, 403, 404, 429, 500, 503):
            self.assertEqual(code, self.call("PROPFIND", f"/errors/{code}")[0])

    def test_custom_root_is_served(self):
        # ADR-0106: the mock serves a user-chosen root, not only /AllMusic.
        Handler.root = "/MP3/Collection"
        try:
            status, _, body = self.call("PROPFIND", "/MP3/Collection", {"Depth": "1"})
            self.assertEqual(207, status)
            self.assertIn(b"/MP3/Collection/", body)
            self.assertEqual(404, self.call("PROPFIND", "/AllMusic", {"Depth": "1"})[0])
            range_status, headers, data = self.call(
                "GET", "/MP3/Collection/test.wav", {"Range": "bytes=0-0"})
            self.assertEqual(206, range_status)
            self.assertEqual(b"R", data)
        finally:
            Handler.root = "/AllMusic"

    def test_custom_root_with_special_characters_stays_valid_xml(self):
        # A legal folder may contain XML metacharacters; the multistatus must stay parseable.
        from xml.etree import ElementTree
        Handler.root = "/Music & Videos"
        try:
            status, _, body = self.call("PROPFIND", "/Music%20%26%20Videos", {"Depth": "1"})
            self.assertEqual(207, status)
            root = ElementTree.fromstring(body)  # raises on invalid XML
            self.assertTrue(root.tag.endswith("multistatus"))
            self.assertIn(b"&amp;", body)
        finally:
            Handler.root = "/AllMusic"

if __name__ == "__main__":
    unittest.main()
