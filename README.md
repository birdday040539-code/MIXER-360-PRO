# MIXER 360 PRO — Mobile Digital Audio Studio

**MIXER 360 PRO** is a Mobile Digital Audio Studio inspired by professional hardware digital mixing consoles (such as the Behringer X32), engineered in Kotlin and Jetpack Compose with a strict separation between the UI layer and the real-time DSP Audio Engine layer.

## Architecture & Honesty Contract

- **Real-Time Float32 DSP Engine (`AndroidAudioDspEngine`)**: Decodes local audio tracks via `MediaExtractor` + `MediaCodec` PCM Float32 (plus built-in Console Oscillator test tones: 440 Hz, 1 kHz, Pink Noise, Chord Pad) and processes all 10 console stages through `RealTimeDspProcessor` before outputting to `AudioTrack` (with `AudioDeviceInfo` preferred output routing).
- **Honest Backend Reporting**: Reports `"Kotlin Float32 AudioTrack DSP (Oboe C++ Upgrade Ready)"` when running — never claiming C++/Oboe is active unless a native JNI Oboe engine is bound.
- **No Fake Telemetry**: Analyzer and Dashboard meters display real measurements from `FftAnalyzer` when audio is active, or explicitly show `WAITING FOR AUDIO INPUT` when idle.
- **Policy-Compliant YouTube Playback**: YouTube playback uses an embedded iframe player without extracting audio streams or claiming internal DSP processing on YouTube audio.

## 9 Studio Pages

1. **Page 01 — Dashboard (`DashboardScreen`)**: Console branding, Audio Engine Connect/Standby toggle, Console Oscillator test generator, live Input/Output & Master meters, Current Music card, EQ & FX Rack summaries, real CPU/Latency telemetry, and Quick Access matrix.
2. **Page 02 — Music Player (`MusicPlayerScreen`)**: SAF local music library routed through the Float32 DSP Engine, playback queue, Play/Pause/Prev/Next/Seek/Repeat/Shuffle controls, Output device list (`AudioManager`), and policy-compliant YouTube iframe embed player.
3. **Page 03 — Parametric EQ (`ParametricEqScreen`)**: 4-Band PEQ (`LOW`, `LOW MID`, `HIGH MID`, `HIGH`) with Freq, Gain, Q, Enable, HPF/LPF, real-time mathematical biquad curve graph with touch dragging, presets, and reset.
4. **Page 04 — Graphic EQ (`GraphicEqScreen`)**: 31-Band ISO 1/3-octave equalizer (`20 Hz` – `20 kHz`, `±15 dB`) with Flat/Reset/Presets/Bypass, scrollable portrait fader bank, and full-width 31-band landscape layout.
5. **Page 05 — FX Rack (`FxRackScreen`)**: 8-slot Hybrid FX Rack (Hall Reverb, Room Reverb, Stereo Delay, Chorus, Flanger/Phaser, Compressor, Exciter/Saturation, Multiband Dynamics) with Insert/Send mode, Input/Output, Wet/Dry, Send/Return, FX Library switcher, and Edit trigger.
6. **Page 06 — FX Editor (`FxEditorScreen`)**: Slot switcher (`FX 1–8`), Insert vs. Send/Return routing + Send/Return level controls, dynamic parameter encoders tailored to each FX type, Wet/Dry/Input/Output/Mix, FX presets, A/B Compare banks, Reset, and Bypass.
7. **Page 07 — Analyzer (`AnalyzerScreen`)**: Live Radix-2 FFT spectrum curve, 31-band ISO RTA, Peak/RMS meters, Stereo correlation bar, Phase goniometer scope, Clipping latch/reset, Console Oscillator controls, and `WAITING FOR AUDIO INPUT` standby indicator.
8. **Page 08 — Master Mixer (`MasterMixerScreen`)**: Master volume fader, Mute/Dim, Stereo Balance with Center (`C`) reset, Master EQ status, Master Bus Compressor, Brickwall Limiter, Output Bus routing, Output Device selector, and Master Bypass.
9. **Page 09 — Presets & Settings (`PresetSettingsScreen`)**: Room-backed Preset & Scene Save/Load/Rename/Delete, DataStore-backed Audio & UI Settings, DSP pipeline overview, and About MIXER 360 PRO.

## Project Structure (`app/src/main/java/com/example/`)

- `audio/interfaces/` — `AudioEngineInterface`, `AnalyzerDataInterface`, `AudioDeviceInterface`
- `audio/models/` — `DspConfiguration`, `EqModels`, `FxModels`, `MasterAndAnalyzerModels`, `MusicModels`, `AudioPipelineModels`
- `audio/engine/` — `AndroidAudioDspEngine`, `RealTimeDspProcessor`, `FftAnalyzer`, `EqMath`, `FxLibrary`, `StandbyAudioEngine`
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
