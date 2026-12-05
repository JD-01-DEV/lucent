# Project State

Last updated: 2026-12-05

## One-line status

Lucent is a privacy-first Android assistant alpha with encrypted local chat,
local screen context, extractive on-device summaries/quizzes, a consent-gated
cloud relay path, and a mock Live voice transport. The debug app builds, 22 JVM
tests pass, lint is clean, and a broad feature pass has run on a physical Android
16 device, including app-to-relay cloud requests in mock mode, consent scopes,
encrypted persistence, deletion and Live start/stop. Real Gemini Live, Gemini
Nano, cloud vision, AISeal, app integrations, screen actions and a third-party
screen-context trigger are not implemented.

## Build and test verification

Verified on 2026-12-05 in this workspace with a temporary JDK 17 / Android SDK 35
toolchain and the checked-in Gradle 8.10.2 wrapper:

- `./gradlew assembleDebug` — **passed**; debug APK ~58 MB at
  `app/build/outputs/apk/debug/app-debug.apk`.
- `./gradlew testDebugUnitTest` — **passed**, 22 tests:
  8 router, 4 local-engine, 5 relay-URL-policy, 3 retention-cutoff,
  2 retention-load-order.
- `./gradlew lintDebug` — **passed** on 2026-12-05 with 0 errors and 27 warnings
  (see `ENVIRONMENT.md`). Re-run after UI changes.
- **Device UI — verified** on 2026-12-05 on a physical Android 16 (SDK 36),
  arm64-v8a device over ADB Wi-Fi. Onboarding, local chat, local summary/quiz,
  cloud disclosure, general and sensitive cloud consent, settings relay
  validation/clear, encrypted photo attachment, history persistence, activity,
  chats/activity/all-data deletion, Live start/stop with a microphone foreground
  notification, and the screen-context own-package exclusion were exercised with
  no crash-buffer entries after the fixes below.
- **Relay runtime — verified** on 2026-12-05 with Node 26.14.0: health, mock chat,
  invalid-request handling and Live WebSocket start/stop passed, and prompt
  content did not appear in logs. **App-to-relay requests now verified** in mock
  mode through the debug loopback relay; no real model was called.
- **Not verified:** real cloud model output (no server key), Live audio quality
  or upstream Gemini Live, notification-permission denial, camera capture/return,
  screen capture while a third-party app is foreground, password-redaction on a
  real third-party screen, relay auth/TLS/rate limiting, real Nano/vision/OAuth/
  AISeal, and release signing.

Re-run all three commands after any change. Do not claim device behavior from a
green JVM build.

## Bugs found and fixed in the device pass

- **Chat data loss on cold start:** `DataLifecycleManager.applyRetentionPolicy`
  called `purgeOlderThan` before the chat/activity archives were hydrated, so
  retention rewrote an empty archive to disk on every launch and by the daily
  worker. Fixed by loading both archives before purging, extracted the ordering
  into `applyRetention`, and added `RetentionOrderTest` (2 tests). Verified on
  device: a chat survives force-stop/relaunch and the final build.
- **Misleading “Delete all local data”:** the action removed chats, activity and
  attachments but left consent choices and the relay URL. It now also wipes the
  encrypted settings store, clears the in-memory consent ledger and returns to
  onboarding. Dialog copy is now specific to chats, activity or all data.
  Verified on device; the file store is preferentially deleted and then recreated
  on first onboarding finish.
- A failed encrypted-store read now logs only the filename and exception class,
  never plaintext, to make future key/envelope mismatches diagnosable.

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
  node/byte/depth bounds; local-only snapshot handling; own-package exclusion.
- Live foreground service streaming PCM16 to a relay WebSocket, in-memory
  transcript bus, STOP, persistent notification, and API 29/30+ handling.
- Chat ViewModel: threads, encryption, screen questions, cloud consent,
  action confirmation, cancellation, attachments, data-deletion refresh.
- Compose UI: chat with rich cards/image attachments/history sheet, onboarding,
  Live, Privacy Hub, Settings, shared components and privacy dialogs.
- Self-hosted Node relay: `/health`, `/v1/chat` with optional Gemini upstream,
  `/v1/live` mock, no prompt logging, body limits. **Executed and smoke-tested**
  on 2026-12-05 in mock mode; no auth/TLS/rate limiting yet.
- Retention cutoff uses a tested UTC calendar-month helper. This fixes a real
  device startup crash caused by `Instant.minus(..., MONTHS)`.
