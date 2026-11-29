# ADR-001: Data validation and calculation policy

## Status

Accepted for implementation.

## Context

The supplied event file is a read-only JSON export from a legacy operational
system, "representative of a remote event stream". The original assignment brief
states that repeated records with the same `eventId` represent the same event;
the exercise repository later stopped listing the data's quirks (its contract
now describes `eventId` only as a unique identifier), so they have to be found
in the data. Flight numbers are reused across days, and event times are
airport-local date-times without offsets. The handling of each quirk is recorded
here, together with the evidence for it.

Inspection of `data/turn-events.json`, confirmed by the typed loader and tests,
found:

- 1,415 raw event records, with 1,400 distinct `eventId` values.
- 15 `eventId` values appear twice; all 15 pairs are identical, so there are no
  conflicting duplicates. Collapsing them in memory leaves 1,400 unique events.
  `data/turn-events.json` itself is never edited.
- Five supported airport codes: LGW, LTN, MAN, BRS and AMS.
- All timestamps are in August 2026.
- The 1,400 unique events are exactly 140 complete ten-event lifecycles: 140
  completed arrivals, 140 completed departures, and one `STARTED` and one
  `COMPLETED` event for each of the four operations in each turn.

Raw record counts by type and state (before deduplication) are inflated by the
15 repeated records and therefore do not form whole lifecycles: 142 arrivals,
141 departures, 143 and 141 unloading `STARTED`/`COMPLETED`, 141 cleaning
and loading `STARTED`/`COMPLETED`, and 142 departure-preparation
`STARTED`/`COMPLETED`. Raw counts must not be used to infer the number of
turns; the expected result is **140 turns** after deduplication.

The loader still establishes exact duplicate identity per `eventId` and rejects
conflicting duplicates rather than relying on aggregate counts.

## Source data audit

A full audit of `data/turn-events.json` and `data/airport-slas.md` found only
two real discrepancies. The rest of the data is clean, which is recorded so
that later changes to the files are noticed (`SuppliedDataQualityTest`).

| Finding | Handling |
|---|---|
| 15 identical repeated records (1,415 raw, 1,400 unique) | Collapsed in memory and reported; see Duplicate events. |
| File is not in chronological or `eventId` order | Events are never assumed to be ordered; each flight's events are sorted by time (ties broken by event type then state) before turns are built. |
| 5 turns finish exactly on the SLA target (LGW 1, LTN 1, MAN 2, BRS 1) | Boundary rule applied as specified: total <= target meets the SLA; compared unrounded. Covered by a test. |
| 20 of 140 turns exceed their target; turn times range 28-42 minutes | Expected data, no handling required. |

Checked and clean: all records have the six expected fields; IDs, flight numbers
and timestamps are uniformly formatted; no leading or trailing whitespace;
airport codes are upper case and all five have an SLA; timestamps have no
offsets and no seconds (seconds are still handled); there are no overnight
turns (arrival-date reporting still applies if one appears); operations never
overlap, run in the expected order and sit inside the arrival-departure window;
every flight serves a single airport with exactly one turn per day from
2026-08-03 to 2026-08-09; no timestamp ties.

Defensive handling for input that is absent from this file but possible in
future: malformed or blank fields, unknown event types or states, timestamps
with an invalid format, and unknown airport codes all
fail startup with the offending record named. SLA rows that do not parse
(for example `thirty-five minutes`) or have a non-positive target fail startup
instead of being skipped, so an airport can never lose its SLA silently.

## Decision

### Duplicate events

The source is treated as an at-least-once feed: the same event may be delivered
more than once, so ingestion must be idempotent on `eventId`. The supplied file
is never edited or rewritten; all handling happens in memory at load time.

| Situation | Handling |
|---|---|
| Same `eventId`, every field identical | Keep the first occurrence and discard the rest. This is safe because no information is lost. The loader logs a `WARN` with the number of collapsed records and the first affected IDs, so repeats are visible rather than silent. |
| Same `eventId`, any field differs | Fail startup naming the event ID and both records. The correct version cannot be known, and picking first or last would silently change SLA results. |
| Different `eventId`, same flight, airport, type and state | Not merged. Retransmission cannot be told apart from a genuine repeat, so the lifecycle check rejects the turn ("expected 1 ... but found 2"). |

Rejected alternatives:

- *Deduplicate on a natural key (flight, airport, type, state, time)* - hides
  genuine anomalies and could merge two real events.
- *Last-write-wins or first-wins for conflicts* - silent data loss with
  unpredictable effects on turn times.
- *Drop bad events and continue* - produces plausible but wrong
  statistics; see Lifecycle validation.
- *Remove duplicates from `data/turn-events.json`* - the file is supplied input
  and must stay byte-for-byte unchanged.

If new data with repeats ever arrives (a replacement file, or a streaming
source later), the same rules apply on every load. A streaming implementation
could quarantine conflicting or incomplete events instead of failing, but that
is outside this exercise.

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

