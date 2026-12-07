# Project State

Last updated: 2026-12-07

## One-line status

Lucent is a privacy-first Android assistant alpha with encrypted local chat,
local screen context, extractive on-device summaries/quizzes, a consent-gated
cloud path (self-hosted relay or optional direct provider), Markdown-rendered
replies, a curated model picker, an on-device Digital Assistant, and a mock Live
voice transport. The debug app builds, 70 JVM tests pass, lint is clean, and a
broad feature pass has run on a physical Android 16 device, including real Gemini
output through an encrypted direct API key, Markdown rendering, the Gemini model
dropdown, consent scopes, encrypted persistence, deletion, Live start/stop, and
assistant app launch/reminders/alarms/timers plus the Android assistant role. The
relay remains mock-only until a server key is configured. Real Gemini Live, Gemini
Nano, cloud vision, AISeal, third-party OAuth integrations, screen automation and
a third-party screen-context trigger are not implemented.

## Build and test verification

Verified on 2026-12-07 in this workspace with a temporary JDK 17 / Android SDK 35
toolchain and the checked-in Gradle 8.10.2 wrapper:

- `./gradlew assembleDebug` — **passed**; debug APK ~58 MB at
  `app/build/outputs/apk/debug/app-debug.apk`.
- `./gradlew testDebugUnitTest` — **passed**, 70 tests:
  8 router, 19 cloud-provider, 6 local-engine/classifier, 5 relay-URL-policy,
  3 retention-cutoff, 2 retention-load-order, 7 Markdown parser, 4 Markdown inline,
  16 Digital Assistant parser/action.
- `./gradlew lintDebug` — **passed** on 2026-12-07 with 0 errors and 27 warnings
  (see `ENVIRONMENT.md`). Re-run after UI changes.
- **Device UI — verified** on 2026-12-05, 2026-12-06 and 2026-12-07 on a physical
  Android 16 (SDK 36), arm64-v8a device over ADB Wi-Fi. Onboarding, local chat,
  local summary/quiz, cloud disclosure, general and sensitive cloud consent, relay
  validation/clear, direct-provider selection and key entry, real Gemini output,
  the Gemini model dropdown, Markdown-rendered replies, encrypted photo
  attachment, history persistence, activity, chats/activity/all-data deletion,
  Live start/stop with a microphone foreground notification, screen-context
  own-package exclusion, and the Digital Assistant (invocation, app launch,
  reminders, alarms, timers, assistant role) were exercised with no crash-buffer
  entries after the fixes below.
- **Relay runtime — verified** on 2026-12-05 with Node 26.14.0: health, mock chat,
  invalid-request handling and Live WebSocket start/stop passed, and prompt
  content did not appear in logs. **App-to-relay requests verified** in mock mode
  through the debug loopback relay; no real relay upstream was called.
- **Direct provider — verified** on 2026-12-06 with a real Google Gemini API key:
  encrypted key save, cloud opt-in, real replies, route badge, per-request
  sensitive consent (approve and decline), model change, and a local-only image
  attachment. No plaintext key appeared in app-private files or logcat. The
  2026-12-07 build added the model dropdown and Markdown rendering (below).
- **Not verified:** direct OpenRouter/OpenAI/Anthropic requests with real keys,
  real relay upstream, Live audio quality or upstream Gemini Live,
  notification-permission denial, reminder delivery while Doze delays work,
  power-button assistant invocation (OEM-reserved on the test device), camera
  capture/return, screen capture while a third-party app is foreground,
  password-redaction on a real third-party screen, relay auth/TLS/rate limiting,
  real Nano/vision/OAuth/AISeal, and release signing.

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
- **Sensitivity classifier gap:** a medication question was initially treated as
  general during the direct-provider test. Added common medication-name suffixes
  and health terms, plus word-boundary handling so “Spain”/“pillow” do not become
  false health matches. Covered by 6 classifier tests; the device now shows the
  one-time consent dialog before that category is sent.
- **Assistant cloud-context leak:** the current assistant turn was duplicated in
  cloud history and stayed eligible for later cloud context after a declined
  consent. Fixed by excluding the current turn until a cloud reply succeeds;
  declined or failed turns never become context.
- **“Delete all local data” left reminders:** the wipe removed chats, activity,
  attachments, settings and consent but not the encrypted reminder archive or its
  WorkManager jobs. Fixed by cancelling reminder work and clearing the archive as
  part of the wipe; the dialog copy now names reminders.
- **Compound reminder text over-cleaned:** “remind me to meet in the office in
  20 minutes” could lose text before the duration. The parser now chooses the last
  duration phrase and scans only a leading duration; two regression tests cover
  “meet in the office” and “a minute 30 seconds”.
