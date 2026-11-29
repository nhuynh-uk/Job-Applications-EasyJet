# ADR-006: Calculation and rounding

**Status:** Accepted

## Context
The contract defines a turn as arrival to departure, `metSla` as total ≤ target, the average as an
arithmetic mean and compliance as met ÷ count × 100, grouped by local date over an inclusive range.
Rounding was left open.

## Decision
- Durations are exact (seconds between instants). The SLA comparison uses the **unrounded** total,
  so a 40m01s turn misses a 40-minute target even though it displays as 40.0.
- Averages are the mean of exact durations, rounded **once**. Averaging already-rounded values drifts.
- Published values are `BigDecimal` with one decimal place, `HALF_UP`. Counts are integers.
- `dailyPerformance` lists only dates that have turns, in ascending order. An empty range gives zero
  counts and empty collections. The portfolio lists only airports with turns.
- One pure `PerformanceCalculator` serves all three endpoints.

## Alternatives rejected
- **Integer minutes:** hides sub-minute misses.
- **`double` arithmetic:** 34.05 can round to 34.0.
- **Zero-filled days:** the contract doesn't require them, and they add noise.

## Consequences
Five turns in the data land exactly on their target and count as met. Tests:
`PerformanceCalculatorTest` (boundaries, rounding traps, empty and inclusive ranges, midnight).
