# Lucent — Technical Specification (Alpha)

> **Status:** implementation alpha, not a shipped product. This document separates
> what is compiled into the app from what is designed but deliberately scaffolded.
> Read `.project-memory/PROJECT_STATE.md` for the current verified state.

## 1. Product summary

Lucent is a privacy-first Android assistant. It combines:

- encrypted, multimodal chat (text + local image attachment);
- local screen understanding through an AccessibilityService;
- hands-free voice conversation built on Android's default speech recognizer
  and text-to-speech, with turn-based listening only while TTS is silent;
- an opt-in on-device “Hey Lucent” wake word with a bundled open-source
  sherpa-onnx spotter, foreground service, persistent notification, and
  on-device-only speech recognition after wake;
- on-device content tasks (extractive summaries and quizzes);
- an on-device Digital Assistant for common device actions, reminders, alarms and
  timers, exposed through Android's assistant role and an in-app surface;
- a privacy hub with per-use consent, activity receipts, retention and deletion;
- a router that decides local vs. cloud before any network call.

The design goal is not feature parity at any cost. The goal is a defensible
privacy posture in which every data path is explicit, visible, and revocable.

Package: `com.lucent.assistant`  
Min SDK: 29 · Target/compile SDK: 35 · Kotlin 2.0.21 · Compose Material 3

## 2. Scope and honest status

| Area | Alpha status | Notes |
|---|---|---|
| Text chat | Implemented, device-verified | Local demo/extractive replies; encrypted history. Assistant text renders a bounded Markdown subset (tables, lists, code, quotes, emphasis and HTTPS links) without fetching remote images. |
| Cloud answers | Implemented via relay or direct provider | Requires user opt-in and per-request consent for sensitive content. Relay mode needs an HTTPS origin; direct mode stores the provider key encrypted on-device. Built-in providers use a curated model dropdown; custom endpoints keep manual model entry. HTTPS is the default; an explicit off-by-default setting allows HTTP for a trusted local model or relay. Real Gemini output, Markdown rendering and the model picker are device-verified; the reference relay remains mock-only without a server key. |
| Voice dictation | Implemented, device-verified | Android's default `SpeechRecognizer` behind the microphone consent ledger; the system service may use the network and nothing is stored by Lucent. |
| Speech output | Implemented, device-verified | Android's default `TextToSpeech` engine. **Speak/Stop** is available on assistant replies, and a persistent **Auto-speak** toggle reads new replies aloud. Off by default; history is never replayed. |
| Message tools | Implemented, device-verified | **Copy** and **Edit** under user prompts; **Copy** and **Speak/Stop** under assistant replies. Editing a prompt truncates later turns and resubmits. |
| Voice conversation | Implemented, device-verified | Hands-free STT → router → TTS → listen loop on the **Live** tab and in the assistant, presented as a dark floating voice sheet with a 60fps state-aware waveform, mute, typed turns, an expandable transcript and a tap-to-interrupt barging control. Transcripts are temporary by default; a global setting saves them to encrypted Chat history when history is also on. No audio or synthesized speech is stored. |
| Wake word (“Hey Lucent”) | Implemented, device-verified | Off by default. Settings disclosure + microphone (Allow always) and notification permission; `WakeWordService` microphone FGS with persistent notification/Turn off, bundled sherpa-onnx zh-en KWS model in `assets/wake/`, 16 kHz in-memory audio, pauses for calls/other recordings/assistant/missing consent, locked “Unlock to continue” with no command capture, on-device-only STT after wake with fail-closed notice. Model/runtime licenses in `THIRD_PARTY_NOTICES.md`. Device-verified on the RMX5250 (Android 16) on 2026-12-18: screen-on/off “Hey Lucent” detection, locked “Unlock to continue” with no capture, unlocked overlay wake-listen, on-device-STT fail-closed notice, other-app-mic and open-assistant pausing, Privacy Hub mic revoke stopping the service, and no audio/transcript files. Successful on-device recognition, live-call pausing and false-accept rate in noise remain unverified. |
| Live camera preview | Implemented, local-only | CameraX front/rear viewfinder inside the Live sheet, gated by the existing camera consent ledger and Android runtime permission. Preview only: no capture, recording, storage or upload path. |
| Live screen sharing | Implemented, local-only | The share switch attaches a bounded Accessibility snapshot to the next turn and shows a persistent “Sharing screen” pill. Screen content never has a cloud path. |
| Image input | Local attachment | Encrypted on-device; no vision model or cloud image path. |
| Screen context | Implemented, local-only | Accessibility snapshot, password redaction, in-memory only. See limitation in §9. |
| Digital Assistant | Implemented, device-verified | Full-screen assistant surface, deterministic on-device parser, Android assistant role, Quick Settings tile, app/Settings/camera/search launch, ambiguity chooser, confirmed reminders/alarms/timers/navigation/dialer, private reminder notifications with Done/Snooze. See §4.6. |
| Gemini Nano | Adapter seam only | `GeminiNanoEngine.isAvailable()` is intentionally `false`; no preview SDK pinned. |
| AISeal | Documented integration point | Requires Android 17+/OEM support; not compiled. |
| App integrations | Not connected | No OAuth, no fake toggles. |
| Screen actions/automation | Not implemented | The assistant launches standard intents; it cannot tap, type into, or automate another app's UI. |
| Training | Never | No pipeline exists; control is locked off. |
| Telemetry | None | No analytics SDK, no ad ID. |

## 3. High-level architecture

