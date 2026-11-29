# Project Assumptions and Decisions

This document records the requirements and working assumptions gathered so far for the EasyJet aircraft turn performance exercise. Items marked **Requirement** come from the supplied email, assignment, or repository. Items marked **Working assumption** are implementation choices and can be revisited before implementation.

## Confirmed Requirements

- **Requirement:** Build a locally runnable, cross-platform backend for the supplied aircraft-turn dashboard.
- **Requirement:** Use the provided event JSON and airport SLA Markdown as read-only source data.
- **Requirement:** Integrate with the supplied React application; do not redesign or extend its UI.
- **Requirement:** Implement:
  - `GET /api/airports/slas`
  - `GET /api/airports/performance?from=YYYY-MM-DD&to=YYYY-MM-DD`
  - `GET /api/airports/{airportCode}/performance?from=YYYY-MM-DD&to=YYYY-MM-DD`
- **Requirement:** Performance date ranges are inclusive local calendar dates. `from` and `to` are required for performance endpoints.
- **Requirement:** A turn's reporting date is the local date of its completed `aircraftArrival` event.
- **Requirement:** Turn duration is elapsed time from completed arrival to completed departure. Operation duration is elapsed time between its `STARTED` and `COMPLETED` events.
- **Requirement:** A turn meets SLA when its duration is less than or equal to the airport target.
- **Requirement:** Averages are arithmetic means; compliance is the percentage of turns meeting SLA. Daily performance uses the same calculations grouped by arrival date.
- **Requirement:** A valid date range with no turns returns a successful response with empty collections and zero counts.
- **Requirement:** Invalid input and unknown airports should use conventional HTTP error status codes; the frontend treats non-2xx responses as failures.
- **Requirement:** Automated backend tests, frontend quality checks, quickstart and architecture/design documentation, and a short recording are expected deliverables.

## Technology and Architecture

- **Working decision:** Java 25, Spring Boot 4, Gradle 9, JUnit/Spring testing/Mockito, and JaCoCo with an 80% line-coverage gate.
- **Working decision:** Use the Gradle `idea` plugin for IntelliJ IDEA metadata.
- **Working assumption:** Keep the implementation as a proportionate modular Spring application. Separate source loading, lifecycle reconstruction, performance calculation, and HTTP/API concerns.
- **Working assumption:** Keep calculations testable outside controllers.
- **Working assumption:** Avoid a database, queues, caching, and distributed deployment for this static-data take-home unless a demonstrated need arises.
- **Working decision:** Timestamps are airport-local ISO date-times. Each airport has a configured IANA time zone and durations are computed between real moments in time, so daylight-saving changes cannot distort them (ADR-001). An explicit offset in a source timestamp is honoured.
- **Working assumption:** Treat the supplied source repository as a separate input repository. Do not copy its contents wholesale into the solution repository; use its `data/` files without modifying them.

## Data and Error-Handling Decisions

- **Working assumption:** Identify a turn using flight number, airport code, and the local arrival date because flight numbers are reused on later dates.
- **Working assumption:** If the same event ID appears more than once with identical content, treat it as one event. Conflicting records with the same ID should be treated as malformed input, not silently selected.
- **Decision:** Do not calculate a performance result for an incomplete or invalid lifecycle. Fail application startup with a specific validation error rather than silently omitting bad records.
- **Decision:** Identical repeated records with the same `eventId` are deduplicated. Conflicting records sharing an `eventId` fail startup.
- **Decision:** Compare unrounded elapsed duration with the SLA target; expose durations, averages and percentages rounded to one decimal place using `HALF_UP`.
- **Decision:** Return `400` for malformed or reversed date ranges and `404` for an unknown airport code.
- **Decision:** Configure the event and SLA file paths through Spring properties (`app.data.events-path` and `app.data.slas-path`) with local defaults and environment/property overrides.

See [`architecture/ADR-001-data-validation-and-calculation-policy.md`](architecture/ADR-001-data-validation-and-calculation-policy.md) for the rationale and observed source-data counts.

## AWS Configuration Assumption

- **Working assumption (deployment only):** The application may be deployed in AWS and use AWS Systems Manager Parameter Store for non-secret configuration and AWS Secrets Manager for secrets if any are needed.
- **Local-run requirement takes precedence:** AWS access must not be required to build or run the exercise locally. Local configuration should be possible through environment variables and/or Spring property overrides, with safe non-secret defaults where appropriate.
- The static event and SLA files remain local, read-only application inputs; they are not configuration secrets.
- No credentials, access keys, or secret values should be committed to the repository or stored in this document.
- **Open decision:** No AWS parameter names, secret names, AWS region, IAM role, or Spring Cloud AWS dependency have been selected. Add AWS integration only if needed for a real deployment; do not add cloud-specific complexity to the exercise by default.

## Source Locations

- Solution repository root: `.`
- Supplied exercise repository reference: <https://github.com/EasyJet-Interview/ej-interview-aircraft-turn-performance-dashboard>
- In-repo copied reference brief and contracts:
  - `docs/reference/ASSIGNMENT.md`
  - `docs/reference/contracts/api-contract.md`
  - `docs/reference/contracts/event-contract.md`
- In-repo copied source data:
  - `data/turn-events.json`
  - `data/airport-slas.md`
- In-repo copied supplied frontend application:
  - `frontend/`
