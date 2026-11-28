# FieldCapture evaluation status

## Status: real-frame evaluation not run

There is no user-captured, permission-cleared frame set in this workspace. The required minimum of 40 unique real frames (including at least 10 nameplates and 10 low-light frames) has therefore not been evaluated. No per-field accuracy, five-worst-failure list, demo footage, or real job JSON has been invented.

The quality thresholds in the app are initial engineering heuristics, not measurements from a representative test set. Confidence values are rule-based and must not be interpreted as calibrated probabilities.

## Run the evaluation with real captures

Create a JSONL manifest with one entry per unique image. Paths are relative to the manifest. Each entry must include:

- `frame`: path to a non-empty image captured from a permitted walk-through
- `category`: use `nameplate` for nameplate examples
- `low_light`: `true` for low-light examples
- `ground_truth`: hand-checked field values
- `prediction`: each predicted field as `{ "value": ..., "confidence": ... }`
- `failure_cause`: required when any predicted field differs from ground truth

Then run:

```bash
python3 tools/evaluate_fieldcapture.py path/to/real-captures.jsonl \
  --output docs/evaluation-results.json
```

The evaluator rejects missing/empty or duplicate frame files, fewer than 40 frames, fewer than 10 nameplates or low-light frames, invalid confidence values, and wrong predictions without a failure cause. It reports per-field exact-match accuracy, mean confidence split by correctness, and up to five lowest-confidence failures. Inspect the resulting report against the original images before publishing it.

## Automated software checks

The following checks passed during implementation:

- `:app:testDebugUnitTest` — Android unit tests.
- `:app:compileDebugAndroidTestKotlin` — instrumentation source compiles.
- `python3 -m unittest discover -s tools` — 3 Python tests.
- `:app:connectedDebugAndroidTest` — all 26 instrumentation tests passed on an I2207 phone running Android 15 (API 35). The suite exercises MockDeviceKit registration/device state, session and stream lifecycle, disconnect recovery, photo/video controls, recording, and the FieldCapture dialog.

The connected tests use MockDeviceKit and synthetic feeds; they do not validate actual glasses camera/speech performance or the FieldCapture command-to-record pipeline against real scenes. A physical-glasses walk-through and the real-frame evaluation above are still outstanding.
