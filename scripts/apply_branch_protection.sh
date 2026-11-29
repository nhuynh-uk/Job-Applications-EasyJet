#!/usr/bin/env bash
# Apply the branch protection policy documented in docs/delivery/BRANCH_PROTECTION.md to main.
#
#   scripts/apply_branch_protection.sh                 # dry run: print the payload only
#   scripts/apply_branch_protection.sh --apply         # apply to the current repository
#   scripts/apply_branch_protection.sh --apply --require-review   # also require 1 approval
#   scripts/apply_branch_protection.sh --apply --enforce-admins   # bind administrators too
#
# Default (single-maintainer) policy: changes must go through a pull request whose checks
# pass, but no approving review is required. Add --require-review for team use.
#
# Requires the GitHub CLI (`gh`) authenticated as a repository admin. Nothing is
# changed unless --apply is given. Re-running is safe: the PUT replaces the rule.
set -euo pipefail

apply=false
enforce_admins=false
required_reviews=0
branch=main
for arg in "$@"; do
  case "$arg" in
    --apply) apply=true ;;
    --enforce-admins) enforce_admins=true ;;
    --require-review) required_reviews=1 ;;
    --branch=*) branch="${arg#--branch=}" ;;
    -h|--help) sed -n '2,14p' "$0"; exit 0 ;;
    *) echo "Unknown option: $arg" >&2; exit 2 ;;
  esac
done

repo="${GITHUB_REPOSITORY:-$(gh repo view --json nameWithOwner -q .nameWithOwner)}"

# These must match the job names in .github/workflows exactly (including matrix suffixes).
read -r -d '' payload <<JSON || true
{
  "required_status_checks": {
    "strict": true,
    "contexts": [
      "PR checks passed",
      "SAST (CodeQL, java-kotlin)",
      "SAST (CodeQL, javascript-typescript)",
      "SCA (Dependency review)",
      "Secrets scanning (Gitleaks)",
      "IaC scanning (Checkov)",
      "Container image scanning (Trivy)",
      "License compliance",
      "Generate SBOM"
    ]
  },
  "enforce_admins": ${enforce_admins},
  "required_pull_request_reviews": {
    "required_approving_review_count": ${required_reviews},
    "dismiss_stale_reviews": true,
    "require_code_owner_reviews": false,
    "require_last_push_approval": false
  },
  "restrictions": null,
  "required_linear_history": false,
  "allow_force_pushes": false,
  "allow_deletions": false,
  "block_creations": false,
  "required_conversation_resolution": true,
  "lock_branch": false,
  "allow_fork_syncing": true
}
JSON

echo "Repository: ${repo}   Branch: ${branch}   Required reviews: ${required_reviews}   Enforce for admins: ${enforce_admins}"
echo "${payload}"

if [[ "${apply}" != "true" ]]; then
  echo
  echo "Dry run only. Re-run with --apply to change the repository settings."
  exit 0
fi

echo "${payload}" | gh api --method PUT "repos/${repo}/branches/${branch}/protection" --input - > /dev/null
echo "Branch protection applied to ${repo}@${branch}."
