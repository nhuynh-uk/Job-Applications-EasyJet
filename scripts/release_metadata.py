#!/usr/bin/env python3
"""Write SHA256SUMS and release-metadata.json for the files in a release directory.

Usage: release_metadata.py --dir dist --version 1.2.3
Run metadata comes from the standard GitHub Actions environment (GITHUB_SHA, GITHUB_REF,
GITHUB_RUN_ID, ...); outside Actions those fields are recorded as null. SHA256SUMS uses
the `sha256sum -c` format so a downloaded release can be checked offline.
"""

import argparse
import hashlib
import json
import os
import re
import sys
from datetime import datetime, timezone

SEMVER = re.compile(r"^\d+\.\d+\.\d+(-[0-9A-Za-z.-]+)?(\+[0-9A-Za-z.-]+)?$")
GENERATED = {"SHA256SUMS", "release-metadata.json"}


def sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def artifact_files(directory):
    return sorted(
        name
        for name in os.listdir(directory)
        if name not in GENERATED and os.path.isfile(os.path.join(directory, name))
    )


def build_metadata(directory, version, environ):
    server, repo, run = environ.get("GITHUB_SERVER_URL"), environ.get("GITHUB_REPOSITORY"), environ.get("GITHUB_RUN_ID")
    return {
        "version": version,
        "prerelease": "-" in version,
        "repository": repo,
        "ref": environ.get("GITHUB_REF"),
        "commit": environ.get("GITHUB_SHA"),
        "workflow": environ.get("GITHUB_WORKFLOW"),
        "runId": run,
        "runUrl": f"{server}/{repo}/actions/runs/{run}" if server and repo and run else None,
        "builtAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "artifacts": [
            {
                "name": name,
                "bytes": os.path.getsize(os.path.join(directory, name)),
                "sha256": sha256(os.path.join(directory, name)),
            }
            for name in artifact_files(directory)
        ],
    }


def main(argv=None, environ=None):
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("--dir", required=True)
    parser.add_argument("--version", required=True)
    args = parser.parse_args(argv)
    environ = os.environ if environ is None else environ

    if not SEMVER.match(args.version):
        print(f"::error::'{args.version}' is not a semantic version (x.y.z[-prerelease])", file=sys.stderr)
        return 2
    if not os.path.isdir(args.dir) or not artifact_files(args.dir):
        print(f"::error::no release artifacts found in {args.dir}", file=sys.stderr)
        return 2

    metadata = build_metadata(args.dir, args.version, environ)
    with open(os.path.join(args.dir, "SHA256SUMS"), "w", encoding="utf-8") as sums:
        for artifact in metadata["artifacts"]:
            sums.write(f"{artifact['sha256']}  {artifact['name']}\n")
    with open(os.path.join(args.dir, "release-metadata.json"), "w", encoding="utf-8") as out:
        json.dump(metadata, out, indent=2)
        out.write("\n")
    print(f"Release {args.version}: {len(metadata['artifacts'])} artifacts hashed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
