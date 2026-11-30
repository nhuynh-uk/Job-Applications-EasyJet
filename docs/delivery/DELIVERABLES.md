# Exercise Deliverables

This checklist is based on the original EasyJet email and take-home assignment PDF.

## Required deliverables

- **Repository link**
  - Share the GitHub repository containing the completed solution.
- **README**
  - Quickstart instructions.
  - System or architecture diagrams.
  - Design notes explaining what was chosen and why.
  - Improvements that would be made with more time.
- **Brief recording**
  - Demonstrate the application, or explain a consequential architectural decision,
    code structure, development process, or another aspect that demonstrates capability.

## Technical expectations

- The solution runs locally and cross-platform.
- Dependencies are installable and managed by a build system.
- Automated tests are present and passing.
- The technology choice matches the problem.
- The solution is in a working state.

## Recommended, but not separately required

- Explain responsible AI usage if it is relevant to the recording.
- Mention what was generated or reviewed with AI and what was verified independently.
- Keep design assumptions and trade-offs visible in the README or supporting docs.

## Final submission check

- [x] Backend starts from the documented quickstart (verified from a fresh clone; on a machine with only JDK 21, Gradle downloaded the Java 25 toolchain and the build passed with tests skipped).
- [x] Supplied React application works against the backend (headless-browser walk-through).
- [x] Automated backend tests pass (224) and run in CI on every pull request.
- [x] Frontend tests, lint and build pass.
- [x] API and React integration checks are complete.
- [ ] Playwright end-to-end smoke test (stretch goal, not started).
- [x] PR CI/CD workflows are configured (quality, security, licence, SBOM).
- [x] Branch protection rules are configured for required checks on `main`.
- [x] README is complete.
- [x] Architecture/data-flow diagrams are included (Mermaid source in repo).
- [x] OpenAPI specification is included under `docs/swagger/`.
- [x] Design trade-offs and future improvements are documented.
- [ ] Recording is complete and demonstrates the finished work.
- [ ] Repository link is sent.