- A failed encrypted-store read now logs only the filename and exception class,
  never plaintext, to make future key/envelope mismatches diagnosable.

## Implemented and verified (source + build)

- Root Gradle project, version catalog, checked-in Gradle wrapper, manifest,
  resources, backup rules, accessibility config, icons, debug cleartext override.
- Domain models, encrypted JSON stores (AES-256-GCM + Android Keystore +
  AtomicFile), chat/settings/activity repositories, encrypted attachments,
  retention worker, `AppContainer`, `LucentApp`, `MainActivity` with `FLAG_SECURE`.
- Consent ledger/manager with once/session/always scopes and persisted
  always-grants; relay and direct-provider URL policy (HTTPS, debug loopback
  exception) pure and covered by tests.
- Sensitivity classifier, pure inference router, extractive on-device engine,
  Gemini Nano adapter seam (honestly unavailable), cloud gateway with relay and
  direct-provider clients, orchestrator, safety-gated action proposals.
- Direct providers: OpenRouter, Google Gemini, OpenAI, Anthropic, custom
  OpenAI-compatible and custom Claude-compatible; encrypted key storage,
  provider-switch clearing, provider-specific auth/request/parse logic, redacted
  errors and pure target resolution. Built-in providers have curated model
  catalogs with a dropdown; unknown saved models remain selectable.
- Dependency-free Markdown parser/renderer for assistant replies: headings,
  paragraphs, nested lists, fenced code, quotes, tables, rules, emphasis, inline
  code and HTTPS links. Remote images render as alt text and are never fetched.
- Accessibility screen provider/service with password redaction and strict
  node/byte/depth bounds; local-only snapshot handling; own-package exclusion.
- Live foreground service streaming PCM16 to a relay WebSocket, in-memory
  transcript bus, STOP, persistent notification, and API 29/30+ handling.
- Chat ViewModel: threads, encryption, screen questions, cloud consent,
  action confirmation, cancellation, attachments, data-deletion refresh.
- Compose UI: chat with rich cards/image attachments/history sheet, onboarding,
  Live, Privacy Hub, Settings, shared components and privacy dialogs.
- On-device Digital Assistant: deterministic command/time parser, action executor,
  full-screen Gemini-style surface with suggestions and confirmation cards,
  assistant-role request/status, `ACTION_ASSIST` / `ACTION_VOICE_COMMAND`,
  Settings/Chat invocation and reminder-notification taps. App/Settings/camera/web
  search launch directly; reminders, alarms, timers, navigation and the dialer are
  confirmed. No `QUERY_ALL_PACKAGES`; app lookup uses launcher activities.
- Encrypted reminders (`reminders.enc`) scheduled with WorkManager using an opaque
  id; notification channel, permission-aware delivery, fired-reminder purge,
  list/delete and inclusion in the all-data wipe.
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

## Direct-provider device test (2026-12-06)

Physical Android 16, same device, final debug build lineage:

- Selected Google Gemini in Settings and saved a real API key. The UI reported
  “Saved” and showed the saved-key state; the key field is masked by default.
- Confirmed `privacy-settings.enc` began with the `LCNT` version-1 envelope and
  that app-private files contained no plaintext key or prompt. A logcat search
  found no app entry containing the key, prompt, model output or auth header; the
  only match was `adbd` echoing the test command itself.
- Enabled cloud assistance through the Privacy Hub disclosure, which named Google
  Gemini and the HTTPS host and restated that screen content, images and
  attachments are excluded.
- A general astronomy question returned a real Gemini reply with a
  `Cloud • Google Gemini` badge and a direct-provider detail line.
- An initial health/medication request was declined in the one-time consent
  dialog: nothing was sent, the reply said so, and the badge read
  `Cloud • declined by you`.
- A later health request was approved and sent; Gemini returned a real answer.
  The same turn initially hit a transient HTTP 503, which the app surfaced
  without retrying or leaking the key. Switching the model to
  `gemini-3.5-flash-lite` made subsequent requests reliable; the source default
  was updated to that model.
- Sensitive requests continued to ask for fresh one-time approval after a prior
  approval, and the consent copy named the health category and provider.
- An encrypted photo-picker attachment produced a local-only explanation, no
  cloud-consent prompt and no network request; no image bytes were sent.
- Provider switching was exercised before a key was saved. The code clears a
  stored key on switch, but clearing a *saved* key by switching providers still
  needs an explicit device test.
- The final build (default model and classifier changes) was reinstalled and
  launched; see the final build verification above.

## Markdown and model-picker device test (2026-12-07)

Physical Android 16, same device, final debug build:

