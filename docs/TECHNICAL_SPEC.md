# Lucent — Technical Specification (Alpha)

> **Status:** implementation alpha, not a shipped product. This document separates
> what is compiled into the app from what is designed but deliberately scaffolded.
> Read `.project-memory/PROJECT_STATE.md` for the current verified state.

## 1. Product summary

Lucent is a privacy-first Android assistant. It combines:

- encrypted chat with text and image attachments; a screenshot, camera frame or
  attached image is analyzed by cloud vision only after its own explicit
  one-time approval;
- screen understanding through an AccessibilityService: a bounded local text
  snapshot plus an optional in-memory screenshot that can leave the device only
  through that per-request vision consent;
- on-demand Live camera capture (CameraX) with the same one-time vision consent
  and in-memory-only frames;
- hands-free voice conversation built on Android's default speech recognizer
  and text-to-speech, with turn-based listening only while TTS is silent;
- an opt-in on-device “Hey Lucent” wake word with a bundled open-source
  sherpa-onnx spotter, foreground service, persistent notification, and
  on-device-only speech recognition after wake;
- on-device content tasks (extractive summaries and quizzes);
- an on-device Digital Assistant for common device actions, including a direct
  torch toggle and guided Settings/panel launches for Wi-Fi, Bluetooth, hotspot,
  location, mobile data and airplane mode, plus reminders, alarms and timers,
  exposed through Android's assistant role and an in-app surface;
- a privacy hub with per-use consent, activity receipts, retention and deletion;
- a router that decides local vs. cloud before any network call.

The design goal is not feature parity at any cost. The goal is a defensible
privacy posture in which every data path is explicit, visible, and revocable.

Package: `com.lucent.assistant`  
Min SDK: 29 · Target/compile SDK: 35 · Kotlin 2.0.21 · Compose Material 3

## 2. Scope and honest status

| Area | Alpha status | Notes |
|---|---|---|
| Text chat | Implemented, device-verified | Local demo/extractive replies; encrypted history. History-sheet conversation actions rename, export (passphrase-encrypted `.lucent` file by default via Android’s Save-to picker, or Markdown/JSON/plain text with an unencrypted-copy warning and in-memory share sheet), import encrypted conversation (system file picker, local passphrase, preview) and delete; per-message Delete in Chat removes orphaned encrypted attachments. Assistant text renders a bounded Markdown subset (tables, lists, code, quotes, emphasis and HTTPS links) without fetching remote images. |
| Cloud answers | Implemented via relay or direct provider | Requires user opt-in, an explicit one-time first-cloud disclosure before the first optional request leaves the device, and per-request consent for sensitive content. Relay mode needs an HTTPS origin and a valid relay access token (stored encrypted on-device, sent only as `Authorization: Bearer`); direct mode stores the provider key encrypted on-device. Built-in providers use a curated model dropdown; custom endpoints keep manual model entry. HTTPS is the default; an explicit off-by-default setting allows HTTP for a trusted local model or relay. Real Gemini output, Markdown rendering and the model picker are device-verified; the reference relay is mock-mode by default without a server key and has been live-verified against real Gemini locally (2026-12-26) and over HTTPS/HSTS through Caddy internal TLS on a separate Debian LAN test VM (2026-12-27). |
| Voice dictation | Implemented, device-verified | Android's default `SpeechRecognizer` behind the microphone consent ledger; the system service may use the network and nothing is stored by Lucent. |
| Speech output | Implemented, device-verified | Android's default `TextToSpeech` engine. **Speak/Stop** is available on assistant replies, and a persistent **Auto-speak** toggle reads new replies aloud. Off by default; history is never replayed. |
| Message tools | Implemented, device-verified | **Copy** and **Edit** under user prompts; **Copy** and **Speak/Stop** under assistant replies; Chat adds a confirmed **Delete** (Assistant omits it). Editing a prompt truncates later turns and resubmits. |
| Conversation management | Implemented, instrumented-tested; dialogs/picker checked on device | History-sheet overflow: Rename (normalized, 80-char cap, blank rejected), Export and confirmed Delete; history sheet has **Import encrypted conversation**. Delete cancels generation/pending consent/disclosure, removes empty threads, resets active state and deletes orphaned encrypted attachments. Export defaults to **Encrypted file (recommended)**: passphrase + confirm with no-recovery warning, versioned AAD-authenticated `.lucent` envelope (PBKDF2-HMAC-SHA256 210,000 iterations, random salt, AES-256-GCM random IV/tag) around the sanitized structured JSON payload, saved through `CreateDocument` as `lucent-<slug>-YYYY-MM-DD.lucent` with no storage permission, `FileProvider` or network path; passphrase/key/plaintext buffers are cleared and the passphrase is never stored or recoverable. **Share as text** formats Markdown/JSON/plain text in memory with an unencrypted warning via `ACTION_SEND`. Both exclude reasoning/streaming placeholders and include attachment metadata only. Import reads the picked file (≤16 MiB), decrypts locally, fails closed on wrong passphrase/tamper with nothing imported (retry allowed), previews title/message count, and adds a new encrypted thread with fresh ids, 200-message cap, attachment metadata only, `cloudSafe=false`, and a non-evicting refusal at 40 threads. Full picker round-trip is instrumented-tested, not exercised end-to-end on device. |
| Permission-denial polish | Implemented, unit-tested | Shared `PermissionDenial.kt` app-settings intent/notice matcher; **Open settings** on permission-denial notices in Chat, Live, Assistant (in-app + overlay service), Settings wake word and Privacy Hub; permanent denials add “Android will not ask again” copy. |
| Voice conversation | Implemented, device-verified | Hands-free STT → router → TTS → listen loop on the **Live** tab and in the assistant, presented as a dark floating voice sheet with a 60fps state-aware waveform, mute, typed turns, an expandable transcript and a tap-to-interrupt barging control. Transcripts are temporary by default; a global setting saves them to encrypted Chat history when history is also on. No audio or synthesized speech is stored. |
| Voice safety | Implemented, device-verified + instrumented | `VoiceConsentPolicy` (`core/voice/VoiceSafety.kt`) is shared by Live and the assistant: hands-free cloud auto-approval covers only non-vision text, and spoken “yes”/transcripts never approve a pending vision card. Backgrounding or leaving discards pending in-memory vision; backgrounding Live pauses and ignores late TTS completion; backgrounding the assistant clears Speaking, stops TTS and suspends spoken replies. Microphone revocation on START/RESUME ends an active voice session/dictation, and TTS unavailable/error ends the session with a visible notice. `SpeechPlayback` ignores stale callbacks, stops on partial `speak` failure and reports empty chunks as errors. Device-verified on the RMX5250 (Android 16) on 2026-12-20: Live background pause/resume and pending camera-frame vision discard with notice/camera release; Assistant background from Listening/Speaking showing “Live mode paused” and resuming to Listening; OS `RECORD_AUDIO` revocation fail-closed via process restart (permission restored); Live TTS unavailability by temporarily disabling both TTS packages then restoring them (visible “Speech stopped unexpectedly”/“Speech output is unavailable” notices). Assistant pending-vision discard and Assistant TTS-unavailable paths are instrumented-tested. |
| Wake word (“Hey Lucent”) | Implemented, device-verified | Off by default. Settings disclosure + microphone (Allow always) and notification permission; `WakeWordService` microphone FGS with persistent notification/Turn off, bundled sherpa-onnx zh-en KWS model in `assets/wake/`, 16 kHz in-memory audio, pauses for calls/other recordings/assistant/missing consent, locked “Unlock to continue” with no command capture, on-device-only STT after wake with fail-closed notice. Model/runtime licenses in `THIRD_PARTY_NOTICES.md`. Device-verified on the RMX5250 (Android 16) on 2026-12-18: screen-on/off “Hey Lucent” detection, locked “Unlock to continue” with no capture, unlocked overlay wake-listen, on-device-STT fail-closed notice, other-app-mic and open-assistant pausing, Privacy Hub mic revoke stopping the service, and no audio/transcript files. Successful on-device recognition, live-call pausing and false-accept rate in noise remain unverified. |
| Live camera preview | Implemented, device-verified | CameraX front/rear viewfinder inside the Live sheet, gated by the camera consent ledger and Android runtime permission. The “Ask what camera sees” button captures one on-demand frame (`ImageCapture`), encodes an ephemeral JPEG in memory and pauses for a separate one-time cloud vision approval. Declining discards the frame; nothing is recorded, stored or uploaded without approval. Device-verified: preview controls, app consent → Allow once, capture → consent card → Keep local discard, ONCE re-prompt after closing the preview, and an approved one-frame send returning a real Gemini visual reply (2026-12-20) with no persisted frame markers. |
| Live screen sharing | Implemented, device-verified | The share switch attaches a bounded Accessibility text snapshot plus one in-memory screenshot to the next turn. With cloud ready, the turn pauses for the same per-request vision consent card; otherwise it returns a local text reply with an honest screenshot note. No pixel stream. |
| Image input | Implemented, device-verified | Photo-picker image is encrypted on device. On demand, an approved vision request decrypts/decodes it into one ephemeral JPEG in memory and sends it for that request only; with cloud off/unconfigured it stays unprocessed because there is no on-device vision model. Device-verified 2026-12-20: an approved neutral synthetic image returned a correct real Gemini answer while the original stayed encrypted and unmodified. |
| Screen context | Implemented, device-verified | Accessibility snapshot (password redaction, bounded nodes/bytes/depth, own-package exclusion) plus one in-memory screenshot on Android 11+ (`canTakeScreenshot`, window-specific API on Android 14+). Screenshot failure or `FLAG_SECURE` fails closed to the local text reply with a note. Cloud vision is offered only through a separate one-time consent card. Device-verified on the RMX5250 (Android 16) on 2026-12-22: overlay above a non-Settings third-party app, password field redacted (`[password field]`) with the typed secret absent, a 300-node layout truncated to 171 elements with the truncation notice, `FLAG_SECURE` blocking screencap, own-UI exclusion when Lucent is full-screen, and the per-request vision consent **Keep local** path sending nothing. Keyguard behavior remains unverified. See §4.3 and §9. |
| Device controls | Implemented, device-verified | Torch is toggled through `CameraManager.setTorchMode` after the confirmation card (device-verified on/off). Wi-Fi and mobile data open the closest system panel; Bluetooth, hotspot, location and airplane mode open their Settings pages, with guidance that the user must tap the switch and nothing was changed automatically. Device-verified: Wi-Fi panel opened, `wifi_on` stayed 0. Apps cannot directly toggle those radios on modern Android. |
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
        SCREEN["ScreenContextService<br/>AccessibilityService<br/>text + optional in-memory screenshot"]
        MEDIA["EncodedImage / ImageEncoder<br/>(ephemeral JPEG, redacted toString)"]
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
    ORCH -->|"screen capture on request"| SCREEN
    ORCH -->|"encode one approved image in memory"| MEDIA
    ORCH -->|"cloud only after policy + per-request consent"| RELAY
    ORCH -->|"direct HTTPS after policy + per-request consent"| DIRECT
    RELAY -->|"server-side key; validated image inline_data"| GEMINI
    UI --> CONSENT
    VM --> STORE
    WORK --> STORE
    VM --> LIVE
    ASST --> LIVE
    SCREEN -.->|"text snapshot + optional screenshot (memory only)"| ORCH
    MEDIA -.->|"one image for one approved request"| ORCH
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
│   ├── media/                Ephemeral EncodedImage + JPEG ImageEncoder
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

