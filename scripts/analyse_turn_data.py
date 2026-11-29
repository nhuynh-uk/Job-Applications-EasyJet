#!/usr/bin/env python3
"""Reproduce the figures in docs/DATA_FINDINGS.md from the raw source files.

Usage: python3 scripts/analyse_turn_data.py [--events data/turn-events.json] [--slas data/airport-slas.md]

This is an independent re-implementation (it shares no code with the Java service), so it
also serves as the oracle for the integration tests' expected values. Standard library only.
"""

import argparse
import collections
import json
import re
import statistics
from datetime import datetime

OPERATIONS = ["aircraftUnloading", "aircraftCleaning", "aircraftLoading", "departurePreparation"]
STEPS = OPERATIONS + ["idle"]


def load(events_path, slas_path):
    with open(events_path, encoding="utf-8") as handle:
        raw = json.load(handle)
    unique = {}
    for event in raw:
        unique.setdefault(event["eventId"], event)
    with open(slas_path, encoding="utf-8") as handle:
        slas = {
            m.group(1): int(m.group(2))
            for m in re.finditer(r"`([A-Z]{3})`\s*\|\s*(\d+)\s+minutes", handle.read())
        }
    return raw, list(unique.values()), slas


def reconstruct(events, slas):
    by_flight = collections.defaultdict(list)
    for event in events:
        by_flight[(event["flightNumber"], event["airportCode"])].append(event)
    turns = []
    for (flight, airport), items in by_flight.items():
        items.sort(key=lambda e: e["eventDateTime"])
        current = []
        for event in items:
            current.append(event)
            if event["eventType"] == "aircraftDeparture":
                at = {(e["eventType"], e["state"]): datetime.fromisoformat(e["eventDateTime"]) for e in current}
                arrival = at[("aircraftArrival", "COMPLETED")]
                total = (at[("aircraftDeparture", "COMPLETED")] - arrival).total_seconds() / 60
                steps = {op: (at[(op, "COMPLETED")] - at[(op, "STARTED")]).total_seconds() / 60 for op in OPERATIONS}
                steps["idle"] = total - sum(steps.values())
                turns.append({
                    "flight": flight, "airport": airport, "date": arrival.date(),
                    "total": total, "steps": steps, "met": total <= slas[airport],
                })
                current = []
    return turns


def primary_contributors(turns, slas, per_airport):
    def baseline(airport, step):
        pool = [t for t in turns if t["airport"] == airport] if per_airport else turns
        return statistics.median(t["steps"][step] for t in pool)

    counts, minutes = collections.Counter(), collections.Counter()
    for turn in (t for t in turns if not t["met"]):
        excess = {s: max(0.0, turn["steps"][s] - baseline(turn["airport"], s)) for s in STEPS}
        counts[max(STEPS, key=lambda s: excess[s])] += 1
        overrun, total_excess = turn["total"] - slas[turn["airport"]], sum(excess.values())
        for step in STEPS:
            if total_excess:
                minutes[step] += overrun * excess[step] / total_excess
    return counts, minutes


def analyse(events_path="data/turn-events.json", slas_path="data/airport-slas.md"):
    raw, unique, slas = load(events_path, slas_path)
    turns = reconstruct(unique, slas)
    missed = [t for t in turns if not t["met"]]
    airports = {}
    for code, target in slas.items():
        mine = [t for t in turns if t["airport"] == code]
        airports[code] = {
            "target": target,
            "turns": len(mine),
            "mean": round(statistics.mean(t["total"] for t in mine), 1),
            "min": min(t["total"] for t in mine),
            "max": max(t["total"] for t in mine),
            "missed": sum(not t["met"] for t in mine),
            "on_target": sum(t["total"] == target for t in mine),
        }
    network_counts, _ = primary_contributors(turns, slas, per_airport=False)
    airport_counts, airport_minutes = primary_contributors(turns, slas, per_airport=True)
    return {
        "raw_records": len(raw),
        "unique_events": len(unique),
        "repeated_ids": len(raw) - len(unique),
        "turns": len(turns),
        "met": len(turns) - len(missed),
        "missed": len(missed),
        "total_overrun_minutes": round(sum(t["total"] - slas[t["airport"]] for t in missed), 1),
        "median_step_minutes": {s: statistics.median(t["steps"][s] for t in turns) for s in STEPS},
        "airports": airports,
        "primary_contributor_network_baseline": dict(network_counts),
        "primary_contributor_airport_baseline": dict(airport_counts),
        "overrun_minutes_airport_baseline": {k: round(v, 1) for k, v in airport_minutes.items()},
        "dates": sorted({t["date"].isoformat() for t in turns}),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("--events", default="data/turn-events.json")
    parser.add_argument("--slas", default="data/airport-slas.md")
    args = parser.parse_args()
    result = analyse(args.events, args.slas)
    result["dates"] = f"{result['dates'][0]} .. {result['dates'][-1]} ({len(result['dates'])} days)"
    print(json.dumps(result, indent=2))


if __name__ == "__main__":
    main()
