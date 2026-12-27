# Changelog (append-only)

Newest entries at the bottom. Do not rewrite history. Dates are ISO-8601.

## 2026-12-01 — Project inception

- Established Lucent, package `com.lucent.assistant`, single-module Kotlin/Compose
  Android alpha.
- Added Gradle scaffold, version catalog, manifest, resources, accessibility
  config, backup rules, icons and theme.
- Added domain models, AES-256-GCM encrypted stores, chat/settings/activity
  repositories, attachment manager, retention worker and manual `AppContainer`.
- Added consent ledger/manager, relay URL policy, sensitivity classifier,
  extractive local engine, Gemini Nano seam, inference router, cloud gateway,
  orchestrator, action proposals and screen context service.
- Added Live foreground service and in-memory session bus.
- Added unit tests for routing and the local engine (execution pending toolchain).
- Environment lacked JDK, Android SDK, Gradle and git, so no build was verified.

## 2026-12-04 — UI completion, relay, docs, memory

- Added the chat UI, onboarding, Live screen, Privacy Hub, Settings and four-tab
  shell; fixed a `ChatViewModel` syntax error and duplicate activity logging.
- Added in-process data-deletion refresh for the chat ViewModel.
- Added the Node relay reference: `/health`, `/v1/chat` with optional Gemini
  upstream, `/v1/live` mock, no prompt-body logging, size limits and generic
  errors. Documented that it lacks auth/TLS/rate limiting.
- Added technical specification (Mermaid architecture/data flows, permissions,
  protocol, threat notes, acceptance criteria) and privacy-policy outline.
- Added root README and all twelve project-memory files plus validator.
- Provisioned a temporary JDK 17, Gradle 8.10.2 and Android SDK 35 outside the
  repository; began the first build verification. Build result to be recorded in
  the next entry rather than claimed here.

## 2026-12-04 — First verified build, tests and lint

- Generated and committed the Gradle 8.10.2 wrapper (`gradlew`,
  `gradle-wrapper.jar`, `gradle-wrapper.properties`).
- `./gradlew assembleDebug` **passed**; debug APK ~58 MB.
- `./gradlew testDebugUnitTest` **passed**: 17 tests (8 router, 4 local engine,
  5 relay URL policy).
- `./gradlew lintDebug` **passed** with 0 errors.
- Fixed the debug/main manifest `usesCleartextTraffic` merge with `tools:replace`.
- Fixed Kotlin compilation: `AccessibilityServiceInfo` import and `Sequence`
  `takeLast` usage in cloud-history construction.
- Changed relay URL validation from `android.net.Uri` to `java.net.URI` so the
  privacy policy is testable off-device; added `RelayUrlPolicyTest`.
- Replaced a lint-rejected `produceState` attachment loader with
  `remember` + `LaunchedEffect`.
- Fixed the API 29 Live foreground-service path: microphone types are only passed
  on API 30+, avoiding an unsupported type constant on Android 10.
- Added notification-permission handling to the Live start flow.
- Initialized git on `main` and created the initial alpha commit.
- The Node relay was still not executed: Node/npm are unavailable in this
  environment. Device/emulator behavior remains unverified.

## 2026-12-05 — Relay runtime, physical-device test, retention crash fix

- Installed Node 26.14.0 and npm 11.21.3 in the external toolchain; installed the
  relay's `ws` dependency and tracked `relay/package-lock.json`.
- Executed the relay in mock mode: `npm run check` passed; `/health` returned
  200; `/v1/chat` returned 200 for a valid request and 400 for an invalid one;
  `/v1/live` WebSocket start/stop passed. A unique prompt marker did not appear
  in logs.
- Installed Android Emulator 37.3.10 and the API 35 AOSP ATD `x86_64` image.
  Without `/dev/kvm` the TCG emulator ANRs and segfaults during app launch, so it
  is not usable on this host.
- Connected a physical Android 16 (SDK 36), arm64-v8a device over ADB Wi-Fi;
  installed and cold-launched the debug APK successfully.
- Found and fixed a device startup crash: `ChatRepository.purgeOlderThan` and
  `ActivityRepository.purgeOlderThan` used
  `Instant.minus(months, ChronoUnit.MONTHS)`, which Android rejects with
  `UnsupportedTemporalTypeException`. Added the UTC `retentionCutoffMillis`
  helper and 3 regression tests, including month-end clamping.
- Rebuilt and reinstalled; `assembleDebug` and `testDebugUnitTest` passed with 20
  tests. On-device smoke test passed for onboarding, a local-only chat reply,
  Privacy Hub and Settings, with no crash-buffer entries.
- Verified `relay/package-lock.json` is the only new relay file; `node_modules`
  remains ignored.
- Removed 2.8 GB of regenerable/duplicate data (scratch cache, pip cache, a
  duplicate installer) to restore build headroom; disk free ~3.1 GB.
- Not verified: consent scopes, deletion cascade, third-party screen capture,
  Live audio, app-to-relay cloud requests, relay auth/TLS.

## 2026-12-05 — Device feature pass; retention data-loss and full-wipe fixes

- Found a cold-start data-loss bug: retention ran before chat/activity hydration
  and rewrote an empty archive, so history disappeared after force-stop. Fixed by
  loading both archives before purging; extracted `applyRetention`; added
  `RetentionOrderTest` (2 tests). A chat now survives restart on the device.
- Fixed “Delete all local data”: it now also deletes encrypted settings, clears
  the in-memory consent ledger and relay configuration, and returns to onboarding.
  Dialog copy is specific to chats, activity or all data.
- Added a non-sensitive read-failure log (filename + exception class only) to the
  encrypted store for future key/envelope diagnosis.
- Verified on the physical Android 16 device: onboarding (including after a full
  wipe), local extractive summary and interactive quiz, general cloud request in
  mock mode, sensitive health consent approve/decline, consent once/session/
  always and session expiry on new chat, relay URL validation/save/clear,
  encrypted photo-picker attachment with a no-vision response, chat persistence,
  encrypted-file header/mode and absence of plaintext, activity and deletion,
  Live start/STOP with microphone FGS notification, screen own-package exclusion,
  and FLAG_SECURE screenshot blocking. No crash-buffer entries in the final pass.
- Verified `assembleDebug`, 22 unit tests and `lintDebug` (0 errors, 27 warnings)
  on the final build. Restored the device accessibility setting, stopped the
  relay, removed the ADB reverse and deleted the test image after the pass.
- Not verified: real cloud model output, Live upstream/audio framing,
  notification-permission denial, camera capture/return, third-party screen
  capture, password redaction on a real third-party screen, relay auth/TLS,
  Nano/vision/OAuth/AISeal, release signing and instrumented tests.

## 2026-12-06 — Public repository published

- Published the full history to `https://github.com/JD-01-DEV/lucent` as a public
  repository with description, topics and a dedicated SSH push key.
- Updated the README alpha status to the latest verified build and device pass.
- No application source, privacy behavior or test result changed in this entry.

## 2026-12-06 — Apache-2.0 license and AI authorship

- Added the Apache License 2.0 and a NOTICE with copyright and AI-authorship
  attribution.
- Added a prominent README disclosure that Lucent is developed by an AI coding
  agent (OpenCode) under human direction.
- No application source, privacy behavior or test result changed in this entry.

## 2026-12-06 — Optional direct cloud providers; real Gemini device test

- Added `CloudProvider` and an encrypted `Secret` API key to privacy settings, with
  provider specs and HTTPS base-URL policy for OpenRouter, Google Gemini, OpenAI,
  custom OpenAI-compatible and custom Claude-compatible endpoints. The relay
  remains the default destination.
- Rewrote the cloud gateway with relay and direct clients: OpenAI-style
  `/chat/completions`, Anthropic `/messages`, and Gemini
  `/models/<model>:generateContent`; per-call timeouts, cancellation, response
  parsing, provider-specific auth headers, redacted error text and a
  cloud-enabled guard.
- Replaced the relay-only Settings card with a provider/key/model/base-URL editor.
  Keys are masked, stored only in the encrypted settings envelope and cleared when
  the provider changes. Cloud stays off until enabled in Privacy Hub; sensitive
  requests still require a fresh approval.
- Updated routing, route badges, consent disclosures, Privacy Hub/onboarding copy
  and technical docs for direct providers. Screen content, images and attachments
  remain local-only.
- Updated the Gemini default to `gemini-3.5-flash-lite` after confirming
  `gemini-2.5-flash` is deprecated and `gemini-4-hydrogen` was intermittently
  returning HTTP 503. Gemini 3/4 requests use `thinkingLevel` with a 4,096-token
  output cap. Relay defaults and examples now use the same current model.
