# ADR-002: Duplicate events

**Status:** Accepted

## Context
The original brief says repeated records with the same `eventId` are the same event. The exercise
repository later stopped listing the data's quirks, so they had to be found in the data. The
supplied file has 15 identical repeats (1,415 records, 1,400 unique). The source is "representative
of a remote event stream", which means at-least-once delivery. The file must not be modified.

## Decision
Ingestion is idempotent on `eventId`; everything happens in memory and the file is never edited.

| Situation | Handling |
|---|---|
| Same `eventId`, identical fields | Keep the first, drop the rest, log a warning with the count and sample IDs, and expose the count as a metric |
| Same `eventId`, any field differs | Fail, naming the ID and both records: the correct version cannot be known |
| Different `eventId`, same flight/airport/type/state | Not merged; the lifecycle check rejects the turn (see ADR-003) |

## Alternatives rejected
- **Deduplicate on a natural key** (flight, airport, type, state, time): could merge two real events
  and hide anomalies.
- **First or last wins on conflict**: silent data loss that changes turn times.
- **Clean the file**: forbidden by the brief, and it hides the problem from the next consumer.

## Consequences
Repeats are tolerated but visible: a warning at startup and the
`turnperformance.events.collapsed.duplicates` metric. Conflicts are loud. Tests:
`TurnDataParserTest`, `SuppliedDataQualityTest`.
