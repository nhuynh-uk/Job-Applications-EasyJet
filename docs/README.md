# Documentation

## Reviewing this in 10 minutes

1. **Run it** (2 min): the [README quickstart](../README.md#quickstart).
2. **What the data hides** (3 min): [DATA_FINDINGS.md](DATA_FINDINGS.md). It covers the quirks, why
   every airport performs alike, and what does (and doesn't) drive missed targets.
3. **The key decisions** (3 min): the [decision records](architecture/decisions/README.md). Start with
   ADR-004 (fail fast) and ADR-005 (time zones).
4. **Where the numbers are proved** (1 min): [TESTING_STRATEGY.md](TESTING_STRATEGY.md), the
   independent oracle.
5. **Where it goes next** (1 min): [FROM_FILE_TO_STREAM.md](FROM_FILE_TO_STREAM.md).

## Design

| Document | What's in it |
|---|---|
| [architecture/architecture-diagrams.md](architecture/architecture-diagrams.md) | Context, packages, startup flow, turn lifecycle, request sequence |
| [architecture/decisions/](architecture/decisions/README.md) | Seven short ADRs |
| [DATA_FINDINGS.md](DATA_FINDINGS.md) | Data quirks, performance, contributor analysis |
| [FROM_FILE_TO_STREAM.md](FROM_FILE_TO_STREAM.md) | Live-stream design and next API additions |
| [ASSUMPTIONS.md](ASSUMPTIONS.md) | Requirements, and the assumptions where the brief is silent |
| [swagger/openapi.yaml](swagger/openapi.yaml) | API specification, checked against the real responses in tests |

## Quality

| Document | What's in it |
|---|---|
| [TESTING_STRATEGY.md](TESTING_STRATEGY.md) | Test layers, the oracle, what isn't tested yet |
| [SECURITY_REVIEW.md](SECURITY_REVIEW.md) | Findings and status: validation, errors, CORS, auth, rate limits, supply chain |
| [AI_USAGE.md](AI_USAGE.md) | How AI was used and what was verified independently |

## Running and operating

| Document | What's in it |
|---|---|
| [CONFIGURATION.md](CONFIGURATION.md) | Every setting, its environment variable and default |
| [FRONTEND_INTEGRATION.md](FRONTEND_INTEGRATION.md) | Running the supplied dashboard against the backend, and its checks |
| [DEVELOPMENT_CONTAINER.md](DEVELOPMENT_CONTAINER.md) | VS Code Dev Container |
| [AWS_CONFIGURATION.md](AWS_CONFIGURATION.md) | Deployment-only configuration mapping; nothing needed locally |

## Delivery

| Document | What's in it |
|---|---|
| [delivery/CI_CD.md](delivery/CI_CD.md) | Workflows, required checks, SBOMs, licence policy, releases, provenance |
| [delivery/BRANCH_PROTECTION.md](delivery/BRANCH_PROTECTION.md) | The policy applied to `main` |
| [delivery/stories/](delivery/stories/00-README-story-index.txt) | The plan the work was delivered in |
| [delivery/DELIVERABLES.md](delivery/DELIVERABLES.md) | Submission checklist |

## Reference (from the exercise repository, unchanged)

[reference/ASSIGNMENT.md](reference/ASSIGNMENT.md), [reference/contracts/](reference/contracts/) and
[reference/UPSTREAM_SNAPSHOT.md](reference/UPSTREAM_SNAPSHOT.md).

## Repository map

| Path | Contents |
|---|---|
| `src/main`, `src/test` | Backend and tests; packages and their allowed dependencies are in [architecture-diagrams.md](architecture/architecture-diagrams.md#2-packages-and-dependencies) |
| `data/` | Supplied event and SLA files (read-only) |
| `frontend/` | Supplied React dashboard (kept in step with the exercise repository) |
| `docs/` | This documentation |
| `scripts/` | CI tooling and the independent data analysis (`analyse_turn_data.py`) |
| `.github/workflows/` | CI: build and test, security scans, licences, SBOM, releases ([delivery/CI_CD.md](delivery/CI_CD.md)) |
