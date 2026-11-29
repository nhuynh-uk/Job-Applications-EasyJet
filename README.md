# Aircraft Turn Performance Backend

A Java 25 / Spring Boot 4 backend for the easyJet aircraft turn performance dashboard.
It reads a static event log and airport SLA table, reconstructs every aircraft turn,
and serves the three endpoints the supplied React dashboard expects.

For the 140 turns in the supplied data it reports, for example, 85.7% SLA compliance
network-wide, with Amsterdam at 100.0% and Luton at 46.4%. Every airport actually turns
aircraft in about 35 minutes; Luton's figure comes from its tighter target
([what the data shows](docs/DATA_FINDINGS.md)).

**Reviewing this?** Start with the [10-minute guide](docs/README.md#reviewing-this-in-10-minutes).

- [Quickstart](#quickstart) - [Configuration](#configuration) - [API](#api) - [Testing](#testing)
- [Architecture](#architecture) - [Design notes](#design-notes) - [Limitations and next steps](#limitations-and-next-steps)
- [Use of AI](#use-of-ai) - [Repository map](#repository-map)

## Quickstart

### Prerequisites

| Tool | Version | Notes |
|---|---|---|
| JDK | 17 or newer | Any JDK that can run Gradle. The build needs Java 25; if it is not installed, Gradle downloads it automatically on the first build (needs internet access once). |
| Node.js | 22+ | Only for the supplied frontend. |

The Gradle wrapper (`./gradlew`, or `gradlew.bat` on Windows) downloads Gradle itself.

### Run the backend

```bash
./gradlew bootRun
```

The API is now on <http://localhost:8080>. Try it:

```bash
curl http://localhost:8080/api/airports/slas
curl "http://localhost:8080/api/airports/performance?from=2026-08-03&to=2026-08-09"
curl "http://localhost:8080/api/airports/LGW/performance?from=2026-08-03&to=2026-08-09"
```

Run it from the repository root: the data files are read from `data/` relative to the working
directory (override with `APP_DATA_EVENTS_PATH` and `APP_DATA_SLAS_PATH`). If port 8080 is busy:
`SERVER_PORT=8081 ./gradlew bootRun`, and point `VITE_API_BASE_URL` below at the same port.

### Run the dashboard against it

In a second terminal:

```bash
cd frontend
npm ci
printf 'VITE_USE_MOCK_API=false\nVITE_API_BASE_URL=http://localhost:8080\n' > .env.local
npm run dev
```

Open <http://localhost:5173>. `frontend/.env.local` is git-ignored. The backend only accepts browser
requests from `http://localhost:5173`; if Vite starts on another port (it moves to 5174 when 5173 is
busy), restart the backend with `APP_CORS_ALLOWED_ORIGINS=http://localhost:5174`. More detail, including
how to run the frontend checks, is in [docs/FRONTEND_INTEGRATION.md](docs/FRONTEND_INTEGRATION.md).

### Dev Container (VS Code)

Install Docker and the Dev Containers extension, open the repository, and choose
**Dev Containers: Reopen in Container**. It provides JDK 25, Gradle and Node 22 with ports
8080 and 5173 forwarded; then follow the steps above. See
[docs/DEVELOPMENT_CONTAINER.md](docs/DEVELOPMENT_CONTAINER.md).

## Configuration

Everything has a local default and an environment-variable override. No AWS account or
credentials are needed ([deployment notes](docs/AWS_CONFIGURATION.md)).

| Setting | Environment variable | Default |
|---|---|---|
| Events file | `APP_DATA_EVENTS_PATH` | `data/turn-events.json` |
| SLA file | `APP_DATA_SLAS_PATH` | `data/airport-slas.md` |
| Allowed CORS origins (comma-separated) | `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:5173` |
| Port | `SERVER_PORT` | `8080` |
| Longest date range per request (days) | `APP_API_MAX_RANGE_DAYS` | `366` |
| Accepted `X-API-Key` values (comma-separated; empty disables the check) | `APP_SECURITY_API_KEYS` | empty |
| Per-client rate limit on `/api/**` (requests/minute) | `APP_RATE_LIMIT_REQUESTS_PER_MINUTE` | `300` |
| Rate limiting on or off | `APP_RATE_LIMIT_ENABLED` | `true` |
| Airport time zones | `app.airports.time-zones[CODE]` in `application.properties` | London for LGW, LTN, MAN, BRS; Amsterdam for AMS |

## API

Full specification: [docs/swagger/openapi.yaml](docs/swagger/openapi.yaml) (import it into
Swagger Editor or Postman).

| Endpoint | Returns |
|---|---|
| `GET /api/airports/slas` | The five airport SLA targets. |
| `GET /api/airports/performance?from=&to=` | One summary per airport with turns in the range: turn count, average turn time, SLA counts and compliance, daily performance. |
| `GET /api/airports/{airportCode}/performance?from=&to=` | The same summary plus every turn with its four operations. |

`from` and `to` are required, inclusive `YYYY-MM-DD` dates, given once each and at most 366 days apart. Errors are
[RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem documents: `400` for a missing,
malformed or reversed range, `404` for an unknown airport (codes are case-sensitive, so
`lgw` is unknown), `429` with `Retry-After` when a client exceeds the rate limit, and `401` when API
keys are configured and none is sent. Every problem includes `instance` and a `requestId` that matches
the `X-Request-Id` response header and the logs. A valid range with no turns returns `200` with empty
collections.

## Testing

```bash
./gradlew clean build     # compile, 223 tests, 80% coverage gate, wildcard-import check
cd frontend && npm test && npm run lint && npm run build     # without a .env.local file
```

| Layer | What it proves |
|---|---|
| Unit tests | Event parsing, duplicate handling, lifecycle reconstruction, duration and SLA maths, rounding and boundary cases. |
| Contract tests | JSON field names and types match the supplied API contract; the OpenAPI file matches the real responses (a field renamed in either place fails the build). |
| Integration tests | The real application and the real data files, with expected values computed independently in a separate script (for example LGW: 28 turns, 27 meeting SLA, 34.8 min average). Errors, CORS preflight and no-leak behaviour are covered too. |
| Browser check | The supplied dashboard was driven through every airport and several date ranges against the running backend, with no failed API calls. |

Coverage is 695 of 697 lines and 232 of 238 branches; only the `main` method is fully uncovered.

## Architecture

```mermaid
flowchart LR
    user([Operations user])
    subgraph client["Supplied React app (unchanged)"]
        ui["Dashboard UI<br/>Vite dev server :5173"]
    end
    subgraph backend["Spring Boot backend :8080"]
        api["REST API<br/>/api/airports/..."]
    end
    files[("Read-only static files<br/>data/turn-events.json<br/>data/airport-slas.md")]

    user --> ui
    ui -- "HTTP JSON, CORS-restricted" --> api
    files -- "read once at startup" --> backend
```

Inside the backend, data is loaded and validated once at startup and every request is
then a pure in-memory calculation:

```mermaid
flowchart LR
    files[("JSON events<br/>Markdown SLAs")] --> loader["loader<br/>parse, dedupe, validate"]
    loader --> recon["TurnReconstructor<br/>events to turns"]
    recon --> turns[("140 turns in memory")]
    turns --> calc["PerformanceCalculator<br/>pure functions"]
    calc --> controller["AirportController<br/>JSON + problem errors"]
    controller --> react["React dashboard"]
```

More diagrams (package dependencies, startup flow, the accepted turn lifecycle and a request
sequence) are in [docs/architecture/architecture-diagrams.md](docs/architecture/architecture-diagrams.md).

## Design notes

The decisions that matter. Each has a short
[decision record](docs/architecture/decisions/README.md) with the alternatives rejected:

- **Static, in-memory, no database.** The input is two read-only files, so turns are
  reconstructed once at startup. Requests are then cheap, deterministic calculations, and
  there is nothing to install or migrate.
- **Fail fast on bad data.** Conflicting duplicate event IDs, incomplete or inconsistent
  lifecycles, unknown airports and unparseable SLA rows stop startup with an error that names
  the record. Silently skipping data would produce plausible but wrong statistics.
- **Duplicates are handled, not hidden.** The supplied file contains 15 identical repeated
  records (1,415 raw, 1,400 unique). They are collapsed in memory, and logged as a warning,
  without touching the source file.
- **A turn is identified by flight + airport + arrival date.** Flight numbers are reused every
  day, and events arrive out of order, so events are sorted per flight and split at each
  completed departure. A turn is reported on its arrival date, even if it ends after midnight.
- **Daylight-saving safe.** Timestamps carry no offset, so each airport has a configured time zone and every
  event is resolved to a real moment in time before any arithmetic. A turn spanning a clock change is measured
  correctly (30 minutes, not 90), a time that never happened or happened twice is rejected rather than guessed,
  and a source that supplies an offset is honoured. The August data never crosses a change, but the service
  does not depend on that.
- **Exact maths, rounded last.** SLA comparison and averages use exact seconds, and published
  values are rounded once to one decimal place (HALF_UP). A 40m01s turn shows `40.0` but
  correctly misses a 40-minute target, and five turns in the data land exactly on their target
  and count as met.
- **Thin, layered code.** `domain` records depend on nothing; `loader`, `service` and `api` each
  have one job. All three endpoints share one tested calculator.
- **Errors as problem documents.** Every failure, including unexpected ones, is an RFC 9457 body.
  Unexpected exceptions are logged in full and returned generically, so no internals leak.
- **Operable.** Every request gets a correlation id (`X-Request-Id`, reused from a gateway when safe)
  that appears in an access-log line, in every log line for that request and in error bodies.
  `/actuator/metrics` exposes request metrics plus data-quality gauges such as the number of
  collapsed duplicate events. In a deployment, serve actuator on a separate internal port.
- **Contract kept honest.** The OpenAPI file is checked against the real responses in tests.

Assumptions are listed in [docs/ASSUMPTIONS.md](docs/ASSUMPTIONS.md), and the security review
in [docs/SECURITY_REVIEW.md](docs/SECURITY_REVIEW.md).

## Limitations and next steps

Deliberate limits for a take-home:

- Data is loaded once at startup; changing the files needs a restart.
- Authentication is an optional shared API key (off by default so the browser dashboard works
  locally) and rate limiting is per instance. A real deployment would put OAuth2/OIDC, TLS and
  distributed rate limiting at a gateway in front of the service.
- `dailyPerformance` lists only dates that have turns, rather than zero-filled days.
- Overlap/gap clock times without an offset are rejected at startup rather than resolved by guessing.

With more time I would:

- **Quarantine instead of failing** on bad events (streaming ingestion), with a dead-letter
  report, so one bad record cannot stop the service.
- **Persist and reload** events (a database or object store) and recompute incrementally.
- **Run against a live stream:** idempotent consumer, in-progress turns, dead-letter queue and
  materialised daily aggregates ([design](docs/FROM_FILE_TO_STREAM.md)).
- **Show what drives misses:** a contributor breakdown and idle time per turn, as additive API fields
  ([analysis](docs/DATA_FINDINGS.md#3-which-parts-of-a-turn-contribute-to-missed-targets)).
- **Deepen observability:** structured JSON logs and distributed tracing.
- **Harden delivery:** a Dockerfile and image scan, a Playwright end-to-end smoke test and a
  DAST baseline (stories 22 and 23 in `docs/delivery/stories`).
- **Serve Swagger UI** in development and publish the OpenAPI file from CI.
- **Paginate turns** for large ranges, and support time-zone aware reporting if airports in
  different zones need a shared definition of "a day".

## Use of AI

I used Claude Code with a small set of community agents and skills as a pair programmer, and
stayed responsible for every decision and line: I set the stories and policies, AI drafted tests
first and then code, and I reviewed and ran every change. The numbers are proved against an
independent script, not the generated code, and review caught several AI mistakes (a silently
skipped SLA row, leaked type names in errors, a CI job that skipped the coverage gate). Details and
my view: [docs/AI_USAGE.md](docs/AI_USAGE.md).

## Repository map

| Path | Contents |
|---|---|
| `src/main`, `src/test` | Backend and tests |
| `data/` | Supplied event and SLA files (read-only) |
| `frontend/` | Supplied React dashboard (unchanged) |
| `docs/` | Documentation, with a [reading guide](docs/README.md) |
| `docs/architecture/` | Diagrams and decision records |
| `docs/swagger/openapi.yaml` | API specification |
| `docs/delivery/` | CI/CD, branch protection, the delivery stories |
| `docs/reference/` | Assignment brief and API/event contracts (unchanged) |
| `scripts/` | CI tooling and the independent data analysis (`analyse_turn_data.py`) |
| `.github/workflows/` | CI: build and test, security scans, licences, SBOM, releases ([docs/delivery/CI_CD.md](docs/delivery/CI_CD.md)) |