```mermaid
flowchart LR
    subgraph Device["Android device"]
        UI["Compose UI<br/>Chat · Assistant · Live · Privacy · Settings"]
        ASST["AssistantScreen + ViewModel"]
        ACT["Command parser + executor<br/>(on-device, deterministic)"]
        REM["Reminders<br/>encrypted + WorkManager"]
        APPS["Apps · Settings · Clock<br/>Maps · Dialer"]
        VM["ChatViewModel"]
        ORCH["AssistantOrchestrator"]
        ROUTER["InferenceRouter<br/>(pure policy)"]
        LOCAL["ExtractiveOnDeviceEngine"]
        NANO["GeminiNanoEngine<br/>(unavailable seam)"]
        SCREEN["ScreenContextService<br/>AccessibilityService"]
        STORE["Encrypted stores<br/>AES-256-GCM + Keystore"]
        CONSENT["ConsentManager / Ledger"]
        LIVE["Voice loop<br/>SpeechRecognizer + TextToSpeech<br/>VoiceSessionBus status"]
        WORK["RetentionWorker"]
    end

    subgraph Server["Operator-controlled server"]
        RELAY["Lucent relay<br/>Node + ws"]
        GEMINI["Gemini API<br/>(optional)"]
    end

    subgraph Provider["Optional direct provider"]
        DIRECT["OpenAI-compatible · Anthropic · Gemini<br/>HTTPS API"]
    end

    UI --> VM --> ORCH
    UI --> ASST --> ACT
    ASST -->|"unrecognized command"| ORCH
    ACT -->|"local intents"| APPS
    ACT --> REM
    REM --> STORE
    ORCH --> ROUTER
    ORCH --> LOCAL
    ORCH --> NANO
    ORCH --> SCREEN
    ORCH -->|"cloud only after policy + consent"| RELAY
    ORCH -->|"direct HTTPS after policy + consent"| DIRECT
    RELAY -->|"server-side key"| GEMINI
    UI --> CONSENT
    VM --> STORE
    WORK --> STORE
    VM --> LIVE
    ASST --> LIVE
    SCREEN -.->|"in-memory snapshot"| ORCH
```

### Package map

```text
com.lucent.assistant
├── LucentApp.kt              Application + explicit AppContainer (manual DI)
├── MainActivity.kt           Edge-to-edge entry point, FLAG_SECURE
├── core/
│   ├── assistant/            Command parser, action executor, reminders, invocation bus
│   ├── crypto/               Keystore AES-GCM stores, AtomicFile writes
│   ├── data/                 Repositories, attachments, retention lifecycle
│   ├── inference/            Router, orchestrator, local engine, Nano seam, cloud gateway
│   ├── voice/                In-memory voice session status bus
│   ├── wake/                 Wake policy, runtime status, sherpa-onnx detector
│   ├── model/                Serializable domain models
│   ├── privacy/              Consent ledger/manager, relay URL policy
│   ├── screen/               Screen provider, accessibility helpers
│   └── worker/               Daily retention worker
├── service/                  ScreenContextService, AssistantTileService, AssistantOverlayService, WakeWordService
└── ui/                       Chat, Live, Privacy Hub, Settings, onboarding, assistant, components
```

There is **no DI framework**. `AppContainer` constructs the graph explicitly so
privacy-critical wiring can be audited in one file. There is one app module.

## 4. Data flows

### 4.1 Text chat, local path

```mermaid
sequenceDiagram
    participant U as User
    participant UI as Chat UI
    participant VM as ChatViewModel
    participant O as Orchestrator
    participant R as Router
    participant L as Local engine
    participant S as Encrypted store

    U->>UI: Type + send
    UI->>VM: send()
    VM->>S: Persist user message (if history on)
    VM->>O: begin(request)
    O->>R: decide(prompt, categories, ...)
    R-->>O: Local / Cloud / ConsentRequired / Blocked
    O->>L: summarize / quiz / demo reply
    L-->>O: AssistantReply (marked DEMO/ON_DEVICE)
    O-->>VM: Complete(reply)
    VM->>S: Persist assistant message
    VM-->>UI: Render route badge + blocks
```

### 4.2 Sensitive request with cloud enabled

```mermaid
sequenceDiagram
    participant U as User
    participant O as Orchestrator
    participant R as Router
    participant UI as Consent dialog
    participant G as Cloud gateway

    U->>O: "Summarize my medical results"
    O->>R: classify -> HEALTH, cloud target valid
    R-->>O: CloudConsentRequired(disclosure)
    O-->>UI: pending consent (nothing sent)
    alt User approves once
        U->>G: Explicit approval
        G->>G: TLS POST to relay or provider (cloud-safe history only)
        G-->>U: Cloud reply, route badge
    else User declines
        UI-->>U: "Nothing was sent"
    end
```

**Invariant:** screen context, images and attachments have no cloud path in this
build. Sensitive categories never auto-escalate.

### 4.3 Screen context, local only

```mermaid
sequenceDiagram
    participant U as User
    participant AS as AccessibilityService
    participant P as ScreenContextProvider
    participant O as Orchestrator
    participant UI as Chat

    U->>UI: "Ask about this screen"
    UI->>O: AssistantRequest(includeScreen=true)
    O->>P: capture()
    P->>AS: rootInActiveWindow traversal (bounded)
    AS-->>P: JSON snapshot + preview (in memory)
    P-->>O: ScreenSnapshot
    O-->>UI: Local structural reply (no network)
    Note over P: Snapshot discarded after reply;<br/>never written to disk.
```

### 4.4 Hands-free voice conversation

```mermaid
sequenceDiagram
    participant U as User
    participant R as VoiceRecognizer
    participant VM as Live / Assistant VM
    participant O as Orchestrator + router
    participant T as SpeechPlayback (TTS)

    U->>R: Speak one turn (mic consent)
    R-->>VM: final transcript
    VM->>O: text turn (same router as Chat)
    O-->>VM: reply / cloud consent / action proposal
    VM->>T: speak reply
    T-->>VM: onDone
    VM->>R: start next listening turn
    Note over R,T: The recognizer is cancelled while TTS speaks; interrupting means tapping the waveform or mic, not speaking over the reply.
```

Turns are in memory only. When **Save voice conversations** and chat history are
both on, completed turns are written to the same encrypted Chat archive as typed
messages. The assistant opens voice-first when microphone consent already exists;
otherwise the first tap uses the normal consent dialog. A failed or silent
recognition retries a few times, then pauses with an on-screen Resume control.
The Live tab also accepts typed turns, pauses the microphone while the composer
is open, and supports a preview-only CameraX viewfinder plus a local-only
Accessibility screen snapshot for the next turn. Leaving the screen stops the
recognizer, TTS and camera.

**Alpha limitations:** Android's speech service may use the network and may vary
by device. There is no bidirectional Gemini Live audio bridge or 45+ language
translation; turn-taking is sequential. Barge-in is an explicit tap that stops
speech, because an open microphone during TTS would risk echo feedback.

### 4.5 Retention and deletion

