# From file to stream

The brief describes the supplied file as "representative of a remote event stream". The service
deliberately treats it as a static file (ADR-001, ADR-004). This page sets out how the same domain
logic would run against a live feed, and which current decisions would change.

## What changes when the data is live

| Concern | Static file (today) | Live stream |
|---|---|---|
| Delivery | Read once at startup | Continuous, at least once, out of order, late |
| Duplicates | Collapsed in memory on `eventId` | Idempotent consumer keyed on `eventId` |
| Incomplete turn | Invalid, so startup fails | Normal: the turn is **in progress** until it departs |
| Bad event | Stops startup | Quarantined to a dead-letter queue with the reason; the rest continues |
| Aggregates | Computed per request from in-memory turns | Materialised per airport per day, updated incrementally |
| Late event for a past day | Not applicable | Recompute that day's aggregate (event time, not arrival time) |
| History | 7 days in memory | Retained in a database; replayable from the topic |

## Proposed design

```mermaid
flowchart LR
    src["Operational system<br/>turn events"] --> topic[("Event topic<br/>partitioned by airport + flight")]
    topic --> consumer["Turn consumer<br/>idempotent on eventId"]
    consumer -->|invalid| dlq[("Dead-letter topic<br/>event + reason")]
    consumer --> state[("Turn state store<br/>in progress / complete / invalid")]
    state -->|turn completed or corrected| agg["Aggregator<br/>event-time, per airport per day"]
    agg --> db[("Daily aggregates<br/>+ completed turns")]
    db --> api["Performance API<br/>(same contract)"]
    api --> ui["Dashboard"]
    dlq --> ops["Alerting and<br/>data-quality dashboard"]
```

- **Partitioning by airport and flight** keeps a turn's events in order within a partition and
  spreads the load.
- **Turn state machine:** the same lifecycle rules as `TurnReconstructor`, applied incrementally.
  Arrival opens a turn; each operation event updates it; departure completes it. A rule violation
  marks the turn invalid and sends the offending event to the dead-letter topic.
- **Event time and lateness:** each turn belongs to its arrival date in the airport's zone (ADR-005).
  An event arriving after its day's aggregate was published triggers a recalculation of that day.
  A watermark (for example 24 hours) bounds how long a day stays open.
- **Read model:** the API reads daily aggregates and completed turns from a database (Postgres; the
  queries are range filters and group-bys), so query cost no longer grows with history.
- **Replay:** rebuilding the read model from the topic recovers from bugs and allows the rules to
  change.

## What carries over unchanged

These are pure and already unit-tested, so they move to the stream processor as they are:
- the domain model (`Turn`, `TurnOperation`);
- time-zone resolution (`AirportTimeZones`);
- the calculations (`PerformanceCalculator`).

The API contract, error shape and observability stay the same.

## A smaller step first

Before any of this, the existing service can handle in-progress and invalid turns gracefully with a
policy switch, `app.data.invalid-turns=fail|exclude` (ADR-004):
- invalid turns are excluded and counted in a metric;
- incomplete turns are reported as in progress;
- the API keeps serving the rest.

## Next API additions

All three are additive or opt-in (the supplied frontend ignores unknown fields and sends no paging parameters), so the contract doesn't break:
- **`missedTargetContributors` on each airport summary:** per step, the number of missed turns where
  it was the primary contributor and the overrun minutes attributed to it. The definition and
  baseline are stated alongside, because the answer depends on them ([DATA_FINDINGS.md](DATA_FINDINGS.md)).
- **`idleMinutes` on each turn:** the waiting time between operations, about 20% of a turn and
  invisible today.
- **Opt-in paging of an airport's `turns`:** optional `limit` and `offset` parameters, with a
  `nextOffset` field next to the list. With neither supplied the response is identical to today's,
  so the dashboard, which renders the whole list, is unaffected. The summary figures and daily
  rows keep covering every turn in the range, not just the returned page. Bad values (negative,
  or above a maximum) are rejected with a `400` like any other input (ADR-007). Paging by default
  would be the wrong choice: the dashboard would silently show only the first page.
