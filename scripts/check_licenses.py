#!/usr/bin/env python3
"""Check dependency licenses against .github/license-policy.json.

Inputs (either or both):
  --gradle-bom  CycloneDX JSON from `./gradlew cyclonedxDirectBom` (runtime classpath)
  --npm-lock    frontend/package-lock.json (lockfile v2/v3; dev packages are flagged)

Exit status: 0 all licenses acceptable, 1 violations found, 2 bad input or policy.
A component passes if any one of its licenses (or one side of an OR expression)
is acceptable; an AND expression needs every part to be acceptable.
"""

import argparse
import fnmatch
import json
import os
import re
import sys
from collections import Counter

RUNTIME = "runtime"
DEV = "dev"


class PolicyError(Exception):
    pass


def load_policy(path):
    try:
        with open(path, encoding="utf-8") as handle:
            policy = json.load(handle)
    except (OSError, ValueError) as error:
        raise PolicyError(f"cannot read policy {path}: {error}") from error
    for key in ("allowed", "denied"):
        if not isinstance(policy.get(key), list):
            raise PolicyError(f"policy is missing the list '{key}'")
    policy.setdefault("allowedDevOnly", [])
    policy.setdefault("aliases", {})
    policy.setdefault("exceptions", [])
    for exception in policy["exceptions"]:
        if not exception.get("package") or not exception.get("reason"):
            raise PolicyError("every exception needs a 'package' and a 'reason'")
    return policy


# ---- SPDX expression evaluation -------------------------------------------------

_TOKEN = re.compile(r"\(|\)|[^\s()]+")


def _tokens(expression):
    return _TOKEN.findall(expression)


def _parse_or(tokens, pos, ok):
    result, pos = _parse_and(tokens, pos, ok)
    while pos < len(tokens) and tokens[pos].upper() == "OR":
        right, pos = _parse_and(tokens, pos + 1, ok)
        result = result or right
    return result, pos


def _parse_and(tokens, pos, ok):
    result, pos = _parse_atom(tokens, pos, ok)
    while pos < len(tokens) and tokens[pos].upper() == "AND":
        right, pos = _parse_atom(tokens, pos + 1, ok)
        result = result and right
    return result, pos


def _parse_atom(tokens, pos, ok):
    if pos >= len(tokens):
        raise ValueError("unexpected end of license expression")
    if tokens[pos] == "(":
        result, pos = _parse_or(tokens, pos + 1, ok)
        if pos >= len(tokens) or tokens[pos] != ")":
            raise ValueError("missing ')' in license expression")
        return result, pos + 1
    identifier = tokens[pos]
    pos += 1
    if pos + 1 < len(tokens) and tokens[pos].upper() == "WITH":
        identifier = f"{identifier} WITH {tokens[pos + 1]}"
        pos += 2
    return ok(identifier), pos


def evaluate_expression(expression, ok):
    """True if the SPDX expression is acceptable under the predicate `ok`."""
    tokens = _tokens(expression)
    if not tokens:
        raise ValueError("empty license expression")
    result, pos = _parse_or(tokens, 0, ok)
    if pos != len(tokens):
        raise ValueError(f"unexpected '{tokens[pos]}' in license expression")
    return result


# ---- policy decisions -----------------------------------------------------------


def evaluate_component(name, version, licenses, scope, policy):
    """Return (status, detail). status is 'ok', 'exception' or 'violation'."""
    for exception in policy["exceptions"]:
        if exception["package"] == name and exception.get("version") in (None, version):
            return "exception", f"allowed by exception: {exception['reason']}"

    if not licenses:
        return "violation", "no license declared"

    aliases = policy["aliases"]
    allowed = set(policy["allowed"])
    if scope == DEV:
        allowed |= set(policy["allowedDevOnly"])

    def acceptable(identifier):
        identifier = aliases.get(identifier, identifier)
        return identifier in allowed

    try:
        if any(
            evaluate_expression(aliases.get(entry, entry), acceptable) for entry in licenses
        ):
            return "ok", ", ".join(licenses)
    except ValueError as error:
        return "violation", f"unparseable license '{' / '.join(licenses)}': {error}"

    shown = " / ".join(licenses)
    denied = [
        pattern
        for entry in licenses
        for part in re.split(r"[\s()]+", aliases.get(entry, entry))
        for pattern in policy["denied"]
        if part and fnmatch.fnmatchcase(part, pattern)
    ]
    if denied:
        return "violation", f"{shown} is denied by policy ({denied[0]})"
    if scope == RUNTIME and any(
        aliases.get(entry, entry) in policy["allowedDevOnly"] for entry in licenses
    ):
        return "violation", f"{shown} is only allowed for dev tooling, not shipped code"
    return "violation", f"{shown} is not on the allow list"


