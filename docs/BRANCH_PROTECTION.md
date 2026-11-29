# Branch Protection Policy (main)

`main` only accepts changes through reviewed pull requests whose checks pass. The policy
below is applied by [`scripts/apply_branch_protection.sh`](../scripts/apply_branch_protection.sh)
and is described alongside the workflows in [CI_CD.md](CI_CD.md).

## Rules

1. Require a pull request before merging (no direct pushes).
2. Require at least one approving review; dismiss stale approvals when new commits are pushed.
3. Require all conversations to be resolved.
4. Require the status checks below, and require the branch to be up to date before merging.
5. Block force pushes and branch deletion.

## Required status checks

These are the exact job names reported by the workflows. `scripts/test_required_checks.py`
fails the build if one stops matching a real job.

| Check | Workflow |
|---|---|
| PR checks passed (gate for: Gradle wrapper validation, Backend build and tests (Gradle), Frontend test/lint/build (Node)) | PR Build and Quality |
| SAST (CodeQL, java-kotlin) | PR Security Scans |
| SAST (CodeQL, javascript-typescript) | PR Security Scans |
| SCA (Dependency review) | PR Security Scans |
| Secrets scanning (Gitleaks) | PR Security Scans |
| IaC scanning (Checkov) | PR Security Scans |
| Container image scanning (Trivy) | PR Security Scans (passes, skipped, when there is no Dockerfile) |
| License compliance | License Compliance |
| Generate SBOM | SBOM Generation |

## Applying the policy

```bash
scripts/apply_branch_protection.sh            # dry run: prints the payload, changes nothing
scripts/apply_branch_protection.sh --apply    # apply to the current repository (needs admin)
```

Or in the GitHub UI: Settings, Branches, Add branch protection rule for `main`, and enter the
rules and check names above. A status check can only be selected after it has run at least
once, so open a PR first.

### Sole-maintainer note

GitHub does not let an author approve their own pull request. By default the script does
**not** enforce the rules on administrators, so the repository owner can still merge their own
PR once every check passes, while everyone else needs an approval. Pass `--enforce-admins` for
the stricter setup, in which case a second reviewer is required for every PR.

The repository also has a ruleset that blocks deletion and non-fast-forward updates of the
default branch and requests Copilot code review. It complements this policy and does not
conflict with it.

## Status

Applied to `main` on 2026-11-29 with `scripts/apply_branch_protection.sh --apply` (administrators
not enforced) and verified through the GitHub API. Re-run the script to change the policy; it
replaces the rule.

Because the new `PR checks passed` and `License compliance` jobs only exist once their workflows
have run, the first pull request that adds them is the one that reports them for the first time.
