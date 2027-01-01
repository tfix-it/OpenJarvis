# OpenJarvis Android Companion

Native Android companion app for [OpenJarvis](https://github.com/open-jarvis/OpenJarvis), built with **Kotlin**, **Jetpack Compose**, and **Material 3**.

## Features

- **Streaming Chat & Persistent History** — Connects to `POST /v1/chat/completions` with real-time SSE token streaming, stop/cancel, copy, complexity/engine/latency chips, a model picker modal backed by `GET /v1/models`, and local Room multi-conversation persistence (auto-titled threads, switch, new chat, rename, and delete).
- **Operators & Tasks** — Lists managed agents (`GET /v1/managed-agents`), filters by status, shows tasks/findings/memory summaries, streams real-time operator events over WebSocket (`/v1/agents/events`) with live status badges and a collapsible event feed, and triggers **Run / Pause / Resume** actions. Falls back to `GET /v1/agents` when the agent manager is not mounted.
- **Telemetry & Traces** — Displays session stats (`/v1/telemetry/stats`), energy metrics (`/v1/telemetry/energy`), cloud savings comparisons (`/v1/savings`), telemetry reset, and recent traces (`/v1/traces`) with a step-by-step trace detail screen.
- **Voice Input & TTS** — Supports both server-side speech (`/v1/speech/transcribe`, `/v1/speech/synthesize`) and on-device Android `SpeechRecognizer` / `TextToSpeech` with **Auto**, **On-device**, and **Server** engine modes, per-message read-aloud, auto-speak toggle, and adjustable speed.
- **Server Settings** — Persists Server URL, optional Bearer API key (`oj_sk_...`), default model, temperature, max tokens, custom system prompt, and voice settings via DataStore, with a live **Save & Test Connection** check (`/health`, `/v1/info`, `/v1/speech/health`, `/v1/speech/tts/health`).

## Build & Test

Requires JDK 17+ (works with JDK 21) and Android SDK API 35.

```bash
cd android
./gradlew testDebugUnitTest assembleDebug
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Connecting to OpenJarvis

Start the OpenJarvis server on your machine:

```bash
jarvis serve
```

Then in the app's **Settings** tab:
- **Android Emulator**: `http://10.0.2.2:8000` (default)
- **Physical device over USB**: run `adb reverse tcp:8000 tcp:8000` and use `http://127.0.0.1:8000`
- **Physical device over LAN**: bind your server with an API key (`OPENJARVIS_API_KEY`) and connect to `http://<host-ip>:8000` with your key entered in the API Key field.
