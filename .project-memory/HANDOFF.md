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
   the alpha and runtime verification. Keep privacy-sensitive changes reviewable.

## Where things live

- Chat state/UI: `ui/chat/ChatViewModel.kt`, `ui/chat/ChatScreen.kt`.
- Privacy UI: `ui/privacy/PrivacyHubScreen.kt`.
- Consent: `core/privacy/Consent.kt`.
- Routing: `core/inference/InferenceRouter.kt` (pure, tested).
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

- **Build and limited device test verified on 2026-12-05:** `assembleDebug`,
  20 unit tests and `lintDebug` passed with the checked-in wrapper. A physical
  Android 16 device installed and ran the app through onboarding, local chat,
  Privacy Hub and Settings. Re-run after changes; do not generalize the smoke
  test into full feature verification.
- **Retention uses calendar months:** `Instant.minus(..., ChronoUnit.MONTHS)`
  crashes on Android with `UnsupportedTemporalTypeException`. Keep using
  `retentionCutoffMillis` and `RetentionCutoffTest`.
- **Screen context trigger gap:** invoking from the chat means Lucent's own UI is
  foreground; the service excludes its own package, so the target app is not read.
  Fix the trigger, not the redaction/bounds.
- **Live is mock-only:** audio is discarded by the relay. Do not describe it as a
  working Gemini Live conversation. No device audio test has been run.
- **Cloud path:** the relay runs in mock mode, but the Android client has not
  completed an end-to-end request. Do not claim cloud chat is device-verified.
- **Nano is unavailable:** do not flip `isAvailable()` without a pinned, tested
  SDK and a device-support check.
- **Image data has no cloud path:** do not add vision upload without a privacy
  review, disclosure, and tests.
- **Integrations are not connected:** confirmations do not execute actions.
- **Relay is not production-ready:** no auth, rate limiting or TLS termination.
- **No secrets in repo/memory.** If you find one, remove it from history and
  rotate it.

## Safe next changes

1. Add a screen-context trigger that captures only on explicit user action while
   another app is foreground (e.g., notification action or accessibility
   shortcut), with tests.
2. Add instrumented tests for consent/encryption/retention/deletion and verify
   once/session/always plus Settings revocation on the physical device.
3. Exercise cloud chat end-to-end from the device against the relay, then verify
   Live audio on Android 13+/16 including notification denial and STOP.
4. Add relay auth and a deployment example.
5. Keep privacy invariants intact when changing routing or storage.

## Verification etiquette

- Report exact commands and results.
- Distinguish "compiled", "unit tests passed", "lint clean", "device-tested",
  "designed only".
- Never claim feature parity with Gemini, 45+ language Live, cloud vision, Nano,
  AISeal or integrations unless the code and a device prove it.
- Update `CHANGELOG.md` (append), `PROJECT_STATE.md`, and `FEATURES.md` when
  behavior changes.
