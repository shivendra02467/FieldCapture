# Research memo: Field estimation on Meta glasses

## Finding

Meta glasses can provide useful first-person evidence, but the DAT camera stream is not a calibrated measurement feed. The official camera-processing guide says the glasses crop the sensor image to 9:16, correct lens distortion, stabilize the image, and encode HEVC; Bluetooth bandwidth management can lower resolution and frame rate and increase compression. A requested stream quality therefore does not guarantee consistent per-frame detail. These transformations matter for OCR, blur/framing thresholds, and any pixel-to-size conversion.

The current app can attach photos to a job and extract labeled nameplate text with bundled on-device ML Kit. It does not infer a damaged area's physical dimensions from pixels. The room and surface are spoken, while damage type and rough dimensions are only heuristically populated from a follow-up note. This is intentional: a monocular image without known scale, camera calibration, surface pose, or depth cannot support a defensible area estimate. The generated estimate codes are suggestions, not priced work orders.

## SDK details that change the product

- A `DeviceSession` is fire-and-forget on start; capabilities must be attached after `STARTED`, and a stopped session is terminal. Reconnect therefore requires a new session and reattaching state, not restarting the old object.
- The v1.1 Speech capability is explicitly development/beta-only and unsupported in production release channels. It needs the DAT microphone permission and reports both typed errors and lifecycle state; the capability may stop without an error. FieldCapture uses a phone-recognition fallback when DAT Speech is unavailable.
- MockDeviceKit includes MockSpeechKit for injected transcripts and a live host-microphone source. FieldCapture uses the live source automatically and shows the active route only while listening. The live source uses the host phone microphone and platform speech recognition; the injection API remains available for automated testing rather than adding a manual mode to the technician screen. If Mock/DAT Speech cannot start, the UI identifies the fallback to the direct phone recognizer.
- The mock stream can exercise camera lifecycle and recorded media, but it does not validate field accuracy, real glasses camera handling, Bluetooth performance, or environmental microphone behavior.

The public references explain the API contract, but they do not supply this app's calibration data, scene-specific OCR accuracy, or a validated relationship between the delivered frame and physical dimensions. The current thresholds are provisional. The app can calculate a rectangular area from dimensions explicitly stated in a note, but this is not visual/depth sensing and has not been compared with tape-measure ground truth. No real glasses, user scenes, or labeled frame set were available during implementation, so this memo makes no empirical accuracy or latency claim.

For the size estimate, pixel dimensions alone were rejected because the stream has no known physical scale. Phone AR depth was also rejected because it is not guaranteed to align with the glasses-camera frame; a fiducial marker could supply scale but would require carrying and positioning a reference object. The implemented option reuses the hands-free note flow: the technician states both dimensions with units, and the app labels the rectangular square-foot result as calculated from reported dimensions. This avoids extra hardware and capture steps, but remains an unvalidated, technician-reported estimate.

## First hardware change

I would prototype a camera-aligned short-range time-of-flight sensor on the safety-glasses frame. Range plus a calibrated camera transform would provide a scale cue for approximate damage-area estimates; it would still need validation for angled, irregular, reflective, or partially occluded surfaces. A diffused work light would be a useful next change for dark-cupboard captures, but it does not solve the scale ambiguity.

## References

- [DAT camera stream processing](https://wearables.developer.meta.com/docs/develop/dat/camera-stream-processing/)
- [DAT streaming and bandwidth behavior](https://wearables.developer.meta.com/docs/develop/dat/streaming/)
- [Android Speech API v1.1](https://wearables.developer.meta.com/docs/reference/android/dat/1.1/com_meta_wearable_dat_speech_speech)
- [Android DeviceSession API v1.1](https://wearables.developer.meta.com/docs/reference/android/dat/1.1/com_meta_wearable_dat_core_session_devicesession)
