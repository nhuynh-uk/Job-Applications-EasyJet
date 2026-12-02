# ADR-001: In-memory calculation over static files

**Status:** Accepted

## Context
The input is two read-only files: about 1,400 events and five SLA rows. The API answers arbitrary
inclusive date ranges. The exercise asks for a locally runnable, cross-platform service.

## Decision
- Load and validate both files once at startup into an immutable `LoadedTurnData` bean (a
  `domain` record, created in `config.TurnDataConfig`).
- Reconstruct turns once and index them by airport and arrival date.
- Calculate each response on request from the turns in its range. There is no database, cache
  layer or queue.
- File locations are configurable (`APP_DATA_EVENTS_PATH`, `APP_DATA_SLAS_PATH`) with defaults
  that suit the quickstart.

## Alternatives rejected
- **A database** (Postgres, Mongo): adds setup, migrations and failure modes for a dataset that
  fits in memory many times over.
- **Precomputing every answer**: impossible for arbitrary ranges, and unnecessary at this size.

## Consequences
- Requests are deterministic and take milliseconds. There is nothing to install beyond a JDK.
- The data only changes on restart, and each instance holds its own copy.
- This decision changes when the data becomes a live feed, outgrows memory, or several instances
  must agree. See [../../FROM_FILE_TO_STREAM.md](../../FROM_FILE_TO_STREAM.md).