**First-cloud disclosure gate.** Before any optional cloud request can leave the
device, `InferenceRouter.decide` checks
`PrivacySettings.firstCloudDisclosureAcknowledged` (default `false`; the legacy
`cloudDisclosureAcknowledged` JSON key is ignored so existing installs see the
disclosure once). While false, every cloud-eligible request on Chat, the Digital
Assistant and Live returns `RoutingDecision.CloudDisclosureRequired` carrying a
structured `CloudFirstUseDisclosure(destination, transport, whatIsSent,
retention, destinationNote, requiresPerRequestConsent)`. The on-screen card shows
the active destination (relay host or direct provider), transport (TLS or
explicit HTTP), what is sent, retention and the direct-endpoint/search note, with
**Keep local** and **Acknowledge & send**. Only that explicit on-screen action
sets the flag; enabling cloud, onboarding and hands-free voice cannot, and
`VoiceConsentPolicy.canVoiceAcknowledgeFirstCloudDisclosure()` is `false`.
Declining sends nothing and leaves the flag `false`. After acknowledgement,
general requests proceed; sensitive and vision requests still stop at their own
per-request consent cards with the original disclosure, image and context
preserved. `CloudGateway.complete`/`stream` also refuse while the flag is false
(defense in depth). Chat, Assistant and Live keep pending state and clear it on
decline, background or leave; a Live acknowledgement never auto-approves a
sensitive or vision request, even when **Hands-free cloud sends** is on.

**Invariant:** screen text, screenshots, camera frames and image attachments
never enter a cloud request implicitly. Each visual payload needs its own
per-request consent card (never auto-approved by Hands-free cloud sends), and
sensitive categories never auto-escalate.

### 4.3 Screen context and one-time cloud vision

