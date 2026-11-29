#!/usr/bin/env python3
"""Keeps docs/DATA_FINDINGS.md honest: its headline figures must match the data.
Run: python3 -m unittest discover -s scripts -v"""

import os
import unittest

import analyse_turn_data as analysis

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")


class DataFindingsTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.result = analysis.analyse(
            os.path.join(ROOT, "data", "turn-events.json"), os.path.join(ROOT, "data", "airport-slas.md"))

    def test_record_and_turn_counts(self):
        r = self.result
        self.assertEqual((r["raw_records"], r["unique_events"], r["repeated_ids"]), (1415, 1400, 15))
        self.assertEqual((r["turns"], r["met"], r["missed"]), (140, 120, 20))
        self.assertEqual(r["total_overrun_minutes"], 48.0)

    def test_every_airport_averages_about_35_minutes(self):
        means = {code: a["mean"] for code, a in self.result["airports"].items()}
        self.assertEqual(means, {"LGW": 34.8, "LTN": 35.1, "MAN": 35.2, "BRS": 34.9, "AMS": 35.0})
        self.assertEqual(self.result["airports"]["LTN"]["missed"], 15)

    def test_contributor_answer_depends_on_the_baseline(self):
        self.assertEqual(self.result["primary_contributor_network_baseline"]["aircraftLoading"], 11)
        self.assertEqual(self.result["primary_contributor_airport_baseline"]["aircraftUnloading"], 9)
        self.assertEqual(self.result["overrun_minutes_airport_baseline"]["idle"], 0.0)

    def test_idle_time_between_operations(self):
        self.assertEqual(self.result["median_step_minutes"]["idle"], 7.0)


if __name__ == "__main__":
    unittest.main()