- Tightened the sensitivity classifier for medication names and health terms, with
  word-boundary handling to avoid “Spain”/“pillow” false positives; 6 classifier
  tests now cover it.
- Added 15 provider tests (target resolution, URL policy, request building,
  response parsing, key redaction including truncation boundaries, cloud-off
  refusal). `assembleDebug`, `testDebugUnitTest` (39 tests) and `lintDebug`
  (0 errors, 27 warnings) pass.
- Verified on the physical Android 16 device with a real Gemini key: encrypted
  key save, cloud opt-in, real replies, `Cloud • Google Gemini` badge, one-time
  health consent approve/decline, transient 503 surfaced without a key leak,
  model switch to 3.5 Flash-Lite, and a photo attachment staying local with no
  consent prompt or network request. App-private files and app logs contained no
  plaintext key, prompt or model output.
- Not verified: direct OpenRouter/OpenAI/Anthropic calls with real keys, clearing a
  saved key by switching providers, real relay upstream, Live upstream/audio,
  camera return, third-party screen capture, notification denial and instrumented
  tests.

## 2026-12-07 — Markdown replies and provider model picker

- Added a dependency-free Markdown parser/renderer (`MarkdownParser.kt`,
  `MarkdownText.kt`) and wired assistant messages to it. Supported blocks:
  headings, paragraphs, nested bullet/ordered lists, fenced code, blockquotes,
  tables and rules; inline: bold, italic, strikethrough, code, HTTPS links and
  autolinks. User messages stay plain text. Remote images render as alt text and
  are never fetched; non-HTTPS links stay literal.
- Added `ModelOption` plus curated, default-first catalogs for OpenRouter, Google
  Gemini, OpenAI and Anthropic. Settings now shows an `ExposedDropdownMenuBox` for
  built-in providers and keeps the manual Model ID field only for custom
  OpenAI/Claude-compatible endpoints. `modelChoicesFor()` preserves an unknown
  saved model as “Saved current model”.
- Updated provider defaults and payload compatibility: OpenAI `gpt-6-luna` and
  Anthropic `claude-haiku-5-5`; GPT-5/6 and o-series use
  `max_completion_tokens` + `reasoning_effort: "low"` without `temperature`;
  Anthropic uses the current API version header and omits sampling parameters.
- Added 7 block-parser and 4 inline-renderer tests plus provider catalog and
  payload tests. `assembleDebug`, `testDebugUnitTest` (54 tests) and `lintDebug`
  (0 errors, 27 warnings) pass.
- Verified on the physical Android 16 device: the Gemini model dropdown listed
  the catalog with IDs and notes and saved the selection; a Markdown reply
  rendered a table, bullet and numbered lists, inline code and a fenced code
  block with a language label and no raw `**`/pipe/backtick/fence markers.
  App-private files and logcat contained no plaintext key, prompt or model output;
  no crash-buffer entries.
- Not verified: real-key OpenRouter/OpenAI/Anthropic requests or their dropdowns
  on device, and clearing a saved key by switching providers. The catalog is
  app-side metadata and adds no model-listing network call.

## 2026-12-07 — On-device Digital Assistant, reminders and assistant role

- Added a full-screen, Gemini-style Digital Assistant invoked by Android's
  assistant role, `ACTION_ASSIST` / `ACTION_VOICE_COMMAND`, the Settings “Open
  assistant” button, the Chat top bar, and reminder notifications.
  `AssistantCommandParser` is a deterministic on-device grammar; unrecognized
  prompts fall through to the existing local/cloud router.
- Added `AssistantActionExecutor`: open an installed app (launcher activities
  only; no `QUERY_ALL_PACKAGES`), Settings sections, camera, web search,
  navigation, dialer, time/date/battery, reminders, alarms, timers and reminder
  listing. Low-risk actions run directly; reminders, alarms, timers, navigation
  and the dialer show a confirmation card first. Alarms/timers pass
  `AlarmClock.EXTRA_SKIP_UI=true` only after Lucent's own confirmation.
- Added encrypted reminders (`reminders.enc`) scheduled with WorkManager using an
  opaque id, a reminder notification channel with permission-aware delivery,
  list/delete, fired-record purge on load, and cancellation/removal in “Delete all
  local data”. No exact-alarm permission is requested, so Doze may delay delivery.
- Fixed an assistant cloud-context bug: the current turn was duplicated in history
  and stayed eligible after a declined consent. It is now excluded until a cloud
  reply succeeds. Fixed compound reminder text such as “meet in the office in 20
  minutes” being over-cleaned.
- Added `AssistantCommandParserTest` (16 tests). `assembleDebug`,
  `testDebugUnitTest` (70 tests) and `lintDebug` (0 errors, 27 warnings) pass.
- Verified on the physical Android 16 device: assistant-role corner swipe,
  `ACTION_ASSIST`, `ACTION_VOICE_COMMAND`, Settings and Chat invocation; “open
  calculator” launched the installed app; a confirmed reminder was stored
  encrypted, listed, deleted and delivered by WorkManager, and its notification
  reopened Lucent; a 7:30 AM alarm and a one-minute timer were handed to Fossify
  Clock; a past-time reminder was refused without saving. The role was restored to
  its original holder. Power-button hold remained OEM-reserved and did not invoke
  Lucent.
- Not verified: assistant behavior with notification permission denied or under
  Doze-delayed WorkManager, real-key OpenRouter/OpenAI/Anthropic requests, clearing
  a saved key on provider switch, third-party screen capture, camera return and
  Live upstream/audio quality.

## 2026-12-08 — Assistant polish, private reminder actions and Quick Settings tile

- Added a pure `matchApps` matcher and a selectable app chooser. Matching is
  exact label/package first, then prefix, then substring; more than one match in
  the winning tier shows each app's label and package instead of silently opening
  the first. Selection, cancel, a new command and a new session clear the list.
  Added `AppMatcherTest` (7 tests).
- Added private reminder notifications (`VISIBILITY_PRIVATE`) with a public
  version that says only “Reminder / Unlock to view”, plus **Done** and
  **Snooze 10 min** actions. Fired reminders are retained encrypted for 24 hours
  so actions survive process death, then purged; active lists exclude them.
  Added `ReminderRetentionTest` (4 tests) for retention and snooze.
- Fixed a cold-start data-loss race in the action receiver: `Done` could run in a
  newly started process with an empty in-memory list and rewrite the archive
  without other reminders. The receiver now loads the encrypted archive before
  mutating. Device-verified by killing the app, pressing Done, and confirming a
  control reminder survived.
- Added the `AssistantTileService` “Ask Lucent” Quick Settings tile, sharing
  `AssistantEntryPoints.ACTION_OPEN_ASSISTANT`; it calls `unlockAndRun` when
  locked. Updated the manifest, icon and Settings instructions.
- `assembleDebug`, `testDebugUnitTest` (81 tests) and `lintDebug` (0 errors,
  28 warnings) pass.
- Verified on the physical Android 16 device: “open c” showed five candidates and
  launched Clock on selection; a reminder notification was private with working
  Snooze and cold-start Done; denying notification permission still saved the
  reminder with an explicit warning and delivery resumed after re-granting; a
  screen-off forced-idle test delayed delivery until idle was released; the tile
  opened the assistant from Settings. No crash-buffer entries; test reminders and
  jobs were cleaned up.
- Not verified: secure-keyguard tile behavior (device has no secure lock
  credential); real-key OpenRouter/OpenAI/Anthropic requests; saved-key clearing;
  screen capture from a third-party app; camera return; Live audio. A malformed
  reminder-like command was once seen reaching cloud without an observed consent
  dialog; reproduce and audit the fallback path in the trust sprint.

## 2026-12-09 — Streaming replies and provider reasoning

- Added provider-native streaming: `CloudGateway.stream()` emits
  `CloudStreamDelta(text, reasoning)` for OpenAI-compatible `stream: true`
  responses, Anthropic `text_delta`/`thinking_delta` events, Gemini
  `:streamGenerateContent?alt=sse` thought parts and a new relay JSON SSE mode.
  The orchestrator forwards deltas to the chat and assistant ViewModels.
- Added the collapsible `ReasoningSection`. Reasoning is shown only when the
  provider actually sends it (OpenAI `reasoning_content`/`reasoning`/
  `reasoning_details`, Anthropic thinking deltas, Gemini `thought: true` parts,
  relay `reasoning`), is never synthesized, and is never added to future cloud
  context. Gemini 3/4 requests opt in with `thinkingConfig.includeThoughts`.
- Streaming placeholders are display-only and excluded from the encrypted
  archive; the finalized reply replaces them. Stop cancels the OkHttp call, keeps
  the partial text and records “Stopped by you”. Cloud HTTP calls now use a 120 s
  read timeout with no overall call timeout so long streams are not cut at 90 s.
