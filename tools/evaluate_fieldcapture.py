#!/usr/bin/env python3
"""Evaluate FieldCapture predictions against a hand-labeled real-frame JSONL manifest."""

from __future__ import annotations

import argparse
import json
import sys
from collections import defaultdict
from datetime import datetime, timezone
from pathlib import Path
from typing import Any


class EvaluationError(ValueError):
    pass


def _read_manifest(path: Path) -> list[dict[str, Any]]:
    entries: list[dict[str, Any]] = []
    try:
        lines = path.read_text(encoding="utf-8").splitlines()
    except OSError as error:
        raise EvaluationError(f"Cannot read manifest {path}: {error}") from error

    for line_number, line in enumerate(lines, start=1):
        if not line.strip():
            continue
        try:
            entry = json.loads(line)
        except json.JSONDecodeError as error:
            raise EvaluationError(f"Invalid JSON on line {line_number}: {error}") from error
        if not isinstance(entry, dict):
            raise EvaluationError(f"Line {line_number} must be a JSON object.")
        entries.append(entry)
    return entries


def _normalized(value: Any) -> str | None:
    if value is None:
        return None
    return " ".join(str(value).strip().casefold().split())


def evaluate(manifest_path: Path) -> dict[str, Any]:
    manifest_path = manifest_path.resolve()
    entries = _read_manifest(manifest_path)
    if len(entries) < 40:
        raise EvaluationError(f"Need at least 40 unique frames; found {len(entries)}.")

    frame_paths: set[Path] = set()
    nameplate_count = 0
    low_light_count = 0
    metrics: dict[str, dict[str, Any]] = defaultdict(
        lambda: {"correct": 0, "total": 0, "correct_confidence": [], "wrong_confidence": []}
    )
    failures: list[dict[str, Any]] = []

    for index, entry in enumerate(entries, start=1):
        frame_value = entry.get("frame")
        if not isinstance(frame_value, str) or not frame_value.strip():
            raise EvaluationError(f"Entry {index} has no frame path.")
        frame_path = (manifest_path.parent / frame_value).resolve()
        if not frame_path.is_file() or frame_path.stat().st_size == 0:
            raise EvaluationError(f"Entry {index} references a missing or empty frame: {frame_value}.")
        if frame_path in frame_paths:
            raise EvaluationError(f"Frame is listed more than once: {frame_value}.")
        frame_paths.add(frame_path)

        if entry.get("category") == "nameplate":
            nameplate_count += 1
        if entry.get("low_light") is True:
            low_light_count += 1

        ground_truth = entry.get("ground_truth")
        predictions = entry.get("prediction")
        if not isinstance(ground_truth, dict) or not isinstance(predictions, dict):
            raise EvaluationError(f"Entry {index} needs ground_truth and prediction objects.")
        if not ground_truth:
            raise EvaluationError(f"Entry {index} has no labeled fields.")

        for field, expected in ground_truth.items():
            prediction = predictions.get(field, {})
            if not isinstance(prediction, dict):
                raise EvaluationError(f"Entry {index} prediction for {field!r} must be an object.")
            actual = prediction.get("value")
            confidence = prediction.get("confidence", 0.0)
            if (
                isinstance(confidence, bool)
                or not isinstance(confidence, (int, float))
                or not 0.0 <= confidence <= 1.0
            ):
                raise EvaluationError(
                    f"Entry {index} confidence for {field!r} must be a number from 0 to 1."
                )
            correct = _normalized(expected) == _normalized(actual)
            metric = metrics[field]
            metric["total"] += 1
            if correct:
                metric["correct"] += 1
                metric["correct_confidence"].append(float(confidence))
            else:
                metric["wrong_confidence"].append(float(confidence))
                cause = entry.get("failure_cause")
                if not isinstance(cause, str) or not cause.strip():
                    raise EvaluationError(
                        f"Entry {index} has a wrong {field!r} value; annotate failure_cause."
                    )
                failures.append(
                    {
                        "frame": frame_value,
                        "field": field,
                        "expected": expected,
                        "predicted": actual,
                        "confidence": float(confidence),
                        "cause": cause.strip(),
                    }
                )

    if nameplate_count < 10:
        raise EvaluationError(f"Need at least 10 nameplate frames; found {nameplate_count}.")
    if low_light_count < 10:
        raise EvaluationError(f"Need at least 10 low-light frames; found {low_light_count}.")

    field_accuracy = {}
    for field, metric in sorted(metrics.items()):
        total = metric["total"]
        field_accuracy[field] = {
            "correct": metric["correct"],
            "total": total,
            "accuracy": metric["correct"] / total,
            "mean_confidence_when_correct": _mean(metric["correct_confidence"]),
            "mean_confidence_when_wrong": _mean(metric["wrong_confidence"]),
        }

    failures.sort(key=lambda failure: (failure["confidence"], failure["frame"], failure["field"]))
    return {
        "generated_at": datetime.now(timezone.utc).isoformat(),
        "manifest": manifest_path.name,
        "frame_count": len(frame_paths),
        "nameplate_frame_count": nameplate_count,
        "low_light_frame_count": low_light_count,
        "field_accuracy": field_accuracy,
        "worst_failures": failures[:5],
        "failure_count": len(failures),
    }


def _mean(values: list[float]) -> float | None:
    return sum(values) / len(values) if values else None


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest", type=Path, help="JSONL labels and predictions for real frames")
    parser.add_argument("--output", type=Path, help="Write the complete report as JSON")
    args = parser.parse_args()
    try:
        report = evaluate(args.manifest)
    except EvaluationError as error:
        print(f"Evaluation failed: {error}", file=sys.stderr)
        return 2

    rendered = json.dumps(report, indent=2, ensure_ascii=False)
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(rendered + "\n", encoding="utf-8")
    print(rendered)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
