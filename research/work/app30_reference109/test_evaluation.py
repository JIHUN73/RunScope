"""Run with python -m unittest discover -s research/work/app30_reference109."""
import unittest

from compare_test_one_frame import summarize
from public_check import check_examples, check_models, initial_macro
from reference_paths import RESEARCH


class PublicEvaluationTest(unittest.TestCase):
    def test_initial_matrix(self):
        matrix = RESEARCH / "model_v1/reports/test_confusion_matrix.csv"
        self.assertEqual(round(initial_macro(matrix), 4), 0.9585)

    def test_published_model_table(self):
        self.assertEqual(check_models(), (0.5253, 0.7440, 0.8246))

    def test_report_and_runtime(self):
        self.assertEqual(check_examples(), (10, [16.984, 16.854]))

    def test_missed_stride_and_frame_average(self):
        row = summarize("sample", 4, 3, 2, 3, [.25, .5, .75, 1])
        self.assertEqual((row["fp"], row["fn"]), (1, 2))
        self.assertAlmostEqual(row["landing"], 4/7)
        self.assertAlmostEqual(row["mixed"], (4/7 + 2.25) / 4)
        self.assertAlmostEqual(row["mixed2"] - row["mixed"], (2/7) / 4)
        self.assertAlmostEqual(row["strict"], .625)

    def test_invalid_tolerance_counts(self):
        for hit1, hit2 in [(3, 2), (2, 4), (-1, 1)]:
            with self.subTest(hit1=hit1, hit2=hit2):
                with self.assertRaises(ValueError):
                    summarize("sample", 4, 3, hit1, hit2, [1] * 4)


if __name__ == "__main__":
    unittest.main()
