# Handoff

## First 30 minutes

1. Read the six-file onboarding set (see `README.md`).
2. Confirm the verified date in `PROJECT_STATE.md`; re-run the build commands if
   the code changed.
3. Run the memory validator:
   `python3 scripts/check_project_memory.py`.
4. Inspect `LucentApp.kt` (`AppContainer`), `AssistantOrchestrator.kt` and
   `InferenceRouter.kt` before touching routing or cloud behavior.
5. Check `git status`; the repository is initialized on `main` with commits for
   the alpha and runtime verification, and the public origin is
   `https://github.com/JD-01-DEV/lucent`. Keep privacy-sensitive changes reviewable.

## Where things live

- Chat state/UI: `ui/chat/ChatViewModel.kt`, `ui/chat/ChatScreen.kt`.
- Digital Assistant: `core/assistant/AssistantCommandParser.kt`,
  `AssistantActionExecutor.kt`, `AppMatcher.kt`, `Reminders.kt`,
  `AssistantInvocation.kt`, `ui/assistant/AssistantScreen.kt`,
  `AssistantViewModel.kt`.
- Assistant role/invocation wiring: `MainActivity.kt`, `ui/LucentRoot.kt`,
  `ui/settings/SettingsScreen.kt`, `service/AssistantTileService.kt`,
  `AndroidManifest.xml`.
- Assistant sheet: `ui/assistant/AssistantSheet.kt` (host, stops, aura, header,
  chips, composer), `ui/assistant/AssistantScreen.kt` (state, chips, voice loops,
  dialogs and overlay inline cards), `AssistantOverlayHost.kt`.
- Over-app host: `service/AssistantOverlayService.kt` (special-use FGS +
  `TYPE_APPLICATION_OVERLAY` ComposeView, back dispatcher, notification),
  `service/AssistantBridgeActivity.kt` (picker/permission/deep-link results),
  `ui/theme/Theme.kt` (`LucentAssistantTheme`).
- Markdown rendering: `ui/components/MarkdownParser.kt`, `MarkdownText.kt`.
- Wake word: `core/wake/WakeWord.kt` (spec + pure `WakeWordPolicy`),
  `core/wake/WakeWordRuntime.kt` (status/visibility/acks),
  `core/wake/SherpaWakeWordDetector.kt` (sherpa-onnx `KeywordSpotter` wrapper),
  `service/WakeWordService.kt` (microphone FGS loop/notifications),
  `assets/wake/` (bundled model/tokens/keywords), `app/libs/` (slim arm64-v8a
  sherpa-onnx AAR), `THIRD_PARTY_NOTICES.md`. Assistant wake plumbing:
  `core/assistant/AssistantInvocation.kt`, `MainActivity.kt`, `ui/LucentRoot.kt`,
  `service/AssistantOverlayService.kt`, `ui/assistant/AssistantScreen.kt`,
  `ui/components/VoiceRecognizer.kt` (`onDeviceOnly`).
- Speech: `ui/components/VoiceInputDialog.kt` (system STT),
  `SpeechPlayback.kt` (system TTS), `SpeechText.kt` (Markdown flattening and
  chunking), `MessageActions.kt` (Copy/Edit/Speak).
- Privacy UI: `ui/privacy/PrivacyHubScreen.kt`.
- Consent: `core/privacy/Consent.kt`.
- Privacy tests: `app/src/androidTest/` (isolated cache roots and Keystore
  aliases) and `app/src/test/.../ConsentLedgerTest.kt`. Run the instrumented
  suite with `am instrument` (see README); never `connectedDebugAndroidTest`,
  which uninstalls the app and wipes local data.
- CI: `.github/workflows/android-ci.yml` runs JVM tests, lint and debug assemble.
- Routing: `core/inference/InferenceRouter.kt` (pure, tested).
- Provider specs/URL policy: `core/inference/CloudProviders.kt`.
- Cloud transport: `core/inference/CloudGateway.kt` (relay + direct providers).
- Provider/key UI: `ui/settings/CloudProviderCard.kt`.
- Local models: `core/inference/OllamaAdmin.kt` (unload + `/api/tags` listing)
  and `core/inference/WebSearch.kt` (keyless Wikipedia/Google News search and
  relevance filter).
- Mock provider: `tools/mock_provider.py` (OpenAI/Anthropic SSE scenarios; use
  with `adb reverse tcp:8099 tcp:8099`).
- Engine coordination: `core/inference/AssistantOrchestrator.kt`.
- Local engine: `core/inference/OnDeviceEngine.kt`.
- Nano seam: `GeminiNanoEngine` in the same file.
- Screen: `service/ScreenContextService.kt`, `core/screen/ScreenContext.kt`.
- Voice: `ui/live/LiveViewModel.kt`, `ui/live/LiveScreen.kt`,
  `ui/live/LiveSessionSheet.kt`, `ui/live/LiveWaveform.kt`,
  `ui/live/LiveCameraPreview.kt`, `ui/live/LiveVisuals.kt`,
  `ui/live/LiveTheme.kt`, `ui/components/VoiceRecognizer.kt`,
  `ui/components/VoiceReply.kt`, `core/voice/VoiceSessionBus.kt`.
