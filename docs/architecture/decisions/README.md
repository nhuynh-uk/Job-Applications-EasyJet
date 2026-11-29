# Architecture decision records

Short records of the decisions a reviewer or future maintainer is most likely to question. Each
gives the context, the decision, the alternatives rejected and the consequences. The evidence about
the supplied data is in [../../DATA_FINDINGS.md](../../DATA_FINDINGS.md).

| ADR | Decision | Status |
|---|---|---|
| [ADR-001](ADR-001-in-memory-static-data.md) | Load the static files once and calculate in memory; no database | Accepted |
| [ADR-002](ADR-002-duplicate-events.md) | Idempotent ingestion on `eventId`: collapse identical repeats, reject conflicts | Accepted |
| [ADR-003](ADR-003-turn-identity-and-lifecycle.md) | A turn is flight + airport + arrival date; lifecycle validated after sorting by time | Accepted |
| [ADR-004](ADR-004-fail-fast-on-invalid-data.md) | Invalid source data stops startup rather than being skipped | Accepted, revisit for a live stream |
| [ADR-005](ADR-005-time-zones-and-daylight-saving.md) | Resolve local times in each airport's zone; reject times that cannot be resolved | Accepted |
| [ADR-006](ADR-006-calculation-and-rounding.md) | Exact arithmetic, compare unrounded, round once (1 dp, HALF_UP) | Accepted |
| [ADR-007](ADR-007-api-input-and-error-rules.md) | Strict inputs, one RFC 9457 error shape everywhere | Accepted |
