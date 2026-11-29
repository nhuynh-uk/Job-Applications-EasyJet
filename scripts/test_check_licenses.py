#!/usr/bin/env python3
"""Unit tests for check_licenses.py. Run: python3 -m unittest discover -s scripts -v"""

import contextlib
import io
import json
import os
import tempfile
import unittest

import check_licenses as cl

POLICY = {
    "allowed": ["Apache-2.0", "MIT", "EPL-2.0", "GPL-2.0-only WITH Classpath-exception-2.0"],
    "allowedDevOnly": ["MPL-2.0"],
    "denied": ["GPL-*", "AGPL-*", "LGPL-*", "SSPL-*"],
    "aliases": {"The Apache Software License, Version 2.0": "Apache-2.0"},
    "exceptions": [],
}


def check(licenses, scope=cl.RUNTIME, policy=POLICY, name="pkg", version="1.0"):
    return cl.evaluate_component(name, version, licenses, scope, policy)


class ExpressionTests(unittest.TestCase):
    ok = staticmethod(lambda ident: ident in {"MIT", "Apache-2.0", "X WITH Y"})

    def test_single(self):
        self.assertTrue(cl.evaluate_expression("MIT", self.ok))
        self.assertFalse(cl.evaluate_expression("GPL-3.0-only", self.ok))

    def test_or_needs_one(self):
        self.assertTrue(cl.evaluate_expression("GPL-3.0-only OR MIT", self.ok))
        self.assertFalse(cl.evaluate_expression("GPL-3.0-only OR AGPL-3.0-only", self.ok))

    def test_and_needs_all(self):
        self.assertTrue(cl.evaluate_expression("MIT AND Apache-2.0", self.ok))
        self.assertFalse(cl.evaluate_expression("MIT AND GPL-3.0-only", self.ok))

    def test_parentheses_and_precedence(self):
        self.assertTrue(cl.evaluate_expression("(MIT OR GPL-3.0-only) AND Apache-2.0", self.ok))
        self.assertFalse(cl.evaluate_expression("MIT AND (GPL-3.0-only OR AGPL-3.0-only)", self.ok))
        # AND binds tighter than OR
        self.assertTrue(cl.evaluate_expression("GPL-3.0-only AND MIT OR Apache-2.0", self.ok))

    def test_with_exception_is_one_identifier(self):
        self.assertTrue(cl.evaluate_expression("X WITH Y", self.ok))
        self.assertFalse(cl.evaluate_expression("X WITH Z", self.ok))

    def test_malformed(self):
        for bad in ("", "(MIT", "MIT OR", "MIT )"):
            with self.assertRaises(ValueError, msg=bad):
                cl.evaluate_expression(bad, self.ok)


class DecisionTests(unittest.TestCase):
    def test_allowed_license_passes(self):
        self.assertEqual(check(["MIT"])[0], "ok")

    def test_alias_is_resolved(self):
        self.assertEqual(check(["The Apache Software License, Version 2.0"])[0], "ok")

    def test_multiple_entries_are_alternatives(self):
        # logback style: EPL-2.0 or LGPL-2.1 -> the allowed one is enough
        self.assertEqual(check(["EPL-2.0", "LGPL-2.1-only"])[0], "ok")

    def test_only_denied_license_fails_with_reason(self):
        status, detail = check(["GPL-3.0-only"])
        self.assertEqual(status, "violation")
        self.assertIn("denied by policy (GPL-*)", detail)

    def test_lgpl_alone_is_denied(self):
        self.assertEqual(check(["LGPL-2.1-only"])[0], "violation")

    def test_gpl_with_classpath_exception_is_allowed(self):
        self.assertEqual(check(["GPL-2.0-only WITH Classpath-exception-2.0"])[0], "ok")

    def test_unknown_license_not_on_allow_list(self):
        status, detail = check(["Some-Custom-1.0"])
        self.assertEqual(status, "violation")
        self.assertIn("not on the allow list", detail)

    def test_missing_license_fails(self):
        status, detail = check([])
        self.assertEqual((status, detail), ("violation", "no license declared"))

    def test_dev_only_license(self):
        self.assertEqual(check(["MPL-2.0"], scope=cl.DEV)[0], "ok")
        status, detail = check(["MPL-2.0"], scope=cl.RUNTIME)
        self.assertEqual(status, "violation")
        self.assertIn("only allowed for dev tooling", detail)

    def test_unparseable_expression_fails_instead_of_passing(self):
        status, detail = check(["(MIT"])
        self.assertEqual(status, "violation")
        self.assertIn("unparseable", detail)

    def test_exception_by_package_and_version(self):
        policy = dict(POLICY, exceptions=[{"package": "pkg", "version": "1.0", "reason": "legal reviewed"}])
        self.assertEqual(check(["GPL-3.0-only"], policy=policy)[0], "exception")
        self.assertEqual(check(["GPL-3.0-only"], policy=policy, version="2.0")[0], "violation")
        self.assertEqual(check(["GPL-3.0-only"], policy=policy, name="other")[0], "violation")

    def test_exception_without_version_covers_all_versions(self):
        policy = dict(POLICY, exceptions=[{"package": "pkg", "reason": "ok"}])
        self.assertEqual(check(["GPL-3.0-only"], policy=policy, version="9.9")[0], "exception")