- Settings showed a read-only **Model** dropdown for Google Gemini instead of the
  former free-form Model ID field. Opening it listed the curated catalog with
  model IDs and notes; selecting `gemini-3.5-flash-lite` and saving reported
  success and kept the saved-key state.
- A short Markdown-format request returned a reply that rendered a two-column
  table, bullet and numbered lists, inline code, and a fenced code block with a
  language label. No raw `**`, pipe, backtick or fence markers appeared in the
  UI dump; the code block sat in a horizontal scroll container.
- The parser tests cover headings, nested lists, quotes, rules, links, images,
  malformed input and unclosed fences; only the blocks above were exercised on
  this device.
- App-private files and logcat were rechecked: no plaintext key, prompt or model
  output, and no crash-buffer entries. `privacy-settings.enc` still began with the
  `LCNT` version-1 envelope.
- The model catalog is app-side metadata; no model-listing network request was
  added.
- Not verified: OpenAI/Anthropic/OpenRouter real-key requests or their dropdowns
  on device (catalog and payloads are unit-tested), and clearing a saved key by
  switching providers.

## Digital Assistant device test (2026-12-07)

Physical Android 16, same device, final debug build:

- The assistant opened through `ACTION_ASSIST`, `ACTION_VOICE_COMMAND`, Settings →
  “Open assistant”, the Chat top-bar button, and the assistant-role corner swipe.
  The role card correctly changed between “Lucent is your default assistant” and
  “Assistant role is available / Not set”; the role was restored to its original
  holder (`com.yugahashimoto.andcode`) after testing.
- “open calculator” launched `devs.org.calculator` and Lucent reported “Opened
  Calculator.”
- A reminder was created through the confirmation card, stored in `reminders.enc`,
  listed by “show my reminders”, deleted, and delivered by WorkManager at the due
  time. The notification opened Lucent when tapped.
- “remind me to meet in the office in 1 minute” kept the full text and fired at
  the expected time. A reminder for a past time showed “That time has passed” and
  saved nothing.
- “set an alarm for 7:30 am” created a 7:30 AM alarm for the next day in Fossify
  Clock; “set a timer for 1 minute” started a one-minute timer there. Both used
  `EXTRA_SKIP_UI=true` after Lucent's own confirmation.
- The device's power-button long-press did **not** open Lucent; it is reserved by
  the OEM. Corner swipe works only while Lucent holds the assistant role.
- The 16 parser tests cover apps, Settings, camera, relative/compound/tomorrow/
  noon/tonight reminders, alarms, timers, search, navigation, dialer,
  informational commands, fallback, wake prefixes and duration parsing.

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
- **Cloud:** direct Gemini is device-verified end-to-end, including sensitive
  consent, encrypted key storage, the model dropdown and Markdown replies. The
  relay path is mock-verified only. Direct OpenRouter/OpenAI/Anthropic real-key
  calls, OAuth, user auth and production relay hardening are not done.
- **Third-party integrations:** no OAuth. The Digital Assistant executes standard
  Android intents and local reminders, but it cannot read or modify another app's
  content or automate its UI.
- **Digital Assistant limits:** deterministic command set only; unknown phrasing
  falls back to the normal assistant. Power-button/corner gestures are OEM/system
  controlled. Reminders use WorkManager, so Doze can delay them; alarm/timer
  behavior depends on the installed clock app.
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
2. Test the Digital Assistant with notification permission denied, with WorkManager
   delayed under Doze, and after moving the assistant role between apps; document
   OEM power-button behavior rather than trying to override it.
3. Add instrumented tests for consent scopes, encryption, retention and deletion;
   test Android-permission denial and notification denial.
4. Exercise OpenRouter, OpenAI and Anthropic direct modes with real keys,
   including their model dropdowns, GPT reasoning-field payloads and Claude
   sampling compatibility; then test clearing a saved key by switching providers
   and by rotating the key.
5. Complete camera capture/return and Live audio-framing tests; verify Live on
   Android 13+/16 with notification permission denied.
6. Exercise a real relay upstream only after the missing server key and privacy
   review; keep mock-mode claims explicit.
7. Harden the relay with authentication, rate limiting and a TLS deployment
   example.
8. Pin a Gemini Nano preview SDK only when terms and device support are verified.

## Defaults

- Cloud off, history on, auto-delete 3 months, training off, no telemetry.
- Sensitive cloud requests ask every time; screen/images never use cloud.
- Relay keys server-side; optional direct keys encrypted on-device and cleared on
  provider switch. All cloud endpoints require HTTPS (debug loopback exception).
- Assistant commands parse on-device; side-effecting actions require confirmation.
  Reminder text is encrypted and delivered through WorkManager (possibly delayed
  under Doze).
- “Delete all local data” removes content, reminders, consent and relay settings
  and returns to onboarding.
