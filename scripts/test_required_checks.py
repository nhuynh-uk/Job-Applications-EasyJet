#!/usr/bin/env python3
"""Guards against drift between branch protection and the workflows.

Every required status check named in scripts/apply_branch_protection.sh must be the
name of a real workflow job, otherwise the pull request would wait forever for a check
that never reports. Run: python3 -m unittest discover -s scripts -v
"""

import glob
import os
import re
import unittest

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")


def job_names():
    """Names GitHub reports for each job, expanding a simple one-axis matrix."""
    names = set()
    for path in glob.glob(os.path.join(ROOT, ".github", "workflows", "*.yml")):
        text = open(path, encoding="utf-8").read()
        in_jobs = False
        for block in re.split(r"\n(?=  [A-Za-z0-9_-]+:\n)", text.split("\njobs:\n", 1)[1] if "\njobs:\n" in text else ""):
            match = re.search(r"^    name: (.+)$", block, re.M)
            if not match:
                continue
            name = match.group(1).strip().strip("'\"")
            matrix = re.search(r"^        (\w+): \[([^\]]+)\]", block, re.M)
            if matrix and "${{ matrix.%s }}" % matrix.group(1) in name:
                for value in (v.strip() for v in matrix.group(2).split(",")):
                    names.add(name.replace("${{ matrix.%s }}" % matrix.group(1), value))
            else:
                names.add(name)
    return names


def required_checks():
    script = open(os.path.join(ROOT, "scripts", "apply_branch_protection.sh"), encoding="utf-8").read()
    block = re.search(r'"contexts": \[(.*?)\]', script, re.S).group(1)
    return re.findall(r'"([^"]+)"', block)


class RequiredChecksTests(unittest.TestCase):
    def test_every_required_check_is_a_real_job(self):
        jobs = job_names()
        missing = [check for check in required_checks() if check not in jobs]
        self.assertEqual(missing, [], f"required checks with no matching job; jobs are: {sorted(jobs)}")

    def test_there_are_required_checks_for_build_security_license_and_sbom(self):
        checks = " ".join(required_checks())
        for keyword in ("PR checks passed", "CodeQL", "Dependency review", "Gitleaks", "License", "SBOM"):
            self.assertIn(keyword, checks)

    def test_job_name_parser_finds_expected_jobs(self):
        jobs = job_names()
        self.assertIn("SAST (CodeQL, java-kotlin)", jobs)
        self.assertIn("PR checks passed", jobs)


if __name__ == "__main__":
    unittest.main()
