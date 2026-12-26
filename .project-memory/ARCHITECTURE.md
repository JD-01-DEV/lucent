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
  │     └── standard Android intents (apps, Settings, panels, camera,
  │         search, maps, dialer, clock alarms/timers) + CameraManager torch
  │           └── ReminderRepository → ReminderScheduler (WorkManager)
  ├── MarkdownText / MarkdownParser (local reply rendering)
  ├── LiveScreen + LiveViewModel (hands-free voice loop)
  │     ├── LiveCameraPreview (CameraX preview + on-demand one-frame capture)
  │     └── VoiceConsentPolicy (core/voice/VoiceSafety.kt; shared with assistant)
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
  │     └── optional one in-memory screenshot (API 30+)
  ├── EncodedImage / ImageEncoder (ephemeral JPEG, redacted toString)
  └── CloudGateway
      ├── self-hosted relay → optional Gemini API (validated images)
      └── optional direct provider (OpenAI-compatible / Anthropic / Gemini)
        │
        ▼
Encrypted stores (settings, chats, activity, attachments, reminders)
```

## Component boundaries

- **UI** never decides routing. It displays `RouteInfo` and collects consent.
  Assistant text is rendered locally by `MarkdownText`; links open only for
  HTTPS and images are alt text, never remote fetches.
- **ChatViewModel** owns thread state, persistence and consent-dialog state,
  including conversation rename, conversation delete, per-message delete and
  pending consent/disclosure cleanup. Pure helpers live in
  `core/model/ChatMaintenance.kt` (`normalizeThreadTitle`,
  `orphanAttachmentIds`); `core/export/ChatExport.kt` formats Markdown/JSON/plain
  text entirely in memory and parses the versioned JSON envelope;
  `core/export/EncryptedChatExport.kt` builds/decrypts the passphrase-protected
  `.lucent` envelope and prepares a detached imported thread;
  `core/privacy/PermissionDenial.kt` centralizes the
  app-settings intent and permission-notice matching used by Chat, Live,
  Assistant, Settings and Privacy Hub.
- **AssistantViewModel** owns the assistant transcript, pending confirmation,
  ambiguity choices, cloud-consent handoff and reminder actions. The same sheet is
  hosted by `MainActivity` (in-app) or by `AssistantOverlayService` over another
  app.
  `AssistantCommandParser` is pure and deterministic; `AppMatcher` is pure and
  ranks exact label/package, then prefix, then substring, returning an ambiguity
  list instead of guessing. `AssistantActionExecutor` is the only place that
  launches assistant intents, toggles the torch through `CameraManager` or writes
  reminders. Assistant command text is never sent to a model unless the parser
  returns `AskAssistant`, which then follows the normal router/consent path.
  Torch and Wi-Fi/Bluetooth/hotspot/location/mobile-data/airplane-mode commands
  all pass through the confirmation card; radio controls open the closest official
  system panel/Settings page and state that the user must tap the switch.
- **AssistantOrchestrator** is the only class that calls engines. It enforces the
  first-cloud disclosure gate (preserving any pending image/context with
  `PendingFirstCloudDisclosure`), the per-request vision-consent flow (screenshot,
  camera frame or attached image), action proposals and cloud consent. Vision
  requests never silently reach cloud; local-only replies stay `cloudSafe =
  false` and are excluded from context.
- **EncodedImage / ImageEncoder** (in `core/media/ImageEncoding.kt`) is a
  memory-only JPEG wrapper with redacted `toString()`. It is created on demand for
  a pending vision request, never written to disk and discarded on decline/finish.
- **InferenceRouter** is pure and unit-tested. It receives settings, on-device
  availability and network state; it returns Local / Cloud / CloudConsentRequired
  / CloudDisclosureRequired / Blocked. Before `firstCloudDisclosureAcknowledged`
  is true, every optional cloud path returns `CloudDisclosureRequired` carrying a
  structured `CloudFirstUseDisclosure` (destination, transport, what is sent,
  retention, direct-endpoint/search note) regardless of surface. It never
  performs I/O.
- **ConsentManager** intersects the app ledger with Android runtime permissions.
- **AssistantOverlayService** is the optional over-app host: a special-use
  foreground service owning a `TYPE_APPLICATION_OVERLAY` `ComposeView`, with its
  own lifecycle/view-model/saved-state/back owners. It is gated by
  `Settings.canDrawOverlays` and the off-by-default setting. Activity-result
  requests route through the transparent `AssistantBridgeActivity`; activity
  launches use a PendingIntent with the Android 14+ BAL opt-in. The overlay is
  `FLAG_SECURE`. For an explicit screen query, `ScreenContextProvider`'s capture
  wrapper hides this overlay, captures the topmost non-Lucent application window
  plus one optional in-memory screenshot on API 30+, then restores the sheet.
- **CloudGateway** is the only network client. It chooses the relay or a direct
  provider from `PrivacySettings`, builds provider-specific requests, parses
  responses, redacts errors and refuses to run when cloud is off or the
  first-cloud disclosure has not been acknowledged. In relay mode it requires a
  valid `PrivacySettings.relayAuthToken` (`RelayAuthTokenPolicy`, 32–512 visible
  ASCII) and sends it only as `Authorization: Bearer <token>`; `resolveCloudTarget`
  returns null and routing blocks with Settings copy when the token is missing
  or invalid. Relay HTTP 401/403 maps to update-the-token copy and 429/503 to
  rate-limited/busy copy without echoing response bodies or the token. On an
  approved vision request it attaches the single ephemeral image to the final
  user message only (OpenAI `image_url` data URL, Anthropic base64 source or
  Gemini `inline_data`) and revalidates MIME/size/base64 counts. Images never
  enter `cloudSafe` history or the encrypted chat archive.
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
- **Services** own OS integration: Accessibility snapshots plus on-demand
  screenshots, the assistant tile, the optional over-app host and the opt-in
  wake-word listener. They publish only in-memory state. Voice is a screen-owned
  ViewModel loop, not a background service: `SpeechRecognizer`, `TextToSpeech`
  and `VoiceSessionBus` status are released when the surface leaves composition,
  and backgrounding pauses Live or clears the assistant's Speaking state, stops
  TTS, ignores late completion callbacks and discards any pending in-memory
  vision card. The wake service shares the microphone with the assistant by
  pausing whenever an assistant surface is STARTED.

## Key invariants

1. Screen text, screenshots, camera frames and attachments never enter cloud
   context implicitly. Vision requires cloud enabled/configured/online plus a
   separate explicit on-screen one-time approval with a non-null image; otherwise
   the request stays local with an honest explanation. An approved image is
   attached only to that final user message, never persisted or added to future
   context.
2. Sensitive categories never auto-escalate to cloud. If cloud is disabled or
   unconfigured, they are blocked, not silently downgraded.
3. Cloud is off by default and requires a valid HTTPS relay with a valid relay
   access token, or a configured direct provider (loopback HTTP only in debug
   builds).
4. Only `cloudSafe` history is sent; local-only replies, screen answers,
   attachment answers and error messages are structurally excluded. Reasoning is
   display-only and excluded too.
5. Prompts, screen text, captions, model output and attachments are never logged.
6. Activity records metadata only.
7. Relay model keys stay server-side. The relay access token and an optional
   direct-provider key are stored only inside the encrypted settings envelope,
   are sent only to their destination (relay token only as an `Authorization`
   header), and are never logged or placed in a URL. Switching providers, clearing
   the relay or disabling insecure HTTP for a saved `http://` relay clears the
   relay token.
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
14. Vision consent is per request and cannot be auto-approved by voice
    auto-approve, voice “yes” or another implicit gate; only an explicit on-screen
    approval sends one image. Screenshot capture failure, `FLAG_SECURE`, timeout,
    API < 30 or a missing image fails closed to the local text reply with a note,
    never to an image-less vision request. Screenshots, camera frames and decoded
    attachment JPEGs are held only in memory for the pending request and are
    discarded on decline, backgrounding or leaving the surface.
