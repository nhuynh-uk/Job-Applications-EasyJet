# ADR-004: Fail fast on invalid source data

**Status:** Accepted for the static file. Revisit for a live stream.

## Context
Invalid input could include an incomplete lifecycle, a conflicting duplicate, an unknown airport,
an unparseable SLA row, a time that cannot be resolved, or a file with no events at all (a
truncated or wrongly mounted file would otherwise start "healthy" and answer every query with an
empty result). Skipping such a turn silently changes
averages and compliance, and nobody notices.

## Decision
Any invalid input stops startup with an error that names the record and the rule. Nothing is
silently omitted.

## Alternatives rejected
- **Skip and continue silently:** plausible but wrong numbers.
- **Skip with a warning only:** better, but a warning in a log is easily missed, and the API would
  still present partial data as complete.

## Consequences
- For a static file, correctness wins over availability: a bad file is found before anyone sees a
  wrong number.
- **Known limitation:** the brief calls the file "representative of a remote event stream". In a
  stream, a turn that has arrived but not departed is normal, and one corrupt event should not take
  down all five airports.
- **Known rough edge:** some malformed event files stop startup with an unhelpful message. A `null`
  element in the events array (for example `[null]`) fails with a bare `NullPointerException` that
  names neither the file nor the row, and a JSON syntax error is reported by Jackson without the
  "Failed to parse turn events file" wrapper. Startup still stops, so no wrong numbers are served;
  only the message is poor. Left as is because the supplied file is valid. The fix is a null check
  per element and wrapping `JacksonException` with the file path.
- The next step is a policy switch, `app.data.invalid-turns=fail|exclude`. With `exclude`:
  - incomplete turns are reported as in progress and left out of completed-turn statistics;
  - invalid turns are counted in a metric and logged.
- The full streaming design quarantines events in a dead-letter queue; see
  [../../FROM_FILE_TO_STREAM.md](../../FROM_FILE_TO_STREAM.md).
