STORY INDEX - Aircraft Turn Performance Backend
================================================
Contract source: docs/reference/contracts/api-contract.md   Assumptions: docs/ASSUMPTIONS.md

These are the planning stories the work was delivered in, one branch and pull
request per story (or small group). Status: 01-21 done; 22 and 23 (stretch goals)
not started.

Order (dependencies in brackets):
 01 Data inspection and decisions
 02 Gradle project scaffold                       [01]
 03 Load SLAs and turn events                     [02]
 04 OpenAPI/Swagger documentation                 [02]
 04B Initial Mermaid architecture/data-flow diagrams [01-04]
 05 Reconstruct turns                             [03]
 06 Performance calculations                      [05]
 07 GET /api/airports/slas                        [03-04]
 08 GET /api/airports/performance                 [04-06]
 09 GET /api/airports/{code}/performance          [04-06]
 10 Error handling and CORS                       [07-09]
 11 Frontend integration                          [07-10]
 12 Quality, security and AWS config              [02-11]
 13 README, diagrams and recording                [all]
 14 CI PR build/lint/test gate                    [02,11]
 15 CI PR security scan gate (SAST/SCA/secrets/IaC/image) [14]
 16 SBOM generation and publication               [14]
 17 License compliance scan                       [14,16]
 18 Dependabot automation                         [14]
 19 Branch protection and required checks         [14,15]
 20 Release pipeline and versioning               [14,19]
 21 Build provenance and attestation              [20]
 22 Playwright E2E smoke (stretch)                [07-11]
 23 DAST baseline (stretch)                       [22]

Working rules:
 - Test first. Do not modify the supplied data files.
 - Local runs must not need AWS (Parameter Store / Secrets Manager are deployment-only).
 - Do not commit or push until explicitly asked.
 - Record AI usage notes for the recording as you go.