15. Direct torch control is confirmed and uses `CameraManager.setTorchMode`.
    Wi-Fi, Bluetooth, hotspot, location, mobile data and airplane mode open
    system panels/Settings pages and disclose that the user must tap the switch;
    Lucent requests no extra radio/location/write-settings permissions.
16. Voice fails closed: `VoiceConsentPolicy` gates hands-free auto-approval to
    non-vision text only; late TTS completion after stop/background is ignored;
    microphone revocation ends active voice/dictation; TTS unavailable/error ends
    the session with a visible notice and releases audio state; `SpeechPlayback`
    ignores stale callbacks, stops on partial speak failure and reports empty
    chunks as errors.
17. The first optional cloud request on any surface requires an explicit one-time
    on-screen disclosure naming the active destination, transport, what is sent
    and retention. Only that action sets `firstCloudDisclosureAcknowledged` (the
    legacy JSON key is ignored); enabling cloud, onboarding, voice and hands-free
    paths cannot; `CloudGateway` also refuses until acknowledged. Sensitive and
    vision requests still require their own per-request consent afterward.

## State and threading

- Repositories use `StateFlow`; UI uses `collectAsStateWithLifecycle`.
- `AppContainer.appScope` is `SupervisorJob + Dispatchers.IO` for settings load
  and retention.