- Chat and assistant lists follow growing replies; the typing indicator hides
  while deltas are arriving.
- Added `CloudStreamingTest` (9 tests) covering SSE parsing, reasoning
  separation, stream request flags, caps and non-stream behavior. `relay/server.mjs`
  gained the SSE `/v1/chat` mode, Gemini streaming upstream and mock streaming.
- `assembleDebug`, `testDebugUnitTest` (90 tests) and `lintDebug` (0 errors,
  28 warnings) pass.
- Verified on the physical Android 16 device with a real Gemini direct key:
  incremental chat growth (479 → 841 chars in ~3 s), incremental assistant text
  (280 → 1,113 chars), an expandable Reasoning section containing Gemini's own
  planning text, Stop mid-stream keeping the partial reply, and persistence of
  the stopped reply exactly once after force-stop/relaunch. Mock relay SSE was
  verified with `curl`.
- Not verified: OpenAI/Anthropic reasoning on device, real relay upstream,
  mid-stream HTTP error rendering on device, relay streaming on device after the
  provider switch, and secure-keyguard tile behavior.

## 2026-12-09 — Trust audit of the reminder-like cloud fallback

- Audited the previously observed fallback. Result: no consent bypass — general
  non-sensitive prompts use cloud under the one-time cloud disclosure, while
  per-request consent is reserved for sensitive categories. The likely trigger was
  a reminder synonym the parser did not recognize.
- Extended `AssistantCommandParser` so “remember to …” and “don’t forget to …” are
  reminder intents, with the existing local missing-time clarification. Added a
  parser test; 17 parser/action tests now pass (91 total).
- Device-verified: “remember to water the plants” replied “When should I remind
  you?” with no cloud call; supplying “in 1 minute” produced the reminder
  confirmation for “water the plants” at the stated time, and Cancel left no
  scheduled job.
- Documented the residual product question: whether every general cloud turn
  should require a fresh per-request consent dialog. The current sensitive-only
  model is unchanged.


## 2026-12-09 — Android-default speech and message tools

- Voice input now uses Android's default `SpeechRecognizer` instead of preferring
  an on-device recognizer; the dialog is explicit that the system service may use
  the network and that Lucent stores no audio.
- Added `SpeechPlayback`, a thin wrapper over Android's default `TextToSpeech`
  engine with per-message Speak/Stop, main-thread progress handling, Markdown
  flattening and long-reply chunking. Nothing is persisted.
- Added a shared `MessageActions` row under Chat and Digital Assistant bubbles:
  Copy (system clipboard), Speak/Stop, and Edit for user prompts. Editing replaces
  the prompt and truncates later turns before resubmitting through the normal
  router/streaming path. Assistant edits also clear pending clarification,
  consent and action cards.
- Device-verified: microphone consent → system recognizer returned “hello”;
  default Marmalade TTS started and stopped; clipboard paste returned the exact
  message; edit/resend removed the old reply and produced a fresh streaming reply.
- Added 5 speech text/chunking tests; 96 JVM tests pass. `assembleDebug` and
  `lintDebug` (0 errors, 28 warnings) pass.

## 2026-12-09 — Auto-speak, assistant-only Speak, header polish

- Removed **Speak** from user prompts in both Chat and the Digital Assistant;
  user bubbles keep **Copy/Edit**, while assistant replies keep **Copy/Speak**.
- Added a persistent **Auto-speak** chip to both composers, backed by the new
  `PrivacySettings.autoSpeakReplies` flag (off by default). A shared
  `AutoSpeakEffect` speaks only newly finalized, non-error assistant replies and
  baselines the latest message when the toggle is enabled, a conversation is
  opened, or a surface remounts, so history is never replayed.