# ---- readers --------------------------------------------------------------------


def read_gradle_bom(path):
    with open(path, encoding="utf-8") as handle:
        bom = json.load(handle)
    for component in bom.get("components", []):
        licenses = []
        for entry in component.get("licenses", []):
            if "expression" in entry:
                licenses.append(entry["expression"])
            else:
                detail = entry.get("license", {})
                value = detail.get("id") or detail.get("name")
                if value:
                    licenses.append(value)
        group = component.get("group")
        name = f"{group}:{component['name']}" if group else component["name"]
        yield "gradle", name, component.get("version", ""), licenses, RUNTIME


def read_npm_lock(path):
    with open(path, encoding="utf-8") as handle:
        lock = json.load(handle)
    for key, package in lock.get("packages", {}).items():
        if not key or package.get("link"):
            continue
        name = package.get("name") or key.rsplit("node_modules/", 1)[-1]
        license_value = package.get("license")
        if isinstance(license_value, dict):
            license_value = license_value.get("type")
        licenses = [license_value] if license_value else []
        scope = DEV if package.get("dev") or package.get("devOptional") else RUNTIME
        yield "npm", name, package.get("version", ""), licenses, scope


# ---- reporting ------------------------------------------------------------------


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("--policy", default=".github/license-policy.json")
    parser.add_argument("--gradle-bom")
    parser.add_argument("--npm-lock")
    args = parser.parse_args(argv)
    if not (args.gradle_bom or args.npm_lock):
        parser.error("give at least one of --gradle-bom or --npm-lock")

    try:
        policy = load_policy(args.policy)
        components = []
        if args.gradle_bom:
            components.extend(read_gradle_bom(args.gradle_bom))
        if args.npm_lock:
            components.extend(read_npm_lock(args.npm_lock))
    except (PolicyError, OSError, ValueError, KeyError) as error:
        print(f"::error::license check could not run: {error}", file=sys.stderr)
        return 2

    results = [
        (ecosystem, name, version, scope, *evaluate_component(name, version, lic, scope, policy))
        for ecosystem, name, version, lic, scope in components
    ]
    violations = [r for r in results if r[4] == "violation"]
    exceptions = [r for r in results if r[4] == "exception"]
    counts = Counter(detail for *_rest, status, detail in results if status == "ok")

    lines = [
        f"License check: {len(results)} components, "
        f"{len(violations)} violations, {len(exceptions)} exceptions",
        "",
        "Accepted licenses in use:",
    ]
    lines += [f"  {count:4d}  {license_}" for license_, count in sorted(counts.items(), key=lambda kv: (-kv[1], kv[0]))]
    if exceptions:
        lines += ["", "Exceptions applied:"]
        lines += [f"  {e[0]} {e[1]}@{e[2]}: {e[5]}" for e in exceptions]
    if violations:
        lines += ["", "VIOLATIONS:"]
        lines += [f"  [{v[0]}/{v[3]}] {v[1]}@{v[2]}: {v[5]}" for v in violations]
        lines += [
            "",
            "To resolve: replace or remove the dependency, or, if the license is acceptable, add it to",
            "'allowed' (or 'allowedDevOnly') in .github/license-policy.json, or add a justified entry",
            "to 'exceptions' for that single package. Policy changes need review.",
        ]
    report = "\n".join(lines)
    print(report)

    summary_path = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary_path:
        with open(summary_path, "a", encoding="utf-8") as summary:
            summary.write("### License compliance\n\n```\n" + report + "\n```\n")
    if violations:
        for v in violations:
            print(f"::error title=License policy violation::{v[1]}@{v[2]} - {v[5]}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