- Store reads/writes use a per-store `Mutex` and `Dispatchers.IO`.
- `ChatViewModel` launches generation in `viewModelScope`; STOP cancels the job and
  appends a local "stopped" message. Deleting a message or conversation cancels
  generation/streaming, clears pending cloud consent and first-cloud disclosure,
  updates state, persists through `ChatRepository`, and deletes encrypted
  attachments only after confirming no remaining thread references their id.
  Deleting the active conversation or its last message resets the active view,
  composer and pending attachment. `ChatExporter` runs synchronously in memory;
  the share sheet is the only handoff.
- `LiveViewModel` owns the Live voice transcript in memory, calls the same
  `AssistantOrchestrator`, and persists turns only when both history and
  **Save voice conversations** are enabled. It also owns mute/screen-share state
  and passes `includeScreen` for screen-shared turns. `LiveScreen` hosts the
  floating sheet and camera consent; `LiveSessionSheet`, `LiveWaveform`,
  `LiveCameraPreview` and `LiveVisuals` are presentation-only. `LiveCameraPreview`
  takes one on-demand `ImageCapture` frame when the user taps **Ask what camera
  sees**, converts/encodes it off the main thread and hands the ephemeral JPEG to
  `LiveViewModel` for the vision consent card; leaving the preview/session or
  `ON_STOP` consumes a camera ONCE grant and discards pending frames.
  `AssistantScreen` keeps its own loop state and forwards speech completion back
  into the recognizer start; backgrounding clears `voiceSpeaking`, stops/suspends
  TTS and discards pending vision (`AssistantViewModel.discardPendingVision`),
  while START/RESUME ends an active session if `RECORD_AUDIO` was revoked. Both
  surfaces use `VoiceConsentPolicy` for hands-free/vision decisions; Live ignores
  late `onSpeechFinished` callbacks once a background pause cleared `speechRequest`.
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
- `EncryptedAttachmentStore`: one encrypted file per attachment, ID validated;
  `AttachmentManager.delete` removes orphan ciphertext after message/conversation
  deletion.
- Files live in app-private `filesDir`; backup/device transfer disabled. Exports
  are never written to files; they are passed as text to `ACTION_SEND`.
- `DataLifecycleManager` loads archives before retention, coordinates
  chats/activity/attachment/reminder deletion, cancels reminder work, and performs
  the settings+consent wipe for “Delete all local data”.
- `reminders.enc` uses the same envelope and stores reminder text, trigger time and
  fired state. Fired records are retained for 24 hours, then purged on load;
  active lists show reminders with `firedAt == null`.

## Relay

Node 20+ HTTP + WebSocket server in `relay/`. It exports `loadConfig`,
`createRelay` and `startRelay`; `RELAY_AUTH_TOKEN` (32–512 visible ASCII,
placeholder rejected) is required at startup and `/v1/chat` plus `/v1/live`
require `Authorization: Bearer` (constant-time SHA-256 digest comparison).
`/health` stays unauthenticated metadata (`authRequired: true`). `/v1/chat`
forwards a bounded conversation to Gemini only when a real `GEMINI_API_KEY` is
server-side (empty/placeholder → labeled mock); request bodies are capped at
6 MB, JSON content type required, optional `images` accepted only on `user`
messages (at most 4; JPEG/PNG/WebP/GIF; valid base64; at most 2,000,000 base64
chars each and 4,000,000 total), revalidated server-side and converted to Gemini
`inline_data`; invalid images get HTTP 400. `/v1/live` accepts the handshake and
discards audio. In-memory rate limits per hashed client key (default 30/60 s,
bounded map; `RELAY_TRUST_PROXY=1` opts into last `X-Forwarded-For`), chat
concurrency 16 global/2 per client (`503`/`429` + `Retry-After`), Live 16/2,
30 s body timeout, 75 s upstream, 180 s stream, client-close abort, generic
errors and aggregate-only logs (route/status/duration/rejection reason; never
prompts, images, tokens, API keys or full IPs). Default bind is `127.0.0.1`;
TLS termination belongs at the operator's reverse proxy (`relay/deploy/` has
Caddy, nginx and systemd examples). Node `npm test` covers all of this with a
fake upstream and WebSocket client.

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
remains the default destination; direct mode is opt-in. On an approved vision
request, `CloudGateway` attaches the one ephemeral image to the final user message
for each provider (OpenAI-compatible `image_url` data URL, Anthropic base64 image
source, Gemini `inline_data`) and validates MIME/base64/size before sending.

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
clock, tomorrow/noon/tonight), alarms, timers, time/date/battery, reminder
listing, torch/flashlight toggle and system controls (Wi-Fi, Bluetooth, hotspot,
location, mobile data, airplane mode). Anything else becomes `AskAssistant`.
`AppMatcher` ranks exact label/package, then prefix, then substring; multiple
matches in the winning tier return an ambiguity result, and `AssistantScreen`
shows a label/package chooser.
`AssistantActionExecutor` launches intents with the application context, resolves
app labels through `queryIntentActivities(ACTION_MAIN/CATEGORY_LAUNCHER)`, toggles
the torch through `CameraManager.setTorchMode` (after confirmation; failures such
as camera-in-use, missing flash or blocked torch are reported honestly), and for
radio/location controls opens `Settings.Panel` when resolvable (Wi-Fi, mobile
data/internet) or the relevant Settings page, stating that the user must tap the
switch and nothing was changed automatically. It returns a result card.
`AssistantViewModel` inserts confirmation cards for side-effecting actions
(reminders, alarms, timers, navigation, dialer, torch and system controls) and
only calls the executor after “Run”; local action turns are marked not
cloud-safe. `AssistantInvocationBus` lets the activity, Settings,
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
an explicit tap. It tracks the active utterance base id, ignores stale
`onDone`/`onError` callbacks after stop, replacement or release, stops the engine
and clears completion if a chunk's `speak` fails partway, and reports empty
speech chunks as an error. `MessageActions` is shared by Chat and the Digital
Assistant: Copy uses the system clipboard, Speak/Stop toggles TTS, and Edit
truncates the thread at the selected user prompt before resubmitting through the
existing router/streaming path. Chat also passes `onDelete` for a confirmed
per-message delete; Assistant leaves it unset. No audio, speech or clipboard
content is written to app storage.

