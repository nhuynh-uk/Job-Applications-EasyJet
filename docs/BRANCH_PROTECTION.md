# Branch Protection Policy (main)

Apply these settings in GitHub repository settings for `main`:

1. Require a pull request before merging.
2. Require at least one approval.
3. Dismiss stale approvals when new commits are pushed.
4. Require status checks to pass before merging.
5. Restrict direct pushes to `main`.

## Recommended required checks

- PR Build and Quality / Gradle wrapper validation
- PR Build and Quality / Backend build and tests (Gradle)
- PR Build and Quality / Frontend test/lint/build (Node)
- PR Security Scans / SAST (CodeQL)
- PR Security Scans / SCA (Dependency review)
- PR Security Scans / Secrets scanning (Gitleaks)
- PR Security Scans / IaC scanning (Checkov)
- PR Security Scans / Container image scanning (Trivy) *(only if Dockerfile exists)*
- SBOM Generation / Generate SBOM

## Notes

- Container image scanning is conditional and should be required only once a
  Dockerfile is part of the repository.
- If frontend code remains in a separate repository, do not require the
  frontend check in this repository.
