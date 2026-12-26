# Glossary

| Term | Meaning in Lucent |
|---|---|
| **Lucent** | This Android assistant project; package `com.lucent.assistant`. |
| **Alpha** | Source-complete but not production-verified; some features are seams. |
| **Cloud-safe** | `ChatMessage.cloudSafe == true`; eligible for cloud context history. Screen answers, local-only replies and attachment answers are not. An approved vision image is attached only to one request, never stored as a cloud-safe message. |
| **Consent ledger** | In-memory map of capability → grant scope, backed by persisted always-grants. |
| **Scope** | Once / this chat / always; lifetime of an app-level capability grant. |
| **Capability** | Microphone, camera or notifications; each maps to an Android permission. |
| **RouteInfo** | Per-message label explaining how a reply was produced (on-device, local-only, cloud, demo, blocked). |
| **Local-only** | Data path with no network capability by construction. |
| **On-device** | Inference or processing on the phone; may be extractive or Nano. |
| **Extractive** | Summary built by selecting sentences from source text; not generative. |
| **Nano seam** | `GeminiNanoEngine` adapter interface; returns unavailable until a real SDK is pinned. |
| **AISeal** | Google's Android 17+/OEM hardware-isolated processing concept; documented integration point, not implemented. |
| **Relay** | Self-hosted Node server holding the model API key. The app knows its HTTPS origin and the shared access token, which it sends only as `Authorization: Bearer`. |
| **Relay access token** | Shared `RELAY_AUTH_TOKEN` (32–512 visible ASCII) required by the relay on `/v1/chat` and `/v1/live`; stored on-device as `PrivacySettings.relayAuthToken: Secret` inside the AES-256-GCM settings envelope, never logged or placed in a URL, cleared on provider switch/relay clear/insecure-HTTP disable. `/health` stays unauthenticated. |
| **Relay rate/concurrency limits** | Bounded in-memory per-hashed-client counters in `relay/server.mjs` (default 30 chat requests/60 s; 16 global and 2 per-client chat slots; 16/2 Live sockets); excess returns `429`/`503` with `Retry-After` and no automatic retry. |
| **Direct provider** | Optional mode that calls OpenRouter, Gemini, OpenAI or a custom compatible API over HTTPS, bypassing the relay. |
| **API key (direct)** | Provider credential stored only inside the encrypted settings envelope; sent only to the selected provider and cleared on provider switch. |
| **Cloud disclosure** | Human-readable statement of relay or provider host, categories, training/retention posture, shown before sending. Vision cards additionally name the payload (screenshot/camera frame/attached image), transport, one-time in-memory use and exclusion from future context. |
| **First-cloud disclosure** | `CloudDisclosureRequired`/`CloudFirstUseDisclosure` gate shown once before the first optional cloud request on Chat, Digital Assistant or Live; names the active destination, transport, what is sent and retention, with **Acknowledge & send** vs **Keep local**. Only explicit on-screen acknowledgement sets `firstCloudDisclosureAcknowledged`; enabling cloud, onboarding, voice and hands-free never do. |
| **Pending cloud consent** | `PendingCloudConsent`; a request paused until the user approves once or declines. For vision it also carries `visionKind`, the one ephemeral `EncodedImage` and optional screen context; voice auto-approval cannot approve it. `PendingFirstCloudDisclosure` similarly holds a first-cloud request and any image/context until the explicit first-cloud acknowledgement. |
| **EncodedImage** | Memory-only JPEG wrapper (`mimeType`, base64 data, redacted `toString`) used for one screenshot, on-demand camera frame or decoded attachment in a pending vision request. Never persisted. |
| **ImageEncoder** | JPEG encoder limiting images to a 1280 px max edge, stepping quality and capping at 1.2 MB; runs off the main thread for screenshots/camera frames. |
| **Vision payload kind** | `VisionPayloadKind`: `SCREENSHOT`, `CAMERA_FRAME` or `IMAGE_ATTACHMENT`; drives the router's per-request vision consent and route detail. |
| **Vision consent** | Explicit on-screen one-time approval (**Send image once** vs **Keep local**) required for one screenshot, camera frame or attachment. Separate from mic/camera app scopes and **Hands-free cloud sends**; never auto-approved by voice. Refused with a local explanation if cloud is off/unconfigured/offline or the image is null. |
| **Screenshot capture** | `ScreenContextService` on-demand capture on Android 11+ backed by `android:canTakeScreenshot="true"`; `takeScreenshotOfWindow` on API 34+, `takeScreenshot` below, 2.5 s timeout, hardware buffer → bitmap → ephemeral JPEG. Failure/`FLAG_SECURE`/API 29/timeout returns a local text reply with `screenshotNote`. |
| **Streaming placeholder** | In-memory `ChatMessage`/`AssistantTurn` marked `streaming = true` while deltas arrive; replaced by the final reply and never archived in that state. |
| **Reasoning trace** | Provider-supplied thinking text (OpenAI reasoning fields, Claude `thinking_delta`, Gemini `thought` parts). Display-only and excluded from future cloud context; never synthesized. |
| **Safety gate** | Confirmation requirement before a side-effecting action; the Digital Assistant executes a reviewed local command set after “Run”, while third-party content actions remain unconnected. |
| **Digital Assistant** | The dark frosted-glass bottom sheet plus on-device command parser/executor for apps, Settings, camera, search, reminders, alarms, timers, navigation, the dialer, flashlight/torch and guided system controls. |
| **Over-app mode** | Optional presentation that hosts the same assistant sheet in a permission-gated `SYSTEM_ALERT_WINDOW` foreground service so the caller app stays visible. Off by default; in-app fallback when the grant is missing. |
| **Command parser** | `AssistantCommandParser`; deterministic, local-only grammar that returns a typed action or `AskAssistant`. |
| **App matcher** | `AppMatcher`; pure exact-label/package → prefix → substring ranking. Multiple matches in the winning tier return `Ambiguous`, which the UI renders as a label + package chooser. |
| **Reminder** | Locally stored text + trigger time, encrypted in `reminders.enc`; WorkManager posts a notification, with no exact-alarm permission. Fired reminders are retained encrypted for 24 hours so Done/Snooze survive process death. |
| **Private reminder notification** | `VISIBILITY_PRIVATE` notification whose public lock-screen version says only “Reminder / Unlock to view”; actions are Done and Snooze 10 min. |
| **Quick Settings tile** | `AssistantTileService` (“Ask Lucent”) that opens the shared assistant entry action and calls `unlockAndRun` when locked. |
| **Screen snapshot** | Bounded, redacted, in-memory JSON of visible accessibility nodes; may be paired with one in-memory screenshot for a vision request. |
| **Live camera frame** | One on-demand `ImageCapture` JPEG from `LiveCameraPreview` (CameraX) held only in memory for a pending vision consent. No recording, continuous analysis or storage. The camera ONCE grant is consumed on close/session end/`ON_STOP`. |
| **Torch control** | Confirmed `SetFlashlight` action executed directly with `CameraManager.setTorchMode`; reports camera-in-use, missing-flash or permission failures honestly. |
| **System controls** | Confirmed `SetSystemControl` actions for Wi-Fi, mobile data, Bluetooth, hotspot, location and airplane mode. Wi-Fi/mobile data open `Settings.Panel` when resolvable; others open Settings pages. Lucent never claims the radio changed; the user must tap the switch. |
| **FLAG_SECURE** | Android window flag preventing screenshots and recents previews. |
| **StrongBox** | Hardware-backed Keystore; used when available, with fallback. |
| **AtomicFile** | AndroidX helper for atomic file replacement; prevents partial writes. |
| **Retention** | Auto-delete period: 3 months, 36 months, or manual. |
| **Activity metadata** | Event type, label, route, category, timestamp; never content. |
| **STT** | Speech-to-text through Android's default `SpeechRecognizer`; the system service may use the network and Lucent stores no audio. |
| **TTS** | Text-to-speech through Android's default `TextToSpeech` engine; nothing is persisted. |
| **Voice conversation** | Turn-based loop shared by Live and the assistant: one STT turn → router → TTS reply → listen again. The recognizer is off while TTS speaks. |
| **Voice safety** | Shared `VoiceConsentPolicy` plus lifecycle rules: hands-free sends and spoken “yes” never approve vision; backgrounding/leaving discards pending vision; backgrounding pauses/clears Speaking and ignores late TTS; microphone revocation or TTS failure ends voice with a notice. |
| **Live sheet** | Dark floating voice surface on the Live tab: waveform, elapsed timer, expandable transcript, and camera/screen/mic/text/end controls. |
| **Tap-to-interrupt barge-in** | Tapping the waveform or mic while TTS speaks stops the reply and resumes listening; the recognizer itself stays off during playback to avoid echo. |
| **Live camera preview** | CameraX `PreviewView` in the Live sheet, front/rear, behind camera consent. **Ask what camera sees** captures one on-demand frame into a separate one-time cloud vision approval; no recording, continuous analysis or storage. |
| **Screen sharing (Live)** | Switch that sets `includeScreen` on the next turn and shows a pill; the turn captures an in-memory Accessibility snapshot plus optional screenshot and asks for one-time vision consent if cloud is ready, otherwise returns a local text reply. |
| **Hands-free cloud sends** | Voice setting that lets sensitive voice *text* turns use cloud without a per-turn prompt; still requires the global cloud opt-in and the one-time first-cloud acknowledgement, and never auto-approves the first-cloud disclosure, screenshots, camera frames or attachments. |
| **VoiceSessionBus** | In-memory phase/source/partial state used for microphone and TTS indicators; no audio or transcript storage. |
| **Message actions** | Copy/Edit under user prompts and Copy/Speak/Stop under assistant replies; Chat adds a confirmed Delete, while Assistant omits it. Edit truncates later turns and resubmits the prompt. |
| **Conversation actions** | History-sheet overflow with Rename, Export and confirmed Delete; delete cancels in-flight/pending cloud state, removes empty threads and deletes orphaned encrypted attachments. |
| **Chat export** | One thread formatted by `ChatExporter` (Markdown/JSON/plain text), excluding reasoning/streaming placeholders and image bytes. **Encrypted file (recommended)** produces a `.lucent` envelope saved via Android’s Save-to picker; **Share as text** shares the plaintext copy through `ACTION_SEND` after an unencrypted-copy warning. No network path is added. |
| **Encrypted chat export (`.lucent`)** | Versioned JSON envelope (`lucent-encrypted-chat` v1) with PBKDF2-HMAC-SHA256 (210,000 iterations, 16-byte salt) and AES-256-GCM (12-byte IV, 128-bit tag, AAD-bound header), built by `EncryptedChatExport`. Uses a user-held passphrase that is never stored, logged or recoverable; only ciphertext is handed to Android’s `CreateDocument` picker. |
| **Encrypted import** | **Import encrypted conversation** in Chat history: `OpenDocument` read into memory (≤16 MiB), local passphrase prompt and decryption, fail-closed generic error with nothing imported on wrong passphrase/tamper, preview, then a new encrypted thread with fresh ids, 200-message cap, attachment metadata only, `cloudSafe=false` and no eviction at the 40-thread limit. |
| **Permission-denial action** | Shared `PermissionDenial.kt` helper that opens this app’s Android app-details Settings page and decides which notice strings offer **Open settings**; `isPermissionPermanentlyDenied` adds advisory copy when Android will not show the runtime prompt again. |
| **Auto-speak** | Persistent, off-by-default setting that reads each newly finished assistant reply; enabling it or opening a conversation baselines existing history. |
| **Wake word (“Hey Lucent”)** | Opt-in, off-by-default on-device keyword detection using the bundled sherpa-onnx zh-en KWS model; audio is memory-only. |
| **WakeWordPolicy** | Pure gating function returning `Listening`, a named pause reason, or the locked/unlocked wake-turn decision. |
| **WakeWordRuntime** | In-memory status, STARTED assistant-surface visibility count and start-ack bus for the wake service. |
| **Wake pause** | Capture is stopped during calls, other-app recording, assistant visibility, locked prompt or missing consent/permission/engine. |
| **On-device-only STT** | Wake-initiated `SpeechRecognizer` path using `createOnDeviceSpeechRecognizer` / offline preference; fails closed with no network fallback. |
| **sherpa-onnx** | Apache-2.0 open-source speech toolkit bundled as a slim arm64-v8a Android AAR; ONNX Runtime is its MIT runtime. |
| **Legacy `/v1/live`** | Unused relay PCM16 WebSocket endpoint retained in the reference server (requires the bearer token and connection caps); the app no longer connects to it. |
| **Mock upstream** | Relay returns a labeled placeholder because no model key/bridge is configured. |
| **Cloud transcript** | `buildCloudMessages()` output; only cloud-safe history plus the consented prompt. |
| **Project memory** | The twelve files in `.project-memory/` that carry durable context. |
| **Onboarding test** | A new agent can answer the five questions from six memory files. |
