# Security and quality review (Story 12)

Scope: the Spring Boot backend as built through Story 11. The frontend is the
supplied application and was not reviewed beyond running its checks.

## Findings and status

| Area | Result |
|---|---|
| Input validation | `from`/`to` must be real `YYYY-MM-DD` dates (`2026-02-30`, `2026-8-3` and `03/08/2026` are rejected); a reversed range is rejected. The airport path value is only ever used as a lookup key in an in-memory map, never in a file path, query or command. Covered by tests. |
| Error leakage | All errors are RFC 9457 problem documents, including requests rejected by the web container before Spring sees them (a custom Tomcat error valve; verified with raw-socket tests). Unexpected exceptions are logged in full server-side and returned as a generic 500 with no message, class name, path or stack trace. Framework messages that exposed Java type names were replaced. `server.error.include-*` is set to `never` as defence in depth. Covered by tests that throw an exception containing a fake secret and assert it never reaches the response. |
| Reflected input | The only client value echoed in an error is the airport code in the 404 detail. It is truncated to 16 characters and stripped of control characters. The response is `application/problem+json`, not HTML. |
| CORS | Only GET and OPTIONS; allowed origins are an explicit configurable list (default `http://localhost:5173`), never `*`. Unknown origins and other methods are refused. Error responses carry the CORS headers so the browser can read them. |
| Actuator | Only the default `/actuator/health` is exposed, without details. |
| Secrets | No credentials, tokens or keys in source or configuration. AWS configuration is documented as deployment-only (`docs/AWS_CONFIGURATION.md`). |
| Data integrity | Source files are read-only inputs and never written. Conflicting duplicate events, incomplete lifecycles and unparseable SLA rows stop startup instead of producing wrong results (ADR-001). |
| Dependencies | Runtime dependencies are the four Spring Boot 4.2.0 starters only. `swagger-parser` is test-scope. The repository's PR workflow already runs dependency review and CodeQL. An offline CVE database scan was **not** run locally. |
| Denial of service | Data is fixed at startup and queries are O(turns). Date ranges are capped at 366 days and repeated parameters are rejected. There is no rate limiting (out of scope for this exercise). |
| Authentication | None. The API is read-only over non-sensitive static data and is intended for local use; any real deployment would need authentication and TLS in front of it. |

## Coverage

`./gradlew clean build` enforces 80% line coverage. Measured coverage is 507 of 509
lines and 138 of 138 branches; the only uncovered lines are the `main` method that
starts Spring Boot.
Edge-case tests added in this story: missing range bounds, departure with a
`STARTED` event, absent event fields, SLA files with no rows, airport-code
sanitising, and every error status.

## Not done (deliberately)

- Dockerfile: optional, and adding one would switch on the repository's image-scan
  workflow. Left for the CI stories.
- Dev Container build: not run from this environment; the Gradle build is
  identical there.
