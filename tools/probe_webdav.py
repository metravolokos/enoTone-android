#!/usr/bin/env python3
"""Capability probe for a WebDAV music source (ADR-0106 phase B, research §6).

Run it only against a throwaway test folder. The probe creates four uniquely
named tiny audio files, checks listing stability, exact ``206``/``Content-Range``
Range reads, strong ETag, ``If-Range`` and ETag-change behaviour, then deletes
only the files it uploaded. The folder itself is never deleted. Names cover
space, ``+``, ``%`` and a Unicode emoji.

Credentials are read from the environment or an interactive prompt and are
never printed, logged or written to the report.

Yandex.Disk example (PowerShell):

    $env:ENOTONE_PROBE_USER = "you@yandex.ru"
    $env:ENOTONE_PROBE_PASSWORD = "<WebDAV app password>"
    python tools/probe_webdav.py --folder "/enotone-probe" --yes-test-folder

Exit code: 0 = every contract criterion passed, 1 = at least one failed.
"""
import argparse
import base64
import getpass
import http.client
import json
import os
import re
import secrets
import ssl
import sys
import unicodedata
from urllib.parse import quote, unquote, urlsplit
from xml.etree import ElementTree

DAV = "{DAV:}"

# 70 KiB so that "bytes=0-65535" and a middle slice are real ranges.
FILE_SIZE = 70_000
FILE_CONTENT = bytes((index * 37 + 11) % 256 for index in range(FILE_SIZE))

# (display name, safe suffix). Names exercise the tolerances from research §7.
PROBE_FILES = (
    "space name.mp3",
    "plus+name.mp3",
    "100%name.mp3",
    "Юникод 🎵.flac",
)


def probe_prefix():
    """A per-run prefix so a rerun can never overwrite or delete user files."""
    return f"enotone-probe-{secrets.token_hex(4)} "


def canonical_origin(origin):
    """Validate and normalize an origin; credentials, paths and queries are rejected."""
    parts = urlsplit(origin.strip())
    if parts.scheme != "https" or not parts.hostname:
        raise ValueError("an HTTPS origin is required")
    if parts.username or parts.password or parts.query or parts.fragment:
        raise ValueError("origin must not carry credentials, a query or a fragment")
    if parts.path not in ("", "/"):
        raise ValueError("origin must not carry a path")
    if parts.port not in (None, 443):
        raise ValueError("origin must use the default HTTPS port")
    return f"https://{parts.hostname}"


def is_strong_etag(value):
    """Mirror the production predicate: quoted ASCII, 2..256 chars."""
    return bool(value) and 2 <= len(value) <= 256 and value[0] == '"' and value[-1] == '"' \
        and all(32 <= ord(char) <= 126 for char in value)


def encode_folder(folder):
    """Percent-encode every segment exactly once, returning '/a/b' without a slash."""
    segments = [segment for segment in folder.strip().strip("/").split("/") if segment]
    if not segments:
        raise ValueError("a test folder is required")
    return "/" + "/".join(quote(segment, safe="") for segment in segments)


def folder_url(folder_path):
    return folder_path + "/"


def file_url(folder_path, name):
    return folder_path + "/" + quote(name, safe="")


def parse_multistatus(payload):
    """Return DAV listing entries; raises on malformed XML."""
    root = ElementTree.fromstring(payload)
    entries = []
    for response in root.findall(f"{DAV}response"):
        href = response.findtext(f"{DAV}href") or ""
        propstat = response.find(f"{DAV}propstat")
        status = ""
        props = {}
        if propstat is not None:
            status = propstat.findtext(f"{DAV}status") or ""
            prop = propstat.find(f"{DAV}prop")
            if prop is not None:
                props = {
                    "size": prop.findtext(f"{DAV}getcontentlength"),
                    "etag": prop.findtext(f"{DAV}getetag"),
                    "modified": prop.findtext(f"{DAV}getlastmodified"),
                    "collection": prop.find(f"{DAV}resourcetype/{DAV}collection") is not None,
                }
        entries.append({"href": href, "status": status, "props": props})
    return entries


def status_code(status_line):
    match = re.search(r"\b(\d{3})\b", status_line or "")
    return int(match.group(1)) if match else None


def href_file_name(href):
    """Last path segment, decoded and NFC-normalized; '' for a collection."""
    path = urlsplit(href).path if "://" in href else href
    if path.endswith("/"):
        return ""  # a collection, never a file name
    return unicodedata.normalize("NFC", unquote(path.rsplit("/", 1)[-1]))


def expected_slice(content, start, end):
    return content[start:end + 1]


