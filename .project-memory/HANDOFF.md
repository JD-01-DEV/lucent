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
  `AssistantActionExecutor.kt`, `Reminders.kt`, `AssistantInvocation.kt`,
  `ui/assistant/AssistantScreen.kt`, `AssistantViewModel.kt`.
- Assistant role/invocation wiring: `MainActivity.kt`, `ui/LucentRoot.kt`,
  `ui/settings/SettingsScreen.kt`, `AndroidManifest.xml`.
- Markdown rendering: `ui/components/MarkdownParser.kt`, `MarkdownText.kt`.
- Privacy UI: `ui/privacy/PrivacyHubScreen.kt`.
- Consent: `core/privacy/Consent.kt`.
- Routing: `core/inference/InferenceRouter.kt` (pure, tested).
- Provider specs/URL policy: `core/inference/CloudProviders.kt`.
- Cloud transport: `core/inference/CloudGateway.kt` (relay + direct providers).
- Provider/key UI: `ui/settings/CloudProviderCard.kt`.
- Engine coordination: `core/inference/AssistantOrchestrator.kt`.
- Local engine: `core/inference/OnDeviceEngine.kt`.
- Nano seam: `GeminiNanoEngine` in the same file.
- Screen: `service/ScreenContextService.kt`, `core/screen/ScreenContext.kt`.
- Live: `service/LiveSessionService.kt`, `core/live/LiveSessionBus.kt`.
- Storage: `core/crypto/EncryptedStores.kt`, `core/data/Repositories.kt`.
- Relay: `relay/server.mjs`, `relay/README.md`.
- Spec: `docs/TECHNICAL_SPEC.md`; policy outline:
  `docs/PRIVACY_POLICY_OUTLINE.md`.

## Current risks / must-know

- **Build and device pass verified on 2026-12-07:** `assembleDebug`, 70 unit
  tests and `lintDebug` passed with the checked-in wrapper. A physical Android 16
  device exercised onboarding, local chat/summary/quiz, relay mock + consent,
  consent scopes, history persistence, activity/deletion, Live start/stop, screen
  own-package exclusion, a real direct Gemini request with an encrypted key, the
  Gemini model dropdown, Markdown-rendered replies, and the Digital Assistant
  (role/in-app/notification invocation, app launch, reminders, alarm, timer).
  Re-run after changes; do not generalize this into OpenAI/Anthropic or
  third-party capture verification.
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
  `QUERY_ALL_PACKAGES`). Reminders/alarms/timers/navigation/dialer require
  confirmation; alarms and timers use `EXTRA_SKIP_UI=true` only after Lucent's own
  confirmation. Reminders are encrypted and use WorkManager, so Doze can delay
  them. Power-button hold is OEM-controlled; the corner swipe works only while
  Lucent holds `ROLE_ASSISTANT`. Do not add click injection or broad package
  visibility without review.
- **Screen context trigger gap:** invoking from the chat means Lucent's own UI is
  foreground; the service excludes its own package, so the target app is not read.
  Fix the trigger, not the redaction/bounds.
- **Live is mock-only:** audio is discarded by the relay. Start/STOP and the FGS
  notification are device-verified; upstream Gemini Live and audio quality are not.
- **Cloud path:** relay requests are still mock-only without a server key. Direct
  Gemini (`gemini-3.5-flash-lite`) is device-verified with a real key; OpenRouter,
  OpenAI and Anthropic are covered by request/parse tests, not real accounts.
  Built-in providers use a curated dropdown; custom endpoints keep manual model
  entry. OpenAI GPT-5/6/o-series use reasoning fields, Anthropic omits sampling
  parameters. Direct keys are encrypted on-device and cleared on provider switch.
  Never log or URL-encode a key.
- **Markdown is local-only:** `MarkdownText` renders a bounded subset and never
  loads remote images; only HTTPS links are clickable. Do not replace it with a
  WebView or an image-loading library without a privacy review.
- **Nano is unavailable:** do not flip `isAvailable()` without a pinned, tested
  SDK and a device-support check.
- **Image data has no cloud path:** photo-picker persistence is verified; do not
  add vision upload without a privacy review, disclosure, and tests. Camera capture
  return is still unverified.
- **Consent:** once/session/always scopes were exercised, but
  revoke-in-Android-Settings fail-closed and notification denial are not yet tested.
- **Third-party integrations are not connected:** the assistant executes a reviewed
  local command set, but Gmail/Calendar/Photos actions have no connector.
- **Relay is not production-ready:** no auth, rate limiting or TLS termination.
- **No secrets in repo/memory.** If you find one, remove it from history and
  rotate it.

## Safe next changes

1. Add a screen-context trigger that captures only on explicit user action while
   another app is foreground (e.g., notification action or accessibility
   shortcut), then verify password redaction and bounds on a real third-party screen.
2. Add instrumented tests for consent/encryption/retention/deletion and verify
   Android-permission/notification denial plus Settings revocation fail-closed.
3. Test the Digital Assistant with notification permission denied and with
   reminders delayed under Doze; move the assistant role between apps and document
   OEM power-button behavior instead of overriding it.
4. Complete camera capture/return and independently validate Live audio framing;
   verify Live on Android 13+/16 with notification permission denied.
5. Add relay auth and a deployment example; only then test a real relay upstream.
6. Exercise OpenRouter/OpenAI/Anthropic direct modes with real keys, including
   their model dropdowns and payload compatibility, and add instrumented tests for
   the key-encryption and provider-switch paths.
7. Keep privacy invariants intact when changing routing or storage.

## Verification etiquette

- Report exact commands and results.
- Distinguish "compiled", "unit tests passed", "lint clean", "device-tested",
  "designed only".
- Never claim feature parity with Gemini, 45+ language Live, cloud vision, Nano,
  AISeal or integrations unless the code and a device prove it.
- Update `CHANGELOG.md` (append), `PROJECT_STATE.md`, and `FEATURES.md` when
  behavior changes.
