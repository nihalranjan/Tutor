# Tutor

An AI tutor for Android and desktop where the language model runs **on the student's device**, so
3 to 4 hours of daily use cost nothing per question. Chapters, questions and student records come
from the online backend; only the AI inference is local.

Architecture and roadmap: [Offline AI Tutor: Architecture and Phased Plan](https://claude.ai/artifact/FBGVVZaKuBgZ3eHxxpkD2V).

## Modules

| Module | What it is |
| --- | --- |
| `core` | Kotlin Multiplatform logic shared by every app and the server: model tiers and download, the llama.cpp engine, level- and language-aware prompts (English, Hindi, Hinglish), mastery tracking, adaptive quiz, whiteboard format. |
| `app` | Compose Multiplatform UI for desktop and Android: model setup, home, tutor chat with animated whiteboard, adaptive practice. |
| `androidApp` | The Android application shell. Builds the llama.cpp JNI library with the NDK. The model is **not** in the APK; it downloads after install. |
| `server` | Ktor backend: model manifest, chapters, questions, content search, quiz attempts and student progress. Seeded with CBSE Class 10 Maths, Quadratic Equations. |
| `native` | JNI bridge (`src/tutor_llama.cpp`) and llama.cpp as a pinned git submodule. |

## Run it

```bash
git clone --recursive https://github.com/nihalranjan/Tutor.git
cd Tutor

# 1. Backend (port 8080)
./gradlew :server:run

# 2. Desktop app: builds the native library with CMake, then opens the window
./gradlew :app:run
```

On first launch the app shows the model setup screen. Until the model files are hosted on the
CDN, choose **Use a model file already on this computer** and pick a GGUF file, for example
`Qwen3-1.7B-Q4_K_M.gguf` from Hugging Face.

Android: open the project in Android Studio (with the NDK installed) and run `androidApp`, or
`./gradlew :androidApp:assembleDebug`. The emulator reaches the local backend at `10.0.2.2:8080`.

### Testing on a real phone

1. Download the `tutor-debug-apk` artifact from the latest CI run and install it (allow installs
   from unknown sources).
2. Run `./gradlew :server:run` on your PC. It prints addresses such as `http://192.168.1.5:8080`.
3. With the phone on the same Wi‑Fi, open **AI model** in the app, tap **Change** (or **Retry**
   when offline), enter that address and tap **Connect**. Allow the server through your PC's firewall
   if it can't connect.
4. Copy a small GGUF model to the phone (e.g. `Qwen3-0.6B-Q4_K_M.gguf` or `Qwen3-1.7B-Q4_K_M.gguf`),
   then tap **Use a model file already on this phone**. The app copies it into its own storage once.

Requirements: JDK 17+, CMake 3.22+, a C++17 compiler; Android SDK + NDK for the Android build.

## Hands-free voice

Students can talk to the tutor and answer quizzes by voice, in English, Hindi or Hinglish, fully
offline:

- **Listening:** whisper.cpp, built into the same native library as llama.cpp and sharing its ggml.
  The speech model (Whisper small, about 190 MB; base, about 60 MB, on phones under 4 GB RAM) is
  downloaded in the app from **AI model → Download voice**.
- **Speaking:** the device's own offline voices: Android TextToSpeech (hi-IN, en-IN), `say` on
  macOS, Windows speech, `espeak-ng` on Linux. Maths is read aloud naturally ("x squared minus 5x").
- **Hands-free:** after each reply the tutor listens again. It stops after four silent turns to
  save battery.
- **Commands:** "next question" / "agla sawal", "option B", "my answer is minus 1.5", "hint do",
  "phir se", "ruko", "board dikhao", "Hindi mein samjhao", "start quiz", "go home", "stop listening".
  Anything else in the tutor goes to the AI as a question.

## Tests

```bash
./gradlew :core:desktopTest :server:test   # logic, download/resume/checksum, API
./gradlew :app:desktopTest                 # renders every screen to app/build/screenshots
```

CI runs both, builds the debug APK, and uploads the screenshots and APK as artifacts.

## Design

UI follows the UI/UX Pro Max design system for education (indigo for focus, orange for calls to
action, 16 sp body text, 48 dp+ touch targets, 4.5:1 contrast, motion that respects meaning).
The design skills used to build it live in `.claude/skills`; restore the Taste skill with `npx skills experimental_install` (from `skills-lock.json`).