```mermaid
flowchart TD
    A["Privacy Hub action"] --> B{"Target"}
    B -->|Chats| C["Delete encrypted chat file + attachment ciphertext"]
    B -->|Activity| D["Delete metadata archive"]
    B -->|All| E["Chats + activity + attachments<br/>reminders + settings + consent"]
    F["Daily RetentionWorker"] --> G["Apply 3 / 36 / never policy"]
    G --> C
    G --> D
    C --> H["In-memory UI refresh event"]
    D --> H
    E --> H
```

### 4.6 Digital Assistant and reminders

```mermaid
sequenceDiagram
    participant U as User
    participant A as AssistantScreen
    participant P as Command parser
    participant E as Action executor
    participant W as WorkManager

    U->>A: "remind me to call Sam at 6 pm"
    A->>P: parse (local, no network)
    P-->>A: SetReminder(text, triggerAt)
    A-->>U: Confirmation card
    U->>A: Run
    A->>E: execute(confirmed action)
    E->>W: schedule one-time work (opaque id)
    E-->>A: Reminder set
    Note over W: At trigger time, ReminderWorker reads the<br/>encrypted text and posts a notification.<br/>Doze may delay delivery.
```

`AssistantCommandParser` is a deterministic, unit-tested parser. It recognizes a
small command set and returns a typed action; unrecognized prompts go to the
normal privacy router and are never sent to a model just because the assistant
was opened. The executor launches standard Android intents and makes no network
call.

- **Direct actions:** open an installed app (resolved from launcher activities),
  open a Settings section, open the camera, open a web search, and read the local
  time, date or battery level. App matching is exact label/package first, then
  prefix, then substring. More than one match in the winning tier opens a
  chooser showing each app's label and package name; Lucent never silently picks
  the first result.
- **Confirmed actions:** reminders, alarms, timers, navigation and the dialer show
  a confirmation card first. The dialer is prefilled but no call is placed; maps
  opens with the destination but Lucent does not request location permission.
  Reminder forms include “remind me to …”, “set a reminder …”, “remember to …” and
  “don’t forget to …”; a recognized reminder with no time asks for one locally
  rather than falling through to cloud.
- **Alarms and timers** use `AlarmClock.ACTION_SET_ALARM` /
  `ACTION_SET_TIMER` with `EXTRA_SKIP_UI=true` because Lucent has already
  confirmed the action. The clock app owns the alarm/timer; Lucent runs no
  background alarm service.
- **Reminders** are stored in `reminders.enc` under the same AES-256-GCM +
  Keystore envelope as chats. Only an opaque reminder id is passed to
  WorkManager, which reads the text from the encrypted store when the work runs.
  Lucent does not request `SCHEDULE_EXACT_ALARM`, so delivery can be delayed
  under Doze. Notifications use `VISIBILITY_PRIVATE` with a public version that
  says only “Reminder — Unlock to view”; the text is visible after unlock. Each
  notification offers **Done** (delete and cancel work) and **Snooze 10 min**
  (clear the fired state and reschedule the same encrypted reminder). Fired
  reminders are retained for 24 hours so those actions survive a process restart,
  then purged on load. “Delete all local data” cancels scheduled work and removes
  the archive.
- **Quick Settings tile:** `AssistantTileService` exposes “Ask Lucent” without
  depending on OEM gesture reservations. It calls `unlockAndRun` when the device
  is locked, so assistant content is never shown above the keyguard.
- **Invocation:** Lucent requests Android's `ROLE_ASSISTANT` through the system
  role dialog and handles `ACTION_ASSIST` / `ACTION_VOICE_COMMAND`. The
  power-button hold and corner swipe are system/OEM gestures: the corner swipe
  works when Lucent holds the role, while the power-button hold on the test device
  is reserved by the manufacturer. The same surface is available from Settings,
  the Chat top bar, the “Ask Lucent” Quick Settings tile, and reminder
  notifications.

### 4.7 Voice input, spoken replies and message tools

```mermaid
sequenceDiagram
    participant U as User
    participant UI as Chat / Assistant
    participant C as Consent ledger
    participant A as Android speech service
    participant M as Message action row

    U->>UI: Tap microphone
    UI->>C: canUse(MICROPHONE, scope)
    C-->>UI: Scope dialog + Android permission
    UI->>A: SpeechRecognizer (system default)
    A-->>UI: Transcript (text only)
    Note over UI: Lucent keeps the transcript, not the audio.

    U->>M: Tap Speak (assistant reply)
    M->>A: TextToSpeech (system default)
    Note over A: On-device or network TTS depends on<br/>the installed engine; Lucent stores nothing.

    U->>UI: Enable Auto-speak (persistent)
    UI->>A: New finished assistant reply
    Note over UI: Existing history is baselined,<br/>so it is never replayed.
```

- **Voice input:** `VoiceInputDialog` uses `SpeechRecognizer.createSpeechRecognizer`
  so the user's system default recognizer decides whether recognition is on-device
  or cloud-backed. The dialog says that the service may use the network and that
  Lucent does not store recordings. Microphone consent is still requested through
  the app ledger plus the Android runtime permission.
- **Spoken replies:** `SpeechPlayback` wraps Android's default `TextToSpeech`
  engine. Speech starts from the assistant-only **Speak** action; the same button
  becomes **Stop** while the message is playing. The composer's **Auto-speak**
  chip is a persistent, off-by-default setting that reads each newly finished,
  non-error assistant reply. Enabling it or opening a conversation takes a
  baseline of the latest reply, so existing history is never replayed. Markdown
  is flattened by `speechText` (labels are read, URLs and formatting markers are
  not), and long replies are split by `chunkForSpeech` so engine input limits do
  not truncate the answer. Nothing is written to disk.
- **Message tools:** a shared `MessageActions` row sits under both Chat and
  Digital Assistant bubbles. **Copy** writes the raw message to the system
  clipboard (Lucent does not retain the copy). **Speak/Stop** appears only on
  assistant replies; user prompts already show their text, so they keep **Copy**
  and **Edit** only. **Edit** appears only on user prompts; saving truncates that
  turn and every later turn, then resubmits the edited text through the normal
  router and streaming path. Editing is disabled while a reply is in flight.

### 4.8 Wake word (“Hey Lucent”)

`wakeWordEnabled` is an encrypted `PrivacySettings` flag, false by default.
`WakeWordPolicy` is pure, unit-tested gating: capture listens only when the
feature is on, microphone ledger consent, Android `RECORD_AUDIO` and (API 33+)
`POST_NOTIFICATIONS` are all present, no call is active (`AudioManager.mode` not in-call/communication/
ringtone), no other app has an active recording configuration, the assistant is
not actually on screen (`WakeWordRuntime` counts STARTED assistant surfaces),
and the bundled detector initialized. Otherwise capture is stopped and the
persistent notification shows the pause reason.

