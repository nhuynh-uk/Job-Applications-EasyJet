# ADR-003: Turn identity and lifecycle validation

**Status:** Accepted

## Context
Flight numbers are unique within a day but reused on other days. The file is not in chronological
order. A turn is arrival, then four operations (each `STARTED` then `COMPLETED`), then departure.

## Decision
- **Identity:** `flightNumber + airportCode + the airport-local date of the completed arrival`.
- **Reconstruction:** group by flight and airport, sort by instant (see ADR-005), and close a turn at
  each completed `aircraftDeparture`. Input order is irrelevant.
- **A valid turn has:**
  - exactly one completed arrival and one completed departure, with every operation between them;
  - exactly one start and one completion per operation;
  - no completion before its own start.
- **Not enforced:** the order between the four operations. Overlapping operations are accepted, for
  example cleaning starting before unloading completes. The brief describes an order, but it doesn't
  say a different one is invalid. Every turn in the supplied data follows it
  ([DATA_FINDINGS.md](../../DATA_FINDINGS.md)). Enforcing it would be a one-rule change if the
  business treats overlap as a data error.
- **One implementation:** the rules live only in `TurnReconstructor` (`domain.performance`); the
  startup validator in `ingest` delegates to it, so validation and calculation cannot disagree.

## Alternatives rejected
- **Identity on flight number alone**: merges turns from different days.
- **Trusting file order**: wrong for this file and for any stream.

## Consequences
An overnight turn is reported on its arrival date. A broken lifecycle produces an error naming the
flight, airport and rule; what happens next is ADR-004. Tests: `TurnReconstructorTest`.
