# Architecture

## Shape

Single `:app` Android module, Kotlin 2.0.21, Jetpack Compose Material 3,
minSdk 29 / target 35. Manual dependency injection via `AppContainer` in
`LucentApp.kt`. No DI framework, no multi-module split, no web client.

```text
UI (Compose)
  ├── ChatScreen + ChatViewModel
  ├── AssistantSheet/AssistantScreen + AssistantViewModel
  │     ├── AssistantCommandParser → AssistantActionExecutor
  │     ├── AppMatcher (tiered, ambiguity chooser)
  │     └── standard Android intents (apps, Settings, camera, search,
  │         maps, dialer, clock alarms/timers)
  │           └── ReminderRepository → ReminderScheduler (WorkManager)
  ├── MarkdownText / MarkdownParser (local reply rendering)
  ├── LiveScreen + LiveViewModel (hands-free voice loop)
  ├── VoiceSessionBus (phase/mic/TTS indicators)
  ├── WakeWordService (opt-in mic FGS) → WakeWordPolicy / WakeWordRuntime
  │     └── SherpaWakeWordDetector ← bundled sherpa-onnx + assets/wake
  ├── PrivacyHubScreen
  ├── SettingsScreen
  └── OnboardingScreen
        │
        ▼
AssistantOrchestrator ── InferenceRouter (pure policy)
  ├── ExtractiveOnDeviceEngine (local summaries/quizzes)
  ├── GeminiNanoEngine (seam, unavailable)
  ├── ScreenContextProvider ← ScreenContextService (Accessibility)
  └── CloudGateway
      ├── self-hosted relay → optional Gemini API
      └── optional direct provider (OpenAI-compatible / Anthropic / Gemini)
        │
        ▼
Encrypted stores (settings, chats, activity, attachments, reminders)
```

## Component boundaries

- **UI** never decides routing. It displays `RouteInfo` and collects consent.
  Assistant text is rendered locally by `MarkdownText`; links open only for
  HTTPS and images are alt text, never remote fetches.
- **ChatViewModel** owns thread state, persistence and consent-dialog state.
- **AssistantViewModel** owns the assistant transcript, pending confirmation,
  ambiguity choices, cloud-consent handoff and reminder actions. The same sheet is
  hosted by `MainActivity` (in-app) or by `AssistantOverlayService` over another
  app.
  `AssistantCommandParser` is pure and deterministic; `AppMatcher` is pure and
  ranks exact label/package, then prefix, then substring, returning an ambiguity
  list instead of guessing. `AssistantActionExecutor` is the only place that
  launches assistant intents or writes reminders. Assistant command text is never
  sent to a model unless the parser returns `AskAssistant`, which then follows the
  normal router/consent path.
- **AssistantOrchestrator** is the only class that calls engines. It enforces
  screen/attachment local-only paths, action proposals and cloud consent.
- **InferenceRouter** is pure and unit-tested. It receives settings, on-device
  availability and network state; it returns Local / Cloud / CloudConsentRequired
  / Blocked. It never performs I/O.
- **ConsentManager** intersects the app ledger with Android runtime permissions.
- **AssistantOverlayService** is the optional over-app host: a special-use
  foreground service owning a `TYPE_APPLICATION_OVERLAY` `ComposeView`, with its
  own lifecycle/view-model/saved-state/back owners. It is gated by
  `Settings.canDrawOverlays` and the off-by-default setting. Activity-result
  requests route through the transparent `AssistantBridgeActivity`; activity
  launches use a PendingIntent with the Android 14+ BAL opt-in. The overlay is
  `FLAG_SECURE`. For an explicit screen query, `ScreenContextProvider`'s capture
  wrapper hides this overlay, captures the topmost non-Lucent application window,
  then restores the sheet.
- **CloudGateway** is the only network client. It chooses the relay or a direct
  provider from `PrivacySettings`, builds provider-specific requests, parses
  responses, redacts errors and refuses to run when cloud is off.
- **WakeWordPolicy** is pure gating for the opt-in wake word: it decides
  Listening vs. a named pause reason (feature off, missing consent/permission,
  call, other-app recording, assistant visible, engine unavailable), whether a
  detected wake opens the assistant or shows “Unlock to continue”, and whether
  a wake turn starts on-device STT or fails closed. **WakeWordRuntime** holds
  only in-memory status, STARTED-surface visibility count and assistant-start
  acknowledgements. **WakeWordService** is a `microphone` foreground service
  that keeps 16 kHz PCM16 in memory, feeds `SherpaWakeWordDetector`, stops
  capture on any pause reason, and opens the assistant/overlay or posts a
  notification on trigger. It stores no audio or transcript. The wake gate is
  evaluated in the capture loop while the detecting `AudioRecord` is still
  active, so teardown cannot be mistaken for another app recording. After wake,
  the assistant requests `SpeechRecognizer` with `onDeviceOnly = true`; there is
  no network fallback.