- Moved the **Cloud opt-in**/**Local-first** label below the screen-context dot in
  the Chat header so the title, screen state and cloud state stack cleanly.
- Device-verified on the physical Android 16 device: the toggle persisted across
  a force-stop/relaunch, a new local reply started `app.marmalade.tts`
  automatically with the toggle on, the same flow stayed silent with it off, and
  no TTS session ran on relaunch (history not replayed). A screenshot confirmed
  the stacked header. `assembleDebug`, 96 JVM tests and `lintDebug` (0 errors,
  28 warnings) pass.

## 2026-12-10 — Hands-free voice conversation, voice-first assistant

- Replaced the mock Live relay surface with a working hands-free conversation:
  Android `SpeechRecognizer` captures one turn, the existing privacy router
  answers, Android `TextToSpeech` reads the reply, and the recognizer reopens
  automatically. A tap stops speech; there is no barge-in, so the microphone is
  cancelled while TTS speaks.
- Added a shared `VoiceRecognizer` wrapper, `VoiceReplyEffect`,
  `VoiceSessionBus` phase state, and a TTS completion callback. Added visible
  Listening/Thinking/Speaking/Paused/Confirmation status in Live and the Digital
  Assistant, plus Privacy Hub dots for microphone and speech output.
- Added global **Settings → Voice conversation** controls: voice-first assistant,
  save-vs-temporary transcripts, hands-free cloud sends, and Auto-speak. Voice
  transcripts are memory-only unless saving and chat history are both enabled.
- Made the Digital Assistant voice-first when microphone consent already exists,
  with a visible voice bar, Stop/End controls, background pause with mic-tap
  resume, and a text fallback that pauses the loop. Side-effecting actions still
  require the on-screen confirmation card.
- Retired the PCM16 `LiveSessionService`, `LiveSessionBus`, the manifest service,
  and the foreground-service microphone permissions. The relay's `/v1/live`
  endpoint remains documented as an unused legacy seam.
- Device-verified on the physical Android 16 device: mic consent, Listening,
  routed cloud reply, TTS Speaking, Stop interrupting back to Listening,
  automatic listening after TTS, temporary retention, the timer confirmation
  card with Cancel returning to Listening, voice-first assistant startup, and a
  typed voice turn. `assembleDebug`, 96 JVM tests and `lintDebug` (0 errors,
  34 warnings) pass.

## 2026-12-11 — Frosted assistant sheet and permission-gated over-app overlay

- Rebuilt the Digital Assistant as a dark frosted-glass bottom sheet over a dimmed
  background: 28dp top radius, inner highlights, animated aura, PEEK/HALF/FULL
  drag stops, top-right expand/close, header actions, inline answers, screen chips
  and a pill composer (photo, dictation, Live). Forced-dark `LucentAssistantTheme`
  independent of the app theme; touch targets stay at least 48dp.
- Added the screen chips: “Ask about this screen” and “Summarize” run local screen
  context, prompting with an inline disclosure when Screen access is unavailable;
  “Select area” reports that area selection is not implemented.
- Added optional “Show over other apps” (off by default). It requests Android’s
  per-app Display over other apps permission and, when granted, hosts the same
  sheet in `TYPE_APPLICATION_OVERLAY` from a special-use foreground service with
  `FLAG_SECURE` and an ongoing Close notification. Missing permission falls back
  to the in-Lucent sheet.
- Added `AssistantBridgeActivity` for the system photo picker and runtime
  permission prompts, with `PendingIntent` BAL opt-in for activity launches.
- Fixed cold-start host selection by awaiting encrypted settings before choosing
  the host, and stopped leaking a queued in-app invocation after an overlay start.
- Made over-app screen context work by hiding the overlay only for the explicit
  capture and restoring it after; screen content remains in-memory, local-only and
  excluded from cloud context.
- Settings gained the Assistant presentation toggle with permission request,
  status copy and a Grant permission shortcut.
- Rebuilt, ran 96 JVM tests and `lintDebug` (0 errors, 30 warnings), installed on
  the physical Android 16 device, and verified the sheet and overlay over Settings.

## 2026-12-12 — Floating Live voice surface, local camera and screen share

- Rebuilt the Live tab as a dark floating voice sheet over a dimmed stage: compact
  header, state-aware animated waveform, elapsed timer, expandable local
  transcript drawer, and a control row for camera, screen share, mic, text mode
  and end. All touch targets are at least 48dp.
- Added Live visual states (Ready, Listening, Thinking, Speaking, Muted,
  Attention, Error, Ended) with per-state labels, hints, colors and motion, plus
  microphone RMS normalization for the listening waveform. Added 8 JVM tests.
- Added microphone mute/unmute without ending the session, and a text mode that
  pauses the mic, accepts typed turns and restores listening when closed.
- Added tap-to-interrupt barge-in: tapping the waveform or mic during TTS stops
  speech, dampens the waveform and resumes listening. The recognizer still stays
  off while TTS plays to avoid echo.
- Added a CameraX 1.4.1 preview card (front/rear flip) behind the existing camera
  consent ledger and Android runtime permission. Preview only: frames are never
  captured, stored, uploaded or sent to a model.
- Added local screen sharing: a “Sharing screen · local only” pill, an inline
  disclosure when Accessibility is off, and `includeScreen` on the next turn so
  the orchestrator returns a local screen summary with no cloud path.
- Updated the camera consent rationale, added `LiveVisualsTest`, and
  device-verified the sheet, waveform states, mute, text mode, typed reply,
  interrupt, camera preview/flip, screen-share pill and local screen reply.
  `assembleDebug`, 104 JVM tests and `lintDebug` (0 errors, 42 warnings) pass.

## 2026-12-14 — Instrumented privacy tests, fail-closed fixes and CI

- Added optional storage-root seams to `EncryptedJsonStore`,
  `EncryptedAttachmentStore`, `PrivacySettingsRepository`, `ChatRepository` and
  `ActivityRepository`, plus a test-only permission override on `ConsentManager`.
  Production defaults still use `filesDir` and Android permission checks.
- Added 16 instrumented tests under `app/src/androidTest/` for encrypted
  round-trips, ciphertext-only files, tamper/wrong-key rejection, attachment id
  validation and deletion, consent once/session/always scopes, denied OS
  permission, session isolation, retention ordering, hydrate-before-purge,
  no-write-when-nothing-expired and one-tap deletion. They run in randomized
  cache roots with unique Keystore aliases and clean up afterwards.
- Documented `am instrument` as the device workflow: `connectedDebugAndroidTest`
  uninstalls the app and wipes local data.
- Made application startup read-only: retention moved from `AppContainer` to
  `LucentRoot` (and its existing daily worker), and purge paths now skip the
  store write when nothing is removed. Running the instrumented suite leaves the
  real encrypted stores byte-identical; verified with before/after hashes.
- Fail-closed device sweep: denied mic prompts start nothing; backgrounding
  releases the recognizer and camera and returns to a distinct Paused state;
  revoking Accessibility clears screen sharing with a notice.
- Fixed the sweep findings: separate Paused from Muted (labels, hints, waveform,
  mic button), clear stale notices on background pause, end a session if the mic
  permission disappears on resume, and require two consecutive Accessibility
  misses (~3s) before clearing a share so a stale read cannot cancel a fresh one.
- Added `.github/workflows/android-ci.yml` for JVM tests, lint and debug assemble.
- `assembleDebug`, 111 JVM tests and `lintDebug` (0 errors, 51 warnings) pass;
  16 instrumented tests pass on the RMX5250 (Android 16).

## 2026-12-16 — Local model lifecycle, Markdown reasoning, local web search

- Added `OllamaAdmin`: native-origin derivation and a best-effort
  `keep_alive: 0` unload used when a custom model ID changes.
- Reasoning now renders through `MarkdownText` in compact mode, so lists,
  emphasis, headings and code in streamed thought are formatted instead of shown
  as raw plain text.
- Added an off-by-default **Web search for this model** setting for custom
  OpenAI-compatible endpoints. It adds an OpenAI tool loop with keyless
  Wikipedia/Google News search, untrusted-result labelling, two-round and
  result caps, source links, and a system prompt that prefers dated results.
- Added `WebSearch.kt` with pure parsers and tests, tool-call/`tool_call_id`
  request construction, streamed tool-call parsing, and an injectable search
  seam for MockWebServer tests.
- Fixed main-thread OkHttp execution in the tool flow and preservation of
  empty-content assistant tool-call messages through request sanitisation.
- 141 JVM tests, lint (0 errors) and `assembleDebug` pass; device-verified
  Ollama streaming, auto-unload, Reasoning Markdown and local web search.

## 2026-12-17 — Cloud-consent automation, fail-closed checks and local polish

- Added `ChatCloudConsentInstrumentedTest` (2 tests) using the real
  `ChatViewModel` and `AppContainer` with an isolated storage root, an injected
  online override and a local MockWebServer as the custom endpoint. Declining the
  cloud consent sends zero requests and records a blocked local turn; approving
  sends exactly one request (with no `Authorization` header when the custom key
  is blank) and records the disclosure. Added `AppContainer(context, storageRoot,
  networkOnlineOverride)` and `ReminderRepository(context, root)` seams plus an
  `androidTest` MockWebServer dependency; production defaults are unchanged.
- Device-verified fail-closed permission and voice checks: revoking microphone
  and camera in Android Settings updated Privacy Hub to "Revoked in Android
  Settings" / "Not granted"; starting Live with the microphone revoked stopped at
  the consent dialog and started nothing; choosing "Allow once" for a photo with
  OS camera permission denied surfaced Android's runtime prompt, and denying it
  stayed in Chat with "Permission was not granted. Nothing was captured." and
  opened no camera activity. Rotating the device during a Live listening session
  ended the session cleanly (Ready, recognizer/TTS released, no crash).
- Added an installed-model picker for local/private Ollama endpoints:
  **Load installed models** calls `<origin>/api/tags` (no prompt or key, refused
  for public hosts), lists sorted unique names and fills the Model ID field.
  Device-verified: the picker listed all nine installed models and selected
  `qwen3.5:9b`; the switch released the previously loaded model and `/api/ps`
  was empty.
- Filtered Google News RSS results by query-token relevance (with a
  two-result fallback so phrasing mismatches cannot empty the news side) and
  added five JVM tests covering relevance, fallback, tokenizer, Ollama tag
  parsing and local-only listing.
- **Fixed Stop/cancellation during the tool loop:** `collectSse` registered
  `invokeOnCompletion`, which only fires after the coroutine body returns, so an
  in-flight `execute()` or `readUtf8Line()` could stay blocked after Stop until
  the server sent data or timed out. A child cancellation watcher now calls
  `call.cancel()` as soon as cancellation starts. Added two MockWebServer tests:
  stopping during the search stops the loop before another request, and stopping
  during the follow-up stream cancels the pending HTTP call.
- `assembleDebug`, `lintDebug` (0 errors, 6 warnings) and 148 JVM tests pass; all
  18 instrumented tests pass on the RMX5250 (Android 16) via `am instrument`.
  Camera and microphone permissions were restored and Accessibility re-enabled
  after the device pass.

## 2026-12-17 — Opt-in “Hey Lucent” wake word (compiled, JVM-tested; device pass pending)

- Bundled the Apache-2.0 sherpa-onnx v2.0.4 Android AAR (slim arm64-v8a,
  `app/libs/`, ~14 MB) and the zh-en KWS model/tokens/keywords in
  `app/src/main/assets/wake/` (~5.3 MB); added `abiFilters arm64-v8a` and
  documented licenses/provenance in `NOTICE` and `THIRD_PARTY_NOTICES.md`.
- Added encrypted `wakeWordEnabled` (default false), `WakeWordPolicy` pure
  gating, `WakeWordRuntime` status/visibility/acks, and `SherpaWakeWordDetector`
  wrapping `KeywordSpotter` with 16 kHz in-memory PCM16 audio.
- Added `WakeWordService` microphone foreground service with persistent
  notification + Turn off, disclosure/permission flow in Settings, Privacy Hub
  wake indicator, microphone-revoke and all-data-wipe cancellation, and partial
  wake lock only while capturing.
- Added wake plumbing: `AssistantInvocationBus.requestWake`,
  `MainActivity`/`AssistantOverlayService` wake-listen extra, assistant
  auto-listen with locked “Unlock to continue”, silent fallback notification
  after 2 s without ack, and on-device-only `SpeechRecognizer` with fail-closed
  notice.
- Added 19 JVM wake tests (168 total) and two instrumented assertions (19
  compiled). `assembleDebug`, `assembleDebugAndroidTest` and `lintDebug`
  (0 errors, 6 warnings) pass. The test device was unreachable, so the wake
  hardware pass and the new instrumented assertions remain pending.


## 2026-12-18 — “Hey Lucent” physical-device pass and wake gate teardown race fix

- Fixed `WakeWordService` evaluating the wake gate only after the detecting
  `AudioRecord` had cleared `ownSessionId`, which made the stopping record look
  like another app recording and silently downgraded real detections to IGNORE.
  The gate/trigger is now computed in the capture loop while the record is
  still active, then dispatched to the main thread.
- Device-verified on the RMX5250 (Android 16) over ADB: Settings disclosure +
  microphone/notification permissions and persistent “Listening for ‘Hey
  Lucent’” notification; external “Hey Lucent” playback detection with the
  screen on and off; locked wake posted public notification 7303 “Unlock to
  continue” with no activity/recognizer/command capture, then cleared on
  unlock; unlocked wake opened the over-app assistant and started the
  on-device-only wake-listen turn, which failed closed with “On-device speech
  recognition stopped. No network fallback was used; typing still works.”;
  listening paused/resumed for another app's microphone recording and while
  the assistant was open; Privacy Hub microphone revoke turned wake word off,
  stopped the service, removed notifications and released the partial wake
  lock; no audio/transcript files appeared in app storage.
- Re-ran `assembleDebug`, `assembleDebugAndroidTest`, `testDebugUnitTest`
  (168 tests), `lintDebug` (0 errors, 6 warnings) and all 19 instrumented tests
  via `am instrument` with wake word off. First-time successful on-device
  recognition, live-call pause on device (policy-tested only), false-accept
  rate in real noise and an all-data wipe on the live device (instrumented seam
  covers `cancelWakeWord`; skipped to preserve the saved cloud key) remain
  unverified.

## 2026-12-19 — One-shot cloud vision, on-demand camera capture and system controls

- Added `core/media/ImageEncoding.kt` (`EncodedImage`, `ImageEncoder.encodeJpeg`)
  for memory-only JPEGs with a 1280 px max edge, stepped quality, 1.2 MB cap and
  redacted `toString()`. Screenshots, camera frames and decoded attachments never
  touch disk, logs, activity or chat history.
- Extended routing and orchestration with vision-specific per-request consent:
  `VisionPayloadKind` (`SCREENSHOT`, `CAMERA_FRAME`, `IMAGE_ATTACHMENT`),
  `CloudConsentRequired` with a disclosure naming payload/destination/transport
  and one-time use, and local explanations when cloud is off/unconfigured/offline.
  Voice auto-approval is disabled for vision (`visionKind != null`), and voice
  “yes” cannot approve a vision card. An approved image attaches only to the final
  user message; declined/closed surfaces discard it.
- Added provider image payloads in `CloudGateway` (OpenAI data URL, Anthropic
  base64 source, Gemini `inline_data`) with MIME/base64/size validation. Relay
  `/v1/chat` accepts user-only `images` (≤4; JPEG/PNG/WebP/GIF; valid base64;
  ≤2,000,000 base64 chars each, ≤4,000,000 total), caps bodies at 6 MB and forwards
  Gemini `inline_data`; mock-mode valid image → HTTP 200 and invalid shapes → 400
  verified, with no request-body logging. Real relay upstream image forwarding
  remains unverified.
- Screen context: fixed the missing `android:canTakeScreenshot="true"` in
  `accessibility_service_config.xml` (with `tools:ignore="UnusedAttribute"` for
  minSdk 29; capabilities now report 129). `ScreenContextService` captures one
  in-memory screenshot on API 30+ (`takeScreenshotOfWindow` on API 34+, 2.5 s
  timeout), recycles buffers/bitmaps, and fails closed to the local text reply plus
  `screenshotNote` on `FLAG_SECURE`/timeout/API 29/error; no image-less vision
  request. Overlay mode hides/restores Lucent's overlay around the explicit read.
- Live camera: `LiveCameraPreview` now captures one on-demand frame on **Ask what
  camera sees** via CameraX `ImageCapture` and sends it to the same vision consent
  path; declining discards it with a local explanation. Fixed ONCE consumption so
  it is consumed on preview close/session end/`ON_STOP` (not before preview start)
  and improved system-permission denial guidance. Approved frame upload was not
  sent from the device.
- Attachments: `AttachmentManager.prepareCloudImage` decrypts/decodes/downscales
  and re-encodes an attachment to an ephemeral JPEG only for a cloud-ready vision
  request; the encrypted original is unchanged and remains the only on-disk form.
  With cloud off the attachment is not decrypted and the local reply says no
  on-device vision model exists.
- System controls: `AssistantCommandParser`/`AssistantActionExecutor` add
  `SetFlashlight` (confirmed `CameraManager.setTorchMode`, preferring a flash-capable
  back camera; reports camera-in-use/missing-flash/blocked failures honestly) and
  `SetSystemControl` for Wi-Fi, mobile data, Bluetooth, hotspot, location and
  airplane mode. Wi-Fi/mobile data use `Settings.Panel` when resolvable; others use
  Settings pages; guidance always says the user must tap the switch and nothing
  was changed automatically. No extra radio/location/`WRITE_SETTINGS` permissions.
- Updated consent dialogs/cards (app dialog, overlay card, Live card) with
  vision-aware title, **Send image once** vs **Keep local**, current copy on
  privacy/settings/onboarding/chat/live surfaces, and technical/privacy docs.
- Tests: added vision/router/image-provider/parser/system-control tests (180 JVM
  tests total) and three instrumented vision tests (22 total): screen vision
  decline sends nothing, approve sends exactly one image and never persists it,
  and blocked screenshot fails closed to local text with no consent card/request.
  `assembleDebug`, `assembleDebugAndroidTest`, `testDebugUnitTest` (180),
  `lintDebug` (0 errors, 6 warnings) and all 22 instrumented tests pass on the
  RMX5250 (Android 16) via `am instrument` with wake word off.
- Device-verified: real Gemini `gemini-3.5-flash-lite` screen-screenshot
  description after **Send image once**; camera capture → vision consent card →
  **Keep local** discard and ONCE re-prompt; torch on/off via confirmation; Wi-Fi
  panel opened with `wifi_on` remaining 0 and honest guidance. Approved
  camera-frame/attachment upload, real relay upstream with images, direct
  Wi-Fi/Bluetooth/etc. toggles and screen touch/scroll/pinch automation remain
  unverified/not implemented.

## 2026-12-20 — Device-verified approved camera-frame and attachment vision

- Completed the remaining vision upload verification on the physical RMX5250
  (Android 16) with direct Google Gemini configured and cloud on; no app source
  required changes (documentation/memory only).
- Live camera frame: app camera consent → Allow once → preview → **Ask what
  camera sees** → camera-frame vision consent card (**Send image once** /
  **Keep local**) → **Send image once** sent one in-memory frame and returned a
  real Gemini visual reply. Frame content was not copied into project docs.
- Image attachment: pushed a neutral synthetic test image (`LUCENT TEST
  2026-12-20` with a red circle, blue square and green triangle) to the device
  gallery, picked it through the photo picker, and confirmed it was stored as an
  encrypted `.enc` attachment (**Encrypted on-device**). The attachment vision
  consent card appeared; **Send image once** returned a correct real Gemini
  answer listing the colors and text.
- Privacy checks after both approvals: app `files/` and `cache/` contained only
  encrypted app files and no `/9j/`, `data:image/`, `base64,` or synthetic-text
  markers; `files/attachments/` contained only the one encrypted original;
  `chats.enc` was unchanged in size by the approved attachment turn; app-pid
  logcat had zero matches for image/Authorization/x-goog-api-key markers; no
  external app cache files were created; `dumpsys media.camera` showed the camera
  closed. The synthetic test file and its gallery/thumbnail entry were deleted
  from the device afterward.
- Remaining gap: real relay upstream with image forwarding (no server-side
  `GEMINI_API_KEY` was used; mock validation and JVM/MockWebServer payload tests
  already pass).

## 2026-12-20 — Voice safety regression pass

- Added `core/voice/VoiceSafety.kt` (`VoiceConsentPolicy`,
  `VoiceConsentDecision`, `VISION_EXPLICIT_TAP_NOTICE`): pure, unit-tested rule
  shared by Live and the assistant so hands-free cloud auto-approval covers only
  non-vision text consent and spoken transcripts/“yes” can never approve a
  pending vision card.
- Assistant lifecycle safety (`AssistantScreen`/`AssistantViewModel`): leaving the
  surface or going to the background discards any pending in-memory vision card
  (`discardPendingVision`, text-only consent cards stay for explicit tap);
  backgrounding during a spoken reply clears `voiceSpeaking`, stops TTS and
  suspends `VoiceReplyEffect`, and late completion callbacks are ignored;
  START/RESUME re-checks the OS microphone permission and ends an active voice
  session or dictation with a notice when it was revoked.
- Live lifecycle/speech safety (`LiveViewModel`): ignores late TTS completion
  after a background pause/end (so a stale callback cannot reopen the
  microphone), keeps using the shared vision-consent policy, and fails cleanly
  with a visible notice when TTS is unavailable or errors.
- `SpeechPlayback` hardening: ignores stale `onDone`/`onError` utterances after a
  stop or new utterance and after release, clears the active base id, stops the
  engine and cleans up when a chunk's `speak` fails partway through, and reports
  empty speech chunks as an error instead of silently returning false.
- Tests: 5 JVM `VoiceConsentPolicyTest` tests (185 JVM total) and 9 instrumented
  `VoiceSafetyInstrumentedTest` tests covering Live/Assistant vision
  non-auto-approval, spoken “yes” not approving vision, Live background pause +
  late TTS ignore + pending vision discard, background during speech clearing
  partial listening, TTS unavailable/error ending the session, microphone
  permission error ending the session, hands-free text-only approval, and
  Assistant pending-vision discard vs text-consent retention (31 instrumented
  total across 5 classes).
- Verified offline: `assembleDebug`, `assembleDebugAndroidTest`,
  `testDebugUnitTest` (185), `lintDebug` (0 errors, 6 warnings), and all 5
  instrumented classes via explicit `am instrument` (6 + 4 + 7 + 5 + 9 = 31
  tests, wake word off).
- Device-verified on the RMX5250 (Android 16): Live background pause/resume; Live
  pending camera-frame vision card with hands-free cloud sends ON did not
  auto-send and was discarded on Home with the discard notice and camera
  release; Assistant background during Listening showed “Live mode paused”,
  background during Speaking cleared Speaking and showed “Live mode paused”, and
  resume returned to Listening; revoking `RECORD_AUDIO` in Android Settings
  killed the app process and relaunch showed no active voice session (permission
  restored afterward); temporarily disabling both installed TTS packages made
  Live end with “Speech stopped unexpectedly. Start a new session when you're
  ready.” and “Speech output is unavailable on this device.” (both packages and
  `app.marmalade.tts` restored; changing `tts_default_synth` alone did not force
  failure on this ROM). Assistant pending-vision discard and Assistant
  TTS-unavailable paths are instrumented-only. Accessibility was left disabled
  after the reinstall needed for the new APKs.

## 2026-12-22 — Screen-context privacy device verification

- Device-verified the over-app overlay and screen-context privacy guards on the
  RMX5250 (Android 16) against a neutral third-party test activity (test content
  not recorded; no source changes were required):
  - The overlay opened above a non-Settings app (`Lucent assistant` focused while
    the third-party activity stayed resumed) with “Over your app · nothing is
    read unless you ask”.
  - With cloud enabled, a screen query showed the per-request vision consent
    card; **Keep local** reported “Cloud sharing was declined. Nothing was sent.
    This request stayed on this device.”
  - With cloud off, the local reply read 7 elements, showed the password field as
    `[password field]`, omitted the typed secret entirely, and kept
    non-password text; the footer notes redaction, own-UI exclusion and
    raw-data discard.
  - A 300-node test layout verified truncation: 171 elements returned plus “The
    snapshot was truncated to protect memory and privacy.” Bounds are collected
    in the ephemeral snapshot but not surfaced in UI.
  - `screencap` with the overlay visible was black except the status bar
    (`FLAG_SECURE`); a full-screen Lucent query read no other window (own-UI
    exclusion).
  - Investigated an apparent “Screen off” indicator during `uiautomator` dumps:
    the dump command temporarily detaches the enabled accessibility service on
    this ROM (~1.4 s); logs showed attach and UI state true, so the indicator is
    accurate. Temporary debug logging was reverted.
- Restored device state: cloud assistance on, Accessibility off/unbound,
  temporary neutral test APK uninstalled, `adb reverse` and local test server
  removed, wake word off, TTS unchanged. Build/test/lint counts remain the
  prior verified run (see the December 20 entries above); a debug APK was
  rebuilt from the clean tree.
- Remaining gap: screen-context/overlay behavior above a secure keyguard
  (requires a temporary lock credential).

## 2026-12-23 — Explicit first-cloud-request disclosure gate

- Replaced `PrivacySettings.cloudDisclosureAcknowledged` with
  `firstCloudDisclosureAcknowledged` (default `false`); the legacy JSON key is
  ignored so existing installs see the disclosure once. Onboarding, the Privacy
  Hub cloud-enable dialog and Settings copy no longer acknowledge it.
- Added the gate in `InferenceRouter` for every optional cloud path (Chat,
  Digital Assistant, Live): while unacknowledged, cloud-eligible requests return
  `RoutingDecision.CloudDisclosureRequired` carrying
  `CloudFirstUseDisclosure(destination, transport, whatIsSent, retention,
  destinationNote, requiresPerRequestConsent)`. The disclosure names the active
  relay host or direct provider, transport (TLS or explicit HTTP), what is sent,
  retention and the direct-endpoint/search note.
- `CloudGateway.complete`/`stream` now refuse when the first-cloud disclosure is
  unacknowledged (defense in depth).
- `AssistantOrchestrator` adds `PendingFirstCloudDisclosure` and
  `OrchestrationResult.NeedsFirstCloudDisclosure`; all begin paths return it
  preserving any pending vision image/context, and
  `continueAfterFirstCloudDisclosure(pending, onDelta)` resumes only after the
  explicit on-screen acknowledgement. Sensitive and vision requests still stop at
  their existing per-request consent cards afterward.
- Chat, Assistant and Live keep pending state with explicit acknowledge/decline
  actions and inline/dialog cards; guards prevent sending while pending;
  background/leave discards pending first-cloud state like pending vision. Live's
  acknowledgement never auto-approves sensitive text even with
  `voiceCloudAutoApprove` enabled, and always shows the per-request consent card
  for sensitive/vision requests.
- `VoiceConsentPolicy` takes `firstCloudDisclosureAcknowledged`, blocks
  hands-free auto-approval while false, adds
  `canVoiceAcknowledgeFirstCloudDisclosure() = false` and
  `FIRST_CLOUD_EXPLICIT_TAP_NOTICE`.
- Tests: 12 new JVM tests (router first-cloud gates for general/sensitive/vision/
  camera, direct-provider HTTP/search note, cloud-off/offline unacknowledged,
  acknowledged sensitive still per-request, gateway refusal, VoiceConsentPolicy
  first-disclosure blocking; 197 JVM total) and new
  `FirstCloudDisclosureInstrumentedTest` (8 tests; 39 instrumented total across
  6 classes). Offline `assembleDebug`, `assembleDebugAndroidTest`,
  `testDebugUnitTest` (197) and `lintDebug` (0 errors, 6 warnings) pass.
- Device-verified on the RMX5250 (Android 16) against a temporary local mock HTTP
  endpoint via `adb reverse` with neutral synthetic prompts (content not
  recorded): Chat showed “Before your first cloud request” with destination,
  what-is-sent and retention copy; **Keep local** sent zero requests and recorded
  the declined local turn; the next prompt showed the disclosure again and
  **Acknowledge & send** produced exactly one mock request and reply; a third
  general prompt skipped the disclosure and produced one additional request;
  after acknowledgement a synthetic sensitive-category prompt still showed the
  per-request consent card and declining sent nothing; a Live camera frame still
  showed **Send image once** and **Keep local** sent nothing; after restoring
  pre-acknowledgement data, the over-app Assistant showed the inline disclosure
  with “Cloud disclosure needed” / “Review the first-cloud disclosure on screen.
  Voice cannot acknowledge it.” and **Keep local** sent nothing. Assistant
  acknowledge and Live first-cloud card paths remain instrumented-tested.
- Restored device state: temporary test provider, mock server, `adb reverse` and
  test APK removed; original app data restored from backup (cloud on, Gemini
  direct key preserved, Accessibility off/unbound, wake word off, TTS
  unchanged). Relay server-side testing remains deferred.

## 2026-12-23 — Chat management, export and permission-denial polish

- Chat message actions now include a confirmed **Delete** in Chat (the shared
  Assistant row omits it). The conversation history sheet adds an overflow menu
  per thread with **Rename**, **Export** and a confirmed **Delete**.
- Deleting a message or conversation cancels in-flight generation/streaming,
  clears pending cloud consent and first-cloud disclosure state, removes an
  emptied thread, resets the active view/composer/pending attachment when needed,
  persists through `ChatRepository` (`renameThread`, `deleteThread`,
  `deleteMessage`) and deletes encrypted attachments that are no longer
  referenced by any remaining thread (`AttachmentManager.delete`). Titles are
  trimmed, whitespace-collapsed and bounded to 80 characters; blank titles are
  rejected.
- Added in-memory export in `core/export/ChatExport.kt`: Markdown (`.md`,
  `text/markdown`), JSON (`.json`, `application/json`, with `format`, `version`,
  `exportedAt` and the thread) and plain text (`.txt`, `text/plain`). Exports
  exclude provider reasoning and streaming placeholders, include attachment
  metadata only (never image bytes), are built entirely in memory and are handed
  to Android’s share sheet via `ACTION_SEND` text extras with no new storage
  permission, `FileProvider`, file write or network path. The export dialog warns
  that exports are unencrypted outside Lucent’s encrypted storage; encrypted
  passphrase export remains the P2 item.
- Added `core/privacy/PermissionDenial.kt` with a shared app-settings intent,
  `openAppSettings`, `isPermissionPermanentlyDenied` and
  `permissionNoticeOffersSettings`. Permission-denial notices now offer **Open
  settings** from Chat’s composer notice, Live’s notice card (including its
  callback), Assistant’s inline notice (in-app and through
  `AssistantOverlayService` request code 13), Settings’ wake-word notice and
  Privacy Hub; permanent denial explains that Android will not ask again.
- Tests: added `ChatExportTest` (6), `ChatMaintenanceTest` (3) and
  `PermissionNoticeTest` (2) — **208 JVM tests** — plus
  `ChatManagementInstrumentedTest` (4: rename persistence/blank rejection,
  message delete with orphan attachment removal and empty-thread reset,
  shared-attachment retention on conversation delete, and pending
  consent/disclosure clearing with zero network requests) for **43 instrumented
  tests across 7 classes**. Offline `assembleDebug`,
  `assembleDebugAndroidTest`, `testDebugUnitTest` (208) and `lintDebug` (0
  errors, 6 existing warnings) pass.
- Device UI check on the RMX5250 (Android 16): launched the debug build, opened
  the conversation history sheet and its actions menu (Rename/Export/Delete),
  inspected the export dialog (unencrypted-copy warning, Markdown/JSON/plain-text
  options with MIME types and thread) and the rename dialog, and observed the
  Chat per-message Delete action; dialogs were canceled without changing any
  saved conversation. Test APK uninstalled afterward; Accessibility off, wake
  word off and microphone/camera permissions left granted. The permission-denial
  **Open settings** button was not exercised on device in this pass (unit-tested
  and compiled). Relay server-side testing remains deferred.

## 2026-12-24 — Passphrase-encrypted export and import (`.lucent`)

- Added `core/export/EncryptedChatExport.kt`: a versioned, AAD-authenticated JSON
  envelope (`lucent-encrypted-chat` v1, PBKDF2-HMAC-SHA256 210,000 iterations,
  random 16-byte salt, AES-256-GCM with random 12-byte IV and 128-bit tag,
  base64 fields, 16 MiB file cap) wrapping the existing sanitized structured JSON
  export. Passphrase validation (`validateNewPassphrase`) rejects blank or
  mismatched input; encryption/decryption clear derived key bytes, plaintext
  buffers and `PBEKeySpec` passwords. Decryption fails closed with distinct
  generic outcomes for blank passphrase, not-a-Lucent-file, unsupported version,
  wrong passphrase/tamper, and invalid decrypted content.
- Import preparation assigns fresh thread/message/attachment ids, strips
  reasoning/streaming state, caps at 200 messages, keeps attachment metadata only
  (local blobs are never linked), normalizes blank titles to “Imported
  conversation” and forces `cloudSafe=false` so imported text never enters future
  cloud context. `ChatExporter` now exposes `parseStructured` for the versioned
  JSON payload and `sanitized`/`slug` helpers.
- `ChatViewModel.importConversation` adds the prepared thread at the history-sheet
  action, cancels generation/pending cloud consent/disclosure, selects the new
  thread, closes history, shows a notice and persists via `ChatRepository`,
  refusing at the 40-thread limit instead of evicting existing chats.
- Chat UI: the Export dialog defaults to **Encrypted file (recommended)** with
  passphrase + confirm fields, visibility toggle, no-recovery warning and an
  **Encrypt & save** action that runs encryption off the main thread, zeroes the
  passphrase chars and launches Android’s `CreateDocument` **Save to** picker with
  `lucent-<slug>-YYYY-MM-DD.lucent` (no storage permission). **Share as text**
  keeps the existing Markdown/JSON/plain-text `ACTION_SEND` flow with its
  unencrypted warning. The history sheet adds **Import encrypted conversation**
  (`OpenDocument`, 16 MiB cap) with passphrase dialog (inline retryable failure,
  no logging), preview dialog (title, message count, attachment-metadata-only and
  local-only notes), and byte-buffer zeroing on cancel/complete. No new
  permissions, `FileProvider` or network path; no export file is written to app
  storage.
- Tests: `EncryptedChatExportTest` (11 JVM tests: validation, round-trip
  sanitization/fresh ids/`cloudSafe=false`/200-message cap, wrong passphrase,
  tampered ciphertext/IV/salt/header, unsupported version/malformed files,
  invalid payload, blank passphrase, filename slug/UTC date, structured parser,
  unique ciphertexts) → **219 JVM tests**; `EncryptedChatExportInstrumentedTest`
  (3: encrypted import round-trip with existing-thread preservation, fresh ids,
  unlinked attachment metadata, no plaintext/passphrase markers in isolated
  storage; wrong/tampered/blank passphrase leaving history untouched; 40-thread
  limit refusal without eviction) → **46 instrumented tests across 8 classes**.
  Offline `assembleDebug`, `assembleDebugAndroidTest`, `testDebugUnitTest` (219)
  and `lintDebug` (0 errors, 6 existing warnings) pass.
- Device UI check on the RMX5250 (Android 16): the encrypted export dialog showed
  both modes, passphrase/confirm fields, visibility toggle, no-recovery warning
  and **Encrypt & save**; **Import encrypted conversation** opened Android’s
  document picker and canceled cleanly. Dialogs/picker were canceled without
  changing saved chats; logcat marker scan found no test passphrase/plaintext.
  Test APK uninstalled; original app data preserved (cloud on, Gemini direct key,
  chats/activity), wake word off, Accessibility off, mic/camera granted. A full
  Save-to/import file round-trip through the device picker was not exercised on
  device (covered by instrumented tests). Relay server-side testing remains
  deferred.

## 2026-12-26 — Relay bearer auth, limits and Android encrypted relay token

- **Relay server (`relay/server.mjs`):** exported `loadConfig`, `createRelay`
  and `startRelay`. Fail-closed startup requires `RELAY_AUTH_TOKEN` (32–512
  visible ASCII, no whitespace, placeholder rejected); `RELAY_HOST` defaults to
  `127.0.0.1`; `RELAY_TRUST_PROXY=1` opts into the last `X-Forwarded-For` entry
  (ignored by default); `PORT`/rate/limit env vars are integer-validated with
  error messages that name the setting, never its value; an untouched
  `GEMINI_API_KEY` placeholder runs in mock mode. `/v1/chat` and `/v1/live`
  require `Authorization: Bearer` compared in constant time over SHA-256
  digests (`401` + `WWW-Authenticate: Bearer`; query/`X-API-Key` rejected);
  `/health` stays unauthenticated and returns
  `{ok, service, model, mock, liveUpstream, authRequired}`. Bounded in-memory
  rate limiter keyed by a truncated SHA-256 hash of the client address (default
  30 requests/60 s, bad-auth attempts counted, `429` + `Retry-After`); chat
  concurrency 16 global/2 per client (`503`/`429` + `Retry-After`); Live 16
  global/2 per client; 6 MiB body cap (Content-Length and chunked), 30 s body
  timeout, `application/json` required (`415`), 24 messages/8,000 chars/image
  validation, 75 s upstream timeout and 180 s stream cap, upstream abort on
  client close, generic errors only, mock/real non-stream and SSE with
  `inline_data` image forwarding and reasoning separation. Logs contain only
  aggregate `[relay] route=… status=… durationMs=…` and rejection-reason lines;
  prompts, replies, images, tokens, API keys, Authorization headers and full
  client IPs are never logged.
- **Android client:** `PrivacySettings.relayAuthToken: Secret` (encrypted by the
  existing AES-256-GCM settings envelope); `RelayAuthTokenPolicy` mirrors the
  server's 32–512 visible-ASCII rule and redacts in `toString`;
  `resolveCloudTarget` returns null and `cloudTargetProblem`/routing blocks
  with Settings copy when the token is missing/invalid; `RelayCloudGateway`
  validates before any request and sends the token only as `Authorization:
  Bearer`, never in body/URL/log, mapping 401/403 to update-token copy and
  429/503 to rate-limited/busy copy without echoing bodies. Settings adds a
  masked relay access token field with visibility toggle and Save/Clear; the
  token is cleared on provider switch, relay clear and disabling insecure HTTP
  when an `http://` relay was saved. Settings technical status, Privacy Hub and
  the first-cloud destination note name the encrypted relay token.
- **Deploy/docs:** `relay/.env.example`, `relay/README.md`, `README.md`,
  `docs/TECHNICAL_SPEC.md`, `docs/PRIVACY_POLICY_OUTLINE.md` updated;
  `relay/deploy/Caddyfile`, `relay/deploy/nginx.conf` and
  `relay/deploy/lucent-relay.service` add TLS/HSTS/no-buffering proxy and
  hardened systemd examples. Untracked `relay/.env` was created mode 0600 with
  a generated `RELAY_AUTH_TOKEN` (never printed) and a placeholder
  `GEMINI_API_KEY`; the user later added a real key to that local file only
  (never printed or committed).
- **Tests:** new `relay/test/relay.test.mjs` with `npm test` (`node --test`) —
  **17 Node tests** pass against a fake local Gemini upstream and a real `ws`
  client (config fail-closed, health, auth rejections, validation/body/image
  limits, rate limiting/proxy trust, global/per-client concurrency, mock + real
  non-stream/SSE, `inline_data` and reasoning separation, generic upstream
  errors/timeouts/aborts, Live auth/caps/discard, CLI startup, log-leak checks).
  New `RelayGatewayTest` (7 MockWebServer tests) plus relay-token additions in
  `CloudProvidersTest`/`InferenceRouterTest` bring JVM tests to **231**. New
  `DataLifecycleInstrumentedTest.relayTokenIsEncryptedAtRestAndSurvivesReload`
  brings instrumented tests to **47 across 8 classes**, all passed on the
  RMX5250 (Android 16) via explicit per-class `am instrument` with wake word
  off. Offline `assembleDebug`, `assembleDebugAndroidTest`, `testDebugUnitTest`
  (231) and `lintDebug` (0 errors, 6 existing warnings) pass. Test APK
  uninstalled; original app data preserved (cloud on, Gemini direct key,
  chats/activity), Accessibility off, wake word off, mic/camera granted.
- **Live relay verification (later on 2026-12-26):** after the user pasted a
  real `GEMINI_API_KEY` into untracked `relay/.env`, `npm run start:env` bound
  `127.0.0.1:8787` and `/health` returned `mock:false`/`authRequired:true`.
  Host-side checks passed: no auth → `401`; real Gemini non-stream → `200`
  (`mock:false`, model `gemini-3.5-flash-lite`, answered `relay-ok`); real SSE
  → `200 text/event-stream` (3 frames, 2 text deltas, final `done:true`); real
  `inline_data` image request with a neutral in-memory 32×32 blue PNG → `200`
  answered “Blue”. Relay log lines were aggregate-only and contained no token,
  API key, prompt marker, image data, Authorization header, upstream URL or
  client IP. On the RMX5250 (Android 16), with `adb reverse tcp:8787 tcp:8787`,
  allow-insecure-HTTP on for loopback, origin `http://127.0.0.1:8787` and the
  token saved through the masked **Relay access token** field, **Save relay**
  confirmed “A relay token is saved…” and a Chat turn returned a real Gemini
  reply badged “Cloud via relay” (`gemini-3.5-flash-lite`). Scans of the relay
  log, `logcat -d` and raw `privacy-settings.enc` found no token,
  `Authorization` or `Bearer` bytes. Device files were then restored
  byte-for-byte from the pre-test tar backup (sha256 of `activity.enc`,
  `chats.enc` and `privacy-settings.enc` matched; relaunch showed Google Gemini
  direct with saved key and cloud on), `adb reverse --remove-all`, relay
  stopped and temp files deleted. Not yet verified: on-device vision through
  the relay, a device UI wrong/missing-token pass, and TLS/HSTS/SSE on a real
  public hostname.

## 2026-12-27 — Dedicated LAN relay test VM with Caddy internal TLS

- **Server VM setup:** a separate Debian 13 (trixie) minimal VirtualBox guest
  (2 vCPU, ~2 GiB RAM, 20 GB disk) is the Lucent relay test server. `lucent`
  has passwordless sudo; the agent SSH public key is installed in
  `~/.ssh/authorized_keys` and the private key remains only at
  `~/.ssh/lucent_relay_ed25519` in the workspace host (never printed or
  committed). `/etc/ssh/sshd_config.d/99-lucent-hardening.conf` disables
  password, keyboard-interactive, root and X11 logins; `sshd -t` passed and
  `ssh` reloaded. `ufw` defaults to deny incoming / allow outgoing and allows
  TCP 22/80/443 only from the LAN `/24`.
- **Relay install:** APT installed Node 20.19.2, Caddy 2.6.2, OpenSSL, curl and
  ufw (`npm` is absent; the `ws` module is copied with the runtime). A
  `lucent-relay` system user owns the runtime group; the runtime files
  (`server.mjs`, `package*.json`, `node_modules`, README, deploy) were copied
  to `/opt/lucent-relay` as `root:lucent-relay` (dirs 750/files 640), excluding
  `.env`, tests and secrets. `relay/deploy/lucent-relay.service` was installed
  and enabled/running, listening only on `127.0.0.1:8787`. A root-only 0600
  `/etc/lucent-relay.env` holds `PORT=8787`, `RELAY_HOST=127.0.0.1`,
  `RELAY_TRUST_PROXY=1`, `GEMINI_MODEL=gemini-3.5-flash-lite`, a fresh
  server-side 64-hex `RELAY_AUTH_TOKEN` generated via `crypto.randomBytes(32)`,
  and the user's `GEMINI_API_KEY` transferred over SSH stdin from local
  untracked `relay/.env` (neither secret printed; remote temp file removed).
- **Caddy LAN TLS:** `/etc/caddy/Caddyfile` serves `https://<LAN-IP>` with
  `tls internal` (Caddy local CA, LAN-test only), one-year HSTS with
  `includeSubDomains`, `-Server`, a 6 MB request-body cap,
  `reverse_proxy 127.0.0.1:8787` with `flush_interval -1`, and no access-log
  directive. HTTP port 80 returns 308 to HTTPS; Caddy admin stays on
  `127.0.0.1:2019`; external 8787 and 2019 were blocked/filtered.
- **Verification from this workspace** (trusting a temporary copy of the Caddy
  root CA that was deleted after): `/health` returned HTTP/2 200 with HSTS and
  `mock:false`/`authRequired:true`; missing and wrong bearer tokens returned
  401 with a Bearer challenge; real Gemini non-stream returned 200
  (`gemini-3.5-flash-lite`, `mock:false`); real SSE returned 200
  `text/event-stream` with text deltas and final `done`/`mock:false`; a neutral
  in-memory 32×32 blue PNG `inline_data` request returned 200 and answered
  “Blue”. TLS 1.2 and TLS 1.3 were accepted and TLS 1.1 rejected. Relay
  journal entries were aggregate-only; Caddy journal had zero access-log lines;
  scans found no token, API key, prompt marker, Authorization/Bearer text,
  upstream URL or client IP. No Android source changed, so the prior
  build/test/device results remain current.
- **Phone HTTPS relay chat (later on 2026-12-27):** the user installed Caddy's
  local root CA on the RMX5250 and saved the LAN relay origin
  (`https://<LAN-IP>`) plus encrypted access token in Lucent. The first live
  Chat failed with “Could not reach cloud relay” before reaching Caddy because
  targetSdk 35 ignores user-installed CAs without a network security config.
  Added `app/src/debug/AndroidManifest.xml` (`android:networkSecurityConfig`)
  and `app/src/debug/res/xml/network_security_config.xml` trusting `system` and
  `user` CAs with `cleartextTrafficPermitted="true"` (matching existing policy)
  and `tools:ignore` for the intentional debug-only
  `AcceptsUserCertificates`/`InsecureBaseConfiguration` lint warnings. Release
  builds keep the platform default; `processReleaseMainManifest` confirmed the
  merged release manifest has no `networkSecurityConfig` (system CAs only).
  Offline `assembleDebug`, `assembleDebugAndroidTest`, `testDebugUnitTest`
  (231 tests) and `lintDebug` (0 errors, 6 existing warnings) passed. The 47
  instrumented tests last passed before this debug-manifest-only change and
  were not re-run. Installed the debug APK with `adb install -r`, launched, and
  sent a Chat turn over HTTPS: reply `relay-ok` badged “Cloud via relay”
  (`gemini-3.5-flash-lite`), relay journal aggregate-only (`route=chat status=200
  durationMs=...`). App logcat, `privacy-settings.enc`, relay journal and Caddy
  journal scans found no token, Gemini key, prompt marker,
  Authorization/Bearer text; the only `googleapis` matches were unrelated
  ColorOS system-logcat telemetry lines, and Caddy had zero access-log lines
  (its startup journal includes the configured listen address).
  Device files were restored byte-for-byte from the pre-test tar backup
  (`activity.enc`, `chats.enc`, `privacy-settings.enc` sha256 match), debug APK
  remains installed, temporary files were deleted and logcat cleared.
- **Remaining:** publicly trusted TLS on a real hostname (release builds trust
  system CAs only), approved on-device vision through the relay, and device UI
  wrong/missing-token copy. The server token stays only in the server env file
  and must never be printed or committed.