```mermaid
sequenceDiagram
    participant U as User
    participant AS as AccessibilityService
    participant O as Orchestrator + router
    participant UI as Consent card
    participant G as CloudGateway / relay

    U->>O: "Ask about this screen" (explicit chip/button)
    O->>AS: capture one snapshot + optional screenshot (in memory)
    AS-->>O: ScreenSnapshot(text preview, optional EncodedImage)
    alt cloud off, not configured, or offline
        O-->>U: Local text reply + honest reason/note
    else screenshot missing or FLAG_SECURE/timeout/API<30
        O-->>U: Local text reply + screenshotNote (nothing sent)
    else cloud ready
        O->>UI: CloudConsentRequired(vision disclosure, image, text context)
        alt User taps "Keep local" / declines
            UI-->>U: "Nothing left this device"; image discarded, zero requests
        else User taps "Send image once"
            U->>G: TLS POST with one JPEG + bounded text snapshot for this request
            G-->>U: Cloud vision reply; route notes "one screenshot sent once"
        end
    end
```

**Capture and bounds.** `ScreenContextService` selects the topmost visible
non-Lucent application window (or `rootInActiveWindow` when it is another app)
only after an explicit screen request. It bounds traversal to 220 nodes / 32 KB
and redacts password fields. On Android 11+ the service declares
`android:canTakeScreenshot="true"` and takes one screenshot with
`takeScreenshotOfWindow(windowId)` on Android 14+ or `takeScreenshot(...)` below
that, with a 2.5 s timeout. `HardwareBuffer` → `Bitmap` conversion and JPEG
encoding happen off the main thread; the bitmap and buffer are recycled. The
JPEG is bounded by `ImageEncoder` (max 1280 px edge, stepped quality, 1.2 MB
cap). Nothing is written to disk or logs. If capture fails (API 29, protected
`FLAG_SECURE` window, timeout, decode/encode failure, missing access) the reply
falls back closed to the local text snapshot plus `screenshotNote`; no
image-less cloud vision request is created. Over-app mode hides Lucent's overlay
briefly before capture so it is not included, then restores it.

**Consent.** `InferenceRouter.decide(..., visionKind = SCREENSHOT)` requires
cloud enabled, a configured valid relay/direct target and network online;
otherwise the result is a local reply naming the reason. When ready it returns
`CloudConsentRequired` with a disclosure naming the payload (screenshot plus
bounded text snapshot; camera frame; or attached image), destination, transport
(TLS or explicit HTTP), one-time memory retention and the fact that the payload
is not added to future cloud context. If the one-time first-cloud disclosure has
not yet been acknowledged, the request stops there first while keeping the image
in memory; after acknowledgement it proceeds to this separate vision consent
card (never merged, never auto-approved). The app-level consent UI (`ExplicitCloud
Dialog`, the overlay/assistant card and the Live card) shows “Send image once”
vs “Keep local”. Voice auto-approval (`voiceCloudAutoApprove`) is gated to
non-vision turns, and voice “yes”/hands-free loops cannot approve a pending
vision card. One pending consent exists at a time; leaving the screen or
backgrounding the Live assistant drops the pending image.

**Transport.** On approval `CloudGateway` attaches the one image to the final
user message only: an OpenAI-compatible `image_url` data URL, an Anthropic
base64 image source, or Gemini `inline_data`. The relay accepts at most 4
images per request (JPEG/PNG/WebP/GIF), at most 2,000,000 base64 characters
each and 4,000,000 total, validates base64 on user messages only and forwards
`inline_data` to Gemini with a 6 MB body cap. The approved image is never
written into the archived `ChatMessage` (the user message stays `cloudSafe =
false`), and the cloud reply’s route detail notes the one-time payload. A
`toString()` on `EncodedImage` redacts the base64 payload.

**Live camera.** `LiveCameraPreview` uses CameraX `PreviewView` plus
`ImageCapture`. The “Ask what camera sees” button calls `takePicture` on demand,
converts the resulting image to a `Bitmap` off the main thread, encodes it with
`ImageEncoder` and releases/recycles intermediates. The frame is held only in
memory for one pending request; it is submitted to the same orchestrator vision
path (`CAMERA_FRAME`). Declining discards it with a local explanation. There is
no continuous frame analysis, recording, storage or background capture. The
camera app scope must be granted (Once/Session/Always); an ONCE grant is
consumed when the viewfinder closes, the session ends or the app goes to
background (not before preview starts), so the next use asks again.

**Attachments.** With cloud vision ready, `AttachmentManager.prepareCloudImage`
decrypts the selected encrypted attachment, decodes and re-encodes it as an
ephemeral JPEG only when the decision is cloud vision; with cloud off the
attachment is not decrypted and the local reply states that no on-device vision
model is available. The attachment remains encrypted at rest and unmodified.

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
is open, offers an on-demand CameraX viewfinder that can capture one frame for an
explicit cloud-vision approval, and can attach a bounded Accessibility text
snapshot plus screenshot to the next turn (still gated by the same per-request
vision card). Leaving the screen stops the recognizer, TTS and camera; an ONCE
camera grant is consumed, and any pending visual payload is discarded.

Voice safety is owned by the screens and a single pure policy:

- `VoiceConsentPolicy` is shared by Live and the assistant. Hands-free cloud
  auto-approval covers non-vision text only; a spoken “yes”/transcript never
  approves a pending vision card.
- Backgrounding Live pauses the session, clears speech/partial transcript state,
  discards any pending in-memory vision card with a notice, and ignores late TTS
  completion callbacks so a stale callback cannot reopen the microphone.
- Backgrounding the assistant stops TTS, clears `voiceSpeaking`/partials, suspends
  the spoken-reply effect and discards any pending in-memory vision card; leaving
  the assistant also discards pending vision. Text-only consent cards remain for
  an explicit tap.
- START/RESUME checks the microphone permission; revocation ends an active voice
  session or dictation with an inline notice. On Android 16 an OS revocation also
  kills the app process, so relaunch starts with no active session.
- TTS unavailable/error ends the session with a visible notice instead of leaving
  the sheet stuck in Speaking.
- While `firstCloudDisclosureAcknowledged` is false, voice auto-approval is
  blocked and a spoken transcript or “yes” cannot acknowledge the disclosure;
  `VoiceConsentPolicy` exposes `FIRST_CLOUD_EXPLICIT_TAP_NOTICE` (“Review the
  first-cloud disclosure on screen. Voice cannot acknowledge it.”). The explicit
  on-screen first-cloud acknowledgement never replaces per-request sensitive or
  vision consent, and a Live acknowledgement still shows the sensitive/vision
  consent card instead of auto-sending.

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
- **Device controls:** torch/flashlight commands use `CameraManager.setTorchMode`
  after confirmation; failures such as camera-in-use, missing flash or blocked
  torch control are reported without claiming a change. Wi-Fi, Bluetooth,
  hotspot, location, mobile data and airplane mode cannot be toggled directly by
  third-party apps on modern Android. After confirmation Lucent opens the
  closest official system panel (Wi-Fi / internet connectivity) or Settings page
  and says the user must tap the switch; the action card and result state
  explicitly that nothing was changed automatically. No `WRITE_SETTINGS`,
  `BLUETOOTH_CONNECT`, `NEARBY_WIFI_DEVICES` or location permission is requested.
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
  not truncate the answer. Nothing is written to disk. `SpeechPlayback` ignores
  stale `onDone`/`onError` callbacks after stop, release or a newer utterance,
  stops the engine and clears completion when a chunk's `speak` fails partway
  through, and surfaces empty speech text as an error; the voice loop ends with a
  visible notice when TTS is unavailable or errors.
