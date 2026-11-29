#!/usr/bin/env python3
"""Unit tests for release_metadata.py. Run: python3 -m unittest discover -s scripts -v"""

import contextlib
import hashlib
import io
import json
import os
import subprocess
import tempfile
import unittest

import release_metadata as rm

ENV = {
    "GITHUB_SERVER_URL": "https://github.com",
    "GITHUB_REPOSITORY": "owner/repo",
    "GITHUB_RUN_ID": "42",
    "GITHUB_SHA": "abc123",
    "GITHUB_REF": "refs/tags/v1.2.3",
    "GITHUB_WORKFLOW": "Release and Provenance",
}


class ReleaseMetadataTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.dir = self.tmp.name
        self.write("app-1.2.3.jar", b"jar-bytes")
        self.write("sbom.cdx.json", b"{}")

    def write(self, name, data):
        with open(os.path.join(self.dir, name), "wb") as handle:
            handle.write(data)

    def run_main(self, *args, environ=ENV):
        err = io.StringIO()
        with contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(err):
            code = rm.main(["--dir", self.dir, *args], environ)
        return code, err.getvalue()

    def test_writes_metadata_with_hashes_and_run_details(self):
        code, _ = self.run_main("--version", "1.2.3")
        self.assertEqual(code, 0)
        with open(os.path.join(self.dir, "release-metadata.json"), encoding="utf-8") as handle:
            meta = json.load(handle)
        self.assertEqual(meta["version"], "1.2.3")
        self.assertFalse(meta["prerelease"])
        self.assertEqual(meta["commit"], "abc123")
        self.assertEqual(meta["runUrl"], "https://github.com/owner/repo/actions/runs/42")
        by_name = {a["name"]: a for a in meta["artifacts"]}
        self.assertEqual(set(by_name), {"app-1.2.3.jar", "sbom.cdx.json"})
        self.assertEqual(by_name["app-1.2.3.jar"]["sha256"], hashlib.sha256(b"jar-bytes").hexdigest())
        self.assertEqual(by_name["app-1.2.3.jar"]["bytes"], len(b"jar-bytes"))

    def test_sha256sums_verifies_with_sha256sum_format(self):
        self.run_main("--version", "1.2.3")
        with open(os.path.join(self.dir, "SHA256SUMS"), encoding="utf-8") as handle:
            lines = handle.read().splitlines()
        expected = hashlib.sha256(b"jar-bytes").hexdigest()
        self.assertIn(f"{expected}  app-1.2.3.jar", lines)
        self.assertEqual(len(lines), 2)
        for tool in (["shasum", "-a", "256", "-c", "SHA256SUMS"], ["sha256sum", "-c", "SHA256SUMS"]):
            try:
                result = subprocess.run(tool, cwd=self.dir, capture_output=True, text=True, check=False)
            except FileNotFoundError:
                continue
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            break

    def test_generated_files_are_not_hashed_into_themselves_on_rerun(self):
        self.run_main("--version", "1.2.3")
        self.run_main("--version", "1.2.3")
        with open(os.path.join(self.dir, "release-metadata.json"), encoding="utf-8") as handle:
            names = [a["name"] for a in json.load(handle)["artifacts"]]
        self.assertEqual(names, ["app-1.2.3.jar", "sbom.cdx.json"])

    def test_prerelease_is_detected(self):
        self.run_main("--version", "1.2.3-rc.1")
        with open(os.path.join(self.dir, "release-metadata.json"), encoding="utf-8") as handle:
            self.assertTrue(json.load(handle)["prerelease"])

    def test_rejects_non_semver_version(self):
        for bad in ("v1.2.3", "1.2", "latest", "1.2.3 beta"):
            code, err = self.run_main("--version", bad)
            self.assertEqual(code, 2, bad)
            self.assertIn("not a semantic version", err)

    def test_rejects_empty_or_missing_directory(self):
        os.remove(os.path.join(self.dir, "app-1.2.3.jar"))
        os.remove(os.path.join(self.dir, "sbom.cdx.json"))
        code, err = self.run_main("--version", "1.2.3")
        self.assertEqual(code, 2)
        self.assertIn("no release artifacts", err)

    def test_outside_actions_run_fields_are_null(self):
        self.run_main("--version", "1.2.3", environ={})
        with open(os.path.join(self.dir, "release-metadata.json"), encoding="utf-8") as handle:
            meta = json.load(handle)
        self.assertIsNone(meta["commit"])
        self.assertIsNone(meta["runUrl"])


if __name__ == "__main__":
    unittest.main()
