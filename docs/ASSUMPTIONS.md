# Requirements and assumptions

What the brief requires, and the assumptions made where it is silent. The decisions themselves,
with alternatives and consequences, are in the [decision records](architecture/decisions/README.md).

## Requirements (from the email, the brief and the exercise repository)

- A locally runnable, cross-platform backend for the supplied dashboard. The frontend is not
  redesigned.
- Source data is used as is and never modified.
- Three endpoints:
  - `GET /api/airports/slas`
  - `GET /api/airports/performance?from=&to=`
  - `GET /api/airports/{airportCode}/performance?from=&to=`

  Field names and enum values are case-sensitive.
- `from` and `to` are required, inclusive, local `YYYY-MM-DD` dates.
- **Turns:**
  - A turn runs from completed arrival to completed departure and is reported on the local date of
    its arrival.
  - An operation runs from `STARTED` to `COMPLETED`.
  - A turn meets its SLA when total ≤ target.
- **Aggregates:**
  - Averages are arithmetic means.
  - Compliance is met ÷ count × 100.
  - Daily performance uses the same calculations grouped by date.
- A valid range with no turns returns success with empty collections. Invalid input and unknown
  airports use conventional error codes.
- **Deliverables:** repository, short README (quickstart, diagrams, design notes, improvements),
  automated tests, and a short recording.

## Assumptions where the brief is silent

| Topic | Assumption | Where |
|---|---|---|
| Rounding | One decimal place, `HALF_UP`, applied once after exact arithmetic | ADR-006 |
| Invalid or incomplete turns | Stop startup with a precise error rather than skip silently | ADR-004 |
| Repeated `eventId` with different content | Treated as malformed, never silently resolved | ADR-002 |
| Time zones | Each airport has a configured IANA zone; durations are real elapsed time | ADR-005 |
| Days without turns | Omitted from `dailyPerformance` | ADR-006 |
| Airport code case | Case-sensitive, so `lgw` is unknown (404) | ADR-007 |
| Maximum range | 366 days per request | ADR-007 |
| Deployment | Optional AWS configuration, never needed locally | [AWS_CONFIGURATION.md](AWS_CONFIGURATION.md) |

## Source material in this repository

The exercise repository's data, brief, contracts and frontend are copied in unchanged by the
`sync-exercise-assets` workflow, so the solution is self-contained. The copied commit is recorded
in [reference/UPSTREAM_SNAPSHOT.md](reference/UPSTREAM_SNAPSHOT.md).

- **Brief and contracts:** [reference/ASSIGNMENT.md](reference/ASSIGNMENT.md) and
  [reference/contracts/](reference/contracts/).
- **Data:** `data/turn-events.json` and `data/airport-slas.md`, read-only.
- **Frontend:** `frontend/`. Dependabot does not update it; its dependencies follow upstream.
