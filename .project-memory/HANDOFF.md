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

- **Build and device pass verified on 2026-12-12:** `assembleDebug`, 104 unit
  tests and `lintDebug` (0 errors, 42 warnings) passed with the checked-in wrapper. A physical
  Android 16 device exercised onboarding, local chat/summary/quiz, relay mock +
  consent, consent scopes, history persistence, activity/deletion, hands-free
  voice conversation, screen own-package exclusion, a real direct Gemini request
  with an encrypted key,
  streaming replies with provider reasoning, Stop mid-stream, the Gemini model
  dropdown, Markdown-rendered replies, Android default STT/TTS, per-message
  Copy/Edit/Speak, and the Digital Assistant
  (role/in-app/notification/tile invocation, streamed assistant turns, app
  ambiguity, reminders, alarm, timer, private notification actions, permission
  denial and a Doze-delayed reminder). The 2026-12-11 pass added the frosted
  PEEK/HALF/FULL sheet, over-app overlay over Settings (typing + Gemini reply,
  chips, mic scope, Live, photo picker, screen context), the Settings toggle and
  the in-app fallback. The 2026-12-12 pass added the floating Live surface,
  waveform states, mute and text mode, tap barge-in, CameraX preview/flip, local
  screen sharing and the ended state. Re-run after changes; do not generalize
  this into OpenRouter/OpenAI/Anthropic or other OEMs.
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
  Gemini (`gemini-3.5-flash-lite`) is device-verified with a real key, including
  SSE streaming and thought display; OpenRouter, OpenAI and Anthropic are covered
  by request/stream/parse tests, not real accounts. Built-in providers use a
  curated dropdown; custom endpoints keep manual model entry. OpenAI
  GPT-5/6/o-series use reasoning fields, Anthropic omits sampling parameters.
  Direct keys are encrypted on-device and cleared on provider switch. Reasoning is
  display-only and must never be added to future cloud context. Never log or
  URL-encode a key.
- **Markdown is local-only:** `MarkdownText` renders a bounded subset and never
  loads remote images; only HTTPS links are clickable. Do not replace it with a
  WebView or an image-loading library without a privacy review.
- **Nano is unavailable:** do not flip `isAvailable()` without a pinned, tested
  SDK and a device-support check.
- **Image data has no cloud path:** photo-picker persistence is verified; do not
  add vision upload without a privacy review, disclosure, and tests. Camera capture
  return is still unverified.
- **Consent:** once/session/always scopes and notification denial were exercised;
  microphone/camera denial and revoke-in-Android-Settings fail-closed still need a
  test. A malformed reminder-like command was once observed reaching cloud without
  a visible consent dialog; reproduce and audit the fallback path before treating
  assistant fallthrough as consent-safe.
- **Third-party integrations are not connected:** the assistant executes a reviewed
  local command set, but Gmail/Calendar/Photos actions have no connector.
- **Relay is not production-ready:** no auth, rate limiting or TLS termination.
- **No secrets in repo/memory.** If you find one, remove it from history and
  rotate it.

## Safe next changes

1. Verify password redaction and bounds on a real third-party screen, exercise
   the overlay over a non-Settings app, and test keyguard behavior if a temporary
   secure credential is permitted. Add a small `uiautomator` overlay smoke script
   because the window cannot be screenshotted.
2. Add instrumented tests for consent/encryption/retention/deletion and verify
   microphone/camera denial plus Settings revocation fail-closed.
3. Run the trust/coverage sprint: real-key OpenRouter/OpenAI/Anthropic tests,
   model dropdowns, GPT reasoning and Claude sampling compatibility, saved-key
   clearing on provider switch, then the assistant fallback-consent audit.
4. Complete camera capture/return and add voice regression tests for background
   pause/resume, microphone revocation, and TTS failure.
5. Add relay auth and a deployment example; only then test a real relay upstream.
6. Verify the Quick Settings tile above a secure keyguard if the user permits a
   temporary lock credential; otherwise keep the limitation documented.
7. Keep privacy invariants intact when changing routing or storage.

## Verification etiquette

- Report exact commands and results.
- Distinguish "compiled", "unit tests passed", "lint clean", "device-tested",
  "designed only".
- Never claim feature parity with Gemini, 45+ language Live, cloud vision, Nano,
  AISeal or integrations unless the code and a device prove it.
- Update `CHANGELOG.md` (append), `PROJECT_STATE.md`, and `FEATURES.md` when
  behavior changes.