def range_problems(method_status, headers, body, content, start, end):
    """Contract check for one partial read; returns human-readable problems."""
    problems = []
    expected_length = end - start + 1
    if method_status != 206:
        problems.append(f"status {method_status}, expected 206")
    expected_content_range = f"bytes {start}-{end}/{len(content)}"
    content_range = headers.get("content-range")
    if content_range != expected_content_range:
        problems.append(f"Content-Range {content_range!r}, expected {expected_content_range!r}")
    content_length = headers.get("content-length")
    if content_length is not None:
        try:
            if int(content_length) != expected_length:
                problems.append(f"Content-Length {content_length}, expected {expected_length}")
        except ValueError:
            problems.append(f"Content-Length {content_length!r} is not an integer")
    encoding = headers.get("content-encoding")
    if encoding not in (None, "", "identity"):
        problems.append(f"Content-Encoding {encoding!r}, expected identity")
    if len(body) != expected_length:
        problems.append(f"body is {len(body)} bytes, expected {expected_length}")
    elif body != expected_slice(content, start, end):
        problems.append("range bytes differ from the uploaded file")
    return problems


def sanitize(text, folder_path):
    decoded = unquote(folder_path)
    return str(text).replace(folder_path, "<probe-folder>").replace(decoded, "<probe-folder>")


class Session:
    def __init__(self, origin, user, password, timeout):
        parts = urlsplit(canonical_origin(origin))
        self._host = parts.hostname
        self._port = 443
        self._timeout = timeout
        self._context = ssl.create_default_context()
        raw = f"{user}:{password}".encode("utf-8")
        try:
            self._auth = "Basic " + base64.b64encode(raw).decode("ascii")
        finally:
            raw = b"\x00" * len(raw)

    def request(self, method, path, headers=None, body=None):
        """One request on a fresh connection; redirects are not followed (fail closed).

        Content-Length for [body] is set by http.client; a body string is never
        used, so the app contract (bytes only) is mirrored.
        """
        request_headers = {"Authorization": self._auth}
        request_headers.update(headers or {})
        connection = http.client.HTTPSConnection(
            self._host, self._port, timeout=self._timeout, context=self._context)
        try:
            connection.request(method, path, body=body, headers=request_headers)
            response = connection.getresponse()
            payload = response.read()
            response_headers = {key.lower(): value for key, value in response.getheaders()}
            return response.status, response_headers, payload
        except (OSError, http.client.HTTPException) as error:
            return None, {}, str(error).encode("utf-8")
        finally:
            connection.close()

    def close(self):
        pass  # every request owns and closes its connection


