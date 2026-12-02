# Security and quality review (Story 12)

Scope: the Spring Boot backend as it stands on `main`, including the API hardening, observability,
optional API key and rate limiting. The frontend is the supplied application and was not reviewed
beyond running its checks.

## Findings and status

| Area | Result |
|---|---|
| Input validation | `from`/`to` must be real `YYYY-MM-DD` dates (`2026-02-30`, `2026-8-3` and `03/08/2026` are rejected); a reversed range is rejected. The airport path value is only ever used as a lookup key in an in-memory map, never in a file path, query or command. Covered by tests. |
| Error leakage | All errors are RFC 9457 problem documents, including requests rejected by the web container before Spring sees them (a custom Tomcat error valve) and errors forwarded to `/error` (a replacement error controller; Spring Boot's default JSON is no longer reachable). Verified with raw-socket tests, including `TRACE` and a direct `GET /error`. Unexpected exceptions are logged in full server-side and returned as a generic 500 with no message, class name, path or stack trace. Framework messages that exposed Java type names were replaced. `server.error.include-*` is set to `never` as defence in depth. Covered by tests that throw an exception containing a fake secret and assert it never reaches the response. |
| Reflected input | The only client value echoed in an error is the airport code in the 404 detail. It is truncated to 16 characters and stripped of control characters. The response is `application/problem+json`, not HTML. |
| CORS | Only GET and OPTIONS; allowed origins are an explicit configurable list (default `http://localhost:5173`), never `*`. Unknown origins and other methods are refused. Error responses carry the CORS headers so the browser can read them. |
| Actuator | Only `/actuator/health` and `/actuator/metrics` are exposed. `env` and `configprops` return 404 (tested). Health is open for probes; when API keys are set, the rest of the actuator needs the key too, wherever its base path is moved to (tested, including encoded and decorated spellings of the path). |
| Secrets | No credentials, tokens or keys in source or configuration. AWS configuration is documented as deployment-only (`docs/AWS_CONFIGURATION.md`). |
| Data integrity | Source files are read-only inputs and never written. Conflicting duplicate events, incomplete lifecycles, unparseable SLA rows and an events file with no events stop startup instead of producing wrong results (ADR-002, ADR-004). |
| Dependencies | Runtime dependencies are the four Spring Boot 4.2.0 starters only. `swagger-parser` is test-scope. The repository's PR workflow already runs dependency review and CodeQL. An offline CVE database scan was **not** run locally. |
| Denial of service | Data is fixed at startup and queries are O(turns). Date ranges are capped at 366 days and repeated parameters are rejected. There is a per-client rate limit on `/api/**` (300 requests a minute by default), which is per instance; limits across instances belong at a gateway. |
| Authentication | Optional shared API key (`APP_SECURITY_API_KEYS`, `X-API-Key`), compared in constant time and never logged; off by default so the supplied browser dashboard works locally. CORS preflight and `/actuator/health` stay open; the other actuator endpoints need the key. A real deployment should use OAuth2/OIDC at a gateway. |
| Rate limiting | Per-client token bucket on `/api/**` (300 requests/minute by default), returning `429` with `Retry-After`; memory and CPU for tracked clients are bounded: past the tracking limit, new addresses share one allowance and idle entries are swept at most twice a minute. It is per instance and keyed on the remote address, so behind a proxy set `server.forward-headers-strategy=native`, and for several instances enforce limits at the gateway. |
| Observability | Correlation id per request (`X-Request-Id`, unsafe incoming values replaced), one access-log line per request with control characters neutralised, request context on every unexpected-error log, and `/actuator/metrics` (no `env` or `configprops`). |

## Coverage

`./gradlew clean build` enforces 80% line coverage. In practice the only uncovered lines are the
`main` method that starts Spring Boot; exact figures are in the JaCoCo report attached to each CI run.
Edge-case tests added in this story: missing range bounds, departure with a
`STARTED` event, absent event fields, SLA files with no rows, airport-code
sanitising, and every error status.

## Not done (deliberately)

- Dockerfile: optional, and adding one would switch on the repository's image-scan
  workflow. Left for the CI stories.
- Dev Container build: not run from this environment; the Gradle build is
  identical there.
