<div align="center">

# Mary — Autonomous Android AI Agent

**Control any Android app hands-free with an animated floating cursor, 100% offline voice wake word, and multi-provider LLM APIs — no root required.**

[![Latest Release](https://img.shields.io/github/v/release/DevQissy/Mary?label=Download%20APK&color=2457D6&logo=android&logoColor=white)](https://github.com/DevQissy/Mary/releases/latest)
[![Platform](https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Wake Word](https://img.shields.io/badge/Wake%20Word-Vosk%20Offline-0EA5E9)](https://alphacephei.com/vosk/)
[![License](https://img.shields.io/badge/License-All%20Rights%20Reserved-DC2626)](LICENSE)

[**Download Latest APK (Releases)**](https://github.com/DevQissy/Mary/releases/latest)

</div>

---

## About

Most mobile AI agents require ADB, a PC host server, paid subscriptions, or root access. **Mary** runs **100% natively on Android**:

- **Zero root & zero PC required** — controls apps directly via Android's `AccessibilityService` (`dispatchGesture`, live UI tree inspection, and optional Vision screenshots).
- **Free & flagship LLM APIs** — connect your own free key from **Google Gemini**, **Groq**, or **OpenRouter**, or switch anytime to **DeepSeek**, **xAI Grok**, or **Anthropic Claude**.
- **Visible agent cursor** — watch Mary glide across the screen, tap with ripple feedback, swipe with drag trails, and display concise color-coded status in a borderless capsule above the pointer.
- **Keyless offline wake word** — powered by **Vosk** (`vosk-android`), listening on-device with no internet or third-party wake-word license key required.
- **Anti-spam ActionGuard** — verifies UI state transitions after every step and automatically blocks duplicate comment or message submissions.

---

## Download & Install

Ready-to-install APK builds are published under [**GitHub Releases**](https://github.com/DevQissy/Mary/releases/latest):

1. Download the latest APK from [**Releases (`v1`)**](https://github.com/DevQissy/Mary/releases/latest) and install it on your Android device (**Android 7.0+ / API 24+**, Android 11+ recommended for Vision mode).
2. Open **Mary → Settings** (top-right gear icon), select a preset (e.g., **Gemini 2.5 Flash**), paste your API key, and tap **Test Connection**.
   - Tap the **`?`** icon in the **AI Model Configuration** card for direct links to official provider consoles.
3. On the main screen, tap **Screen Control** and enable **Mary — Smart Screen Control** in Android Accessibility Settings.
   - *Android 13+ sideload note:* If Android restricts the Accessibility toggle, open **App Info → Mary → ⋮ (top right) → Allow restricted settings**.
4. Issue a command via text, microphone, floating cursor, or enable **Offline Voice Wake Word**.

---

## Key Features

| Category | Capabilities |
|---|---|
| **Autonomous UI Control** | `tap`, `long_press`, `swipe`, `type` (with optional IME submit), `open_app` (fuzzy app launcher), `back`, `home`, `recents`, `wait`, `done`, `fail` |
| **Unified Floating Cursor** | Single draggable vector cursor (`TYPE_ACCESSIBILITY_OVERLAY`), smooth interpolated motion, tap ripples, swipe trails, auto-hiding top status capsule, and bottom `×` drag-to-dismiss target |
| **Voice-First UX** | Offline **Vosk** wake-word foreground service + compact animated audio-frequency capsule directly above the cursor + Telegram-style animated voice waveform inside the app composer |
| **Multi-Provider LLM Engine** | Native REST clients for **Google Gemini**, **Anthropic Claude**, and **OpenAI-Compatible** hosts (**Groq**, **OpenRouter**, **DeepSeek**, **xAI Grok**) with zero heavy networking SDKs |
| **ActionGuard & State Diffing** | Tracks empty hint inputs (`isShowingHintText`), `selected`/`checked` states, `"Posting…"`/`"Sending…"` indicators, and blocks duplicate side-effect loops |
| **Material 3 Design** | Borderless tonal surfaces, Light/Dark + Dynamic Color, auto-saving settings, and English (primary) + Persian localization |

---

## System Architecture

Mary executes an observe → reason → guard → act loop natively on-device using Kotlin coroutines:

```mermaid
flowchart TD
    User["User Input<br/>(App Composer · Floating Cursor · Offline Vosk Wake Word)"] --> Controller["AgentController<br/>(Step Loop & Coroutine Orchestrator)"]

    Controller --> Reader["ScreenReader + AgentAccessibilityService<br/>(UI Tree · Hint/Selected States · Optional Vision Screenshot)"]
    Reader --> LLM["LlmClient<br/>(Gemini · Claude · Groq · OpenRouter · DeepSeek · Grok)"]
    LLM --> Parser["ActionParser<br/>(Resilient JSON Extractor & Node Coordinate Resolver)"]
    Parser --> Guard{"ActionGuard<br/>(Duplicate & Loop Check)"}

    Guard -- "Blocked duplicate" --> History["Inject Guard Warning<br/>into Step History"]
    History --> Controller

    Guard -- "Allowed" --> Overlay["CursorOverlayController & CursorView<br/>(Smooth Glide · Click Ripple · Swipe Trail · Top Capsule)"]
    Overlay --> Exec["AgentAccessibilityService<br/>(dispatchGesture · ACTION_SET_TEXT · Global Actions)"]
    Exec --> Settle["Smart UI Settle Wait &<br/>Before/After Screen Diff"]
    Settle --> Controller
```

### Core Components

1. **Perception (`ScreenReader.kt` & `ScreenSnapshot.kt`)**
   - Traverses the active app's `AccessibilityNodeInfo` hierarchy (skipping Mary's own overlay), deduplicating nested wrappers and prioritizing editable, focused, selected, and bottom-bar interactive elements (up to 120 nodes).
   - Flags empty hint fields (`hint="Add a comment..." (EMPTY)`) and `[selected]` / `[checked]` toggles so the model accurately detects cleared inputs and already-active toggles.
   - Optionally attaches a downscaled JPEG screenshot (`takeScreenshot`, Android 11+) for multimodal Vision models.

2. **Reasoning (`LlmClient.kt` & `ActionParser.kt`)**
   - Sends the user goal, compact UI tree, and verified outcome history to the configured LLM via standard `HttpURLConnection`.
   - `ActionParser` safely extracts JSON even if wrapped in markdown fences or extra text, clamps coordinates to screen bounds, and resolves node-index references as fallback.
   - Automatically retries on HTTP `429` rate limits common on free API tiers.

3. **Safety & Transition Verification (`ActionGuard.kt` & `AgentController.kt`)**
   - Blocks repeated identical `Type` inputs or repeated `Post`/`Send` taps once a submission has already occurred.
   - Dynamically waits after submissions and `"Posting…"` indicators, then reports a factual before/after transition summary to the model (e.g., `input field cleared after submit — CONFIRMED SENT`).

4. **Unified Floating Cursor & Isolated Prompt (`CursorView.kt`, `CursorOverlayController.kt`, `CommandPromptActivity.kt`)**
   - Uses `WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY` with a non-touchable full-screen canvas during execution so `dispatchGesture` events are never blocked by the cursor.
   - Tapping the idle cursor opens `CommandPromptActivity` in an isolated task (`taskAffinity=""`, `launchMode="singleInstance"`, zero transition animation), floating directly over the current app without bringing `MainActivity` to the front.
   - Dragging the cursor onto the bottom `×` zone hides it from view while keeping offline wake-word listening active until summoned again.

5. **Offline Voice Wake Word (`WakeWordService.kt` & `WakeWordMatcher.kt`)**
   - Runs **Vosk** (`vosk-android:0.3.75`) inside a `FOREGROUND_SERVICE_TYPE_MICROPHONE` service using lightweight grammar spotting for low CPU consumption and zero API cost.
   - On wake-word detection, releases the microphone from Vosk, displays a compact animated audio-frequency capsule directly above the cursor, captures the command via Android `SpeechRecognizer`, launches `AgentController`, and cleanly resumes listening.

---

## Supported AI Providers

| Provider | Preset Model | Free Tier | Vision Support | Official Console |
|---|---|---|:---:|---|
| **Google Gemini** | `gemini-2.5-flash` / `gemini-2.5-flash-lite` | Yes | Yes | [aistudio.google.com](https://aistudio.google.com/) |
| **Groq** | `llama-3.3-70b-versatile` | Yes | — | [console.groq.com](https://console.groq.com/) |
| **OpenRouter** | `meta-llama/llama-3.3-70b-instruct:free` | Yes | Model-dependent | [openrouter.ai](https://openrouter.ai/) |
| **DeepSeek** | `deepseek-chat` | Paid / Promo | — | [platform.deepseek.com](https://platform.deepseek.com/) |
| **xAI Grok** | `grok-3-mini` | Paid / Promo | — | [console.x.ai](https://console.x.ai/) |
| **Anthropic Claude** | `claude-sonnet-4-5` | Paid | Yes | [console.anthropic.com](https://console.anthropic.com/) |
| **Custom OpenAI-Compatible** | Any model & Base URL | Depends | Model-dependent | Any `/v1/chat/completions` host |

---

## Action JSON Protocol

At each step, the model responds with a single JSON object:

```json
{
  "thought": "Tap the search bar to enter the query",
  "action": "tap",
  "x": 540,
  "y": 190,
  "node": 4,
  "label": "Search"
}
```

Supported actions: `tap`, `long_press`, `swipe`, `type`, `open_app`, `back`, `home`, `recents`, `wait`, `done`, `fail`.

---

## Project Overview

```text
app/src/main/java/com/devqissy/mary/
├── MainActivity.kt                  # Single-activity shell, unified header & navigation
├── agent/
│   ├── AgentController.kt           # Autonomous step loop, settle waits & retry handling
│   └── ActionGuard.kt               # Duplicate-submission prevention & screen diffing
├── data/
│   └── SettingsStore.kt             # Local SharedPreferences persistence
├── llm/
│   ├── LlmClient.kt                 # Gemini, Claude & OpenAI-compatible REST clients
│   └── ActionParser.kt              # Resilient JSON extractor & coordinate resolver
├── model/
│   ├── AgentAction.kt               # Sealed action protocol & state models
│   ├── ApiConfig.kt                 # Provider presets & configuration model
│   └── ScreenSnapshot.kt            # UI node representation & prompt formatter
├── overlay/
│   ├── CursorView.kt                # Vector cursor, ripples, swipe trails & voice capsule
│   └── CursorOverlayController.kt   # Unified overlay window & bottom × dismiss target
├── service/
│   ├── AgentAccessibilityService.kt # Gesture execution, typing, app launcher & screenshots
│   └── ScreenReader.kt              # AccessibilityNodeInfo tree collector
├── ui/
│   ├── AgentScreen.kt               # Main command composer, waveform & quick controls
│   ├── SettingsScreen.kt            # Auto-saving settings, API guide dialog & history
│   └── theme/                       # Material 3 color schemes & typography
└── voice/
    ├── CommandPromptActivity.kt     # Task-isolated translucent prompt overlay
    ├── VoiceInputManager.kt         # Android SpeechRecognizer wrapper
    ├── WakeWordMatcher.kt           # Text normalization & Vosk grammar builder
    └── WakeWordService.kt           # Foreground microphone service for offline Vosk
```

---

## Privacy & Security

- **Local-only credentials:** API keys are stored exclusively on your device in private `SharedPreferences` and sent only to the provider endpoint you configure.
- **No intermediary server:** Mary communicates directly from your phone to your chosen LLM API.
- **Offline wake word:** Continuous wake-word listening runs 100% locally via Vosk.
- **Instant user override:** Tap the status capsule above the cursor or press **Stop Operation** at any moment to cancel execution immediately.

---

## Terms & Copyright — All Rights Reserved

> **IMPORTANT — SHOWCASE ONLY (NO COPYING OR REUSE PERMITTED)**
>
> **Copyright © 2026 Dev Qissy. All Rights Reserved.**
>
> This repository is published **strictly for demonstration and showcase purposes only**. Under **no circumstances** are you permitted to copy, clone for reuse, modify, distribute, fork for derivative works, sublicense, or use any part of this source code, design, or assets in any personal, educational, open-source, or commercial project without explicit prior written permission from the author.
>
> See [LICENSE](LICENSE) for full terms.
