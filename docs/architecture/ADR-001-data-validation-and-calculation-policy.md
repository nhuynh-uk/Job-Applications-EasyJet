# ADR-001: Data validation and calculation policy

## Status

Accepted for implementation.

## Context

The supplied event file is a read-only JSON export from a legacy operational
system. The contract says that identical repeated records with the same
`eventId` represent one event, flight numbers are reused across days, and event
times are airport-local date-times without offsets.

Static inspection of `data/turn-events.json` found:

- 1,415 event records.
- Five supported airport codes: LGW, LTN, MAN, BRS and AMS.
- All 1,415 timestamps are in August 2026.
- 142 arrival milestones and 141 departure milestones.
- 143 unloading `STARTED` records and 141 unloading `COMPLETED` records.
- 141 cleaning, loading and departure-preparation `STARTED` records.
- 141 cleaning, loading and departure-preparation `COMPLETED` records.
- 1,415 `eventId` fields.

The raw lifecycle totals contain five more records than 141 complete
ten-event lifecycles. This is consistent with the exercise's documented
repeated-record behaviour, but the loader must still establish exact duplicate
identity and reject conflicting duplicates rather than relying on aggregate
counts.

## Decision

### Duplicate events

- Group records by `eventId`.
- Identical records are deduplicated.
- Records sharing an `eventId` but differing in any event field are invalid and
  cause startup to fail with the event ID and conflicting values in the error.
- The source JSON is never modified.

### Turn identity

Use:

```text
flightNumber + airportCode + local arrival date
```

The arrival date is taken from the completed `aircraftArrival` event. This
prevents flight-number reuse on different days from merging separate turns.
Events are grouped after parsing and are not assumed to be in input order.

### Lifecycle validation

A turn is valid only when it has:

- One completed `aircraftArrival`.
- One started and one completed event for each intermediate operation.
- One completed `aircraftDeparture`.
- A completed operation after its corresponding start.
- Departure at or after arrival.

Invalid or incomplete source data causes application startup to fail with a
specific validation error. Invalid turns must not be silently omitted from
performance results.

### Time and rounding

- Parse timestamps as `LocalDateTime`; do not apply timezone conversion.
- Calculate elapsed durations from the original timestamps in seconds.
- Compare the unrounded total duration with the SLA target.
- Expose total durations, operation durations, averages and compliance
  percentages rounded to one decimal place using `HALF_UP`.
- Counts remain integers.

Keeping the comparison unrounded avoids incorrectly meeting or missing an SLA
because of presentation rounding. One decimal place matches the precision
shown by the API contract while retaining useful sub-minute information.

### Data locations

Use configurable Spring properties:

- `app.data.events-path`
- `app.data.slas-path`

The default should point to the supplied data location used by the local
quickstart, while an environment variable or property override must support
the Dev Container, tests and deployment. Loading must fail clearly when either
file is missing or malformed.

## Consequences

- Startup validation makes bad static input visible immediately.
- The application has deterministic in-memory calculations and no database
  requirement.
- Tests must cover duplicate records, conflicting IDs, incomplete lifecycles,
  timestamp ordering, SLA boundaries and one-decimal rounding.
- A future streaming implementation could quarantine malformed events instead,
  but that is outside this take-home exercise.

## Verification note

The aggregate counts above were verified against the supplied JSON using
structural search. Exact duplicate-ID and conflicting-ID grouping must be
confirmed by the typed loader implementation and its tests before Story 01 is
finally closed.
