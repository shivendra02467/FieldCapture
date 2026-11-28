# FieldCapture

FieldCapture is an Android prototype built on Meta Wearables DAT 1.1.0. It turns voice-directed walk-through captures into a local JSON job record with photo evidence, heuristic field extraction, and draft estimate codes. It is not a production estimating system, and it does not fabricate measurements or evaluation data.

## What works

- DAT registration, camera permission, session/stream lifecycle, reconnect handling, and MockDeviceKit support.
- Voice commands: nameplate capture, damage capture with room/surface, and free-text notes. Natural phrasing is accepted (for example, `take a picture of the nameplate`, `capture damage in the kitchen on the north wall`, and `note subfloor soft by the cabinet`); the colon after `note` is optional.
- On-device capture quality checks, bundled ML Kit text recognition, private working copies plus visible public exports (photos in `Pictures/FieldCapture`, job JSON in `Downloads/FieldCapture`), and an optional network-constrained WorkManager upload queue.
- DAT on-glasses Speech on development/beta release channels. MockDeviceKit live voice input in this sample uses the Android phone microphone and Android speech recognition; MockDeviceKit can also inject deterministic speech transcripts for tests.

## Setup (about 10 minutes)

### Requirements

- Android Studio and JDK 17
- Android SDK 36
- Android 12 / API 31 or newer for installation
- Meta AI app and Developer Mode for DAT registration, or MockDeviceKit for development

### Configure and build

1. Clone the repository and open it in Android Studio, or use the Gradle wrapper.
2. Create an untracked `local.properties` in the repository root:

   ```properties
   sdk.dir=/absolute/path/to/Android/Sdk
   mwdat_application_id=0
   mwdat_client_token=0
   # Optional; leave empty to keep jobs local.
   fieldcapture_upload_url=
   ```

   The zero credentials are for Developer Mode only. For a registered production app, use the credentials from Wearables Developer Center and an HTTPS upload endpoint. Do not commit `local.properties`.
3. Build and run:

   ```bash
   ./gradlew assembleDebug
   ./gradlew installDebug
   ```

### Try the walk-through

1. Enable Developer Mode in Meta AI, or open the app's MockDeviceKit screen, enable the kit, pair Ray-Ban Meta, and power on/unfold/don the mock glasses.
2. Select a recorded HEVC video or another supported mock camera feed in the MockDeviceKit controls. Mock video feeds must already be HEVC/H.265; Android does not transcode them automatically.
3. Start a session and camera preview, then open **Field capture**.
4. Say `capture nameplate`, `capture damage in the kitchen on the north wall`, or `note subfloor soft by the cabinet`.
5. In MockDeviceKit mode, grant Android `RECORD_AUDIO` for live phone-microphone commands. DAT Speech on real glasses uses the DAT microphone permission when the app is on a supported development/beta release channel. If DAT Speech is unavailable, the UI explains and falls back to the phone microphone; while listening, the dialog displays the active speech input route.

MockDeviceKit's `MockSpeechKit` supports deterministic injected transcripts. This sample's interactive MockDeviceKit path uses the phone recognizer for live speech instead; the UI explains that distinction. Speech capability APIs are marked development/beta-only by DAT and are not supported in production release channels.

## Architecture

```mermaid
flowchart LR
  UI[Compose camera and FieldCapture UI] --> CVM[CameraViewModel\nDAT session, stream, capture, reconnect]
  UI --> FVM[FieldCaptureViewModel\ncommands, quality gate, OCR, extraction]
  CVM --> SDK[DAT SDK and MockDeviceKit]
  FVM --> OCR[Bundled on-device ML Kit]
  FVM --> Repo[Private atomic job JSON and evidence]
  FVM --> Export[Public MediaStore exports]
  Export --> Gallery[Pictures/FieldCapture]
  Export --> Downloads[Downloads/FieldCapture]
  Repo --> WM[WorkManager\nconnected-network constraint and retry]
  WM --> API[Configured multipart upload endpoint]
  API -. local development .-> Receiver[Loopback Python receiver]
```

The app keeps private working copies for reliable offline uploads and exports user-visible copies automatically. Photos appear in the `Pictures/FieldCapture` album, and job JSON appears in `Downloads/FieldCapture`; existing private jobs are exported when Field capture is opened. The JSON structure is documented in [docs/fieldcapture-job.schema.json](./docs/fieldcapture-job.schema.json). Public job records point to photos by their `Pictures/FieldCapture/...` path.