## Conversation actions and export

The Chat history sheet’s `ThreadRow` has an overflow menu for **Rename**,
**Export** and confirmed **Delete**. Rename normalizes titles (trim/collapse/80
char cap) and persists through `ChatRepository`. Delete and message delete cancel
active generation, clear pending cloud consent/disclosure, remove empty threads,
reset active view/composer/pending attachment and remove orphaned encrypted
attachments. Export uses `ChatExporter` to build Markdown (`.md`,
`text/markdown`), JSON (`.json`, versioned `lucent-chat-export` envelope) or plain
text (`.txt`, `text/plain`) from non-streaming messages with reasoning stripped
and attachment metadata only. The export dialog defaults to **Encrypted file
(recommended)**: `EncryptedChatExport` validates a confirmed non-blank passphrase
(`validateNewPassphrase`), encrypts the JSON envelope with PBKDF2-HMAC-SHA256
(210,000 iterations, random 16-byte salt) and AES-256-GCM (random 12-byte IV,
128-bit tag, AAD binding format/version/KDF/iterations/cipher/salt), formats
`lucent-<slug>-YYYY-MM-DD.lucent` in UTC and launches Android’s `CreateDocument`
Save-to picker with `application/octet-stream`. The passphrase is never stored or
recoverable; passphrase chars, derived key bytes and plaintext buffers are
cleared after use, and only the user-chosen file receives ciphertext (no storage
permission, `FileProvider` or network path). **Share as text** keeps the
unencrypted Markdown/JSON/plain-text `ACTION_SEND` path after its warning; it
sends `EXTRA_TEXT`/`EXTRA_SUBJECT`/`EXTRA_TITLE` and adds no file or network
path.
The Chat history sheet’s **Import encrypted conversation** launches `OpenDocument`
(`*/*`, 16 MiB read cap), decrypts on `Dispatchers.Default` after a passphrase
prompt, and fails closed with a generic message on wrong passphrase/tamper
(nothing imported; retry allowed). Success opens a preview (title, message count,
file name, attachment-metadata-only note, local-only note); confirming calls
`ChatViewModel.importConversation`, which refuses at the 40-thread limit, cancels
generation/pending cloud state, selects the imported thread, closes history and
persists via `ChatRepository`. `EncryptedChatExport.prepareForImport` gives the
thread, messages and attachment metadata fresh UUIDs, strips reasoning/streaming
state, caps at 200 messages, normalizes the title and forces `cloudSafe=false` so
imported text is never included in future cloud context. Attachment bytes are
never exported or restored; file/passphrase buffers are zeroed on cancel or
completion. Permission-denial notices route
**Open settings** through `PermissionDenial.kt`; the overlay service launches the
same intent via a PendingIntent (request code 13).

## Screen capture invocation

`ScreenContextService` selects the topmost visible non-Lucent application window
(or `rootInActiveWindow` when it is another app) only after an explicit screen
request. The service config declares `android:canTakeScreenshot="true"` (with
`tools:ignore="UnusedAttribute"` because minSdk is 29) so Android 11+ grants the
screenshot capability; on Android 14+ it uses `takeScreenshotOfWindow`, below that
`takeScreenshot`. In-app mode reads the app under the sheet; over-app mode hides
Lucent's overlay briefly for the explicit capture and restores it afterward. There
is still no background capture, area selection, automation or continuous pixel
stream. Capture failure fails closed to the local text snapshot plus
`screenshotNote`.
