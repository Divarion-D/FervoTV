import copy
import json
from pathlib import Path
import unittest

from compare import compare


class TwoExamples(unittest.TestCase):
    def example(self, name):
        return json.loads((Path(__file__).parent / "examples" / f"{name}.json").read_text())

    def test_measured(self):
        capture = self.example("measured")
        result = compare(capture)
        self.assertEqual("NOT_ACCEPTED", result["acceptance"])
        metrics = result["metrics"]
        self.assertEqual(dict(n=3, median=300, min=200, max=400, stdev=100), metrics["first_frame_ms"]["compose"])
        self.assertAlmostEqual(100 / 3, metrics["first_frame_ms"]["web_delta_percent"])
        self.assertEqual("INSUFFICIENT_REPEATS", metrics["cold_start_ms"]["status"])
        self.assertEqual("WITHIN_LIMIT", metrics["input_frame_ms"]["status"])
        self.assertEqual("OVER_LIMIT", metrics["epg_frame_ms"]["status"])
        for invalid in (False, -1, 0, float("nan"), float("inf"), "20"):
            broken = copy.deepcopy(capture)
            broken["routes"]["web"]["input_frame_ms"] = [invalid]
            with self.subTest(invalid=invalid), self.assertRaises(ValueError):
                compare(broken)

    def test_incomplete(self):
        capture = self.example("incomplete")
        result = compare(capture)
        self.assertEqual("OPEN_THRESHOLD", result["metrics"]["cold_start_ms"]["status"])
        self.assertIsNone(result["metrics"]["cold_start_ms"]["web"]["stdev"])
        for metric in ("first_frame_ms", "input_frame_ms", "epg_frame_ms", "app_pss_kib"):
            self.assertEqual("NOT_MEASURED", result["metrics"][metric]["status"])
            self.assertIsNone(result["metrics"][metric]["web_delta_percent"])
        del capture["context"]["source"]
        with self.assertRaises(ValueError):
            compare(capture)


if __name__ == "__main__":
    unittest.main()