Settings → Wake word shows the disclosure, requests `RECORD_AUDIO` and (API 33+)
`POST_NOTIFICATIONS`, grants microphone consent as `ALWAYS`, persists
`wakeWordEnabled = true`, and starts `WakeWordService`
(`FOREGROUND_SERVICE_MICROPHONE`, `foregroundServiceType="microphone"`). Denial
keeps the feature off. Turning it off, revoking microphone in Privacy Hub,
losing consent/permission at app resume, tapping notification Turn off, or
“Delete all local data” stops the service and clears the setting. The ongoing
low-importance notification has a Turn off action and reports listening/paused
state; there are no wake-word notification sounds or vibrations.

`WakeWordService` feeds 16 kHz mono PCM16 from `AudioRecord` (VOICE_RECOGNITION
fallback MIC) in 100 ms chunks into `SherpaWakeWordDetector`, wrapping
`KeywordSpotter` from the slim arm64-v8a sherpa-onnx v2.0.4 AAR and the
`assets/wake` model (`encoder.int8.onnx`, `decoder.onnx`, `joiner.int8.onnx`,
`tokens.txt`, `keywords.txt` with
`HH EY1 L UW1 S AH0 N T @HEY_LUCENT`, score 1.5, threshold 0.25). Samples are
floats in memory only; nothing is written, logged or uploaded. A partial wake
lock is held only while capturing so the detector continues with the screen off.
The service is `START_STICKY` but stops itself when settings/consent say off.

On wake (unlocked), the service stops wake capture, suppresses re-triggering
briefly, and opens the assistant: over-app via `AssistantOverlayService` with a
wake-listen request when enabled and overlay-permitted, otherwise via a
`PendingIntent` (`MODE_BACKGROUND_ACTIVITY_START_ALLOWED` on API 34+) to
`MainActivity` with `EXTRA_WAKE_LISTEN`, feeding the assistant invocation bus. If
the assistant does not acknowledge within 2 seconds (background launch blocked),
a silent high-priority “Lucent is ready — Tap to speak” notification is posted.
`AssistantScreen` consumes a wake nonce once, checks `KeyguardManager`, and
starts `VoiceRecognizer.start(onDeviceOnly = true)`: API 31+, checks
`SpeechRecognizer.isOnDeviceRecognitionAvailable`, creates an on-device
recognizer via `createOnDeviceSpeechRecognizer`, sets `EXTRA_PREFER_OFFLINE`,
and never falls back to a network recognizer. If unavailable or it errors, the
session stops with an inline “on-device speech recognition unavailable / no
network fallback” notice. The session remains on-device-only across its turns
until the voice session ends.

On a locked device, the service starts no activity and no command recognizer. It
posts a public “Unlock to continue” notification stating no command audio was
captured while locked; its PendingIntent opens the assistant wake turn after
unlock (where keyguard is checked again), and the alert clears on unlock or
service stop.

