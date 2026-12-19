<div align="center">

# Mary — Autonomous Android AI Agent

**Control any Android app hands-free with an animated floating cursor, offline voice wake word, and free LLM APIs — no root required.**

[![Platform](https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Wake Word](https://img.shields.io/badge/Wake%20Word-Vosk%20Offline-0EA5E9)](https://alphacephei.com/vosk/)
[![License: MIT](https://img.shields.io/badge/License-MIT-22C55E.svg)](LICENSE)

English · [راهنمای فارسی](#-راهنمای-فارسی)

</div>

---

## Why Mary?

Most mobile AI agents require ADB, a PC server, paid subscriptions, or root access. **Mary** runs **100% natively on your Android phone**:

- **Zero root & zero PC required** — operates directly via Android's `AccessibilityService` (`dispatchGesture` + live UI tree + optional Vision screenshots).
- **Free LLM APIs out of the box** — connect your own free key from **Google Gemini**, **Groq**, or **OpenRouter**, or switch anytime to **DeepSeek**, **xAI Grok**, or **Anthropic Claude**.
- **Visible agent cursor** — watch Mary glide across the screen, tap with ripple feedback, drag with swipe trails, and display concise live status in a borderless capsule right above the pointer.
- **Keyless offline wake word** — powered by open-source **Vosk** (`vosk-android`), listening on-device with no internet or third-party license key required.
- **Anti-spam ActionGuard** — verifies UI state transitions after every step and automatically blocks duplicate comment/message submissions.

---

## Key Features

| Category | Capabilities |
|---|---|
| **Autonomous UI Control** | `tap`, `long_press`, `swipe`, `type` (with IME submit), `open_app` (fuzzy English & Persian app matching), `back`, `home`, `recents`, `wait`, `done`, `fail` |
| **Unified Floating Cursor** | Single draggable vector cursor (`TYPE_ACCESSIBILITY_OVERLAY`), smooth interpolated motion, tap ripples, swipe trails, auto-hiding top capsule, and Messenger-style bottom `×` dismiss zone |
| **Voice-First UX** | Offline **Vosk** wake-word foreground service + Telegram-style animated audio waveform capsule right above the cursor + inline voice input inside the app |
| **Multi-Provider LLM Engine** | Native REST clients for **Google Gemini**, **Anthropic Claude**, and **OpenAI-Compatible** endpoints (**Groq**, **OpenRouter**, **DeepSeek**, **xAI Grok**) with zero heavy networking SDKs |
| **ActionGuard & State Diffing** | Detects empty hint fields (`isShowingHintText`), `selected`/`checked` states, `"Posting…"`/`"Sending…"` indicators, and blocks duplicate side-effect loops |
| **Modern Material 3 UI** | Borderless tonal surfaces, Light/Dark + Dynamic Color, auto-saving settings, in-app API key guide with official links, and full **English (LTR)** + **Persian (RTL)** localization |

---

## Architecture

Mary follows a clean observe → reason → guard → act loop running on Kotlin coroutines inside the device:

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

### How Each Layer Works

1. **Perception (`ScreenReader.kt` & `ScreenSnapshot.kt`)**
   - Walks the active application's `AccessibilityNodeInfo` hierarchy (ignoring Mary's own overlay), deduplicating nested wrappers and prioritizing editable, focused, selected, and bottom-bar elements (up to 120 nodes).
   - Explicitly flags empty hint inputs (`hint="Add a comment..." (EMPTY)`) and `[selected]` / `[checked]` toggles so the LLM does not misread cleared inputs or toggle already-liked items.
   - Optionally attaches a downscaled JPEG screenshot (`takeScreenshot`, Android 11+) for multimodal Vision models.

2. **Reasoning (`LlmClient.kt` & `ActionParser.kt`)**
   - Sends the user goal, compact UI tree, and verified outcome history to the configured LLM via standard `HttpURLConnection` (no Retrofit/OkHttp overhead).
   - `ActionParser` safely extracts JSON even when wrapped in markdown fences or extra text, clamps coordinates to screen bounds, and resolves node-index references as fallback.
   - Automatically retries once on HTTP `429` rate limits common on free API tiers.

3. **Safety & Transition Verification (`ActionGuard.kt` & `AgentController.kt`)**
   - Before executing an action, `ActionGuard` blocks repeated identical `Type` inputs or repeated `Post`/`Send` taps after a submission has already occurred.
   - After every action, `AgentController` waits dynamically (longer for `Post`/`Send` submissions and `"Posting…"` indicators) and feeds a factual before/after transition summary back to the LLM (e.g., `input field cleared after submit — CONFIRMED SENT`).

4. **Floating Cursor & Isolated Prompt (`CursorView.kt`, `CursorOverlayController.kt`, `CommandPromptActivity.kt`)**
   - Uses `WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY` with a full-screen `FLAG_NOT_TOUCHABLE` canvas during execution so gestures dispatched via `dispatchGesture` are never intercepted by the cursor itself.
   - Tapping the idle cursor opens `CommandPromptActivity` in an isolated task (`taskAffinity=""`, `launchMode="singleInstance"`, zero window transition animation), so it overlays the active app without bringing `MainActivity` to the foreground.
   - Dragging the idle cursor onto the bottom `×` target hides it until summoned again by voice wake word or a new command.

5. **Offline Voice Wake Word (`WakeWordService.kt` & `WakeWordMatcher.kt`)**
   - Runs **Vosk** (`vosk-android:0.3.75`) inside a `FOREGROUND_SERVICE_TYPE_MICROPHONE` service using lightweight grammar spotting (`["هی مری", "مری", ..., "[unk]"]`) for low CPU usage and zero API cost.
   - On detection, pauses Vosk to release the microphone, displays a compact animated audio-frequency capsule directly above the cursor, captures the spoken command with Android `SpeechRecognizer`, launches `AgentController`, and cleanly resumes wake-word listening.

---

## Supported AI Providers & Free Tiers

| Provider | Preset Model | Free Tier | Vision Support | Console |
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

At each step, the model returns a single JSON object:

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

Supported `action` values: `tap`, `long_press`, `swipe`, `type`, `open_app`, `back`, `home`, `recents`, `wait`, `done`, `fail`.

---

## Getting Started (Build from Source)

### Prerequisites
- Android Studio (Narwhal / latest) with **Android SDK 37** & **JDK 11+**
- An Android device or emulator running **Android 7.0+ (API 24+)** (Android 11+ recommended for Vision screenshots)

### 1. Clone the repository
```bash
git clone https://github.com/<your-username>/Mary.git
cd Mary
```

### 2. Download the Offline Vosk Model (for Wake Word)
The offline Vosk speech model (~53 MB compressed) is excluded from git to keep the repository lightweight. Download and extract `vosk-model-small-fa-0.42` into `app/src/main/assets/vosk-model-fa/`:

**Windows (PowerShell):**
```powershell
Invoke-WebRequest -Uri "https://alphacephei.com/vosk/models/vosk-model-small-fa-0.42.zip" -OutFile "$env:TEMP\vosk-fa.zip"
Expand-Archive -Path "$env:TEMP\vosk-fa.zip" -DestinationPath "$env:TEMP\vosk-extract" -Force
New-Item -ItemType Directory -Force -Path "app\src\main\assets" | Out-Null
Move-Item "$env:TEMP\vosk-extract\vosk-model-small-fa-0.42" "app\src\main\assets\vosk-model-fa"
```

**macOS / Linux:**
```bash
curl -L -o /tmp/vosk-fa.zip https://alphacephei.com/vosk/models/vosk-model-small-fa-0.42.zip
unzip /tmp/vosk-fa.zip -d /tmp/vosk-extract
mkdir -p app/src/main/assets
mv /tmp/vosk-extract/vosk-model-small-fa-0.42 app/src/main/assets/vosk-model-fa
```

### 3. Build & Run Tests
```bash
./gradlew testDebugUnitTest assembleDebug
```

### 4. Device Setup
1. Install `app/build/outputs/apk/debug/app-debug.apk` on your phone.
2. Open **Settings** (top-right icon), pick a free preset (e.g., **Gemini 2.5 Flash**), paste your API key, and tap **Test Connection**.
3. On the main screen, tap **Screen Control** and enable **Mary — Smart Screen Control** in Android Accessibility Settings.
   - *Android 13+ sideload note:* If Android restricts the Accessibility toggle, open **App Info → Mary → ⋮ (top right) → Allow restricted settings**.
4. Give a command via text, microphone, floating cursor, or toggle **Offline Voice Wake Word** and say **"هی مری"**.

---

## Project Structure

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
    ├── WakeWordMatcher.kt           # Persian text normalization & Vosk grammar builder
    └── WakeWordService.kt           # Foreground microphone service for offline Vosk
```

---

## Privacy & Security

- **Local-only credentials:** API keys are stored exclusively on your device in private `SharedPreferences` and sent only to the provider endpoint you configure.
- **No intermediary server:** Mary talks directly from your phone to your chosen LLM API.
- **Offline wake word:** Continuous wake-word listening runs 100% locally via Vosk; audio is never uploaded until the wake word triggers a command.
- **Instant user override:** Tap the floating status capsule above the cursor or press **Stop Operation** at any moment to cancel execution immediately.

---

<details>
<summary><h2>🇮🇷 راهنمای فارسی</h2></summary>

**Mary** یک اپلیکیشن ایجنت هوشمند و متن‌باز برای اندروید است که بدون نیاز به روت یا کامپیوتر، با اتصال به API مدل‌های رایگان (مثل **Google Gemini**، **Groq** و **OpenRouter**) و مدل‌های پیشرفته (**DeepSeek**، **Grok** و **Claude**)، کنترل گوشی را با یک **موسواره شناور انیمیت‌شده** به دست می‌گیرد.

### ویژگی‌های کلیدی
- **کنترل کامل صفحه بدون روت**: کلیک، لمس طولانی، اسکرول، تایپ، باز کردن برنامه‌ها (با نام فارسی و انگلیسی) و کلیدهای سیستمی از طریق `AccessibilityService`.
- **موسواره شناور یکپارچه**: نمایش زنده حرکت، موج کلیک و مسیر کشیدن؛ لمس برای باز کردن پنل فرمان روی برنامه فعلی (بدون سوییچ به صفحه اصلی اپ) و کشیدن روی دایره `×` پایین صفحه برای پنهان‌کردن موقت تا زمان صدا زدن.
- **بیدارباش صوتی ۱۰۰٪ آفلاین و بدون کلید (Vosk)**: با گفتن «هی مری» یا «مری»، بدون نیاز به اینترنت و هیچ کلید لایسنسی، کپسول کوچک فرکانس صوتی بالای موسواره ظاهر می‌شود و فرمان شما را اجرا می‌کند.
- **محافظ ضداسپم (`ActionGuard`)**: جلوگیری خودکار از ارسال تکراری کامنت یا پیام و تحلیل دقیق تغییر صفحه پس از هر مرحله.
- **رابط کاربری Material 3 دوزبانه**: پشتیبانی از انگلیسی (پیش‌فرض) و فارسی (`values-fa`) با ذخیره خودکار تنظیمات.

### راه‌اندازی سریع
1. مخزن را کلون کنید و مدل آفلاین فارسی `vosk-model-small-fa-0.42` را در مسیر `app/src/main/assets/vosk-model-fa/` قرار دهید.
2. پروژه را با Android Studio یا دستور `./gradlew assembleDebug` بیلد و نصب کنید.
3. در بخش تنظیمات، کلید رایگان Google Gemini را وارد کرده و سرویس دسترسی‌پذیری **Mary** را فعال کنید.

</details>

---

## License

Released under the [MIT License](LICENSE).