- **Message tools:** a shared `MessageActions` row sits under both Chat and
  Digital Assistant bubbles. **Copy** writes the raw message to the system
  clipboard (Lucent does not retain the copy). **Speak/Stop** appears only on
  assistant replies; user prompts already show their text, so they keep **Copy**
  and **Edit** only. **Edit** appears only on user prompts; saving truncates that
  turn and every later turn, then resubmits the edited text through the normal
  router and streaming path. Editing is disabled while a reply is in flight. In
  Chat only, a confirmed **Delete** action removes one message.
- **Conversation actions, encrypted export/import and share:** `ThreadRow` in
  the history sheet has an overflow menu with **Rename**, **Export** and confirmed
  **Delete**; the sheet also has **Import encrypted conversation**. Rename
  normalizes titles (trim, collapse whitespace, max 80 chars) and persists via
  `ChatRepository`; blank titles are ignored. Deleting a message or conversation
  cancels the generation job/streaming placeholder, clears pending cloud consent
  and first-cloud disclosure, resets the active view/composer/pending attachment
  when the active thread is removed or emptied, persists through
  `ChatRepository`, and deletes encrypted attachments only when no remaining
  thread references their id.
  **Export** uses `ChatExporter` (Markdown `.md` `text/markdown`, JSON `.json`
  `application/json` with a versioned envelope and ISO timestamps, plain text
  `.txt` `text/plain`), filters streaming placeholders, strips provider reasoning
  and emits attachment metadata only. The dialog defaults to **Encrypted file
  (recommended)**: `EncryptedChatExport` validates a confirmed passphrase
  (`validateNewPassphrase`), wraps the structured JSON payload in a versioned
  AAD-authenticated ASCII JSON envelope (`format="lucent-encrypted-chat"`,
  `version=1`, `kdf="PBKDF2-HMAC-SHA256"`, `iterations=210000`,
  `cipher="AES-256-GCM"`, base64 16-byte salt, 12-byte IV and ciphertext+128-bit
  tag; AAD binds format/version/KDF/iterations/cipher/salt), formats
  `lucent-<slug>-YYYY-MM-DD.lucent` in UTC and launches Android’s `CreateDocument`
  Save-to picker (`application/octet-stream`) with no storage permission,
  `FileProvider` or network path. Passphrase chars, derived key bytes, plaintext
  arrays and `PBEKeySpec` passwords are cleared; the passphrase is never stored
  or recoverable. **Share as text** warns that the copy is unencrypted and sends
  `EXTRA_TEXT`/`EXTRA_SUBJECT`/`EXTRA_TITLE` via `ACTION_SEND` through the system
  chooser without writing a file.
  **Import** launches `OpenDocument` (`*/*`) and reads at most 16 MiB into memory;
  a passphrase dialog decrypts on `Dispatchers.Default`, clears the entered
  passphrase after each attempt, and shows a retryable inline error on failure
  (“Couldn’t decrypt this file. Check the passphrase and try again.” for wrong
  passphrase/tamper, nothing imported). Decryption rejects blank passphrases,
  non-Lucent/malformed/oversized files, unsupported versions, wrong
  KDF/cipher/iterations, bad salt/IV lengths and invalid decrypted payloads.
  Success shows a preview (title, message count, attachment-metadata-only note,
  local-only note); confirming calls `ChatViewModel.importConversation`, which
  refuses without eviction at the 40-thread limit, cancels generation/pending
  cloud state, selects the new thread, closes history, shows a notice and
  persists via `ChatRepository`. `EncryptedChatExport.prepareForImport` assigns
  fresh thread/message/attachment ids, strips reasoning/streaming state, caps at
  200 messages, normalizes blank titles, keeps attachment metadata only
  (unlinked from local blobs) and forces `cloudSafe=false` so imported text never
  enters future cloud context. File byte arrays are zeroed on cancel/complete.
- **Permission-denial action:** `PermissionDenial.kt` centralizes the app-details
  Settings intent, permanent-denial advisory check and keyword matching for
  plain-string notices. Chat’s composer notice, Live’s notice cards, Assistant’s
  in-app inline notice and overlay service (PendingIntent request code 13),
  Settings’ wake-word notice and Privacy Hub show **Open settings** when a notice
  is about an Android permission.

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
| Screen | Accessibility service enablement + `canTakeScreenshot` | on/off only; text snapshot and one screenshot on request; cloud vision needs a separate per-request approval |
| Photos | Android photo picker | per-selection; no library permission requested |

`ConsentManager` enforces the intersection of the Android permission and the
app ledger. Revoking in Lucent blocks immediately; revoking in Android Settings
also fails closed because `canUse()` checks both.

### 5.2 Route policy

| Input | On-device model? | Cloud setting | Result |
|---|---|---|---|
| Screen text only (no screenshot available) | any | any | **Local text reply** with note |
| Screenshot / camera frame / image attachment | no on-device vision | off, unconfigured or offline | **Local explanatory reply**; nothing sent |
| Screenshot / camera frame / image attachment | no on-device vision | on + valid cloud target + online | **One-time per-request vision consent** (CloudConsentRequired); decline sends nothing |
| Sensitive category | available | any | Local |
| Sensitive category | unavailable | off | Blocked |
| Sensitive category | unavailable | on + valid cloud target | One-time consent dialog |
| General | any | off | Local demo |
| General | any | on + valid cloud target | Cloud |
| Any | any | on, no/invalid relay or missing key | Blocked (never silent downgrade) |
| Offline cloud request | any | on | Blocked, not queued |

Hands-free voice auto-approval applies only to non-vision text turns; a
screenshot, camera frame or attachment always produces an on-screen consent card
even when **Hands-free cloud sends** is enabled. Spoken transcripts (including
“yes”) never approve a pending vision card, and backgrounding/leaving discards
the pending in-memory image. A revoked microphone ends an active voice session
or dictation, and TTS unavailable/error ends the session with a visible notice.

### 5.3 Cloud context filtering