- Storage: `core/crypto/EncryptedStores.kt`, `core/data/Repositories.kt`.
- Relay: `relay/server.mjs`, `relay/README.md`.
- Spec: `docs/TECHNICAL_SPEC.md`; policy outline:
  `docs/PRIVACY_POLICY_OUTLINE.md`.

## Current risks / must-know

- **Wake-word device pass verified on 2026-12-18 (RMX5250, Android 16):**
  `assembleDebug`, `assembleDebugAndroidTest`, 168 JVM tests and `lintDebug`
  (0 errors, 6 warnings) pass, and all 19 instrumented tests pass via
  `am instrument` with wake word off. The physical pass verified Settings
  disclosure/permissions/toggle, the persistent notification, screen-on/off
  “Hey Lucent” detection, locked “Unlock to continue” with no activity,
  recognizer or command capture (cleared on unlock), unlocked overlay
  wake-listen with fail-closed on-device STT notice, pause/resume for another
  app's microphone and open assistant, Privacy Hub microphone revoke turning
  wake word off and stopping the service, and no audio/transcript files. A
  teardown race that made a stopping Lucent `AudioRecord` look like another
  app's recording was fixed by evaluating the gate while the record is still
  active. `WakeWordService` still depends on the bundled arm64-v8a-only
  AAR/model; do not claim other ABIs work. Residual unverified items:
  live-call pause on device (covered by pure policy tests only), successful
  on-device recognition (the test device's recognizer service fails to bind),
  and false-accept rate in real noise. The wake settings flag remains off by
  default after verification; revoking microphone or wiping data turns it off.
- **Previous wake-word pass (2026-12-17) was compiled/JVM-tested only** because
  the device was unreachable (`Connection refused`); superseded by the
  2026-12-18 device pass above.
- **Previous device pass verified on 2026-12-17:** `assembleDebug`, 148 JVM
  tests, 18 instrumented tests (`am instrument`) and `lintDebug` (0 errors,
  6 warnings) passed with the checked-in wrapper on the physical Android 16
  device. The cumulative device pass covers onboarding, local chat/summary/quiz,
  relay mock + consent, consent scopes, history persistence, activity/deletion,
  hands-free voice conversation, screen own-package exclusion, real Gemini and
  OpenRouter direct requests with encrypted keys, streaming replies with
  provider reasoning, Stop mid-stream, Markdown-rendered replies, the model
  dropdown, Android default STT/TTS, per-message Copy/Edit/Speak, the Digital
  Assistant, the frosted PEEK/HALF/FULL sheet, the over-app overlay over Settings,
  the floating Live surface with CameraX preview and local screen sharing, and
  local Ollama models (no key, auto-unload, Reasoning Markdown, local web search
  with sources, installed-model picker). The 2026-12-17 pass added automated
  cloud-consent decline/approve coverage, fail-closed mic/camera revocation and
  camera-prompt denial checks, a clean Live session end on rotation, and prompt
  Stop cancellation for in-flight HTTP/tool rounds. Re-run after changes; do not
  generalize this to other OEMs or claim OpenAI/Anthropic real-key behavior.
- **Retention safety:** both the UTC calendar-month cutoff
  (`retentionCutoffMillis`) and archive hydration before purge are required.
  Without the latter, startup retention rewrites an empty chat archive and loses
  history. `RetentionCutoffTest` and `RetentionOrderTest` cover both.
- **Delete-all semantics:** “Delete all local data” now wipes chats, attachments,
  activity, reminders, encrypted settings, consent and relay configuration, then
  returns to onboarding. It also cancels reminder WorkManager jobs. Keep
  content-only deletion separate in `deleteChats`/`deleteActivity`.
- **Assistant is local and deliberately small:** `AssistantCommandParser` is
  deterministic and covered by 16 tests; unknown phrasing falls through to the
  normal router. App launch uses launcher-visible activities (no
  `QUERY_ALL_PACKAGES`); ambiguous names show a label/package chooser rather than
  guessing. Reminders/alarms/timers/navigation/dialer require confirmation; alarms
  and timers use `EXTRA_SKIP_UI=true` only after Lucent's own confirmation.
  Reminders are encrypted and use WorkManager, so Doze can delay them. The action
  receiver must call `load()` before mutating or a cold-start Done can wipe other
  reminders. Power-button hold is OEM-controlled; the corner swipe works only
  while Lucent holds `ROLE_ASSISTANT`, and the “Ask Lucent” tile is the
  role-independent entry point. Do not add click injection or broad package
  visibility without review.
- **Screen context/overlay:** the service excludes Lucent's own package. In
  over-app mode the capture wrapper hides the overlay for the explicit screen
  query, waits/retries for accessibility, then restores it; do not capture on
  invocation or keep a rolling snapshot. The snapshot stays in memory for one
  reply. The overlay setting is off by default and requires the per-app Display
  over other apps grant; without it, the in-Lucent sheet is the fallback. Keep
  `PendingIntent` BAL opt-in for bridge/picker/settings launches and do not add
  `startActivity` directly from the service. The overlay is `FLAG_SECURE`; verify
  it with `uiautomator`, not screenshots.
- **Voice is turn-based, not Gemini Live:** the app uses Android STT/TTS and does
  not stream audio to the relay. Barge-in is a tap that stops speech; the
  recognizer stays off during TTS to avoid echo. The recognizer may be
  network-backed and TTS may need a downloaded voice; Lucent stores neither.
  Leaving the screen must release both, and voice turns must stay memory-only
  unless history + save-voice are both enabled. The Live camera is preview-only
  (no capture pipeline) and screen sharing is a local Accessibility snapshot;
  neither has a cloud path.
- **Cloud path:** relay requests are still mock-only without a server key. Direct
  Gemini (`gemini-3.5-flash-lite`) and OpenRouter (`openrouter/free`, plus a
  curated free model) are device-verified with real keys, including SSE
  streaming, provider reasoning and model attribution; OpenAI and Anthropic are
  covered by request/stream/parse/MockWebServer tests, not real accounts (no free
  keys). Built-in providers use a curated dropdown; custom endpoints keep manual
  model entry plus an Ollama installed-model picker for local/private origins.
  Ollama works keyless over the explicit insecure-HTTP opt-in, with best-effort
  unload on model switch and an off-by-default local web-search tool (keyless
  Wikipedia/Google News queries leave the device directly; results are labelled
  untrusted and news is relevance-filtered). OpenAI GPT-5/6/o-series use
  reasoning fields, Anthropic omits sampling parameters. Direct keys are
  encrypted on-device and cleared on provider switch. Reasoning is display-only
  and must never be added to future cloud context. Never log or URL-encode a key.
- **Markdown is local-only:** `MarkdownText` renders a bounded subset and never
  loads remote images; only HTTPS links are clickable. Do not replace it with a
  WebView or an image-loading library without a privacy review.
- **Nano is unavailable:** do not flip `isAvailable()` without a pinned, tested
  SDK and a device-support check.
- **Image data has no cloud path:** photo-picker persistence is verified; do not
  add vision upload without a privacy review, disclosure, and tests. Camera capture
  return is still unverified.
- **Consent:** once/session/always scopes, notification denial, revoke-in-Android-
  Settings for microphone/camera and camera-prompt denial were verified on device.
  Cloud-consent decline/approve is automated in `ChatCloudConsentInstrumentedTest`.
  “remember to …”/“don’t forget to …” reminder phrasing stays local after the
  2026-12-09 audit; general non-sensitive prompts still use cloud after the
  one-time disclosure (sensitive-only per-request consent is the intended policy).
- **Third-party integrations are not connected:** the assistant executes a reviewed
  local command set, but Gmail/Calendar/Photos actions have no connector.
- **Relay is not production-ready:** no auth, rate limiting or TLS termination.
- **No secrets in repo/memory.** If you find one, remove it from history and
  rotate it.

## Safe next changes

1. Verify password redaction and bounds on a real third-party screen, exercise
   the overlay over a non-Settings app, and test keyguard behavior if a temporary
   secure credential is permitted. Add a small `uiautomator` overlay smoke script
   because the window cannot be screenshotted. Residual wake-word checks:
   false-accept rate in real noise, live-call pausing on device, and successful
   on-device STT on a device whose recognizer binds.
2. Complete camera capture/return and add voice regression tests for background
   pause/resume, microphone revocation during an active conversation and TTS
   failure.
3. Exercise OpenAI and Anthropic direct modes with real keys when available
   (Gemini and OpenRouter are verified; mock/SSE paths cover the rest).
4. Add relay auth, rate limiting and a TLS deployment example; only then test a
   real relay upstream.
5. Verify the Quick Settings tile above a secure keyguard if the user permits a
   temporary lock credential; otherwise keep the limitation documented.
6. Deferred product/policy work: cloud vision design, localization, AISeal/Nano
   SDKs, legal policy review, and whether every general cloud turn needs
   per-request consent.
7. Keep privacy invariants intact when changing routing or storage.

## Verification etiquette

- Report exact commands and results.
- Distinguish "compiled", "unit tests passed", "lint clean", "device-tested",
  "designed only".
- Never claim feature parity with Gemini, 45+ language Live, cloud vision, Nano,
  AISeal or integrations unless the code and a device prove it.
- Update `CHANGELOG.md` (append), `PROJECT_STATE.md`, and `FEATURES.md` when
  behavior changes.
