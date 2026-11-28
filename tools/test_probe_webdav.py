import unittest
from urllib.parse import quote

from probe_webdav import (
    canonical_origin,
    encode_folder,
    expected_slice,
    href_file_name,
    is_strong_etag,
    parse_multistatus,
    probe_prefix,
    range_problems,
    sanitize,
    status_code,
)

MULTISTATUS = b'''<?xml version="1.0" encoding="UTF-8"?>
<d:multistatus xmlns:d="DAV:">
 <d:response>
  <d:href>/probe/space%20name.mp3</d:href>
  <d:propstat><d:prop>
   <d:getcontentlength>70000</d:getcontentlength>
   <d:getetag>"abc"</d:getetag>
   <d:getlastmodified>Sat, 28 Nov 2026 10:00:00 GMT</d:getlastmodified>
  </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
 </d:response>
 <d:response>
  <d:href>/probe/secret.mp3</d:href>
  <d:propstat><d:prop/>
   <d:status>HTTP/1.1 401 Unauthorized</d:status></d:propstat>
 </d:response>
 <d:response>
  <d:href>/probe/</d:href>
  <d:propstat><d:prop>
   <d:resourcetype><d:collection/></d:resourcetype>
  </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
 </d:response>
</d:multistatus>'''

CONTENT = bytes(range(256)) * 2


class EncodeFolderTest(unittest.TestCase):
    def test_encodes_every_segment_once(self):
        self.assertEqual("/probe", encode_folder("probe"))
        self.assertEqual("/a/b", encode_folder("/a/b/"))
        self.assertEqual("/a%20b", encode_folder("a b"))
        self.assertEqual("/plus%2Bname", encode_folder("plus+name"))
        self.assertEqual("/100%25name", encode_folder("100%name"))
        self.assertEqual("/" + quote("Юникод 🎵.flac", safe=""),
                         encode_folder("Юникод 🎵.flac"))

    def test_rejects_empty_folder(self):
        with self.assertRaises(ValueError):
            encode_folder("  /  ")


class MultistatusTest(unittest.TestCase):
    def test_reads_props_and_per_entry_status(self):
        entries = parse_multistatus(MULTISTATUS)
        self.assertEqual(3, len(entries))
        self.assertEqual("70000", entries[0]["props"]["size"])
        self.assertEqual('"abc"', entries[0]["props"]["etag"])
        self.assertEqual(200, status_code(entries[0]["status"]))
        self.assertEqual(401, status_code(entries[1]["status"]))
        self.assertTrue(entries[2]["props"]["collection"])

    def test_status_code_tolerates_missing(self):
        self.assertIsNone(status_code(""))
        self.assertIsNone(status_code("garbage"))


class HrefTest(unittest.TestCase):
    def test_decodes_last_segment(self):
        self.assertEqual("space name.mp3", href_file_name("/probe/space%20name.mp3"))
        self.assertEqual("plus+name.mp3", href_file_name("/probe/plus%2Bname.mp3"))
        self.assertEqual("Юникод 🎵.flac", href_file_name(
            "https://webdav.yandex.ru/probe/" + quote("Юникод 🎵.flac", safe="")))
        self.assertEqual("", href_file_name("/probe/"))


class RangeContractTest(unittest.TestCase):
    def test_accepts_exact_partial_content(self):
        body = expected_slice(CONTENT, 10, 20)
        headers = {
            "content-range": f"bytes 10-20/{len(CONTENT)}",
            "content-length": str(len(body)),
        }
        self.assertEqual([], range_problems(206, headers, body, CONTENT, 10, 20))

    def test_rejects_full_body_and_missing_bounds(self):
        problems = range_problems(200, {}, CONTENT, CONTENT, 0, 99)
        self.assertTrue(any("expected 206" in problem for problem in problems))
        self.assertTrue(any("Content-Range" in problem for problem in problems))

    def test_rejects_wrong_length_and_bytes(self):
        headers = {"content-range": f"bytes 0-9/{len(CONTENT)}", "content-length": "11"}
        problems = range_problems(206, headers, b"\x00" * 10, CONTENT, 0, 9)
        self.assertTrue(any("Content-Length" in problem for problem in problems))
        self.assertTrue(any("range bytes differ" in problem for problem in problems))

    def test_rejects_encoded_body(self):
        body = expected_slice(CONTENT, 0, 1)
        headers = {"content-range": f"bytes 0-1/{len(CONTENT)}", "content-encoding": "gzip"}
        problems = range_problems(206, headers, body, CONTENT, 0, 1)
        self.assertTrue(any("Content-Encoding" in problem for problem in problems))


class SanitizeTest(unittest.TestCase):
    def test_hides_the_probe_folder(self):
        self.assertEqual("<probe-folder>/x.mp3", sanitize("/secret/music/x.mp3", "/secret/music"))

    def test_hides_a_decoded_href(self):
        self.assertEqual("<probe-folder>/a b.mp3",
                         sanitize("/secret/mus%20ic/a b.mp3", "/secret/mus%20ic"))


class OriginTest(unittest.TestCase):
    def test_accepts_and_normalizes_a_bare_https_origin(self):
        self.assertEqual("https://webdav.yandex.ru",
                         canonical_origin(" https://webdav.yandex.ru/ "))
        self.assertEqual("https://host.example", canonical_origin("https://host.example:443"))

    def test_rejects_credentials_path_query_fragment_and_plain_http(self):
        for origin in (
            "https://user:secret@host.example",
            "https://host.example/music",
            "https://host.example/?token=secret",
            "https://host.example/#fragment",
            "http://host.example",
            "https://host.example:8443",
        ):
            with self.assertRaises(ValueError, msg=origin):
                canonical_origin(origin)


class StrongEtagTest(unittest.TestCase):
    def test_mirrors_the_production_predicate(self):
        self.assertTrue(is_strong_etag('"abc"'))
        self.assertTrue(is_strong_etag('"' + "x" * 254 + '"'))
        for weak in (None, "", "abc", 'W/"abc"', '"a\nb"', '"' + "x" * 255 + '"'):
            self.assertFalse(is_strong_etag(weak), repr(weak))


class ProbePrefixTest(unittest.TestCase):
    def test_each_run_gets_a_distinct_prefix(self):
        first, second = probe_prefix(), probe_prefix()
        self.assertNotEqual(first, second)
        self.assertTrue(first.startswith("enotone-probe-"))


if __name__ == "__main__":
    unittest.main()
