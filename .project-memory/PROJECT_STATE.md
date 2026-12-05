# Project State

Last updated: 2026-12-05

## One-line status

Lucent is a privacy-first Android assistant alpha with encrypted local chat,
local screen context, extractive on-device summaries/quizzes, a consent-gated
cloud relay path, a mock Live voice transport, and a complete Compose UI shell.
The debug app builds, the JVM tests pass, the relay runs, and the app has been
smoke-tested on a physical Android 16 device. Production Gemini Live, Gemini
Nano, cloud vision, AISeal, app integrations and screen actions are not
implemented.

## Build and test verification

Verified on 2026-12-05 in this workspace with a temporary JDK 17 / Android SDK 35
toolchain and the checked-in Gradle 8.10.2 wrapper:

- `./gradlew assembleDebug` — **passed**; debug APK ~58 MB at
  `app/build/outputs/apk/debug/app-debug.apk`.
- `./gradlew testDebugUnitTest` — **passed**, 20 tests:
  8 router, 4 local-engine, 5 relay-URL-policy, 3 retention-cutoff.
- `./gradlew lintDebug` — **passed** on 2026-12-05 with 0 errors and 27 warnings
  (see `ENVIRONMENT.md`). Re-run after UI changes.
- **Device UI — verified** on 2026-12-05 on a physical Android 16 (SDK 36),
  arm64-v8a device over ADB Wi-Fi. Install and cold launch succeeded; onboarding,
  a local chat reply, Privacy Hub and Settings were exercised with no crash.
- **Relay runtime — verified** on 2026-12-05 with Node 26.14.0: health, mock chat,
  invalid-request handling and Live WebSocket start/stop passed, and prompt
  content did not appear in logs. This was an independent relay test, not an
  app-to-relay end-to-end test.
- **Not verified:** consent once/session/always flows, deletion cascade, screen
  capture while a third-party app is foreground, Live audio, cloud chat from the
  Android client, accessibility service behavior, and relay authentication/TLS.

Re-run all three commands after any change. Do not claim device behavior from a
green JVM build.

## Implemented and verified (source + build)

- Root Gradle project, version catalog, checked-in Gradle wrapper, manifest,
  resources, backup rules, accessibility config, icons, debug cleartext override.
- Domain models, encrypted JSON stores (AES-256-GCM + Android Keystore +
  AtomicFile), chat/settings/activity repositories, encrypted attachments,
  retention worker, `AppContainer`, `LucentApp`, `MainActivity` with `FLAG_SECURE`.
- Consent ledger/manager with once/session/always scopes and persisted
  always-grants; relay URL policy (HTTPS, debug loopback exception) now pure
  `java.net.URI` and covered by tests.
- Sensitivity classifier, pure inference router, extractive on-device engine,
  Gemini Nano adapter seam (honestly unavailable), relay cloud gateway,
  orchestrator, safety-gated action proposals.
- Accessibility screen provider/service with password redaction and strict
  node/byte/depth bounds; local-only snapshot handling.
- Live foreground service streaming PCM16 to a relay WebSocket, in-memory
  transcript bus, STOP, persistent notification, and API 29/30+ handling.
- Chat ViewModel: threads, encryption, screen questions, cloud consent,
  action confirmation, cancellation, attachments, data-deletion refresh.
- Compose UI: chat with rich cards/image attachments/history sheet, onboarding,
  Live, Privacy Hub, Settings, shared components and privacy dialogs.
- Self-hosted Node relay: `/health`, `/v1/chat` with optional Gemini upstream,
  `/v1/live` mock, no prompt logging, body limits. **Executed and smoke-tested**
  on 2026-12-05 in mock mode; no auth/TLS/rate limiting yet.
- Retention cutoff now uses a tested UTC calendar-month helper. This fixes a real
  device startup crash caused by `Instant.minus(..., MONTHS)`.
- Technical specification with Mermaid diagrams, permissions table, protocol,
  threat model, acceptance criteria; privacy-policy outline; project memory and
  validator.

## Device smoke test (2026-12-05)

Physical Android 16, arm64-v8a, 720×1570 @ 320 dpi, ADB over Wi-Fi:

- Debug APK installed and cold-launched via the correct component.
- First-run onboarding rendered and completed.
- Local chat produced a labeled local-only reply.
- Privacy Hub and Settings screens opened and rendered.
- No crash buffer entries after the retention fix.
- The package is installed for user 0; a work profile and MultiApp user exist on
  the device but do not affect the test.

## Partial / scaffolded

- **Live voice:** app transport exists, relay discards audio; no upstream Gemini
  Live, no 45+ language translation, and no device audio test yet.
- **Gemini Nano:** seam exists; `isAvailable()` false; AICore presence only.
- **Images:** encrypted selection/capture and display; no vision understanding.
- **Screen context:** local snapshot engine works, but the chat invocation reads
  the active window (Lucent itself), so a production trigger that captures while
  another app is foreground is still needed.
- **Cloud:** HTTP relay path exists and the relay runs, but the Android client has
  not completed an end-to-end cloud request; no OAuth, user auth or production
  hardening.
- **Integrations/actions:** proposal UI and confirmation gate; execution is
  deliberately refused because no connector exists.
- **AISeal:** documented integration point only.

## Blocked

- **Emulator:** no `/dev/kvm`/VMX/SVM; TCG runs ANR and segfault. Use the
  physical device or a KVM-capable host.
- **Real Nano / Live / cloud vision:** external SDK and upstream work, plus a
  privacy review, are required.
- **Third-party screen capture trigger:** needs explicit user-action design.
- **Production relay:** auth, rate limiting and TLS termination are not built.

## Next move

1. Make screen context invocation usable from another app (accessibility
   shortcut or notification action) without background capture.
2. Add instrumented tests for consent scopes, encryption, retention and deletion;
   verify consent once/session/always and revoke-in-Settings fail-closed behavior.
3. Exercise cloud chat end-to-end from the device against the relay, then test
   Live audio on Android 13+ including notification denial and STOP.
4. Harden the relay with authentication, rate limiting and a TLS deployment
   example.
5. Decide whether to implement a reviewed Live upstream bridge; do not enable it
   silently.
6. Pin a Gemini Nano preview SDK only when terms and device support are verified.

## Defaults

- Cloud off, history on, auto-delete 3 months, training off, no telemetry.
- Sensitive cloud requests ask every time; screen/images never use cloud.
- Relay keys server-side only; release requires HTTPS (debug loopback exception).
