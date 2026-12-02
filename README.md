# Aircraft Turn Performance Backend

A Java 25 / Spring Boot 4 backend for the easyJet aircraft turn performance dashboard. It
rebuilds aircraft turns from a legacy event export and serves the three endpoints the supplied
React dashboard expects.

On the supplied data it reports 85.7% SLA compliance across 140 turns, with Amsterdam at 100.0%
and Luton at 46.4%. Every airport actually turns aircraft in about 35 minutes: Luton's figure
comes from its tighter target ([what the data shows](docs/DATA_FINDINGS.md)).

Deeper material, including decision records and test strategy: [docs/README.md](docs/README.md).

## Quickstart

**Prerequisites:**
- A JDK 17 or newer to run Gradle. The build needs Java 25; if it isn't installed, Gradle
  downloads it on the first build, which needs internet access once.
- Node.js 22.12 or newer, for the dashboard only.

**1. Start the backend** from the repository root:

```bash
./gradlew bootRun                # Windows: gradlew.bat bootRun
```

The first build downloads Gradle, Java 25 and dependencies. The service is ready when the log shows
`Started TurnPerformanceBackendApplication`. Check it with
`curl http://localhost:8080/api/airports/slas` (on Windows PowerShell, use `curl.exe`).

**2. Start the dashboard** in a second terminal:

```bash
cd frontend
npm ci
cp .env.example .env.local       # Windows: copy .env.example .env.local
```

Edit `.env.local` and set `VITE_USE_MOCK_API=false`, then run `npm run dev` and open
<http://localhost:5173>.

**Check you're on real data:** Luton should show **46.4%**. Any other figure means the dashboard
is still in demo mode.

**If a port is taken:**
- **Backend:** run `./gradlew bootRun --args="--server.port=8081"`, and set `VITE_API_BASE_URL` in
  `.env.local` to match.
- **Dashboard:** if Vite starts on 5174 instead of 5173, add `--app.cors.allowed-origins=http://localhost:5174` to the
  backend's `--args`.

These forms work the same in macOS, Linux and Windows shells. Every other setting is in
[docs/CONFIGURATION.md](docs/CONFIGURATION.md). A VS Code Dev Container is also provided
([docs/DEVELOPMENT_CONTAINER.md](docs/DEVELOPMENT_CONTAINER.md)).

## API

| Endpoint | Returns |
|---|---|
| `GET /api/airports/slas` | The five airport SLA targets |
| `GET /api/airports/performance?from=&to=` | One summary per airport with turns in the range, including daily performance |
| `GET /api/airports/{airportCode}/performance?from=&to=` | The same summary plus every turn and its four operations |