`buildCloudMessages()` includes only text messages with `cloudSafe == true` and
non-blank text, capped at 12 history messages / 16 wire messages. The current
prompt is explicitly added after consent. Local-only replies, screen answers,
attachment answers and error messages are excluded. Digital-assistant commands
and action results are local-only; only an unrecognized `AskAssistant` turn can
enter the cloud path, with the same per-request consent. On an approved vision
request, the single ephemeral image and (for screenshots) the bounded text
snapshot are attached only to that final user request; they are never added to
the history window or future cloud context, and no image bytes are written into
the archived `ChatMessage`.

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
- Screenshot, camera-frame and decoded attachment JPEGs exist only in memory for
  one pending request/consent and are never written to disk, logs, activity or
  chat history. The encrypted attachment stays the only on-disk form.
- Direct-provider API keys are stored inside the encrypted settings envelope; the
  key is never written to logs, URLs, activity metadata, chat history or the
  repository. Switching providers clears it.

## 6. Relay protocol

### 6.1 HTTP

`GET /health` → `{ ok, service, model, mock, liveUpstream, authRequired }`
(unauthenticated; never contains secrets).

`POST /v1/chat` requires `Authorization: Bearer <RELAY_AUTH_TOKEN>`. Missing,
wrong, query-string or non-Bearer credentials → `401` with `WWW-Authenticate:
Bearer`; the server compares SHA-256 digests in constant time. A token is 32–512
visible ASCII characters and the relay refuses to start without one or with the
placeholder. The Android client validates the same policy before routing, sends
the token only as the `Authorization` header, and never puts it in a URL or log.

```json
{
  "messages": [
    {"role": "user", "text": "Explain photosynthesis"},
    {
      "role": "user",
      "text": "What is this?",
      "images": [{"mimeType": "image/jpeg", "data": "<base64>"}]
    },
    {"role": "model", "text": "..."}
  ],
  "categories": ["GENERAL"],
  "stream": false,
  "client": "lucent-android/0.1.0-alpha01"
}
```

`images` is optional and accepted only on `user` messages, at most 4 per
request. Each entry must be a whitelisted MIME type (`image/jpeg`, `image/png`,
`image/webp`, `image/gif`) with valid base64, at most 2,000,000 base64 characters
each and at most 4,000,000 total. The relay validates the shape again and turns
accepted images into Gemini `inline_data` parts after the user text. Images are
not written to logs.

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

Rules: 6 MB body cap, 24 messages max, 8,000 chars per message text, image
validation above, `application/json` content type required (`415`), 30 s body
read timeout, no request-body/image logging, `Cache-Control: no-store`, generic
errors, 75 s upstream timeout for a normal reply and a 180 s total cap for a
stream, client abort cancels upstream, no automatic retry. The relay also
enforces in-memory rate limits per hashed client key (default 30 requests/60 s,
bounded map, `429` + `Retry-After`; bad-auth attempts count) and concurrency caps
(16 global and 2 per client for chat → `503`/`429`; 16 global and 2 per client
for Live). `RELAY_TRUST_PROXY=1` opts into the last `X-Forwarded-For` entry;
otherwise forwarded headers are ignored. `RELAY_HOST` defaults to `127.0.0.1`.
Logs contain only aggregate fields (`route`, `status`, `durationMs`, rejection
reason), never prompts, images, tokens, API keys, Authorization headers or full
IPs. In relay mode the Gemini API key exists only in the server environment; the
client knows only the HTTPS origin and the encrypted shared access token. The
relay mock validates requests and accepts images but calls no model without a
server key. With an operator-supplied server key in untracked `relay/.env`, the
relay CLI was live-verified on 2026-12-26: unauthorized `401`, a real Gemini
non-stream reply, real SSE streaming and a real `inline_data` image request
passed, with no key, token, prompt or image in the aggregate logs. A device chat
through `adb reverse tcp:8787 tcp:8787` with the saved encrypted token also
returned a real reply badged “Cloud via relay”. On 2026-12-27 a separate
Debian 13 LAN test VM (Node 20.19.2, Caddy 2.6.2 with `tls internal`, hardened
systemd unit, root-only 0600 env file, key-only SSH, LAN-scoped ufw) passed
HTTPS `/health`, 401s, real Gemini non-stream/SSE/`inline_data` image requests,
TLS 1.2/1.3 acceptance, TLS 1.1 rejection, HSTS, HTTP→HTTPS 308 redirect, and
aggregate-only relay/Caddy logs with no token, key, prompt, header, upstream
URL or client IP leakage; external 8787/2019 were blocked. On the RMX5250
(Android 16), after the user installed the Caddy local root CA and saved the
relay origin/token, a Chat over `https://<LAN-IP>` returned `relay-ok` badged
“Cloud via relay” (`gemini-3.5-flash-lite`). That required a debug-only network
security config (`app/src/debug/`) trusting user-installed CAs: targetSdk 35
apps ignore user CAs by default, so the first attempt failed before reaching
the relay. Release builds have no network security config and trust system CAs
only (verified in the merged release manifest). App logcat, encrypted settings,
relay journal and Caddy journal scans found no token/key/prompt/Authorization/
Bearer; the only upstream-URL matches were unrelated ColorOS
`play.googleapis.com/generate_204` telemetry lines in system logcat, and Caddy
had zero access-log lines; device data was restored byte-for-byte from the
pre-test backup. On-device vision through the
relay and a publicly trusted hostname deployment remain unverified;
direct-Gemini vision paths are device-verified separately.

Client behavior: `resolveCloudTarget` requires a valid `relayAuthToken`;
missing/invalid tokens block routing with a Settings pointer. `401/403` maps to
“update the access token”, `429/503` to “rate limited or busy”, with no automatic
retry and no response-body echo. Switching providers, clearing the relay, or
turning off insecure HTTP for a saved `http://` relay clears the saved token.

### 6.2 Legacy WebSocket endpoint (unused by the app)