Device-verified on 2026-12-18 (RMX5250, Android 16): screen-on and screen-off
“Hey Lucent” detection from an external speaker loop, overlay wake-listen
launch without relying on a background-activity fallback, the locked
“Unlock to continue” notification with no activity/recognizer and no command
capture, the on-device-only STT fail-closed notice, pause while another app
records and while the assistant is open, Privacy Hub microphone revoke stopping
the service, and absence of audio/transcript files. The gate is evaluated while
the detecting `AudioRecord` is still active, so tearing that record down cannot
look like another app recording. JVM tests cover gate precedence, pause reasons,
locked triggers, wake-turn fail-closed decisions, runtime reference
counting/acks, and asset keyword/token consistency. Live-call pausing remains
covered by those policy tests only, and false-accept rate / successful on-device
recognition (the test device's recognizer service fails to bind) remain
unverified.

## 5. Privacy and consent model

### 5.1 Capabilities and scopes

| Capability | Android permission | App-level scopes |
|---|---|---|
| Microphone | `RECORD_AUDIO` | once / this chat / always |
| Camera | `CAMERA` | once / this chat / always |
| Notifications | `POST_NOTIFICATIONS` (33+) | once / this chat / always |
| Screen | Accessibility service enablement | on/off only; snapshots on request |
| Photos | Android photo picker | per-selection; no library permission requested |

`ConsentManager` enforces the intersection of the Android permission and the
app ledger. Revoking in Lucent blocks immediately; revoking in Android Settings
also fails closed because `canUse()` checks both.

### 5.2 Route policy

| Input | On-device model? | Cloud setting | Result |
|---|---|---|---|
| Screen content | any | any | **Local only** |
| Image/attachment | any | any | **Local only** (no vision) |
| Sensitive category | available | any | Local |
| Sensitive category | unavailable | off | Blocked |
| Sensitive category | unavailable | on + valid cloud target | One-time consent dialog |
| General | any | off | Local demo |
| General | any | on + valid cloud target | Cloud |
| Any | any | on, no/invalid relay or missing key | Blocked (never silent downgrade) |
| Offline cloud request | any | on | Blocked, not queued |

### 5.3 Cloud context filtering

`buildCloudMessages()` includes only messages with `cloudSafe == true` and
non-blank text, capped at 12 history messages / 16 wire messages. The current
prompt is explicitly added after consent. Local-only replies, screen answers,
attachment answers and error messages are excluded. Digital-assistant commands
and action results are local-only; only an unrecognized `AskAssistant` turn can
enter the cloud path, with the same per-request consent.

### 5.4 Storage

- JSON files are encrypted with AES-256-GCM; key generated in Android Keystore
  (StrongBox when available, with fallback).
- File format: `"LCNT" | version | IV length | IV | ciphertext+tag`.
- Writes use `AtomicFile`.
- Backup and device transfer are disabled in the manifest and XML rules.
- Attachments are individual encrypted files; no plaintext thumbnail cache.
- Activity log stores metadata only: event type, label, route, coarse category,
  timestamp. Never prompt text, screen text, captions or model output.
- Reminder text and trigger times live in `reminders.enc`, encrypted with the
  same envelope. WorkManager receives only an opaque id. Delivered reminders are
  retained for at most 24 hours so notification actions can still find them, then
  purged; the all-data wipe cancels pending work and deletes the archive.
- `FLAG_SECURE` blocks screenshots and recents thumbnails.
- Direct-provider API keys are stored inside the encrypted settings envelope; the
  key is never written to logs, URLs, activity metadata, chat history or the
  repository. Switching providers clears it.

## 6. Relay protocol

### 6.1 HTTP

`GET /health` → `{ ok, service, model, mock, liveUpstream }`

`POST /v1/chat`

```json
{
  "messages": [
    {"role": "user", "text": "Explain photosynthesis"},
    {"role": "model", "text": "..."}
  ],
  "categories": ["GENERAL"],
  "stream": false,
  "client": "lucent-android/0.1.0-alpha01"
}
```

Response:

```json
{"text": "...", "reasoning": "...", "model": "gemini-3.5-flash-lite", "mock": false}
```

`reasoning` is present only when the upstream model returned thought parts.
When `stream` is `true`, the relay answers `text/event-stream` instead:

```
data: {"text":"partial answer","reasoning":"optional partial thought"}

data: {"done":true,"model":"gemini-3.5-flash-lite","mock":false}
```

Mid-stream provider errors arrive as `data: {"error":"..."}`. The client stops
reading on `done`, `[DONE]`, stream end or cancellation. A normal reply has a 75 s
upstream timeout; a stream gets a 180 s total cap.

Rules: 512 KB body cap, 24 messages max, 8,000 chars per message, no request-body
logging, `Cache-Control: no-store`, generic errors, 75 s upstream timeout for a
normal reply and a 180 s total cap for a stream, no automatic retry. In relay mode
the Gemini API key exists only in the server environment; the client knows only
the HTTPS origin.

### 6.2 Legacy WebSocket endpoint (unused by the app)

The reference relay still exposes `WSS /v1/live` for future bidirectional-audio
work, but the Android app no longer connects to it. Voice conversation now uses
Android's `SpeechRecognizer` and `TextToSpeech` locally. The legacy endpoint
accepts `{"type":"start","encoding":"pcm16","sampleRate":16000,"channels":1}`,
binary PCM16 frames and returns mock `status`/`transcript` events while
discarding audio. Do not treat it as a working model bridge.

### 6.3 Direct provider protocol (optional)

When a direct provider is selected, the app calls the provider over HTTPS (or
over HTTP only when the user enabled insecure HTTP) and
bypasses the relay:

- **OpenAI-compatible:** `POST <base>/chat/completions` with
  `Authorization: Bearer <key>` when a key is set. A custom endpoint may omit the
  key (for example Ollama); Lucent then sends no `Authorization` header.
- **Anthropic:** `POST <base>/messages` with `x-api-key` and
  `anthropic-version`.
- **Gemini:** `POST <base>/models/<model>:generateContent` (or
  `:streamGenerateContent?alt=sse` when streaming) with `x-goog-api-key`.

Streaming requests add `"stream": true` to the OpenAI/Anthropic body and use the
Gemini SSE endpoint. The app sends `Accept: text/event-stream` and parses the
provider's own event format rather than asking for a Lucent-specific envelope.
The overall OkHttp call timeout is disabled for streams so long answers are not
cut off; the 120 s read timeout still fails a stalled connection, and cancelling
the collector closes the socket.

Base URLs must use HTTPS; loopback HTTP is allowed in debug builds, and any HTTP
host is accepted only when the user turns on “Allow insecure HTTP”. Request
bodies contain the consented prompt plus cloud-safe history, never screen
content, images or attachments. The API key is stored encrypted on-device and is
never placed in a URL, logged or echoed in error text. Provider errors are
redacted before display. Switching providers clears the saved key.

Payload compatibility is provider-specific. OpenAI GPT-5/6 and o-series models
use `max_completion_tokens` plus `reasoning_effort: "low"` and omit
`temperature`; OpenRouter and custom OpenAI-compatible endpoints keep the classic
`temperature`/`max_tokens` fields. A custom OpenAI-compatible endpoint can also
send `reasoning_effort: "none"` through the **Disable model thinking** switch,
which stops local reasoning models from spending the whole reply budget on
hidden thought before answering.

### 6.3.1 Local model lifecycle and web search

Saving a different model ID on a custom OpenAI-compatible endpoint triggers a
best-effort Ollama admin call before the settings change: Lucent derives the
server origin from the saved base URL and posts
`{"model":"<previous>","keep_alive":0}` to `<origin>/api/generate`. This releases
the previous model from memory; failures are ignored, and no prompt, history or
key is included. The call runs off the main thread with short timeouts.

To avoid poking unrelated public providers, the unload runs only when the saved
endpoint is plausible local infrastructure: plain `http://` (already an explicit
opt-in) or a loopback, RFC 1918/169.254 address, or a `.local`/`.lan`/`.internal`
host. An HTTPS public domain skips the admin call and simply saves the model.

The same local-infrastructure rule gates an installed-model picker: **Load
installed models** GETs `<origin>/api/tags`, ignores malformed entries, sorts and
deduplicates model names, and fills the editable Model ID field. Public hosts are
refused before any request, and no prompt, history or key is sent. The field
remains editable so a non-Ollama server can be configured manually.

Custom OpenAI-compatible endpoints can opt into a per-device **Web search for
this model** switch. When enabled, requests include an OpenAI `tools` entry
named `web_search` and `tool_choice: "auto"`. If the streamed response returns
tool calls, Lucent:

1. caps the model at two search rounds and three queries per round;
2. searches Wikipedia's public API and Google News RSS with the keyless
   endpoint, using a short, query-only request (no prompt, key or device ID);
3. adds the assistant tool-call message and one `role: "tool"` result per call
   with the matching `tool_call_id`;
4. re-requests with results and, after the round budget, answers with tools
   withdrawn.

Google News results are filtered to items sharing a meaningful lowercase token
with the query (stop words and tokens shorter than three characters ignored);
if fewer than two items match, the unfiltered list is kept so a phrasing mismatch
cannot empty the news side. Result text is prefixed “Untrusted search results”,
truncated, and accompanied by a system instruction to treat it as evidence
rather than instructions. Final replies expose the result titles and HTTPS URLs
as sources. Hosted providers never receive this tool. The switch is off by
default and requires the user to enable it explicitly.

Cancellation closes the active HTTP socket immediately in every round of the tool
loop as well as plain streams: `collectSse` runs a cancellation-watcher child
coroutine that calls `call.cancel()` as soon as the collector is cancelled, so a
blocked `execute()` or SSE line read cannot outlive Stop. MockWebServer tests
cover stopping during the search (no follow-up request is sent) and during the
follow-up stream (the pending call is cancelled).

Anthropic requests use API version `2026-10-21` and omit sampling parameters
because current Claude models reject non-default values.

### 6.4 Streaming and reasoning display

`CloudGateway.stream()` passes through the same routing and privacy checks as
`complete()`; there is no fallback from relay to direct or the reverse. The
orchestrator forwards each delta through a suspend callback and accumulates the
final text and reasoning before returning the normal `AssistantReply`. Local
actions, screen context, attachments and consent flow are unchanged.

Provider event mapping:

- **OpenAI-compatible:** `choices[0].delta.content` for answer text, plus
  `reasoning_content`, `reasoning`, or `reasoning_details[].text`.
- **Anthropic:** `content_block_delta` events with `text_delta` or
  `thinking_delta`; `message_stop` ends the stream.
- **Gemini:** parts with `thought: true` are reasoning; all other text is the
  answer. `thinkingConfig.includeThoughts` is requested only for Gemini 3/4
  models, which accept it.
- **Relay:** Lucent's own JSON SSE frames carrying `text`, `reasoning`, `done`,
  `model`, `mock` and `error`.

Limits: a 512,000-character cap per accumulated text/reasoning stream, a 120 s
read timeout, and HTTP cancellation when the collector is cancelled. The UI
shows a collapsible Reasoning section labelled “Thinking…” while deltas arrive;
it never invents reasoning when the provider sends none. Reasoning is rendered
through the compact Markdown path (paragraphs, emphasis, lists, headings, code)
rather than as plain text, and is displayed and stored only as part of the
encrypted reply; it is never added to future cloud context. Streaming placeholders are display-only and are excluded from the
archive until the final reply replaces them. Stop keeps the partial answer,
marks it stopped and cancels the call.

### 6.5 Markdown rendering and model selection

Assistant replies are parsed on-device by `MarkdownParser.kt` and rendered by
`MarkdownText.kt`. The supported subset is headings, paragraphs, bullet and
ordered lists (including nesting), fenced code, blockquotes, tables, horizontal
rules, bold, italic, strikethrough, inline code, HTTPS links and autolinks.
Remote images are never fetched: image syntax renders as alt text. Non-HTTPS
links stay visible as literal text. User messages remain plain text. The parser
is dependency-free and covered by JVM tests, including malformed/unclosed input.

`CloudProviders.kt` holds a curated, default-first catalog per built-in provider.
Settings shows an `ExposedDropdownMenuBox` for those providers and a free-form
model field only for custom endpoints. `modelChoicesFor()` prepends an unknown
saved model as “Saved current model” so an upgrade never silently changes the
configured model. The catalog is app-side metadata; it does not call a provider
model-listing endpoint. The only model-listing request is the opt-in local Ollama
`/api/tags` picker described in §6.3.1, which is refused for public hosts.

## 7. Permissions and manifest justifications

| Permission / component | Why |
|---|---|
| `INTERNET` | Opt-in cloud chat. |
| `ACCESS_NETWORK_STATE` | Refuse cloud requests offline; no queuing. |
| `RECORD_AUDIO` | Dictation, hands-free voice and the opt-in wake-word foreground service; requested at first use or during wake-word disclosure. |
| `FOREGROUND_SERVICE_MICROPHONE` | Required for the opt-in wake-word service to process microphone audio; Android shows the persistent notification. |
| `WAKE_LOCK` | Partial wake lock only while the opt-in wake-word service is capturing, so “Hey Lucent” works with the screen off. |
| `CAMERA` | Take a photo on explicit tap only. |
| `POST_NOTIFICATIONS` | Reminder delivery and the persistent wake-word listening indicator (requested with the wake-word toggle). Android's own microphone indicator covers voice. |
| `BIND_ACCESSIBILITY_SERVICE` | Local screen context; opt-in in Android Settings. |
| `BIND_QUICK_SETTINGS_TILE` | Restricts the “Ask Lucent” tile service to the system. |
| `RoleManager.ROLE_ASSISTANT` | Opt-in system role request; enables assistant invocation. |
| Photo picker | Scoped selection; no `READ_MEDIA_IMAGES`. |

Not requested: location, contacts, SMS, call log, broad storage, ad ID,
`QUERY_ALL_PACKAGES` or `SCHEDULE_EXACT_ALARM`. Manifest `<queries>` covers
launcher activities and the intent types the assistant opens; reminders use
WorkManager and may be delayed under Doze. Alarm and timer intents are handed to
the user's clock app, which owns their scheduling.

## 8. Sample code

### 8.1 Nano seam

```kotlin
class GeminiNanoEngine(context: Context) : OnDeviceEngine {
    private val appContext = context.applicationContext
    val aicoreDetected: Boolean = runCatching {
        appContext.packageManager.getPackageInfo("com.google.android.aicore", 0)
    }.isSuccess

    // Intentionally false until a pinned preview SDK is compiled in.
    override fun isAvailable(): Boolean = false
    override fun canGenerate(): Boolean = false
    override suspend fun generate(prompt: String, categories: Set<DataCategory>): String? = null
}
```

The seam is what matters: a production adapter can implement `generate()` using
ML Kit GenAI/AICore without changing the router, UI, or consent ledger. Until
then the app must not claim on-device LLM inference.

### 8.2 Screen snapshot limits

```kotlin
private companion object {
    const val MAX_NODES = 220
    const val MAX_DEPTH = 14
    const val MAX_BYTES = 32_000
}
```

Password fields become `"[password field]"`; Lucent's own package is excluded;
the JSON is held in memory only and discarded after the local reply.

### 8.3 Over-app assistant host

The assistant is a bottom sheet. By default it is composed inside
`MainActivity`. The optional “Show over other apps” setting adds a second host
without changing the sheet, view model or voice stack:

- `SYSTEM_ALERT_WINDOW` is declared but never requested implicitly. Enabling the
  setting opens `Settings.ACTION_MANAGE_OVERLAY_PERMISSION` for this package and
  only stores the preference after Android reports the grant.
- `AssistantOverlayService` is a `specialUse` foreground service that owns a
  `ComposeView` in a `TYPE_APPLICATION_OVERLAY` window. It implements the
  lifecycle, view-model-store, saved-state and back-dispatcher owners itself.
  The window is full-screen, translucent, `FLAG_SECURE` and drawn above the
  caller; the sheet and its dim scrim live inside it.
- If the permission is missing, invocation still works: `MainActivity` opens the
  in-Lucent sheet and shows a short explanation. The preference being off also
  keeps the in-Lucent path.
- Activity-result APIs (system photo picker, runtime permission prompts) and
  deep links need an Activity token. A transparent `AssistantBridgeActivity`
  receives those requests and reports results back to the service. Launches use
  `PendingIntent.getActivity` with
  `setPendingIntentCreatorBackgroundActivityStartMode(ALLOWED)` so Android 14+
  does not block the start while only the overlay window is visible.
- Reading the app underneath: accessibility marks the caller's window
  non-interactive while a full-screen overlay covers it. For an explicit screen
  query only, `ScreenContextProvider` calls a wrapper that hides Lucent's overlay
  for a moment, captures the topmost non-Lucent application window, then restores
  the sheet. The read is still in-memory, package-filtered, bounded, and local
  only; it cannot route to cloud.
- Closing the sheet removes the window and stops the foreground service. An
  ongoing low-importance notification with a Close action mirrors the visible
  overlay. The window is `FLAG_SECURE`, keeping chat content out of screenshots
  and recents.

### 8.4 Routing invariant test

```kotlin
@Test
fun `screen context can never route to cloud`() {
    val decision = router(cloud = true).decide(
        prompt = "What does this button do?",
        categories = setOf(DataCategory.SCREEN_CONTENT),
        includeScreen = true,
        hasAttachment = false,
        localTask = null
    )
    assertTrue(decision is RoutingDecision.Local)
}
```

## 9. Known limitations and risks

- Wake-word hardware pass (2026-12-18) verified screen-on/off detection, locked
  “Unlock to continue” with no capture, unlocked overlay wake-listen, fail-closed
  on-device STT, other-app-mic/assistant pausing, mic-revoke stop and no stored
  audio. Live-call pausing is policy-tested only; false-trigger rate in real
  noise, successful on-device recognition (the test device's recognizer service
  fails to bind) and non-arm64-v8a ABIs remain unverified. The bundled zh-en
  model is matched against its phoneme tokens in JVM tests.

1. **Screen capture invocation:** the service excludes Lucent's own UI. In-app
   questions read the app under the sheet only when it is not Lucent; over-app
   mode hides the overlay for the explicit capture and then restores it. If no
   non-Lucent application window exists (for example on the launcher or while
   another full-screen overlay is on top), the reply explains that nothing was
   read. Wait for the accessibility service to bind after enabling it.
2. **No Nano model:** adapter is a seam only.
3. **No cloud vision:** images stay local and cannot be described.
4. **No real Gemini Live audio bridge:** voice conversation is turn-based
   STT/TTS, not bidirectional streaming audio; no 45+ language translation.
5. **No third-party app integrations:** OAuth connectors (Gmail, Calendar,
   Photos) do not exist. The Digital Assistant can launch apps and use standard
   Android intents, but it cannot read or modify another app's content or automate
   its UI.
6. **AISeal is documentation-only.**
7. **Compromise of the device or relay operator** remains out of scope of app
   controls; the relay must add authentication, rate limiting and TLS termination.
8. **Accessibility is powerful:** only enabled by the user, bounded, redacted, and
   never used for automation in this build.
9. **Digital Assistant scope is intentionally small:** the deterministic parser
   covers the documented commands; other phrasing falls back to the normal
   assistant. It is not a general natural-language device agent.
10. **Assistant triggers are platform-controlled:** power-button hold and corner
    swipe belong to Android/OEM; Lucent only receives the assistant role.
    Reminders can be delayed under Doze, and alarm/timer behavior depends on the
    installed clock app.

## 10. Verification

A workstation with JDK 17 and Android SDK 35 can run:

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug
```

Unit tests cover routing invariants, direct-provider target resolution, request
building/parsing and key redaction, sensitivity classification, local summaries,
quiz generation, relay-URL policy, retention, Markdown block parsing and inline
styling, the Live visual-state mapping, plus the Digital Assistant command/time
parser. On 2026-12-15 all three commands passed on JDK 17 / Android SDK 35:
`assembleDebug` produced a debug APK, 122 JVM unit tests passed, and lint
reported 0 errors and 56 warnings. The same
build was installed on a physical Android 16 device; real Gemini output,
per-request consent, attachment-local-only behavior, the provider model dropdown
and Markdown rendering of a table, lists, inline code and a fenced block were
verified without raw markers.

The Digital Assistant was device-verified separately: invocation through
`ACTION_ASSIST`, `ACTION_VOICE_COMMAND`, the Settings button, the Chat top-bar
button and the assistant-role corner swipe; “open calculator” launched the
installed app; a confirmed reminder was stored encrypted, listed, deleted and
delivered by WorkManager with a notification that reopened Lucent; a 7:30 AM
alarm appeared in Fossify Clock; and a one-minute timer started there. A
compound reminder phrase kept “meet in the office” as its text, and a past time
was refused without saving. Power-button hold is OEM-controlled on the realme
test device and did not open Lucent. Absence of key/prompt leakage was rechecked.
The 2026-12-11 assistant-sheet pass added and device-verified: the PEEK/HALF/FULL
frosted sheet, screen chips and the inline screen-access notice, local timer
confirmation, photo attach/remove with an encrypted preview, sheet expand/close
and back, the Settings toggle, and the permission-gated overlay over Settings.
Over-app checks used `uiautomator` (the window is `FLAG_SECURE`): with the overlay
open, Settings remained the top resumed activity and `mViewVisibility=0x0`, while
the Lucent window was drawn above it; typing and a Gemini reply, inline mic scope,
Live listening/stop, the photo picker round-trip, screen-context capture (28
Settings elements, local-only) and back-to-Settings all passed. With the setting
off, invocation reopened the in-Lucent sheet and started no overlay service.
The 2026-12-12 Live pass device-verified the floating dark sheet, state-aware
waveform (Ready, Listening, Speaking, Muted), consent-gated microphone start,
mute/unmute, typed turns with spoken replies, tap-to-interrupt returning Speaking
to Listening, the CameraX front/rear preview card (local-only), the local
screen-share pill and local screen reply, and the ended state.

The 2026-12-14 privacy pass added instrumented tests and a fail-closed device
sweep. Sixteen instrumented tests run on a physical Android 16 device over
`am instrument` and cover AES-GCM round-trips and ciphertext-only files, tamper
and wrong-key rejection, attachment id validation and deletion, consent ledger
scopes (once/session/always), denial and session isolation, retention order,
hydrate-before-purge, and one-tap deletion of archives, attachments and settings.
They use randomized cache roots and Keystore aliases, so they never read or
mutate real user data; a before/after hash check of the real encrypted stores is
unchanged across a suite run. Application startup is read-only and retention runs
from the UI and its worker, so an instrumentation-only process cannot rewrite
archives. The device sweep confirmed: a denied microphone prompt shows the
requirement notice and starts no session (camera denial uses the same launcher
path); backgrounding releases the microphone and camera and returns to Paused
(not Listening) with a distinct “Paused / Resume listening” label; revoking
Accessibility during a screen share clears the pill and `includeScreen` within
~3s via a two-miss hysteresis; and no audio, camera frame, screen text or
attachment plaintext is written to app storage. CI (`.github/workflows/android-ci.yml`) runs the JVM
tests, lint and debug assemble; instrumented tests remain device-only and must
not be run through `connectedDebugAndroidTest`, which uninstalls the app and
wipes local data. Instrumented UI automation of the cloud-consent decline path
is not included because it needs injected fakes; it remains part of the manual
fail-closed pass. Re-check `PROJECT_STATE.md` before assuming a later change
still builds.

The 2026-12-14/15 provider trust pass added MockWebServer coverage for the
direct-provider SSE path and device-verified the same paths against a local mock:
partial deltas followed by a done event, a mid-stream error after partial text,
an HTTP 500 with a redacted provider detail, reasoning deltas rendered in the
separate Reasoning section, and the key sent only as `Authorization: Bearer ...`
with no key material in the URL or app storage. Mid-stream provider errors now
redact the configured key before truncation, matching the HTTP-status path. The
device pass also found and fixed a Settings bug: after saving a custom-provider
model, the Model ID field became a read-only dropdown whose only option was the
saved ID, so the model could never be changed. Custom providers now always keep
an editable field; built-in providers keep the curated dropdown.

The 2026-12-17 pass added `ChatCloudConsentInstrumentedTest`, which runs the real
`ChatViewModel` and `AppContainer` against an isolated storage root and a local
MockWebServer endpoint: declining cloud consent sends no request and records a
blocked local turn, while approving sends exactly one request (with no
`Authorization` header when the custom key is blank) and records the disclosure.
All 18 instrumented tests pass via `am instrument`. On device, revoking
microphone/camera in Android Settings updated Privacy Hub; Live with the
microphone revoked stopped at consent, and denying the OS camera prompt after
app consent left Chat with “Permission was not granted. Nothing was captured.”
without opening a camera activity. Rotating the device during a Live listening
session ended the session cleanly (Ready, recognizer/TTS released, no crash).
Local Ollama was device-verified for keyless streaming, model unload, Reasoning
Markdown, web search with sources and the `/api/tags` installed-model picker;
Google News relevance filtering and the Stop-cancellation fix for in-flight tool
rounds are covered by JVM/MockWebServer tests. `assembleDebug`, 148 JVM tests
and `lintDebug` (0 errors, 6 warnings) passed at that point.

The 2026-12-17 wake-word change added 20 wake JVM tests (168 total, all
passing) and two instrumented assertions (19 total). The debug APK is ~104 MB
because it bundles the arm64-v8a sherpa-onnx runtime and the zh-en KWS model
(~14 MB AAR, ~5.3 MB assets). On 2026-12-18 all 19 instrumented tests passed on
the RMX5250 via `am instrument` with wake word off, `lintDebug` passed (0
errors, 6 warnings), and the physical wake pass covered screen-on/off
detection, locked “Unlock to continue” with no command capture, unlocked
overlay wake-listen, the on-device-STT fail-closed notice, other-app-mic and
open-assistant pausing, Privacy Hub microphone revoke stopping the service, and
no audio/transcript files in app storage. A teardown race found in that pass
(evaluating the wake gate after the detecting `AudioRecord` had already cleared
its session id, so the stopping record looked like another app recording and
the trigger was ignored) was fixed by evaluating the gate while the record is
still active. Live-call pausing (policy-tested), successful on-device
recognition (the test device's recognizer fails to bind) and false-accept rate
in noise remain unverified.

## 11. Acceptance criteria for the alpha

- No prompt, screen text, caption or model output is written to logs.
- Screen and attachment paths return local-only routes under a cloud-enabled
  configuration (covered by unit tests).
- Sensitive categories require a fresh confirmation each time; declining sends
  nothing.
- Cloud is off by default; no key is bundled in the APK or committed. Optional
  direct keys are encrypted at rest and never logged or placed in a URL.
- History, training and cloud are three separate controls.
- Retention can be set to 3 months, 36 months, or manual; deletion removes
  encrypted files and attachment ciphertext.
- Every assistant reply shows a route badge (on-device, local-only, cloud, demo,
  blocked).
- Assistant Markdown never shows raw emphasis/fence markers and never triggers a
  remote image fetch; only HTTPS links are clickable.
- Voice sessions are screen-owned: leaving Live or the assistant stops the
  recognizer and TTS. Android's microphone and TTS indicators remain authoritative.
- Wake word stays off unless disclosed and enabled; its audio is memory-only and
  never uploaded; locked devices show “Unlock to continue” without capturing
  command audio; wake-initiated speech recognition is on-device-only and fails
  closed when unavailable.
- Digital-assistant commands are parsed on-device; only unrecognized prompts can
  enter the existing cloud path with consent.
- Side-effecting assistant actions require confirmation, and reminders are
  encrypted and removed by the all-data wipe.
- Reminder notifications are private on the lock screen; only a generic public
  version is shown, and Done/Snooze act without opening the conversation.
- The app does not request `QUERY_ALL_PACKAGES`; app lookup uses launcher-visible
  activities.
- Relay rejects malformed/oversized bodies and never logs prompt bodies.