The app does not implement depth sensing or the “Size without depth” stretch goal. It only records rough dimensions when a technician states them in a note; it does not estimate area from an image or compare estimates against tape-measure ground truth. The assignment's core requirements do not require a depth sensor.

## Extraction, quality, and estimates

- **Nameplate:** bundled ML Kit OCR followed by labeled model/serial/date patterns and a known-brand match. Missing or ambiguous fields stay null.
- **Damage:** room and surface come from the voice command. Damage type and rough dimensions are heuristically extracted from a following note, not visually estimated from the photo. The note is also stored as its own record.
- **Notes:** keyword-derived issue, location, and severity fields plus the original transcript.
- **Confidence:** every extracted field includes a heuristic score and source. These scores are not calibrated accuracy probabilities.
- **Estimate items:** 12 self-defined codes are suggested by keyword match. They are draft work categories only; no prices or quantities are inferred.
- **Quality gate:** images are downsampled to 64 × 64 luminance samples. The initial heuristics flag mean luminance below 42, Laplacian variance below 80, center-edge density below 0.005, or border-edge fraction above 0.35. These are provisional starting thresholds; they have not been calibrated on real walk-through frames.

The DAT camera pipeline may crop to 9:16, correct lens distortion, stabilize, compress to HEVC, and reduce resolution or frame rate under bandwidth pressure. Do not treat image pixels as calibrated physical measurements.

The app does not implement depth sensing or the “Size without depth” stretch goal. It only records rough dimensions when a technician states them in a note; it does not estimate area from an image or compare estimates against tape-measure ground truth. The assignment's core requirements do not require a depth sensor.

## Offline upload

Jobs and evidence are saved locally even without an upload URL. To test uploads in the Android emulator:

1. Start the development receiver: `python3 tools/fieldcapture_receiver.py --host 127.0.0.1 --port 8080`.
2. Set `fieldcapture_upload_url=http://10.0.2.2:8080/upload` in `local.properties`.
3. Rebuild and capture a job. The receiver writes accepted records under `fieldcapture-uploads/`.

The receiver accepts loopback connections only and is for local development; it is not a production backend. The debug build permits cleartext HTTP for this test path. Production deployments must configure HTTPS and their own authentication, retention, and authorization policy.

## Tests and evaluation

Run the focused automated checks:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:compileDebugAndroidTestKotlin
python3 -m unittest discover -s tools
```

With an Android device or emulator attached, run MockDeviceKit instrumentation tests using `./gradlew :app:connectedDebugAndroidTest`. The current connected-device results are recorded in [docs/evaluation-report.md](./docs/evaluation-report.md).

The real-frame evaluation tool is [tools/evaluate_fieldcapture.py](./tools/evaluate_fieldcapture.py). It requires at least 40 unique, non-empty real frames, including 10 nameplates and 10 low-light frames, plus hand-entered ground truth, predictions, and a cause for each wrong field. See [docs/evaluation-report.md](./docs/evaluation-report.md). No captured scenes, accuracy numbers, failure examples, demo video, or sample job outputs are included because those must come from the user's own permitted walk-throughs.

## Cost and latency

This implementation does not call a paid vision or speech API; OCR is bundled and runs on-device. It therefore has no per-job third-party inference charge. Android's phone speech-recognition service may have its own network/data behavior. Record actual phone/device timing and costs before claiming field performance; this repository has not yet been measured on a real walk-through.

## Two-week follow-up

1. **Week 1:** capture and label the required 40+ permitted frames; run the evaluator; tune quality thresholds and confidence against the measured failures; produce three real job records and a short failure/recovery demo.
2. **Week 2:** run a five-technician usability pilot on real glasses; measure capture-to-record latency and usable-frame rate; validate reconnect/offline upload behavior; replace heuristic damage classification and code matching with reviewed domain data; prototype a camera-aligned short-range ToF sensor for defensible area estimates.

## Tooling and assumptions

Copilot SDK in VS Code was used for code exploration, implementation, and test assistance; changes were reviewed and validated with the commands above. ML Kit performs local OCR; no remote vision model is configured. The app assumes technicians will review draft fields and line items before they are used for an estimate.

Do not film people or property without permission. Keep captured evidence and credentials out of version control.