- Technical specification with Mermaid diagrams, permissions table, protocol,
  threat model, acceptance criteria; privacy-policy outline; project memory and
  validator.

## Device feature test (2026-12-05)

Physical Android 16, arm64-v8a, 720×1570 @ 320 dpi, ADB over Wi-Fi:

- Debug APK installed and cold-launched via the correct component; onboarding
  rendered and completed both first-run and after a full local wipe.
- Local chat reply, extractive summary and a three-question cloze quiz rendered;
  selecting the correct quiz option showed “Correct.” and the reply detailed the
  local-only route.
- Cloud disclosure accepted; a general request produced a mock relay reply with
  a “Cloud relay • mock upstream” badge. The relay stated that no model was called.
- A health-category request showed the one-time consent dialog; “Keep local”
  declined with nothing sent, and “Send once” produced a mock relay reply.
- Consent scopes: “Allow once” was consumed immediately, “Allow for this chat”
  showed in Privacy Hub and disappeared after starting a new chat; an always-grant
  persisted across restarts (seeded before the wipe). The microphone and camera
  dialogs rendered; camera launched the system capture activity.
- Settings rejected `http://example.com` with an HTTPS error, saved
  `http://127.0.0.1:8787` in debug, and “Clear” removed the relay. Live then
  showed a “Connect your Live relay” gate instead of starting.
- A photo-picker attachment was stored encrypted and produced an honest
  “visual reasoning is not enabled” reply; the app stated no image bytes were sent.
- Chat history survived force-stop/relaunch after the retention fix. At rest,
  `chats.enc` was mode 0600, began with `LCNT` version 1, and did not contain the
  plaintext message marker. Screenshots were blocked by `FLAG_SECURE`.
- Activity showed metadata-only entries (chat, image, cloud request, screen
  request) and “Clear activity” removed them. “Delete chats” removed the encrypted
  archive and attachments. “Delete all local data” wiped chats, activity,
  attachments, consent and relay settings, then returned to onboarding; after
  re-onboarding, cloud was off and no relay was configured.
- Live started against the mock relay, showed “Microphone live”, and posted an
  ongoing foreground notification on `lucent_live` with microphone service type;
  STOP removed the service and notification and reported that no audio or
  transcript was saved.
- Screen context was enabled through Android Accessibility; the service bound and
  “Ask about this screen” correctly refused Lucent's own package. The third-party
  trigger gap remains. `uiautomator dump` temporarily unbinds accessibility
  services, so indicator snapshots taken during a dump can read “Screen off”; this
  is a test artifact, not a background-capture failure.
- Voice input consent was exercised; the on-device recognizer reported “Nothing
  captured” and failed gracefully, so dictation output is not verified on this
  device.
- No crash-buffer entries appeared during the final pass.

## Partial / scaffolded

- **Live voice:** app transport and foreground lifecycle verified; relay discards
  audio; no upstream Gemini Live, no translation, no notification-denial test and
  no independent audio-framing verification.
- **Gemini Nano:** seam exists; `isAvailable()` false; AICore presence only.
- **Images:** photo-picker encryption and display verified; camera launched but
  capture/return was not completed; no vision understanding.
- **Screen context:** local snapshot engine works and excludes Lucent, but the
  chat invocation reads the active window (Lucent itself), so a production
  trigger that captures while another app is foreground is still needed.
- **Cloud:** app-to-relay mock path verified, including sensitive consent; no real
  model upstream, OAuth, user auth or production hardening.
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
   shortcut or notification action) without background capture, then verify
   password redaction and bounds on a real third-party screen.
2. Add instrumented tests for consent scopes, encryption, retention and deletion;
   test Android-permission denial and notification denial.
3. Complete camera capture/return and Live audio-framing tests; verify Live on
   Android 13+/16 with notification permission denied.
4. Exercise a real relay upstream only after the missing server key and privacy
   review; keep mock-mode claims explicit.
5. Harden the relay with authentication, rate limiting and a TLS deployment
   example.
6. Pin a Gemini Nano preview SDK only when terms and device support are verified.

## Defaults

- Cloud off, history on, auto-delete 3 months, training off, no telemetry.
- Sensitive cloud requests ask every time; screen/images never use cloud.
- Relay keys server-side only; release requires HTTPS (debug loopback exception).
- “Delete all local data” removes content, consent and relay settings and returns
  to onboarding.