The reference relay still exposes `WSS /v1/live` for future bidirectional-audio
work, but the Android app no longer connects to it. Voice conversation now uses
Android's `SpeechRecognizer` and `TextToSpeech` locally. Upgrades require the
same bearer token and respect the Live connection caps; missing/wrong auth is
rejected with `401`, excess with `429`. The legacy endpoint accepts
`{"type":"start","encoding":"pcm16","sampleRate":16000,"channels":1}`, binary
PCM16 frames and returns mock `status`/`transcript` events while discarding
audio. Do not treat it as a working model bridge.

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
host is accepted only when the user turns on “Allow insecure HTTP”. Debug
builds overlay `app/src/debug/AndroidManifest.xml` and
`app/src/debug/res/xml/network_security_config.xml` to trust user-installed CAs
in addition to system CAs for private LAN/internal-TLS testing; release builds
keep the platform default (system CAs only). Request
bodies contain the consented prompt, cloud-safe history and — only for an
explicitly approved one-time vision request — one image encoded as an
OpenAI-compatible `image_url` data URL, an Anthropic base64 image source or
Gemini `inline_data`. Other requests never include screen content, images or
attachments. The API key is stored encrypted on-device and is never placed in a
URL, logged or echoed in error text. Provider errors are redacted before
display. Switching providers clears the saved key.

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
| `CAMERA` | Take a photo or capture one on-demand Live camera frame on explicit tap; approved cloud vision sends it only after a separate consent card. |
| `POST_NOTIFICATIONS` | Reminder delivery and the persistent wake-word listening indicator (requested with the wake-word toggle). Android's own microphone indicator covers voice. |
| `BIND_ACCESSIBILITY_SERVICE` | Screen context; opt-in in Android Settings. The service declares `canTakeScreenshot` (used on API 30+) for one in-memory screenshot on explicit request. |
| `BIND_QUICK_SETTINGS_TILE` | Restricts the “Ask Lucent” tile service to the system. |
| `RoleManager.ROLE_ASSISTANT` | Opt-in system role request; enables assistant invocation. |
| Photo picker | Scoped selection; no `READ_MEDIA_IMAGES`. |

Not requested: location, contacts, SMS, call log, broad storage, ad ID,
`QUERY_ALL_PACKAGES`, `SCHEDULE_EXACT_ALARM`, `WRITE_SETTINGS`,
`BLUETOOTH_CONNECT`, `NEARBY_WIFI_DEVICES` or Wi-Fi state permissions. Torch
uses `CameraManager.setTorchMode` (no extra permission); Wi-Fi, Bluetooth,
hotspot, location, mobile data and airplane mode commands open system panels or
Settings pages and ask the user to tap the switch. Manifest `<queries>` covers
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
  for a moment, captures the topmost non-Lucent application window (text
  snapshot plus one optional screenshot on API 30+), then restores the sheet.
  The read is in-memory, package-filtered and bounded. The text reply is local;
  a screenshot may leave the device only through a separate one-time vision
  consent card, never automatically. An ONCE camera permission requested from
  the overlay is consumed when the preview closes, the session ends or the
  service leaves the foreground.
- Closing the sheet removes the window and stops the foreground service. An
  ongoing low-importance notification with a Close action mirrors the visible
  overlay. The window is `FLAG_SECURE`, keeping chat content out of screenshots
  and recents.

### 8.4 Routing invariant test

```kotlin
@Test
fun `screen context with cloud ready asks for per-request vision consent`() {
    val decision = router(cloud = true).decide(
        prompt = "What does this button do?",
        categories = setOf(DataCategory.SCREEN_CONTENT),
        includeScreen = true,
        hasAttachment = false,
        localTask = null,
        visionKind = VisionPayloadKind.SCREENSHOT
    )
    assertTrue(decision is RoutingDecision.CloudConsentRequired)
}

@Test
fun `vision stays local when cloud is off`() {
    val decision = router(cloud = false).decide(
        prompt = "What is on my screen?",
        categories = setOf(DataCategory.SCREEN_CONTENT),
        includeScreen = true,
        hasAttachment = false,
        localTask = null,
        visionKind = VisionPayloadKind.SCREENSHOT
    )
    assertTrue(decision is RoutingDecision.Local)
}
```

For screenshots, camera frames and attachments the router never returns a
plain `RoutingDecision.Cloud`; only `CloudConsentRequired` or a local/blocked
fallback is possible. The app then asks for an explicit on-screen approval and
sends at most one ephemeral image for that turn.

## 9. Known limitations and risks

- Wake-word hardware pass (2026-12-18) verified screen-on/off detection, locked
  “Unlock to continue” with no capture, unlocked overlay wake-listen, fail-closed
  on-device STT, other-app-mic/assistant pausing, mic-revoke stop and no stored
  audio. Live-call pausing is policy-tested only; false-trigger rate in real
  noise, successful on-device recognition (the test device's recognizer service
  fails to bind) and non-arm64-v8a ABIs remain unverified. The bundled zh-en
  model is matched against its phoneme tokens in JVM tests.

1. **Screen capture invocation and platform limits:** the service excludes
   Lucent's own UI. In-app questions read the app under the sheet only when it is
   not Lucent; over-app mode hides the overlay for the explicit capture and then
   restores it. If no non-Lucent application window exists (for example on the
   launcher or while another full-screen overlay is on top), the reply explains
   that nothing was read. Screenshots need Android 11+; protected
   (`FLAG_SECURE`), timed-out or otherwise blocked captures fail closed to the
   local text reply with `screenshotNote`. Wait for the accessibility service to
   bind after enabling it, and re-enable it after reinstall on devices that
   disable it. Overlay over a non-Settings app, third-party password redaction,
   truncation, own-UI exclusion and `FLAG_SECURE` were device-verified on
   2026-12-22; keyguard behavior remains unverified.
2. **No Nano model:** adapter is a seam only.
3. **Vision is one-shot cloud vision only:** there is no on-device vision model,
   no continuous screen/camera analysis, no video, and no multi-image request
   from the app (the relay accepts up to 4 for protocol compatibility). Cloud
   vision needs cloud enabled, a configured valid target and network; otherwise
   the reply says why nothing was sent. The 2026-12-19/2026-12-20 device passes
   verified real Gemini screenshot, on-demand Live camera-frame and encrypted
   attachment cloud vision after **Send image once**, plus camera capture →
   consent → local discard; a real relay upstream with images is still
   unverified.
4. **System controls are limited by Android:** Lucent can toggle only the camera
   torch directly. Wi-Fi, Bluetooth, hotspot, location, mobile data and airplane
   mode open system panels/Settings pages and require the user's tap; Lucent
   states that nothing was changed automatically. A camera-in-use block reports
   torch failure. There is no screen touch/scroll/pinch automation.
5. **No real Gemini Live audio bridge:** voice conversation is turn-based
   STT/TTS, not bidirectional streaming audio; no 45+ language translation.
5. **No third-party app integrations:** OAuth connectors (Gmail, Calendar,
   Photos) do not exist. The Digital Assistant can launch apps and use standard
   Android intents, but it cannot read or modify another app's content or automate
   its UI.
6. **AISeal is documentation-only.**
7. **Compromise of the device or relay operator** remains out of scope of app
   controls; the relay implements bearer authentication and rate/concurrency
   limits, and TLS termination must be supplied by the operator's reverse proxy.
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
The 2026-12-22 screen-privacy pass verified the same build against a neutral
third-party test activity on the RMX5250 (Android 16; test content not recorded):
the overlay opened above a non-Settings app while it stayed the resumed activity;
with cloud enabled the per-request vision consent card appeared and **Keep
local** sent nothing; with cloud off the local reply read 7 elements with the
password field shown as `[password field]` and the typed secret absent; a
300-node test layout returned 171 elements plus “The snapshot was truncated to
protect memory and privacy.”; `screencap` while the overlay was visible was
black except the status bar (`FLAG_SECURE`); and a full-screen Lucent screen
query read no other window (own-UI exclusion). Bounds are collected in the
ephemeral snapshot but are not exposed in UI. The temporary test APK, `adb
reverse` and local test server were removed afterward and cloud assistance was
restored to on with Accessibility disabled. An apparent “Screen off” indicator
during `uiautomator` dumps was an artifact of the dump command temporarily
detaching the accessibility service on this ROM (~1.4 s); the UI state flow
tracked attach/detach correctly.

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

