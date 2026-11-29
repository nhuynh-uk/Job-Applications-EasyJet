# Data findings

What the supplied data contains, what it hides, and what it says about turn performance. Every
figure here is reproduced by `python3 scripts/analyse_turn_data.py`, an independent
re-implementation that shares no code with the service. `scripts/test_analyse_turn_data.py` fails
if the figures stop matching the data.

## 1. The data's quirks

The exercise repository deliberately stopped listing these, so they had to be found.

| Quirk | Evidence | Handling |
|---|---|---|
| The same event delivered more than once | 1,415 records, 1,400 unique `eventId`s: 15 IDs appear twice, every pair identical | Collapsed in memory, logged and published as a metric; conflicts would fail (ADR-002) |
| Not in chronological order | Neither time nor ID order | Sorted per flight before reconstruction (ADR-003) |
| Flight numbers reused every day | 20 flight/airport pairs × 7 days | Turn = flight + airport + arrival date (ADR-003) |
| Local times with no offset | Contract and data | Resolved in each airport's zone; DST-safe (ADR-005) |

After deduplication the data is exactly **140 complete turns**: 1,400 events, ten per turn. Raw
counts by type are inflated by the repeats (for example 142 arrivals and 141 departures), so they
can't be used to count turns.

**Checked and clean:**
- every record has the six fields, with uniform formats and upper-case codes;
- every airport has an SLA;
- there are no offsets and no seconds;
- there are no overnight turns and no overlapping or misordered operations;
- each flight serves one airport, once a day, from 3 to 9 August 2026.

## 2. Performance at a glance

| Airport | Target (min) | Turns | Mean (min) | Range (min) | Missed | Exactly on target |
|---|---:|---:|---:|---:|---:|---:|
| LGW | 40 | 28 | 34.8 | 30–41 | 1 | 1 |
| LTN | 35 | 28 | 35.1 | 28–42 | **15** | 1 |
| MAN | 42 | 28 | 35.2 | 29–42 | 0 | 2 |
| BRS | 38 | 28 | 34.9 | 29–40 | 4 | 1 |
| AMS | 45 | 28 | 35.0 | 30–40 | 0 | 0 |
| **All** | | **140** | | | **20** (85.7% met) | 5 |

**Finding: every airport turns aircraft at the same speed** (mean 34.8–35.3 minutes). The
differences in compliance come from the targets, not the operations. Luton's 35-minute target
equals its average, so it misses about half the time. Manchester and Amsterdam have slack, so they
never miss.

The dashboard's "needs attention: LTN" headline is therefore really a question about how the targets
are set.

The 5 turns that finish exactly on target count as met (total ≤ target, compared unrounded), so the
boundary rule matters.

## 3. Which parts of a turn contribute to missed targets?

The brief asks this, but doesn't define "contribute", and the answer depends on the definition. For
each of the 20 missed turns, each step is compared with a baseline (its median duration), and the
step furthest above its baseline is the **primary contributor**. Waiting time between operations
counts as a step ("idle").

| Definition | Unloading | Cleaning | Loading | Preparation | Idle |
|---|---:|---:|---:|---:|---:|
| Primary contributor, network-wide baseline | 4 | 4 | **11** | 1 | 0 |
| Primary contributor, per-airport baseline | **9** | 6 | 3 | 2 | 0 |
| Overrun minutes split by excess, per-airport baseline (48 min in total) | 12.6 | 11.4 | 13.8 | 10.2 | 0.0 |

**Findings:**
- **There is no single culprit.** The leading step changes with the baseline, and the overrun
  minutes are spread almost evenly.
- **Misses are small:** 48 minutes of overrun across 20 turns, about 2.4 minutes each.
- **Idle time is never the main cause, but it isn't small.** The median gap between operations is
  **7 minutes per turn** (about 20% of the turn). The API, and therefore the dashboard, has no way to
  show it.

The median step durations are: unloading 7.0, cleaning 6.0, loading 10.5, departure preparation 4.5,
idle 7.0 minutes.

## 4. What this suggests for the product

- Show the definition next to any "main contributor" figure, and prefer each airport's own baseline,
  since airports differ.
- Expose idle time per turn. It's a fifth of the turn, and invisible today.
- Review the targets as well as the operations. With identical average performance, compliance here
  mostly reflects where each target was set.

How the service would expose a contributor breakdown without breaking the existing contract (an
additive field on the airport summary) is described in
[FROM_FILE_TO_STREAM.md](FROM_FILE_TO_STREAM.md#next-api-additions).