- **Repositories/stores** encrypt at rest and expose StateFlows.
- **Services** own OS integration: Accessibility snapshots, the assistant tile,
  the optional over-app host and the opt-in wake-word listener. They publish
  only in-memory state. Voice is a screen-owned ViewModel loop, not a background
  service: `SpeechRecognizer`, `TextToSpeech` and `VoiceSessionBus` status are
  released when the surface leaves composition. The wake service shares the
  microphone with the assistant by pausing whenever an assistant surface is
  STARTED.

## Key invariants

1. Screen content and attachments never have a cloud path in this build.
2. Sensitive categories never auto-escalate to cloud. If cloud is disabled or
   unconfigured, they are blocked, not silently downgraded.
3. Cloud is off by default and requires a valid HTTPS relay or a configured
   direct provider (loopback HTTP only in debug builds).
4. Only `cloudSafe` history is sent; local-only replies and screen data are
   structurally excluded.
5. Prompts, screen text, captions, model output and attachments are never logged.
6. Activity records metadata only.
7. Relay keys stay server-side. An optional direct-provider key may be stored on
   the device only inside the encrypted settings envelope, is sent only to that
   provider, and is never logged or placed in a URL.
8. Retention and content deletion apply to encrypted files and attachment
   ciphertext; an all-data wipe also removes encrypted settings and consent.
9. Markdown rendering never fetches remote images and only makes HTTPS links
   clickable; it adds no network destination.
10. Assistant commands parse on-device. Low-risk intents run directly;
    ambiguous app names require an explicit choice; reminders, alarms, timers,
    navigation and the dialer require confirmation. Alarms/timers use
    `EXTRA_SKIP_UI=true` only after Lucent's confirmation.
11. Reminder text is encrypted at rest and only an opaque id goes to WorkManager.
    No exact-alarm permission is requested. Reminder notifications are private on
    the lock screen; fired reminders are retained for 24 hours so Done/Snooze
    survive process death. App lookup uses launcher-visible activities;
    `QUERY_ALL_PACKAGES` is not requested.
12. The Quick Settings tile calls `unlockAndRun`, so assistant content is not
    shown above the keyguard.
13. Wake word is off by default and opt-in only after disclosure. It runs from
    a bundled open-source model with no account/key/network; audio is converted
    in memory and discarded, never stored or logged. Listening pauses during
    calls, other-app recording, assistant visibility or missing permission;
    locked wakes post “Unlock to continue” without capturing command audio;
    post-wake speech recognition is on-device only and fails closed.

## State and threading

- Repositories use `StateFlow`; UI uses `collectAsStateWithLifecycle`.
- `AppContainer.appScope` is `SupervisorJob + Dispatchers.IO` for settings load
  and retention.
- Store reads/writes use a per-store `Mutex` and `Dispatchers.IO`.
- `ChatViewModel` launches generation in `viewModelScope`; STOP cancels the job and
  appends a local "stopped" message.
- `LiveViewModel` owns the Live voice transcript in memory, calls the same
  `AssistantOrchestrator`, and persists turns only when both history and
  **Save voice conversations** are enabled. It also owns mute/screen-share state
  and passes `includeScreen` for screen-shared turns. `LiveScreen` hosts the
  floating sheet and camera consent; `LiveSessionSheet`, `LiveWaveform`,
  `LiveCameraPreview` and `LiveVisuals` are presentation-only. `AssistantScreen`
  keeps its own loop state and forwards speech completion back into the
  recognizer start.
- Voice phase, microphone and TTS indicators live in `VoiceSessionBus` and are
  cleared when the owning surface disposes.
- Wake status, assistant visibility (STARTED lifecycle count) and assistant
  start acknowledgements live in `WakeWordRuntime`; they are memory-only and
  never persisted. `WakeWordService` runs its capture loop in a coroutine on
  `Dispatchers.IO`, holds a partial wake lock only while capturing, and restores
  consent before checking its gate on process start.
- The Activity-scoped `ChatViewModel` survives tab switches.

## Storage

- `EncryptedJsonStore`: `"LCNT" | version | IV length | IV | AES-GCM ciphertext`,
  key alias per file, StrongBox when available, AtomicFile replace.
- `EncryptedAttachmentStore`: one encrypted file per attachment, ID validated.
- Files live in app-private `filesDir`; backup/device transfer disabled.
- `DataLifecycleManager` loads archives before retention, coordinates
  chats/activity/attachment/reminder deletion, cancels reminder work, and performs
  the settings+consent wipe for “Delete all local data”.
- `reminders.enc` uses the same envelope and stores reminder text, trigger time and
  fired state. Fired records are retained for 24 hours, then purged on load;
  active lists show reminders with `firedAt == null`.

## Relay

Node 20+ HTTP + WebSocket server in `relay/`. `/v1/chat` forwards a bounded
conversation to Gemini only when `GEMINI_API_KEY` is server-side; otherwise it
returns a labeled mock. `/v1/live` accepts the handshake and discards audio. No
request-body logging. TLS/auth/rate limiting are deployment responsibilities and
are not included.

## Direct providers