The 2026-12-19 vision/system-controls pass added real one-shot cloud vision and
guided device controls. `EncodedImage`/`ImageEncoder` hold one ephemeral JPEG in
memory; `InferenceRouter` returns a vision-specific `CloudConsentRequired` only
when cloud is configured and online, and voice auto-approval is disabled for
vision. Screen capture now declares `android:canTakeScreenshot="true"` (with
`tools:ignore="UnusedAttribute"` for minSdk 29; the service reports
capabilities=129) and fails closed to the local text reply plus
`screenshotNote`. Live's **Ask what camera sees** captures one CameraX frame on
demand. Flashlight uses a confirmed `CameraManager.setTorchMode`; Wi-Fi/mobile
data open `Settings.Panel` when resolvable and Bluetooth/hotspot/location/airplane
mode open Settings pages with explicit “tap the switch, nothing was changed”
guidance. On the RMX5250 (Android 16), `assembleDebug`,
`assembleDebugAndroidTest`, then-current 180 JVM tests, 22 instrumented tests via
`am instrument` (including decline/approve/no-persistence and blocked-screenshot
vision tests) and `lintDebug` (0 errors, 6 warnings) passed; the later
2026-12-20 voice safety pass brought these to 185 JVM and 31 instrumented tests;
the 2026-12-23 first-cloud pass brought them to 197 JVM and 39 instrumented
tests. Device-verified: a
real Gemini `gemini-3.5-flash-lite` screen screenshot was sent after **Send image
once** and produced a screen description; camera capture → vision consent → **Keep
local** discarded the frame and ONCE re-prompted; torch toggled on/off; the Wi-Fi
panel opened with `wifi_on` still 0. Relay mock-mode testing accepted a valid
base64 image (HTTP 200 mock) and rejected bad MIME/base64, non-user images and
empty messages (HTTP 400), with `node --check` passing. On 2026-12-20 an
approved Live camera frame and an approved encrypted image attachment were also
sent to real Gemini and returned visual replies with no persisted image markers
in app files, logs or extra attachments. A real relay upstream with images and
direct radio toggles remain unverified/not implementable; screen
touch/scroll/pinch automation is deferred.

The 2026-12-20 voice safety pass added `VoiceConsentPolicy`
(`core/voice/VoiceSafety.kt`) shared by Live and the assistant, pending-vision
discard on background/leave, Assistant background TTS cleanup and late-TTS
guards, microphone-revocation handling on START/RESUME, TTS unavailable/error
session ending with a visible notice, and `SpeechPlayback` stale-callback/partial-
failure/empty-chunk hardening. On the RMX5250 (Android 16),
`assembleDebug`, `assembleDebugAndroidTest`, 185 JVM tests, 31 instrumented tests
via explicit `am instrument` with wake word off (5 classes: 6 crypto + 4
lifecycle + 7 consent + 5 chat + 9 voice) and `lintDebug` (0 errors, 6 warnings)
passed. Device-verified: Live background pause/resume; Live pending
camera-frame vision card under hands-free cloud sends ON did not auto-send and
was discarded on Home with the discard notice and camera release; Assistant
background during Listening and Speaking showed “Live mode paused” and resumed
to Listening; revoking `RECORD_AUDIO` in Android Settings killed the process and
relaunch showed no active voice session (permission restored); temporarily
disabling both installed TTS packages made Live end with “Speech stopped
unexpectedly. Start a new session when you're ready.” and “Speech output is
unavailable on this device.” (both packages and `app.marmalade.tts` restored).
Assistant pending-vision discard and Assistant TTS-unavailable paths are covered
by instrumented tests rather than device simulation.

The 2026-12-23 first-cloud disclosure pass added an explicit one-time disclosure
gate for every optional cloud path. `InferenceRouter` returns
`CloudDisclosureRequired` with destination, transport, payload, retention and
search notes while `firstCloudDisclosureAcknowledged` is false;
`CloudGateway.complete`/`stream` reject calls until it is acknowledged;
`AssistantOrchestrator` carries `PendingFirstCloudDisclosure` with any pending
image/context preserved; Chat, Digital Assistant and Live render explicit
acknowledge/decline cards; enabling cloud, onboarding and voice/hands-free paths
cannot set the flag. `VoiceConsentPolicy` blocks hands-free auto-approval until
the flag is true. 12 new JVM tests (router gates for general/sensitive/vision/
camera, direct-provider notes, cloud-off/offline and acknowledged-sensitive
per-request consent, gateway refusal, voice policy) bring the suite to 197;
`FirstCloudDisclosureInstrumentedTest` adds 8 instrumented tests (39 total
across 6 classes). On the RMX5250 (Android 16), `assembleDebug`,
`assembleDebugAndroidTest`, `testDebugUnitTest` (197), `lintDebug` (0 errors,
6 warnings) and all 39 instrumented tests via explicit `am instrument` with wake
word off passed. Device-verified against a temporary local mock HTTP endpoint
via `adb reverse` with neutral synthetic prompts (content not recorded): the
first general Chat prompt showed “Before your first cloud request” with
destination, what-is-sent and retention copy, and **Keep local** sent zero
requests; the next prompt showed the disclosure again and **Acknowledge & send**
produced exactly one mock request and reply; a third general prompt skipped the
disclosure and produced one additional request; a synthetic sensitive-category
prompt still showed the per-request consent card and declining sent nothing; a
Live camera frame still showed **Send image once** after acknowledgement and
**Keep local** sent nothing; after restoring pre-acknowledgement data, the
over-app Assistant showed the inline disclosure with “Cloud disclosure needed”
and “Review the first-cloud disclosure on screen. Voice cannot acknowledge it.”
and **Keep local** sent nothing. Temporary test provider/mock server/reverse/test
APK were removed and original app data restored (Accessibility off/unbound, wake
word off, TTS unchanged). Assistant acknowledge and Live first-cloud card paths
remain instrumented-tested. Relay server-side testing remains deferred.