### Aggregation rules

Implemented once in `PerformanceCalculator` and shared by all endpoints:

- A turn is attributed to the local date of its completed arrival; the `from`
  and `to` dates are both inclusive. A turn that crosses midnight belongs only
  to its arrival date.
- `averageTurnMinutes` is the mean of exact (unrounded) durations. Averaging
  already-rounded values would drift, so rounding happens last.
- `slaCompliancePercentage` is `turnsMeetingSla / turnCount x 100`.
- `dailyPerformance` lists only dates that have turns, in ascending order.
  Days without turns are omitted rather than reported as zero-turn rows.
- An empty range gives zero counts, `0.0` averages and percentages, and empty
  collections. The portfolio result lists only airports that have turns.

### API input rules

- `from` and `to` are required `YYYY-MM-DD` dates (not `2026-8-3` or `03/08/2026`);
  a missing or malformed value, or `from` after `to`, returns `400`.
- A parameter given more than once (`?from=a&from=b`) returns `400`; otherwise the first
  value would be used silently and results would depend on parameter order.
- A range may span at most 366 days (`app.api.max-range-days`, a leap year); a longer
  one returns `400`. The data is bounded so this is not about cost, but an unbounded
  range is never a legitimate dashboard request and the cap keeps responses sensible.
- Every error, including requests the web container rejects before the application
  sees them (for example an encoded slash or invalid percent-encoding), is a generic
  RFC 9457 problem document.
- API responses carry `Cache-Control: no-cache` and an `ETag`, so clients can cache but
  revalidate cheaply (`304 Not Modified`) while the data is unchanged.
- Problem documents have one shape everywhere: `title`, `status`, `detail`, `instance` and,
  when available, `requestId` (the same value as the `X-Request-Id` header and the logs).
  Errors raised outside Spring MVC are answered by a replacement `/error` controller or, for
  requests the container rejects outright, by a Tomcat error valve.
- Range checks live in one place (`InvalidDateRangeException.requireOrdered/requireValid`),
  so every caller rejects a bad range the same way.
- Airport codes in the path are **case-sensitive**, consistent with the
  contract's statement that values are case-sensitive. `lgw` is an unknown
  airport and returns `404`, as does any code without an SLA.
- A valid range with no turns returns `200` with empty collections.
- Domain errors are returned as RFC 9457 `ProblemDetail` responses.

### Time zones and daylight saving

The supplied timestamps are airport-local with no UTC offset, and the contract says
the same. Subtracting two local clock readings is wrong across a daylight-saving
change: a turn that spans the UK spring change reads as 90 minutes locally but lasts
30, and one spanning the autumn change reads as 90 but lasts 150. The data covers only
August, where this never happens, but the service must not silently depend on that.

- Every airport has an IANA time zone (`app.airports.time-zones[LGW]=Europe/London`,
  with LTN, MAN and BRS also London and AMS Amsterdam). A zone missing for an airport,
  or an invalid id, stops startup with the setting to fix.
- Each event is resolved to a moment in time in its airport's zone before anything else
  happens, and ordering and durations use those moments. This is the same as doing the
  arithmetic in UTC, while the API keeps returning the airport-local times the
  contract expects.
- A turn's reporting date is the **airport-local** date of its completed arrival.
- Two local readings cannot be resolved without guessing, so they fail startup instead
  of being guessed: a time that never happened (inside the spring gap) and a time that
  happened twice (inside the autumn overlap). The error names the event and, for an
  overlap, both possible offsets. Neither occurs in the supplied data.
- A source may supply an explicit UTC offset (`2026-10-25T01:30:00+01:00` or `...Z`).
  The offset is then authoritative: it removes the ambiguity and is converted to the
  airport's local time for reporting. The supplied files do not include offsets, so this
  is a forward-compatibility path, not something the exercise depends on.

Alternatives rejected: converting everything to UTC at the API (the frontend and
contract expect local times), and guessing the earlier offset in an overlap (silently
wrong by an hour for those events).

### Time and rounding

- Calculate elapsed durations in seconds between the resolved moments above.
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
- Identical repeats are tolerated but reported; conflicting repeats stop the
  application, which favours correctness over availability for a static file.
- Tests must cover duplicate records, conflicting IDs, incomplete lifecycles,
  timestamp ordering, SLA boundaries and one-decimal rounding.
- A future streaming implementation could quarantine malformed events instead,
  but that is outside this take-home exercise.

## Verification note

The counts above were verified against the supplied JSON. Deduplication and
conflicting-ID rejection are covered by `TurnDataParserTest`, and
`TurnReconstructorTest` asserts that the supplied dataset reconstructs to 140
complete turns from 1,400 unique events. Lifecycle rules are implemented once,
in `TurnReconstructor`; `TurnLifecycleValidator` delegates to it at startup.
