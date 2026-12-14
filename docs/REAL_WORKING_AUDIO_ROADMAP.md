# MIXER 360 PRO — Real Working Audio Development Roadmap

**Project:** MIXER 360 PRO — MOBILE DIGITAL AUDIO STUDIO  
**Target branch:** `ci/build-001-apk`  
**Baseline commit:** `60f02f17d7408a6ddf8f12b261e527b399012e2f`  
**Policy:** Do not modify or merge `main` without explicit approval.

## Product outcome

Deliver a mobile audio application whose controls affect audible PCM audio, whose meters display measured signal data, and whose saved scenes/presets can be restored. A visible control is not considered implemented until it is connected to the audio signal path and verified on a physical Android device.

## Architecture decisions

### App-owned local audio (primary supported path)

Local file URI (Storage Access Framework) → Media3/ExoPlayer decoder → PCM audio processor → DSP core → Android audio output.

- Prefer Media3 with a custom `AudioProcessor` for the app-owned playback path so decoded PCM is processed before output.
- Keep DSP algorithms in a testable native C++ core, exposed through a narrow JNI interface. Evaluate Oboe for a separate low-latency live-input/output path only where the product needs it; do not introduce two competing playback pipelines without a measured requirement.
- Define channel layout, sample format (initially interleaved or clearly specified float PCM), sample rate, frame count, buffer ownership, and thread-safety contracts before JNI integration.
- Audio callbacks must not block, allocate, perform file/database/network I/O, or call UI code.
- Apply parameter changes through a thread-safe command/state handoff; smooth coefficient/gain changes to avoid clicks.
- Keep the existing Compose UI and state/persistence layers; replace the standby backend only after the PCM pipeline is verified.

### External app audio (best-effort, separate capability)

Investigate Android AudioPlaybackCapture only with explicit user consent (MediaProjection) and only for source apps/usages whose capture policy permits it. This captures a copy; it does not universally replace or intercept the source app's output. Avoid claiming system-wide EQ. Test supported sources individually and expose a clear unsupported state when capture is denied or unavailable.

### YouTube

Use an official compliant player flow. Do not extract or intercept YouTube stream audio. Do not promise that embedded YouTube playback passes through the app's DSP.

## Build gates

### 001A — Restore a reliable installable baseline
- Fix compilation regressions and keep identifiers/code symbols unchanged during localization.
- Run unit tests and assemble the debug APK in CI.
- Verify artifact upload, package ID, version, and install/launch on a physical Android device.
- Do not start audio-engine feature work on top of a failing baseline.

**Exit criteria:** CI test and APK tasks pass; APK artifact exists; clean install and launch succeed.

### 002 — PCM playback foundation
- Replace direct MediaPlayer playback with Media3/ExoPlayer for local files.
- Implement a pass-through PCM AudioProcessor first (no DSP yet).
- Prove decoded PCM reaches the processor and output remains audible.
- Verify play/pause/seek/queue/completion, audio focus, interruptions, route changes, and lifecycle cleanup.
- Add instrumentation/debug diagnostics for sample rate, channel count, frame count, underruns, and processor state.

**Exit criteria:** Local playback works through the processor with no audible regression; processor tests validate known PCM buffers.

### 003 — Native DSP core and Parametric EQ
- Add CMake/NDK and a small C++ DSP library plus JNI wrapper.
- Start with stable stereo float processing and a bypass/pass-through mode.
- Implement 4-band parametric EQ using tested biquad filters; validate frequency, gain, Q, coefficient stability, denormals, and parameter smoothing.
- Add unit tests using generated sine waves/impulse signals and compare expected gain response.
- Connect UI changes to the native processor, with clear DSP-connected/bypass/error states.

**Exit criteria:** Measured frequency response changes as expected; audible EQ on/off comparison succeeds on device; no clicks, crashes, or runaway output.

### 004 — Graphic EQ 31-band
- Implement 31-band filters with defined center frequencies, bandwidth/Q, gain limits, and headroom strategy.
- Test individual bands, combined boosts/cuts, bypass, and worst-case headroom.
- Confirm all 31 UI controls update the active audio processor.

**Exit criteria:** Frequency-response tests and device listening checks pass for all bands.

### 005 — FX engine and rack
- Implement and test each effect as an independent DSP unit before exposing it in the rack.
- Add Reverb, Delay, Chorus first; then Compressor and other approved effects.
- Connect slot type, enable, wet/dry, input/output, send/insert routing to the actual processing graph.
- Define CPU budgets and maximum concurrent effect combinations; do not claim unlimited effects.

**Exit criteria:** Every enabled slot audibly affects the signal; bypass restores dry signal; stress tests remain within device budget.

### 006 — Master path and routing
- Implement master gain, balance, compressor and limiter with safe output ceiling.
- Handle Android audio focus, route changes and device disconnects.
- Show selected output and actual connection state without implying unsupported routing control.

**Exit criteria:** No clipping beyond the designed ceiling; route changes recover without app crash or stuck audio.

### 007 — Analyzer and meters
- Derive peak/RMS, spectrum and RTA from the actual PCM path.
- Define analysis tap point and update rate; keep FFT work off the real-time audio callback.
- Verify meter values against known test signals.

**Exit criteria:** Meters and spectrum track generated and playing audio within documented tolerances.

### 008 — Presets and persistence
- Save/load EQ, FX, master and routing parameters with schema versioning.
- Validate defaults, migration, reset, malformed data and app restart.
- Ensure loaded presets are applied to the active DSP engine, not only displayed in UI.

**Exit criteria:** Saved settings restore accurately after force-stop/relaunch and affect audible output.

### 009 — External capture feasibility prototype
- Build a separate opt-in prototype using AudioPlaybackCapture and MediaProjection.
- Test only apps that permit capture; report denial and policy restrictions clearly.
- Measure delay, synchronization, feedback/double-audio risk, CPU and battery.
- Do not ship as universal system-wide processing unless a supported device/OEM integration is established.

**Exit criteria:** A documented compatibility matrix and safe opt-in demo; unsupported apps fail gracefully.

### 010 — Device QA and performance
- Test on target Samsung device and at least one additional Android device/API level.
- Run 30–60 minute playback, route changes, interruptions, background/foreground, screen lock, memory and thermal tests.
- Track underruns, latency, CPU, memory and battery; fix regressions before release.

**Exit criteria:** No critical crash/audio dropouts in the agreed test matrix; performance metrics recorded.

### 011 — Release APK
- Build reproducible release APK/AAB with correct signing and versioning.
- Verify artifact checksum, package ID, install/upgrade path and release notes.
- Publish only after all required gates pass and user approves release/merge.

## Mandatory engineering rules

1. Work only on `ci/build-001-apk` or feature branches created from it.
2. Never push to, modify, or merge `main` without explicit approval.
3. Every build must run CI tests and APK assembly; do not skip tests to manufacture a green build.
4. Never report DSP connected unless PCM is flowing through the processor and verified.
5. Never fabricate CPU, latency, peak, RMS, RTA or spectrum values.
6. Keep a bypass and safe output ceiling throughout DSP development.
7. Add tests with every DSP unit; use synthetic signals as well as physical-device listening.
8. Treat external capture as optional and policy-limited, not as a guaranteed system-wide EQ.
9. Keep each milestone small, reviewable and reversible.

## Immediate next action

Fix the two accidental Kotlin identifier corruptions in the mini-player and dashboard, run CI again, and inspect any subsequent failures before changing audio architecture. The current Build 001 failure is a Kotlin unresolved-reference error; the Google Services missing-file message is currently a warning under the configured strategy, not the reported compilation failure.