`CloudProviders.kt` defines the selectable destinations, their wire protocols and
a curated model catalog. OpenRouter and OpenAI-compatible use
`/chat/completions`, Anthropic-compatible uses `/messages`, and Gemini uses
`/models/<model>:generateContent`. `CloudGateway` builds each request, adds the
provider-specific auth header, parses the response, and redacts provider errors.
OpenAI GPT-5/6 and o-series use `max_completion_tokens` plus `reasoning_effort`
without `temperature`; OpenRouter/custom endpoints keep the classic fields;
Anthropic omits sampling parameters. `ApiUrlPolicy` requires HTTPS (debug
loopback or the explicit off-by-default insecure-HTTP opt-in for local endpoints
only) and rejects credentials in base URLs. The key is a `Secret` inside
`PrivacySettings`, so the existing AES-GCM settings envelope protects it at rest.
Selecting another provider clears the key. Settings renders the catalog as a
dropdown for built-in providers and keeps manual entry for custom endpoints; an
unknown saved model is preserved as “Saved current model”. Custom OpenAI-compatible
endpoints may omit the key (Ollama), may opt into `disableModelThinking`, and for
local/private origins get best-effort Ollama admin (`/api/generate` unload on
model switch, `/api/tags` model listing) plus an off-by-default `web_search` tool
loop implemented in `WebSearch.kt` and `CloudGateway.streamWithSearch`. The relay
remains the default destination; direct mode is opt-in.

### Streaming replies

`CloudGateway.stream()` resolves the same relay/direct target and applies the same
cloud-switch and consent checks as `complete()`; it never falls back between
transports. `RelayCloudGateway` and `DirectApiCloudGateway` read provider SSE with
OkHttp on `Dispatchers.IO`, emit `CloudStreamDelta(text, reasoning)`, and end with
`CloudStreamEvent.Done` or `.Failure`. OpenAI-compatible streams use
`delta.content` plus `reasoning_content`/`reasoning`/`reasoning_details`;
Anthropic uses `text_delta` and `thinking_delta`; Gemini uses
`:streamGenerateContent?alt=sse` and marks thought parts with `thought: true`.
`AssistantOrchestrator.cloudReply()` forwards deltas through a suspend callback and
accumulates the final reply, so local actions and consent flow are unchanged.
`ChatViewModel` and `AssistantViewModel` insert a streaming placeholder, append
deltas, and replace it with the finalized message; placeholders are excluded from
the encrypted archive. `ReasoningSection` renders a collapsible trace only when
`reasoning` is non-blank. Cancelling the collector cancels the HTTP call; the read
timeout (120 s) and a 512,000-character cap still bound a stalled stream.

## Digital assistant

`AssistantCommandParser` recognizes a deliberately small grammar: open app,
Settings sections, camera, web search, navigation, dialer, reminders (relative,
clock, tomorrow/noon/tonight), alarms, timers, time/date/battery and reminder
listing. Anything else becomes `AskAssistant`. `AppMatcher` ranks exact
label/package, then prefix, then substring; multiple matches in the winning tier
return an ambiguity result, and `AssistantScreen` shows a label/package chooser.
`AssistantActionExecutor` launches intents with the application context, resolves
app labels through `queryIntentActivities(ACTION_MAIN/CATEGORY_LAUNCHER)`, and
returns a result card. `AssistantViewModel` inserts confirmation cards for
side-effecting actions and only calls the executor after “Run”; local action turns
are marked not cloud-safe. `AssistantInvocationBus` lets the activity, Settings,
Chat, reminder notification and `AssistantTileService` ask the Compose shell to
show the assistant sheet. The tile uses `unlockAndRun` when locked. Activity
invocations with the optional over-app setting use `AssistantOverlayService`
instead of composing the sheet inside Lucent.
`ReminderActionReceiver` handles Done/Snooze, loads the encrypted archive before
mutating (a broadcast may cold-start the process), and posts private notifications
from `ReminderWorker`. `MainActivity` handles `ACTION_ASSIST` and
`ACTION_VOICE_COMMAND`; the assistant role is requested through `RoleManager`,
never forced. Power-button and corner gestures remain platform/OEM behavior.

## Speech and message actions

`VoiceInputDialog` uses Android's default `SpeechRecognizer`; microphone access
still flows through the consent ledger and the Android runtime permission.
`SpeechPlayback` owns one lazy `TextToSpeech` engine per surface, flattens Markdown
with `speechText`, chunks long replies with `chunkForSpeech`, and only speaks after
an explicit tap. `MessageActions` is shared by Chat and the Digital Assistant:
Copy uses the system clipboard, Speak/Stop toggles TTS, and Edit truncates the
thread at the selected user prompt before resubmitting through the existing
router/streaming path. No audio, speech or clipboard content is written to app
storage.

## Known architectural gap

Screen capture is invoked from the chat, which puts Lucent in the foreground; the
service excludes Lucent's own package, so the useful target screen is not active.
The snapshot engine is correct, but the trigger needs an accessibility shortcut,
notification action, or overlay that captures while another app is foreground.