The 2026-12-23 chat-management/export/permission-denial pass added a confirmed
Chat message **Delete**, conversation **Rename/Export/Delete** in the history
overflow, and **Open settings** on permission-denial notices across Chat, Live,
Assistant (in-app and overlay), Settings wake notice and Privacy Hub. Deletion
cancels in-flight generation, clears pending consent/disclosure state, removes
empty threads, resets active composer/attachment state and removes only
unreferenced encrypted attachments. `ChatExporter` formats Markdown, JSON or
plain text in memory without provider reasoning, streaming placeholders or
image bytes, and the dialog warns that the share-sheet copy is unencrypted; no
file, storage permission, `FileProvider` or network path is added. `ChatExportTest`
(6), `ChatMaintenanceTest` (3) and `PermissionNoticeTest` (2) bring the suite to
208 JVM tests; `ChatManagementInstrumentedTest` (4) brings it to 43 instrumented
tests across 7 classes. Offline `assembleDebug`, `assembleDebugAndroidTest`,
`testDebugUnitTest` (208) and `lintDebug` (0 errors, 6 warnings) pass. On the
RMX5250 (Android 16), the conversation actions menu, export dialog (warning,
formats/MIME types) and rename dialog were opened and canceled without modifying
saved chats, and Chat Delete actions were visible; the permission-denial Open
settings action was not exercised on device. Encrypted passphrase export remained
P2 at that point.

The 2026-12-24 encrypted export/import pass added passphrase-protected `.lucent`
export and import. `EncryptedChatExport` wraps the sanitized structured JSON
export in a versioned AAD-authenticated envelope (PBKDF2-HMAC-SHA256 210,000
iterations, random 16-byte salt, AES-256-GCM random 12-byte IV/128-bit tag),
clears passphrase/key/plaintext buffers, and hands ciphertext to Android’s
`CreateDocument` Save-to picker with `lucent-<slug>-YYYY-MM-DD.lucent` and no
storage permission or network path; **Share as text** keeps the warning-labeled
plaintext `ACTION_SEND` flow. Chat history adds **Import encrypted conversation**
(`OpenDocument`, ≤16 MiB), with a local passphrase prompt, generic fail-closed
retryable errors (nothing imported), a title/message-count preview, and a new
encrypted thread with fresh ids, 200-message cap, attachment metadata only and
`cloudSafe=false`, refusing at the 40-thread limit without evicting chats.
`EncryptedChatExportTest` (11) brings the suite to 219 JVM tests;
`EncryptedChatExportInstrumentedTest` (3) brings it to 46 instrumented tests
across 8 classes. Offline `assembleDebug`, `assembleDebugAndroidTest`,
`testDebugUnitTest` (219) and `lintDebug` (0 errors, 6 warnings) pass. On the
RMX5250 (Android 16), the encrypted export dialog (both modes, passphrase/confirm
fields, visibility toggle, no-recovery warning) and the import document picker
were opened and canceled cleanly without changing saved chats; logcat had no
test passphrase/plaintext markers. The full Save-to/import file round-trip was
not exercised through the device pickers (covered by instrumented tests).

## 11. Acceptance criteria for the alpha

- No prompt, screen text, caption, image bytes or model output is written to logs.
- Screenshots, camera frames and attachments never route as plain cloud. When
  cloud is ready they require a vision-specific one-time **Send image once**
  approval with a non-null image (voice auto-approval and voice “yes” cannot
  approve); when cloud is off/unconfigured/offline or capture fails they stay
  local with an honest explanation/note and send nothing.
- An approved image is attached only to that final user message, is never written
  to disk/chat history/activity and is never added to future cloud context;
  pending images are discarded on decline or leaving the surface.
- Before the first optional cloud request on any surface, an explicit one-time
  on-screen disclosure names the active destination, transport, what is sent and
  retention. Only the explicit acknowledge action sets
  `firstCloudDisclosureAcknowledged`; enabling cloud, onboarding and
  voice/hands-free paths cannot, and sensitive/vision per-request consent is
  unchanged afterward.
- Sensitive categories require a fresh confirmation each time; declining sends
  nothing.
- Cloud is off by default; no key is bundled in the APK or committed. Optional
  direct keys are encrypted at rest and never logged or placed in a URL.
- History, training and cloud are three separate controls.
- Retention can be set to 3 months, 36 months, or manual; deletion removes
  encrypted files and attachment ciphertext.
- Conversation export/import is explicit and local: encrypted `.lucent` export is
  the default (user-held passphrase never stored/logged/recovered, PBKDF2-HMAC-
  SHA256 210,000 iterations + AES-256-GCM with random salt/IV and AAD-bound
  header, saved via Android’s Save-to picker with no storage permission or network
  path), plaintext Share-as-text stays in memory behind an explicit unencrypted
  warning, and both exclude reasoning/streaming placeholders and image bytes.
  Import reads a user-picked file locally, fails closed on wrong passphrase/tamper
  with nothing imported, previews before confirming, creates a new thread with
  fresh ids, attachment metadata only, 200-message cap and `cloudSafe=false`, and
  never evicts existing chats.
- Every assistant reply shows a route badge (on-device, local-only, cloud, demo,
  blocked); a vision reply details the one image sent once.
- Assistant Markdown never shows raw emphasis/fence markers and never triggers a
  remote image fetch; only HTTPS links are clickable.
- Voice sessions are screen-owned and fail closed: leaving Live or the assistant
  stops the recognizer and TTS; backgrounding pauses Live or clears the
  assistant's Speaking state, and background/leave discards any pending in-memory
  vision card. Late TTS callbacks are ignored, microphone revocation ends
  voice/dictation, TTS unavailable/error ends the session with a visible notice,
  and voice “yes”/hands-free sends never approve vision. Android's microphone and
  TTS indicators remain authoritative.
- Wake word stays off unless disclosed and enabled; its audio is memory-only and
  never uploaded; locked devices show “Unlock to continue” without capturing
  command audio; wake-initiated speech recognition is on-device-only and fails
  closed when unavailable.
- Digital-assistant commands are parsed on-device; only unrecognized prompts can
  enter the existing cloud path with consent.
- Side-effecting assistant actions require confirmation, and reminders are
  encrypted and removed by the all-data wipe. Flashlight is toggled directly only
  after confirmation and reports camera-in-use/missing-flash/blocked failures
  honestly; Wi-Fi, mobile data, Bluetooth, hotspot, location and airplane mode
  open system panels/Settings pages and state the user must tap the switch and
  nothing was changed automatically. No `WRITE_SETTINGS`, `BLUETOOTH_CONNECT`,
  `NEARBY_WIFI_DEVICES` or location permission is requested.
- Reminder notifications are private on the lock screen; only a generic public
  version is shown, and Done/Snooze act without opening the conversation.
- The app does not request `QUERY_ALL_PACKAGES`; app lookup uses launcher-visible
  activities.
- Relay rejects malformed/oversized bodies and invalid images and never logs
  prompt bodies or image data.
- The app does not claim on-device vision, screen automation or a real relay
  image upstream without evidence.