class Probe:
    def __init__(self, session, folder_path):
        self.session = session
        self.folder_path = folder_path
        self.prefix = probe_prefix()
        self.uploaded = []
        self.checks = []

    def check(self, name, problems, detail=""):
        problems_text = "; ".join(problems)
        combined = "; ".join(part for part in (detail, problems_text) if part)
        self.checks.append({"name": name, "ok": not problems, "detail": combined})
        mark = "PASS" if not problems else "FAIL"
        line = f"[{mark}] {name}"
        if self.checks[-1]["detail"]:
            line += f": {self.checks[-1]['detail']}"
        print(sanitize(line, self.folder_path))

    def snapshot_listing(self):
        status, headers, payload = self.session.request(
            "PROPFIND", folder_url(self.folder_path), {"Depth": "1", "Content-Type": "application/xml"}
        )
        if status != 207:
            return status, headers, None, f"status {status}"
        try:
            entries = parse_multistatus(payload)
        except ElementTree.ParseError as error:
            return status, headers, None, f"malformed XML: {error}"
        for entry in entries:
            code = status_code(entry["status"])
            if code is not None and code >= 400:
                return status, headers, None, f"entry {href_file_name(entry['href'])}: {entry['status']}"
        return status, headers, entries, ""

    def list_files(self, entries):
        found = {}
        for entry in entries:
            name = href_file_name(entry["href"])
            if name in found:
                found[name]["duplicate"] = True
            else:
                found[name] = entry
                found[name]["duplicate"] = False
        return found

    def run(self):
        files = {}
        for name in PROBE_FILES:
            files[self.prefix + name] = FILE_CONTENT

        # 1. Folder. It is never deleted: a server may answer 201/204 for an
        # existing collection and deleting a user folder must be impossible.
        status, _, _ = self.session.request("MKCOL", folder_url(self.folder_path))
        if status in (201, 204):
            self.check("MKCOL test folder", [])
        elif status == 405:
            self.check("MKCOL test folder", [], "already exists; files are unique to this run")
        else:
            self.check("MKCOL test folder", [f"status {status}"])
            return

        # 2. Refuse to touch anything if the unique names already exist.
        status, _, entries, detail = self.snapshot_listing()
        if entries is None:
            self.check("probe folder is safe", [f"PROPFIND: {detail}"])
            return
        collisions = sorted(
            href_file_name(entry["href"]) for entry in entries
            if href_file_name(entry["href"]).startswith(self.prefix)
        )
        if collisions:
            self.check("probe folder is safe", [f"name collision: {', '.join(collisions)}"])
            return
        self.check("probe folder is safe", [])

        # 3. Upload probe files; only successful uploads are ever deleted.
        put_problems = []
        for name in files:
            status, _, _ = self.session.request(
                "PUT", file_url(self.folder_path, name),
                {"Content-Type": "application/octet-stream"}, FILE_CONTENT,
            )
            if status in (200, 201, 204):
                self.uploaded.append(name)
            else:
                put_problems.append(f"{name}: status {status}")
        self.check("PUT probe files", put_problems)
        if put_problems:
            return

        # 3. Listing #1.
        status, _headers, entries, detail = self.snapshot_listing()
        if entries is None:
            self.check("PROPFIND Depth: 1", [], f"not usable: {detail}")
            return
        listing_problems = []
        if status != 207:
            listing_problems.append(f"status {status}")
        found = self.list_files(entries)
        for name in files:
            entry = found.get(name)
            if entry is None:
                listing_problems.append(f"missing {name}")
                continue
            if entry["duplicate"]:
                listing_problems.append(f"duplicate {name}")
            props = entry["props"]
            if props.get("size") != str(FILE_SIZE):
                listing_problems.append(f"{name}: size {props.get('size')!r}")
            if not is_strong_etag(props.get("etag")):
                listing_problems.append(f"{name}: no strong ETag {props.get('etag')!r}")
            if not props.get("modified"):
                listing_problems.append(f"{name}: no Last-Modified")
        self.check("PROPFIND Depth: 1", listing_problems,
                   f"{len(entries)} entries, {len(found)} unique names")

        first_hrefs = {name: found[name]["href"] for name in found if name in files}
        first_etags = {name: found[name]["props"].get("etag") for name in first_hrefs}

        # 4. Listing #2: raw hrefs, sizes and ETags must be stable.
        status2, _, entries2, detail2 = self.snapshot_listing()
        stable_problems = []
        if entries2 is None:
            stable_problems.append(f"second PROPFIND: {detail2}")
        else:
            found2 = self.list_files(entries2)
            for name, href in first_hrefs.items():
                entry = found2.get(name)
                if entry is None:
                    stable_problems.append(f"{name}: vanished")
                    continue
                if entry["href"] != href:
                    stable_problems.append(f"{name}: href changed")
                if entry["props"].get("etag") != first_etags[name]:
                    stable_problems.append(f"{name}: ETag changed without a write")
                if entry["props"].get("size") != str(FILE_SIZE):
                    stable_problems.append(f"{name}: size changed without a write")
        self.check("listing stability", stable_problems)

        # 5. Exact Range reads on every file.
        range_problems_all = []
        accept_ranges = set()
        for name in files:
            for start, end in ((0, 0), (1, 1), (0, 65535),
                               (FILE_SIZE // 2, FILE_SIZE // 2 + 1023),
                               (FILE_SIZE - 1, FILE_SIZE - 1)):
                status, response_headers, body = self.session.request(
                    "GET", file_url(self.folder_path, name),
                    {"Range": f"bytes={start}-{end}"},
                )
                if response_headers.get("accept-ranges"):
                    accept_ranges.add(response_headers["accept-ranges"])
                for problem in range_problems(status, response_headers, body,
                                              FILE_CONTENT, start, end):
                    range_problems_all.append(f"{name} bytes={start}-{end}: {problem}")
        detail = f"Accept-Ranges: {sorted(accept_ranges) or 'absent (not a blocker)'}"
        self.check("exact partial reads", range_problems_all, detail)

        # 6. If-Range with the current strong ETag must still give 206.
        if_range_problems = []
        for name, etag in first_etags.items():
            if not is_strong_etag(etag):
                if_range_problems.append(f"{name}: ETag cannot be sent as strong If-Range")
                continue
            status, response_headers, body = self.session.request(
                "GET", file_url(self.folder_path, name),
                {"Range": "bytes=0-99", "If-Range": etag},
            )
            for problem in range_problems(status, response_headers, body,
                                          FILE_CONTENT, 0, 99):
                if_range_problems.append(f"{name}: {problem}")
        self.check("If-Range with matching ETag", if_range_problems)

        # 7. Changed file under the old ETag must not mix bytes.
        changed_name = next(iter(first_hrefs))
        changed_content = b"\xff" + FILE_CONTENT[1:]
        status, _, _ = self.session.request(
            "PUT", file_url(self.folder_path, changed_name),
            {"Content-Type": "application/octet-stream"}, changed_content,
        )
        etag_problems = []
        if status not in (200, 201, 204):
            etag_problems.append(f"rewrite status {status}")
        else:
            _, _, entries3, detail3 = self.snapshot_listing()
            if entries3 is None:
                etag_problems.append(f"re-PROPFIND: {detail3}")
            else:
                new_entry = self.list_files(entries3).get(changed_name)
                new_etag = new_entry["props"].get("etag") if new_entry else None
                if not is_strong_etag(new_etag):
                    etag_problems.append(f"no strong ETag after rewrite: {new_etag!r}")
                elif new_etag == first_etags.get(changed_name):
                    etag_problems.append("ETag did not change after rewrite")
                status, response_headers, body = self.session.request(
                    "GET", file_url(self.folder_path, changed_name),
                    {"Range": "bytes=0-99", "If-Range": first_etags.get(changed_name) or ""},
                )
                if status != 200:
                    etag_problems.append(
                        f"stale If-Range returned {status}, expected 200 full body")
                elif body != changed_content:
                    etag_problems.append("stale If-Range returned mixed bytes")
                status, response_headers, body = self.session.request(
                    "GET", file_url(self.folder_path, changed_name),
                    {"Range": "bytes=0-99"},
                )
                for problem in range_problems(status, response_headers, body,
                                              changed_content, 0, 99):
                    etag_problems.append(f"after rewrite: {problem}")
        self.check("ETag change invalidates If-Range", etag_problems)

    def cleanup(self):
        """Delete only files this run uploaded successfully; never the folder."""
        for name in self.uploaded:
            self.session.request("DELETE", file_url(self.folder_path, name))

    def verdict(self):
        return all(check["ok"] for check in self.checks)


def build_parser():
    parser = argparse.ArgumentParser(description="WebDAV capability probe (test folder only).")
    parser.add_argument("--origin", default="https://webdav.yandex.ru",
                        help="HTTPS origin without a path (default: Yandex.Disk WebDAV)")
    parser.add_argument("--folder", required=True,
                        help="throwaway test folder, e.g. /enotone-probe")
    parser.add_argument("--user", default=os.environ.get("ENOTONE_PROBE_USER", ""),
                        help="WebDAV user (or ENOTONE_PROBE_USER)")
    parser.add_argument("--password-env", default="ENOTONE_PROBE_PASSWORD",
                        help="environment variable that holds the app password")
    parser.add_argument("--timeout", type=int, default=30)
    parser.add_argument("--json", help="write the sanitized report to this file")
    parser.add_argument("--keep", action="store_true", help="do not delete probe files")
    parser.add_argument("--yes-test-folder", action="store_true",
                        help="confirm the folder contains no personal library")
    return parser


def main(argv=None):
    args = build_parser().parse_args(argv)
    try:
        origin = canonical_origin(args.origin)
        folder_path = encode_folder(args.folder)
    except ValueError as error:
        print(f"Refusing: {error}.", file=sys.stderr)
        return 2
    if folder_path in ("/AllMusic", "/Music"):
        print("Refusing: that path looks like a real library, not a probe folder.", file=sys.stderr)
        return 2
    if not args.yes_test_folder:
        print("Refusing: pass --yes-test-folder to confirm this is a throwaway folder.",
              file=sys.stderr)
        return 2
    user = args.user.strip()
    if not user:
        print("Missing user: pass --user or set ENOTONE_PROBE_USER.", file=sys.stderr)
        return 2
    password = os.environ.get(args.password_env, "")
    if not password:
        password = getpass.getpass("WebDAV app password: ")
    if not password:
        print("Missing password.", file=sys.stderr)
        return 2

    print("WebDAV capability probe")
    print(f"Origin: {origin}")
    print("Folder: <probe-folder>")
    session = Session(origin, user, password, args.timeout)
    probe = Probe(session, folder_path)
    try:
        probe.run()
    finally:
        if not args.keep:
            probe.cleanup()
        session.close()

    passed = probe.verdict()
    print()
    if passed:
        print("VERDICT: PASS — exact 206/Content-Range, stable ETag and If-Range hold.")
    else:
        print("VERDICT: FAIL — the provider must stay experimental (research §6).")
    if args.json:
        report = {
            "origin": origin,
            "folder": "<probe-folder>",
            "verdict": "PASS" if passed else "FAIL",
            "checks": [
                {"name": check["name"], "ok": check["ok"],
                 "detail": sanitize(check["detail"], folder_path)}
                for check in probe.checks
            ],
        }
        with open(args.json, "w", encoding="utf-8") as handle:
            json.dump(report, handle, ensure_ascii=False, indent=2)
        print(f"Report: {args.json}")
    return 0 if passed else 1


if __name__ == "__main__":
    sys.exit(main())
