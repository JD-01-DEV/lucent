# Project State

Last updated: 2026-12-04

## One-line status

Lucent is a privacy-first Android assistant alpha with encrypted local chat,
local screen context, extractive on-device summaries/quizzes, a consent-gated
cloud relay path, a mock Live voice transport, and a complete Compose UI shell.
The debug app builds and the JVM unit tests and lint pass. Production Gemini
Live, Gemini Nano, cloud vision, AISeal, app integrations and screen actions are
not implemented.

## Build and test verification

Verified on 2026-12-04 in this workspace with a temporary JDK 17 / Android SDK 35
toolchain and the checked-in Gradle 8.10.2 wrapper:

- `./gradlew assembleDebug` — **passed**; debug APK ~58 MB at
  `app/build/outputs/apk/debug/app-debug.apk`.
- `./gradlew testDebugUnitTest` — **passed**, 17 tests:
  8 router, 4 local-engine, 5 relay-URL-policy.
- `./gradlew lintDebug` — **passed** with 0 errors (warnings remain; see
  `ENVIRONMENT.md`).
- **Not verified:** device/emulator UI, runtime permissions, accessibility
  snapshots, Live audio, and the Node relay. No device or Node runtime was
  available.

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
- Self-hosted Node relay scaffold: `/health`, `/v1/chat` with optional Gemini
  upstream, `/v1/live` mock, no prompt logging, body limits. **Source only; not
  executed.**
- Technical specification with Mermaid diagrams, permissions table, protocol,
  threat model, acceptance criteria; privacy-policy outline; project memory and
  validator.

## Partial / scaffolded

- **Live voice:** app transport works, relay discards audio; no upstream Gemini
  Live, no 45+ language translation.
- **Gemini Nano:** seam exists; `isAvailable()` false; AICore presence only.
- **Images:** encrypted selection/capture and display; no vision understanding.
- **Screen context:** local snapshot engine works, but the chat invocation reads
  the active window (Lucent itself), so a production trigger that captures while
  another app is foreground is still needed.
- **Cloud:** HTTP relay path exists; no OAuth, user auth, or production hardening,
  and the relay has not been run here.
- **Integrations/actions:** proposal UI and confirmation gate; execution is
  deliberately refused because no connector exists.
- **AISeal:** documented integration point only.

## Blocked

- Real device/emulator UI testing: no emulator/device in this environment.
- Relay runtime verification: Node/npm are not installed here.
- Gradle wrapper distribution is cached locally; CI still needs network access or
  a mirror.

## Next move

1. Make screen context invocation usable from another app (accessibility
   shortcut or notification action) without background capture.
2. Add instrumented tests for consent scopes, encryption, retention and route
   invariants.
3. Exercise the relay with Node 20+ and verify `/health`, `/v1/chat` mock failure
   modes and `/v1/live` framing.
4. Decide whether to implement a reviewed Live upstream bridge; do not enable it
   silently.
5. Add relay authentication, rate limiting and a deployment manifest.
6. Pin a Gemini Nano preview SDK only when terms and device support are verified.

## Defaults

- Cloud off, history on, auto-delete 3 months, training off, no telemetry.
- Sensitive cloud requests ask every time; screen/images never use cloud.
- Relay keys server-side only; release requires HTTPS (debug loopback exception).
