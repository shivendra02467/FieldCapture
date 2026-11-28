# FieldCapture assignment TODO

This TODO tracks the requirements in [Hands-Free Field Capture on AI Glasses](./Hands-Free%20Field%20Capture%20on%20AI%20Glasses.txt).

**Status:** `[x]` implemented/documented, `[~]` partial, `[ ]` still to do. Passing MockDeviceKit/synthetic tests does not establish real-scene accuracy.

## Core requirements

### 1. DAT integration and device lifecycle

- [x] DAT registration, permissions, session/stream lifecycle, MockDeviceKit pairing, pause/resume, stop, and disconnect recovery are implemented.
- [x] Instrumentation coverage for MockDeviceKit lifecycle and recovery is recorded in [evaluation-report.md](./docs/evaluation-report.md).
- [ ] Run a complete walk-through on real glasses and record any differences from MockDeviceKit.

### 2. Voice commands

- [x] Nameplate, damage-with-room/surface, and free-text note commands are implemented; note punctuation is flexible.
- [x] The app selects its speech route automatically, shows the active route while listening, and explains phone-microphone fallback.
- [ ] Re-run the command-to-saved-job flow on the updated phone build after the UI simplification.
- [ ] Validate recognition across real walk-through noise and speaking styles.

### 3. Capture quality

- [x] On-device checks flag dark, blurry, and poorly framed captures and prompt for a retake.
- [x] Provisional thresholds and the quality-check approach are documented in the README.
- [ ] Evaluate and tune thresholds on the required real-frame set; current thresholds are not calibrated.

### 4. Extraction and confidence

- [x] Nameplate OCR, damage room/surface fields, note structuring, and per-field confidence/source fields are implemented.
- [x] Damage type and rough dimensions can be enriched from a spoken note.
- [ ] Validate extraction and confidence against hand-labeled real captures; confidence values are currently heuristic, not calibrated probabilities.

### 5. Job record and estimate items

- [x] A versioned JSON schema, local job/evidence persistence, per-job public export folders, and 12 draft line-item codes are implemented.
- [x] A quantity can be calculated from two explicit, unit-bearing dimensions stated by the technician.
- [ ] Review real job records and line-item suggestions with a domain expert before relying on them for estimating.

### 6. Evaluation

- [x] An evaluation tool and report template calculate per-field accuracy and summarize failures.
- [ ] Capture and label at least 40 unique permitted real frames, including 10 nameplates and 10 low-light frames.
- [ ] Run the evaluation, publish per-field results, and document the five worst failures and their causes.

### 7. Bad connectivity

- [x] Jobs are saved locally and queued for WorkManager upload with network constraints and retry behavior.
- [ ] Demonstrate queued capture and successful upload after connectivity returns; document observed recovery behavior.

## Stretch goals

- [~] **Size without depth — partial experiment only:** the app computes a rectangular area from dimensions a technician speaks. This is not an image-based estimate and does not complete the assignment stretch goal.
- [ ] For a defensible size-without-depth result, compare estimates against tape-measure ground truth and report the error on real scenes.
- [ ] **Glasses vs. phone comparison:** not implemented or evaluated.
- [ ] **Sensor prototype:** a camera-aligned time-of-flight sensor is proposed in the research memo; no prototype or sensor data is included.
- [ ] **Cost and latency:** no per-job latency measurement or before/after improvement experiment is included.

## Deliverables

- [~] **Code:** the Android project is present and builds locally. This workspace has no configured Git remote or commit history; publishing a cloneable GitHub repository remains outstanding.
- [x] **README:** setup instructions, architecture diagram, assumptions, and two-week follow-up are present.
- [ ] **Demo video:** record a short walkthrough from the submitted build, including a caught failure and recovery.
- [~] **Evaluation report:** tooling and evaluation instructions are present; the required real test set, metrics, and failure analysis are not.
- [~] **Research memo:** the memo describes SDK limitations and proposes hardware; more original findings and evidence are needed.
- [ ] **Sample outputs:** generate three JSON job records from real, permitted walk-throughs.

## Live-session preparation

- [ ] Prepare a maximum-five-minute demo from the submitted build, including one caught failure and recovery.
- [ ] Be ready to explain the architecture, the hardest implementation decision, and what MockDeviceKit cannot simulate.
- [ ] Practice adding a fourth voice command end to end during the live change.
- [ ] Reproduce one real evaluation failure and prepare to diagnose/fix it or explain the tradeoff.
- [ ] Be ready to explain the first hardware change and a week-one validation plan with technicians.

## Ground rules

- [x] No fabricated frames, accuracy numbers, failures, demo footage, or real job outputs are claimed.
- [ ] Use only personally captured scenes and property with permission; do not film people.
- [ ] Keep any credentials and permitted capture evidence out of version control.

## Current product simplification

- [x] The technician flow uses one speech route automatically instead of exposing microphone/injected-source choices.
- [x] The walk screen keeps the primary listening action, a single finish/close action, brief command help, and a compact latest-capture status. Detailed job data remains in the saved JSON rather than filling the walk screen.
