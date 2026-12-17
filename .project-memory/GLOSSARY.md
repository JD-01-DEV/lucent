# Glossary

| Term | Meaning in Lucent |
|---|---|
| **Lucent** | This Android assistant project; package `com.lucent.assistant`. |
| **Alpha** | Source-complete but not production-verified; some features are seams. |
| **Cloud-safe** | `ChatMessage.cloudSafe == true`; eligible for a future cloud context window. Screen/attachment/local-only messages are not. |
| **Consent ledger** | In-memory map of capability → grant scope, backed by persisted always-grants. |
| **Scope** | Once / this chat / always; lifetime of an app-level capability grant. |
| **Capability** | Microphone, camera or notifications; each maps to an Android permission. |
| **RouteInfo** | Per-message label explaining how a reply was produced (on-device, local-only, cloud, demo, blocked). |
| **Local-only** | Data path with no network capability by construction. |
| **On-device** | Inference or processing on the phone; may be extractive or Nano. |
| **Extractive** | Summary built by selecting sentences from source text; not generative. |
| **Nano seam** | `GeminiNanoEngine` adapter interface; returns unavailable until a real SDK is pinned. |
| **AISeal** | Google's Android 17+/OEM hardware-isolated processing concept; documented integration point, not implemented. |
| **Relay** | Self-hosted Node server holding the model API key. The app knows only its HTTPS origin. |
| **Direct provider** | Optional mode that calls OpenRouter, Gemini, OpenAI or a custom compatible API over HTTPS, bypassing the relay. |
| **API key (direct)** | Provider credential stored only inside the encrypted settings envelope; sent only to the selected provider and cleared on provider switch. |
| **Cloud disclosure** | Human-readable statement of relay or provider host, categories, training/retention posture, shown before sending. |
| **Pending cloud consent** | `PendingCloudConsent`; a request paused until the user approves once or declines. |
| **Streaming placeholder** | In-memory `ChatMessage`/`AssistantTurn` marked `streaming = true` while deltas arrive; replaced by the final reply and never archived in that state. |
| **Reasoning trace** | Provider-supplied thinking text (OpenAI reasoning fields, Claude `thinking_delta`, Gemini `thought` parts). Display-only and excluded from future cloud context; never synthesized. |
| **Safety gate** | Confirmation requirement before a side-effecting action; the Digital Assistant executes a reviewed local command set after “Run”, while third-party content actions remain unconnected. |
| **Digital Assistant** | The dark frosted-glass bottom sheet plus on-device command parser/executor for apps, Settings, camera, search, reminders, alarms, timers, navigation and the dialer. |
| **Over-app mode** | Optional presentation that hosts the same assistant sheet in a permission-gated `SYSTEM_ALERT_WINDOW` foreground service so the caller app stays visible. Off by default; in-app fallback when the grant is missing. |
| **Command parser** | `AssistantCommandParser`; deterministic, local-only grammar that returns a typed action or `AskAssistant`. |
| **App matcher** | `AppMatcher`; pure exact-label/package → prefix → substring ranking. Multiple matches in the winning tier return `Ambiguous`, which the UI renders as a label + package chooser. |
| **Reminder** | Locally stored text + trigger time, encrypted in `reminders.enc`; WorkManager posts a notification, with no exact-alarm permission. Fired reminders are retained encrypted for 24 hours so Done/Snooze survive process death. |
| **Private reminder notification** | `VISIBILITY_PRIVATE` notification whose public lock-screen version says only “Reminder / Unlock to view”; actions are Done and Snooze 10 min. |
| **Quick Settings tile** | `AssistantTileService` (“Ask Lucent”) that opens the shared assistant entry action and calls `unlockAndRun` when locked. |
| **Screen snapshot** | Bounded, redacted, in-memory JSON of visible accessibility nodes. |
| **FLAG_SECURE** | Android window flag preventing screenshots and recents previews. |
| **StrongBox** | Hardware-backed Keystore; used when available, with fallback. |
| **AtomicFile** | AndroidX helper for atomic file replacement; prevents partial writes. |
| **Retention** | Auto-delete period: 3 months, 36 months, or manual. |
| **Activity metadata** | Event type, label, route, category, timestamp; never content. |
| **STT** | Speech-to-text through Android's default `SpeechRecognizer`; the system service may use the network and Lucent stores no audio. |
| **TTS** | Text-to-speech through Android's default `TextToSpeech` engine; nothing is persisted. |
| **Voice conversation** | Turn-based loop shared by Live and the assistant: one STT turn → router → TTS reply → listen again. The recognizer is off while TTS speaks. |
| **Live sheet** | Dark floating voice surface on the Live tab: waveform, elapsed timer, expandable transcript, and camera/screen/mic/text/end controls. |
| **Tap-to-interrupt barge-in** | Tapping the waveform or mic while TTS speaks stops the reply and resumes listening; the recognizer itself stays off during playback to avoid echo. |
| **Live camera preview** | CameraX `PreviewView` in the Live sheet, front/rear, behind camera consent. No capture, recording, storage or upload. |
| **Screen sharing (Live)** | Switch that sets `includeScreen` on the next turn and shows a local-only pill; the reply uses an in-memory Accessibility snapshot. |
| **Hands-free cloud sends** | Voice setting that lets sensitive voice turns use cloud without a per-turn prompt; still requires the global cloud opt-in. |
| **VoiceSessionBus** | In-memory phase/source/partial state used for microphone and TTS indicators; no audio or transcript storage. |
| **Message actions** | Copy/Edit under user prompts and Copy/Speak/Stop under assistant replies; Edit truncates later turns and resubmits the prompt. |
| **Auto-speak** | Persistent, off-by-default setting that reads each newly finished assistant reply; enabling it or opening a conversation baselines existing history. |
| **Wake word (“Hey Lucent”)** | Opt-in, off-by-default on-device keyword detection using the bundled sherpa-onnx zh-en KWS model; audio is memory-only. |
| **WakeWordPolicy** | Pure gating function returning `Listening`, a named pause reason, or the locked/unlocked wake-turn decision. |
| **WakeWordRuntime** | In-memory status, STARTED assistant-surface visibility count and start-ack bus for the wake service. |
| **Wake pause** | Capture is stopped during calls, other-app recording, assistant visibility, locked prompt or missing consent/permission/engine. |
| **On-device-only STT** | Wake-initiated `SpeechRecognizer` path using `createOnDeviceSpeechRecognizer` / offline preference; fails closed with no network fallback. |
| **sherpa-onnx** | Apache-2.0 open-source speech toolkit bundled as a slim arm64-v8a Android AAR; ONNX Runtime is its MIT runtime. |
| **Legacy `/v1/live`** | Unused relay PCM16 WebSocket endpoint retained in the reference server; the app no longer connects to it. |
| **Mock upstream** | Relay returns a labeled placeholder because no model key/bridge is configured. |
| **Cloud transcript** | `buildCloudMessages()` output; only cloud-safe history plus the consented prompt. |
| **Project memory** | The twelve files in `.project-memory/` that carry durable context. |
| **Onboarding test** | A new agent can answer the five questions from six memory files. |
