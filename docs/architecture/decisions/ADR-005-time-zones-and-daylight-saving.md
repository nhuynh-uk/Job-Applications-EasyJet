# ADR-005: Time zones and daylight saving

**Status:** Accepted

## Context
Timestamps are airport-local with no UTC offset, as the contract specifies. Subtracting two local
clock readings is wrong across a clock change: a UK spring-forward turn reads as 90 minutes but
lasts 30, and an autumn one reads as 90 but lasts 150. The supplied data is all August, so it never
crosses a change, but the service must not silently depend on that.

## Decision
- Each airport has a configured IANA zone: Europe/London for LGW, LTN, MAN and BRS, and
  Europe/Amsterdam for AMS. A missing or invalid zone stops startup.
- Every event is resolved to an instant in its airport's zone before ordering or arithmetic. This
  is equivalent to calculating in UTC. Responses keep the airport-local times the contract expects.
- A local time that never happened (spring gap) or happened twice (autumn overlap) is **rejected,
  not guessed**. The error names the event and both possible offsets.
- An explicit offset in the source (`...+01:00`, `...Z`) is honoured as authoritative.

## Alternatives rejected
- **Naive local subtraction:** wrong by an hour at each change.
- **Returning UTC from the API:** breaks the contract and the frontend.
- **Guessing the earlier offset in an overlap:** silently wrong for those events.

## Consequences
Correct durations all year round. Tests: `AirportTimeZonesTest` and the daylight-saving cases in
`TurnReconstructorTest`.