class ReaderAndCliTests(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.addCleanup(self.dir.cleanup)

    def write(self, name, data):
        path = os.path.join(self.dir.name, name)
        with open(path, "w", encoding="utf-8") as handle:
            json.dump(data, handle)
        return path

    def run_main(self, *args):
        out, err = io.StringIO(), io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            code = cl.main(list(args))
        return code, out.getvalue(), err.getvalue()

    def bom(self, *components):
        self.counter = getattr(self, "counter", 0) + 1
        return self.write(f"bom{self.counter}.json", {"components": list(components)})

    def test_gradle_bom_reader_handles_id_name_and_expression(self):
        path = self.bom(
            {"group": "g", "name": "a", "version": "1", "licenses": [{"license": {"id": "MIT"}}]},
            {"name": "b", "version": "2", "licenses": [{"license": {"name": "Custom"}}]},
            {"name": "c", "licenses": [{"expression": "MIT OR Apache-2.0"}]},
            {"name": "d"},
        )
        rows = list(cl.read_gradle_bom(path))
        self.assertEqual([r[1] for r in rows], ["g:a", "b", "c", "d"])
        self.assertEqual([r[3] for r in rows], [["MIT"], ["Custom"], ["MIT OR Apache-2.0"], []])

    def test_npm_reader_flags_dev_and_skips_root(self):
        path = self.write("lock.json", {"packages": {
            "": {"name": "root", "license": "GPL-3.0-only"},
            "node_modules/a": {"version": "1", "license": "MIT"},
            "node_modules/x/node_modules/b": {"version": "2", "license": "MPL-2.0", "dev": True},
            "node_modules/c": {"version": "3"},
        }})
        rows = {r[1]: r for r in cl.read_npm_lock(path)}
        self.assertEqual(set(rows), {"a", "b", "c"})
        self.assertEqual(rows["a"][4], cl.RUNTIME)
        self.assertEqual(rows["b"][4], cl.DEV)
        self.assertEqual(rows["c"][3], [])

    def test_cli_exit_codes(self):
        policy = self.write("policy.json", POLICY)
        good = self.bom({"name": "a", "version": "1", "licenses": [{"license": {"id": "MIT"}}]})
        bad = self.bom({"name": "a", "version": "1", "licenses": [{"license": {"id": "AGPL-3.0-only"}}]})

        code, out, _ = self.run_main("--policy", policy, "--gradle-bom", good)
        self.assertEqual(code, 0)
        self.assertIn("0 violations", out)

        code, out, err = self.run_main("--policy", policy, "--gradle-bom", bad)
        self.assertEqual(code, 1)
        self.assertIn("VIOLATIONS", out)
        self.assertIn("a@1", out)
        self.assertIn("add it to", out)

        code, _, err = self.run_main("--policy", policy, "--gradle-bom", "/no/such/file.json")
        self.assertEqual(code, 2)
        self.assertIn("could not run", err)

        code, _, err = self.run_main("--policy", "/no/such/policy.json", "--gradle-bom", good)
        self.assertEqual(code, 2)

    def test_exception_requires_a_reason(self):
        bad_policy = self.write("p.json", dict(POLICY, exceptions=[{"package": "x"}]))
        good = self.bom({"name": "a", "licenses": [{"license": {"id": "MIT"}}]})
        code, _, err = self.run_main("--policy", bad_policy, "--gradle-bom", good)
        self.assertEqual(code, 2)
        self.assertIn("reason", err)

    def test_writes_github_step_summary(self):
        policy = self.write("policy.json", POLICY)
        good = self.bom({"name": "a", "licenses": [{"license": {"id": "MIT"}}]})
        summary = os.path.join(self.dir.name, "summary.md")
        os.environ["GITHUB_STEP_SUMMARY"] = summary
        self.addCleanup(os.environ.pop, "GITHUB_STEP_SUMMARY", None)
        self.run_main("--policy", policy, "--gradle-bom", good)
        with open(summary, encoding="utf-8") as handle:
            self.assertIn("License compliance", handle.read())

    def test_shipped_policy_is_valid_and_accepts_current_dependencies(self):
        here = os.path.dirname(os.path.abspath(__file__))
        policy = cl.load_policy(os.path.join(here, "..", ".github", "license-policy.json"))
        self.assertEqual(check(["Apache-2.0"], policy=policy)[0], "ok")
        self.assertEqual(check(["AGPL-3.0-only"], policy=policy)[0], "violation")
        self.assertEqual(check(["GPL-2.0-with-classpath-exception"], policy=policy)[0], "ok")
        self.assertEqual(check(["OFL-1.1"], policy=policy)[0], "ok")


if __name__ == "__main__":
    unittest.main()
