import json
import tempfile
import unittest
from pathlib import Path

from evaluate_fieldcapture import EvaluationError, evaluate


class EvaluateFieldCaptureTest(unittest.TestCase):
    def test_computes_per_field_accuracy_and_worst_failures(self):
        with tempfile.TemporaryDirectory() as temporary_directory:
            root = Path(temporary_directory)
            entries = []
            for index in range(40):
                frame_name = f"frame-{index:02}.jpg"
                (root / frame_name).write_bytes(b"test fixture, not an evaluation dataset")
                expected = "rheem"
                prediction = "wrong" if index < 5 else expected
                entries.append(
                    {
                        "frame": frame_name,
                        "category": "nameplate" if index < 10 else "damage",
                        "low_light": index < 10,
                        "ground_truth": {"make": expected},
                        "prediction": {
                            "make": {
                                "value": prediction,
                                "confidence": 0.1 if index < 5 else 0.9,
                            }
                        },
                        "failure_cause": "OCR missed the manufacturer line" if index < 5 else "",
                    }
                )
            manifest = root / "labels.jsonl"
            manifest.write_text(
                "\n".join(json.dumps(entry) for entry in entries),
                encoding="utf-8",
            )

            report = evaluate(manifest)

            self.assertEqual(40, report["frame_count"])
            self.assertEqual(10, report["nameplate_frame_count"])
            self.assertEqual(10, report["low_light_frame_count"])
            self.assertEqual(0.875, report["field_accuracy"]["make"]["accuracy"])
            self.assertEqual(5, len(report["worst_failures"]))
            self.assertEqual(0.1, report["field_accuracy"]["make"]["mean_confidence_when_wrong"])

    def test_rejects_missing_frame_coverage(self):
        with tempfile.TemporaryDirectory() as temporary_directory:
            root = Path(temporary_directory)
            entries = []
            for index in range(39):
                frame_name = f"frame-{index:02}.jpg"
                (root / frame_name).write_bytes(b"fixture")
                entries.append(
                    {
                        "frame": frame_name,
                        "category": "nameplate",
                        "low_light": True,
                        "ground_truth": {"make": "rheem"},
                        "prediction": {"make": {"value": "rheem", "confidence": 0.9}},
                    }
                )
            manifest = root / "labels.jsonl"
            manifest.write_text(
                "\n".join(json.dumps(entry) for entry in entries),
                encoding="utf-8",
            )

            with self.assertRaisesRegex(EvaluationError, "at least 40"):
                evaluate(manifest)


if __name__ == "__main__":
    unittest.main()