`from` and `to` are inclusive `YYYY-MM-DD` dates. A valid range with no turns returns `200` with
empty collections. Errors are [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem documents
(rules in [ADR-007](docs/architecture/decisions/ADR-007-api-input-and-error-rules.md), full
specification in [openapi.yaml](docs/swagger/openapi.yaml)).

## Testing

```bash
./gradlew build                  # Windows: gradlew.bat build
```

The expected numbers in the integration tests come from an independent script
(`scripts/analyse_turn_data.py`) that recomputes everything from the raw JSON. They are not taken
from the service's own output. A contract test fails if the real responses drift from the OpenAPI
file. More in [docs/TESTING_STRATEGY.md](docs/TESTING_STRATEGY.md), including how to run the supplied
frontend's own checks.

## Architecture

All the work on the data happens once at startup, so each request is a pure calculation over
turns already held in memory:

```mermaid
flowchart LR
    subgraph startup["At startup, once"]
        files[("turn-events.json<br/>airport-slas.md<br/>(read-only)")] --> load["Parse, collapse duplicates,<br/>validate"]
        load --> recon["Rebuild turns<br/>(in each airport's time zone)"]
        recon --> turns[("140 turns, indexed<br/>by airport and date")]
        load -- "invalid data" --> stop(["Startup fails,<br/>naming the record"])
    end
    subgraph request["Per request"]
        ui["React dashboard"] -- "GET /api/airports/..." --> api["Controller<br/>input checks, errors"]
        api --> calc["PerformanceCalculator<br/>filter range, aggregate, round"]
    end
    turns -. "read-only" .-> calc
```

Package dependencies, the startup decision flow, the turn lifecycle and a request sequence are in
[docs/architecture/architecture-diagrams.md](docs/architecture/architecture-diagrams.md). An
architecture test (ArchUnit) fails the build if a package dependency breaks those rules.

## Design notes

Each choice below has a [decision record](docs/architecture/decisions/README.md) listing the
alternatives rejected.

- **Java 25 / Spring Boot 4 (MVC).** It's on the brief's list and suits a small, synchronous read
  API. It provides validation, problem details, actuator and mature testing out of the box. The
  domain and calculations are plain Java, so the framework stays at the edges.
  *Cost:* heavier than a minimal framework for three GET endpoints.
- **In memory, not a database.** The input is two read-only files (about 1,400 events), so turns
  are rebuilt once and every request is a deterministic calculation with nothing to install.
  *Cost:* changing the data needs a restart, and each instance holds its own copy.
- **Fail fast, not skip.** Conflicting duplicates, broken lifecycles, unknown airports and bad SLA
  rows stop startup with the record named, because plausible but wrong statistics are worse than a
  visible failure.
  *Cost:* one bad record blocks the service. That's right for a static file and wrong for a
  stream, so it's the first item in the next section.
- **Idempotent on `eventId`; a turn is flight + airport + arrival date.** The file repeats 15
  events, arrives out of order and reuses flight numbers daily. Identical repeats are collapsed
  and logged; conflicting ones are rejected.
  *Cost:* a genuine re-send under a new ID is rejected rather than merged.
- **Real elapsed time, not local clock subtraction.** Timestamps have no offset, so each airport
  has a time zone and every event becomes an instant first. A turn across a clock change measures
  30 minutes, not 90, and times that never happened or happened twice are rejected, not guessed.
  *Cost:* every airport needs a configured zone.
- **Exact maths, rounded once.** The SLA comparison uses unrounded durations (a 40m01s turn shows
  `40.0` but misses a 40-minute target), and averages are rounded once, to one decimal place.
  *Cost:* outputs are decimals, which the contract allows.
- **An API key and rate limit in the app, although a gateway would own them in production.** This
  is defence in depth for a single instance that has to run with no extra infrastructure. The key is
  off by default so the supplied browser dashboard works.
  *Cost:* the limit applies per instance.

## What I'd do next

1. **Exclude and report invalid turns instead of failing** (a `fail | exclude` switch). This
   removes the largest operational risk: one bad record stopping the service. About a day.
2. **Run against a live event stream:** an idempotent consumer, in-progress turns, a dead-letter
   queue and event-time daily aggregates. This is the real production shape, and the
   [design](docs/FROM_FILE_TO_STREAM.md) is written. Weeks.
3. **Show what drives misses:** a contributor breakdown and idle time per turn as additive API
   fields. This is the most valuable product addition, and the
   [analysis](docs/DATA_FINDINGS.md#3-which-parts-of-a-turn-contribute-to-missed-targets) is
   done. One to two days.

Smaller items: structured JSON logs and tracing, a Dockerfile and image scan, a Playwright
end-to-end test, Swagger UI in development, and opt-in pagination of the airport detail's turns
(see [next API additions](docs/FROM_FILE_TO_STREAM.md#next-api-additions)).

## Use of AI

I used Claude Code as a pair programmer and stayed responsible for every decision. I set the
stories and policies, AI drafted tests and then code, and I reviewed and ran every change. The
numbers are proved against an independent script rather than trusted. Review caught AI mistakes,
including a silently skipped SLA row and a CI job that never ran the coverage gate. More, with my
view: [docs/AI_USAGE.md](docs/AI_USAGE.md).
