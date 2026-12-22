# VoxPro — AI Voice Recorder & Audio Studio

A native Android voice recorder built with Kotlin, Jetpack Compose, Material 3, Room Database, DataStore Preferences, `AudioRecord` / `MediaRecorder`, and a chunked PCM DSP studio.

## Key Features
- **Live Recording Engine**:
  - Lossless uncompressed **WAV (16-bit PCM)** via `AudioRecord` with real-time RMS/dB/peak waveform capture.
  - Compressed **M4A (MPEG-4 AAC)** and **AAC (ADTS)** via `MediaRecorder` with live amplitude monitoring.
  - True **pause/resume**, live **bookmark markers**, and editable titles during capture.
  - **Foreground Microphone Service** (`RecordingService`) with `WakeLock` and persistent notification showing elapsed time and **Pause/Resume** + **Stop & Save** controls.
  - Audio focus interruption handling (incoming calls auto-pause), Bluetooth/wired mic disconnect fallback, and `StatFs` low-storage safety guard.
- **6 Capture Modes**: Standard Voice, Meeting, Interview, Lecture, Music, and Personal Voice Notes.
- **Audio Player**: Interactive waveform scrubber with bookmark pins, speeds (`0.5x`–`2x`), skip ±10s, file info sheet, SAF export, and `FileProvider` share.
- **Non-Destructive Audio Editor**: Chunked Trim, Cut Selection, Split into two files, Merge (with linear resampling), Undo/Redo, and explicit confirmation before overwriting originals.
- **DSP Enhancement Studio**: High-pass rumble cut, soft noise-floor reduction, 5-band EQ (Bass, Low-Mid, Mid, Presence, Treble), Voice Presence boost, Dynamic Compressor, Peak Normalization, Soft Peak Limiter, Fade In/Out, 3 presets (`Natural Voice`, `Clear Speech`, `Studio Voice`), and instant **A/B Original vs Enhanced** comparison.
- **AI Assistant**:
  - Routed through `AiRepository`. Cloud Gemini AI requires enabling **Firebase AI Logic**; because Firebase setup was declined, cloud analysis currently returns clearly labeled **sample preview** output.
  - Includes real **Android on-device `SpeechRecognizer`** dictation where supported.
  - Exports real **TXT** and native **`PdfDocument` PDF** reports via Storage Access Framework or Share Sheet.
- **Privacy & Settings**: Local-first private storage, zero ads, no hidden/covert recording, optional SHA-256 hashed 4-digit PIN app lock, theme switching (Obsidian Dark default / Daylight Light / System), microphone input picker, format, sample rate (16/44.1/48 kHz), and quality selection.

## Build Instructions
1. Open the project in Android Studio.
2. Ensure JDK 17+ and Android SDK are installed.
3. Build Debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```
4. Release builds are configured with signing configs managed by the environment (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`).
