# MIXER 360 PRO — Build 001 (UI Framework)

**MIXER 360 PRO** is a Mobile Digital Audio Studio inspired by professional hardware digital mixing consoles (such as the Behringer X32), engineered in Kotlin and Jetpack Compose with a strict separation between the UI layer and the DSP-ready Audio Engine interface layer.

## Build 001 Scope & Honesty Contract

Build 001 delivers the complete 9-page studio UI framework, persistent state/preset/scene storage, mathematical EQ response curves, and DSP-ready Kotlin interfaces.

- **Audio Engine Status:** Explicitly reports **`NOT CONNECTED`** in Build 001 (`StandbyAudioEngine`). No fake CPU, latency, spectrum, or signal-meter telemetry is generated.
- **Music Player:** Local audio files are picked via Android Storage Access Framework (SAF) and previewed via standard Android `MediaPlayer`. YouTube playback uses policy-compliant official embedding without audio stream extraction or DSP claims.

## 9 Studio Pages

1. **Page 01 — Dashboard (`DashboardScreen`)**: Console branding, Audio Engine `NOT CONNECTED` status, Input/Output standby meters, Master level, Current Music card, EQ & FX Rack summaries, CPU/Latency standby telemetry, and Quick Access matrix.
2. **Page 02 — Music Player (`MusicPlayerScreen`)**: SAF local music library, playback queue, Play/Pause/Prev/Next/Seek/Repeat/Shuffle controls, Output device list (`AudioManager`), and policy-compliant YouTube embed player.
3. **Page 03 — Parametric EQ (`ParametricEqScreen`)**: 4-Band PEQ (`LOW`, `LOW MID`, `HIGH MID`, `HIGH`) with Freq, Gain, Q, Enable, HPF/LPF, real-time mathematical biquad curve graph with touch dragging, presets, and reset.
4. **Page 04 — Graphic EQ (`GraphicEqScreen`)**: 31-Band ISO 1/3-octave equalizer (`20 Hz` – `20 kHz`, `±15 dB`) with Flat/Reset/Presets/Bypass, scrollable portrait fader bank, and full-width 31-band landscape layout.
5. **Page 05 — FX Rack (`FxRackScreen`)**: 8-slot Hybrid FX Rack (Hall Reverb, Room Reverb, Stereo Delay, Chorus, Flanger/Phaser, Compressor, Exciter/Saturation, Multiband Dynamics) with Insert/Send mode, Input/Output, Wet/Dry, Send/Return, FX Library switcher, and Edit trigger.
6. **Page 06 — FX Editor (`FxEditorScreen`)**: Slot switcher (`FX 1–8`), dynamic parameter encoders tailored to each FX type, Wet/Dry/Input/Output/Mix, FX presets, A/B Compare banks, Reset, and Bypass.
7. **Page 07 — Analyzer (`AnalyzerScreen`)**: Spectrum, 31-band RTA, Peak/RMS meters, Stereo correlation, Phase goniometer scope, Clipping indicators, and explicit `WAITING FOR AUDIO INPUT` standby status.
8. **Page 08 — Master Mixer (`MasterMixerScreen`)**: Master volume fader, Mute/Dim, Stereo Balance, Master EQ status, Master Bus Compressor, Brickwall Limiter, Output Bus routing, Output Device selector, and Master Bypass.
9. **Page 09 — Presets & Settings (`PresetSettingsScreen`)**: Room-backed Preset & Scene Save/Load/Rename/Delete, DataStore-backed Audio & UI Settings, DSP pipeline overview, and About MIXER 360 PRO.

## Project Architecture (`app/src/main/java/com/example/`)

- `audio/interfaces/` — `AudioEngineInterface`, `AnalyzerDataInterface`, `AudioDeviceInterface`
- `audio/models/` — `DspConfiguration`, `EqModels`, `FxModels`, `MasterAndAnalyzerModels`, `MusicModels`, `AudioPipelineModels`
- `audio/engine/` — `StandbyAudioEngine`, `EqMath`, `FxLibrary`
- `data/local/` — `MixerDatabase` (Room), `SettingsDataStore` (DataStore Preferences)
- `data/repository/` — `MixerRepository`, `AudioDeviceRepository`, `LocalAudioPlayerController`
- `ui/state/` — `MixerUiState`, `MixerViewModel`
- `ui/navigation/` — `MixerPage`, `MixerConsoleApp`
- `ui/components/` — `ConsoleComponents` (Faders, Knobs, Meters), `MiniMusicPlayer`
- `ui/pages/*` — Modular screen packages for Pages 01–09
- `ui/theme/` — `Color.kt`, `Type.kt`, `Theme.kt`

## Build & Run

```bash
./gradlew assembleDebug
./gradlew :app:testDebugUnitTest
```

## Build 002 Roadmap (C++ / Oboe DSP Integration)

1. Add `CMakeLists.txt` + Google **Oboe** (`AAudio` / `OpenSL ES`) C++ audio callback engine.
2. Implement `OboeNativeAudioEngine : AudioEngineInterface, AnalyzerDataInterface` via JNI, binding directly to the existing `MixerViewModel` parameter contracts without rewriting the UI layer.
3. Wire real-time FFT + 31-band RTA + Peak/RMS/Phase ring buffers from the C++ audio thread to `AnalyzerDataInterface.analyzerSnapshot`.
4. Route local audio decoder PCM frames into Stage 1 (`Audio Input`) of the 10-stage DSP pipeline.
