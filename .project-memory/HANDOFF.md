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

- Chat state/UI: `ui/chat/ChatViewModel.kt`, `ui/chat/ChatScreen.kt`; pure
  maintenance helpers in `core/model/ChatMaintenance.kt`; in-memory
  Markdown/JSON/plain-text export and structured JSON parsing in
  `core/export/ChatExport.kt`; passphrase-encrypted `.lucent` export/import in
  `core/export/EncryptedChatExport.kt`; permission app-settings intent/notice
  matching in `core/privacy/PermissionDenial.kt`.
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
- Routing: `core/inference/InferenceRouter.kt` (pure, tested; includes the
  one-time `CloudDisclosureRequired`/`CloudFirstUseDisclosure` gate).
- Provider specs/URL policy: `core/inference/CloudProviders.kt`.
- Cloud transport: `core/inference/CloudGateway.kt` (relay + direct providers;
  also refuses until the first-cloud disclosure is acknowledged).
- First-cloud disclosure UI/state: `ui/components/PrivacyDialogs.kt`
  (`FirstCloudDisclosureDialog`/`FirstCloudDisclosureSections`) plus
  `AssistantOrchestrator.kt` (`PendingFirstCloudDisclosure`), and pending
  state/cards in `ChatViewModel.kt`/`ChatScreen.kt`,
  `AssistantViewModel.kt`/`AssistantScreen.kt`,
  `LiveViewModel.kt`/`LiveSessionSheet.kt`/`LiveScreen.kt`. Instrumented test:
  `app/src/androidTest/java/com/lucent/assistant/ui/cloud/
  FirstCloudDisclosureInstrumentedTest.kt` (8 tests).
- Provider/key UI: `ui/settings/CloudProviderCard.kt`. Debug-only LAN CA trust:
  `app/src/debug/AndroidManifest.xml`,
  `app/src/debug/res/xml/network_security_config.xml` (release has no network
  security config and trusts system CAs only).
- Local models: `core/inference/OllamaAdmin.kt` (unload + `/api/tags` listing)
  and `core/inference/WebSearch.kt` (keyless Wikipedia/Google News search and
  relevance filter).
- Mock provider: `tools/mock_provider.py` (OpenAI/Anthropic SSE scenarios; use
  with `adb reverse tcp:8099 tcp:8099`).
- Engines/media: `core/inference/AssistantOrchestrator.kt`,
  `core/media/ImageEncoding.kt` (`EncodedImage`, `ImageEncoder`).
- Local engine: `core/inference/OnDeviceEngine.kt`.
- Nano seam: `GeminiNanoEngine` in the same file.
- Screen: `service/ScreenContextService.kt`, `core/screen/ScreenContext.kt`
  (Accessibility text snapshot + on-demand screenshot).
- System controls: `core/assistant/AssistantCommandParser.kt` (`SetFlashlight`,
  `SetSystemControl`, `SystemControl`, `systemControlGuidance`),
  `AssistantActionExecutor.kt` (`setFlashlight`, `setSystemControl`).
- Memory-only images for screenshots/camera/attachments: `EncodedImage` is passed
  through `AssistantRequest.cameraFrame` / `PendingCloudConsent.visionKind,image`
  and provider payload builders in `CloudGateway.kt`; never write it to disk.
- Voice: `ui/live/LiveViewModel.kt`, `ui/live/LiveScreen.kt`,
  `ui/live/LiveSessionSheet.kt`, `ui/live/LiveWaveform.kt`,
  `ui/live/LiveCameraPreview.kt`, `ui/live/LiveVisuals.kt`,
  `ui/live/LiveTheme.kt`, `ui/components/VoiceRecognizer.kt`,
  `ui/components/VoiceReply.kt`, `core/voice/VoiceSessionBus.kt`,
  `core/voice/VoiceSafety.kt` (`VoiceConsentPolicy` — single source of truth
  for hands-free vision rules), `ui/components/SpeechPlayback.kt`.
  Voice tests: `core/voice/VoiceConsentPolicyTest.kt` (JVM),
  `ui/voice/VoiceSafetyInstrumentedTest.kt` (device, 9 tests).
- Chat management/export tests: `app/src/test/.../core/export/ChatExportTest.kt`,
  `core/export/EncryptedChatExportTest.kt` (11: encrypted envelope round-trip,
  fail-closed passphrase/tamper/version/payload, import hygiene, filenames),
  `core/model/ChatMaintenanceTest.kt`, `core/privacy/PermissionNoticeTest.kt`,
  `app/src/androidTest/.../ui/chat/ChatManagementInstrumentedTest.kt` (4
  tests: rename, message delete/orphan cleanup, conversation delete with shared
  attachment, pending disclosure/consent clearing) and
  `app/src/androidTest/.../ui/chat/EncryptedChatExportInstrumentedTest.kt` (3
  tests: encrypted import round-trip with storage/log marker scan, wrong/tamper/
  blank passphrase leaving history untouched, 40-thread limit refusal).
- Storage: `core/crypto/EncryptedStores.kt`, `core/data/Repositories.kt`.
- Relay: `relay/server.mjs` (exported `loadConfig`/`createRelay`/`startRelay`;
  fail-closed bearer auth, rate/concurrency limits, aggregate-only logs),
  `relay/test/relay.test.mjs` (`npm test`, 17 Node tests with fake upstream),
  `relay/README.md`, `relay/.env.example`, `relay/deploy/` (Caddy, nginx,
  systemd examples). Untracked `relay/.env` is mode 0600 with a generated
  `RELAY_AUTH_TOKEN` and the user's real `GEMINI_API_KEY` added locally (never
  printed or committed); never commit or print its secrets. Android token
  policy/UI/tests:
  `RelayAuthTokenPolicy` in `core/inference/CloudProviders.kt`,
  `PrivacySettings.relayAuthToken: Secret` in `core/model/Models.kt`,
  `RelayCloudGateway` in `core/inference/CloudGateway.kt`,
  `ui/settings/CloudProviderCard.kt`, `RelayGatewayTest.kt`,
  `DataLifecycleInstrumentedTest.relayTokenIsEncryptedAtRestAndSurvivesReload`.
- Spec: `docs/TECHNICAL_SPEC.md`; policy outline:
  `docs/PRIVACY_POLICY_OUTLINE.md`.

## Current risks / must-know

- **2026-12-27 relay test-VM deployment (LAN internal TLS):** a separate
  Debian 13 minimal VirtualBox guest is now the relay test server, accessed
  key-only as `lucent` from this workspace with
  `~/.ssh/lucent_relay_ed25519` (private key never printed/committed; public key
  installed on the VM). Server setup: passwordless sudo for `lucent`, SSH
  drop-in disabling password/kbd-interactive/root/X11 logins, `ufw` deny
  incoming with 22/80/443 allowed only from the LAN `/24`, Node 20.19.2 and
  Caddy 2.6.2 from Debian apt (no `npm`; `ws` copied with the runtime), system
  user `lucent-relay`, runtime at `/opt/lucent-relay` owned `root:lucent-relay`
  without `.env`/tests, `relay/deploy/lucent-relay.service` installed and
  enabled on `127.0.0.1:8787`, and root-only 0600 `/etc/lucent-relay.env` with
  `PORT=8787`, `RELAY_HOST=127.0.0.1`, `RELAY_TRUST_PROXY=1`,
  `GEMINI_MODEL=gemini-3.5-flash-lite`, a fresh server-side 64-hex
  `RELAY_AUTH_TOKEN` (never printed) and the user's `GEMINI_API_KEY`
  transferred over SSH stdin from local untracked `relay/.env` (never printed;
  remote temp removed). Caddy serves `https://<LAN-IP>` with `tls internal`
  (local CA, LAN test only), HSTS one year `includeSubDomains`, `-Server`,
  6 MB body cap, SSE-safe `reverse_proxy 127.0.0.1:8787` (`flush_interval -1`)
  and no access log; HTTP redirects 308 to HTTPS; Caddy admin is loopback-only.
  Verified from this workspace trusting a temporary copy of the Caddy root CA
  (deleted after): `/health` HTTP/2 200 with HSTS and `mock:false`/
  `authRequired:true`; missing/wrong token → 401 with Bearer challenge; real
  Gemini non-stream 200, SSE 200 (`text/event-stream`, text deltas, `done`),
  and neutral in-memory 32×32 blue PNG `inline_data` 200 answered “Blue”; TLS
  1.2 and 1.3 accepted, TLS 1.1 rejected; external 8787/2019 blocked; relay
  journal aggregate-only and Caddy journal had zero access-log lines, with no
  token/key/prompt/Authorization/upstream URL/client IP found. The user then
  installed the Caddy local root CA and saved the relay origin/token on the
  RMX5250; the first phone Chat failed before reaching Caddy because targetSdk
  35 apps ignore user CAs by default. Added a **debug-only** network security
  config (`app/src/debug/AndroidManifest.xml` +
  `app/src/debug/res/xml/network_security_config.xml`) trusting `system` and
  `user` CAs with `cleartextTrafficPermitted="true"` (existing policy) and
  `tools:ignore` for the intentional debug-only warnings; release builds keep
  the platform default (merged release manifest has no
  `networkSecurityConfig`, verified via `processReleaseMainManifest`). Offline
  `assembleDebug`/`assembleDebugAndroidTest`/`testDebugUnitTest` (231 tests)/
  `lintDebug` (0 errors, 6 existing warnings) passed on 2026-12-27; the 47
  instrumented tests last passed on 2026-12-26 and were not re-run after this
  debug-manifest-only change. Phone Chat over `https://<LAN-IP>` then returned
  `relay-ok` badged “Cloud via relay” (`gemini-3.5-flash-lite`, relay
  `route=chat status=200` aggregate line); app logcat, encrypted settings,
  relay journal and Caddy journal scans found no token/Gemini key/prompt/
  Authorization/Bearer text (the only `googleapis` matches were unrelated
  ColorOS system-logcat telemetry lines), Caddy had zero access-log lines,
  device data was restored byte-for-byte from the pre-test backup (hashes match; debug
  APK remains installed), temp files deleted and logcat cleared. Open: publicly
  trusted TLS hostname/certificate, approved on-device vision through the
  relay, and device UI wrong/missing-token pass. Do not print the server token;
  the user can read it locally from `/etc/lucent-relay.env` to enter in the
  app.
- **2026-12-26 relay auth/TLS/rate-limit pass:** `relay/server.mjs` now fails
  closed without a 32–512 visible-ASCII `RELAY_AUTH_TOKEN` (placeholder
  rejected), requires `Authorization: Bearer` on `/v1/chat` and `/v1/live`
  (constant-time SHA-256 compare; `/health` unauthenticated), defaults to
  `RELAY_HOST=127.0.0.1`, treats a placeholder `GEMINI_API_KEY` as mock, enforces
  bounded in-memory hashed-client rate limits (30/60 s default) and concurrency
  caps (16 global/2 per client chat → `503`/`429`; Live 16/2), 6 MiB body/30 s
  body timeout/75 s upstream/180 s stream, aborts upstream on client close,
  returns generic errors and logs only `[relay] route=… status=… durationMs=…`
  lines (never prompts, images, tokens, API keys, Authorization headers or
  full IPs). `RELAY_TRUST_PROXY=1` opts into the last `X-Forwarded-For` entry.
  Android adds `PrivacySettings.relayAuthToken: Secret` (AES-256-GCM settings
  envelope), `RelayAuthTokenPolicy`, routing refusal with Settings copy when
  missing/invalid, header-only bearer in `RelayCloudGateway` with 401/403/429/503
  copy, masked Settings token field with visibility toggle/save/clear, clearing
  on provider switch/relay clear/insecure-HTTP disable, and Privacy Hub/status/
  first-cloud copy naming the encrypted token. `relay/deploy/` adds Caddy,
  nginx and systemd examples; `relay/.env.example`, relay/root READMEs, spec and
  privacy outline are updated. Verification: `cd relay && npm test` — 17 Node
  tests pass against a fake Gemini upstream and `ws` client; `assembleDebug`,
  `assembleDebugAndroidTest`, **231 JVM tests** (`RelayGatewayTest` 7 plus
  token tests in `CloudProvidersTest`/`InferenceRouterTest`), **47 instrumented
  tests across 8 classes** via explicit per-class `am instrument` with wake word
  off (including encrypted relay-token at-rest/reload), and `lintDebug` (0
  errors, 6 existing warnings) pass. `relay/.env` is untracked mode 0600 with a
  generated token (not printed); the user added a real `GEMINI_API_KEY` locally
  and the relay was live-verified on 2026-12-26: `/health` showed `mock:false`/
  `authRequired:true`, no auth returned `401`, real Gemini non-stream, SSE
  streaming and `inline_data` image requests returned `200` with `mock:false`
  (neutral in-memory image answered “Blue”), and request log lines were
  aggregate-only with no token/key/prompt/image/header/IP leakage. On the
  RMX5250 via `adb reverse tcp:8787 tcp:8787` with loopback HTTP allowed and the
  token saved in the masked field, a Chat turn returned a real reply badged
  “Cloud via relay” (`gemini-3.5-flash-lite`); relay log, `logcat -d` and raw
  `privacy-settings.enc` scans found no token/header bytes. Device files were
  then restored byte-for-byte from a pre-test backup (Gemini direct key/cloud
  on), `adb reverse` removed, relay stopped, temp files deleted; test APK
  uninstalled; Accessibility off; wake word off; mic/camera granted. Public
  TLS/HSTS/SSE on a real hostname, on-device vision through the relay and a UI
  wrong/missing-token pass remain unverified. Keep the rule: never print/commit
  `.env` secrets or the relay token, never log Authorization headers/prompts/
  images, and keep `/health` free of secrets.
- **2026-12-24 encrypted export/import pass (`.lucent`):** `assembleDebug`,
  `assembleDebugAndroidTest`, **219 JVM tests**, **46 instrumented tests** via
  explicit per-class `am instrument` with wake word off (8 classes: 6 crypto + 4
  lifecycle + 7 consent + 5 chat-cloud + 4 chat-management + 9 voice + 8
  first-cloud + 3 encrypted-export) and `lintDebug` (0 errors, 6 warnings) pass.
  `EncryptedChatExport` wraps the sanitized structured JSON export in a versioned
  AAD-authenticated envelope (`lucent-encrypted-chat` v1, PBKDF2-HMAC-SHA256
  210,000 iterations, random 16-byte salt, AES-256-GCM random 12-byte IV /
  128-bit tag) and clears passphrase/key/plaintext buffers after use. Export
  defaults to **Encrypted file (recommended)** with passphrase + confirm fields,
  visibility toggle and no-recovery warning, saved via Android’s `CreateDocument`
  Save-to picker as `lucent-<slug>-YYYY-MM-DD.lucent` (no storage permission,
  `FileProvider` or network path); **Share as text** keeps the D-053 unencrypted
  flow with its warning. Chat history adds **Import encrypted conversation**
  (`OpenDocument`, ≤16 MiB) with a local passphrase prompt, generic fail-closed
  error and retry on wrong passphrase/tamper (nothing imported), preview, and a
  new encrypted thread with fresh thread/message/attachment ids, reasoning/
  streaming stripped, 200-message cap, attachment metadata only (unlinked from
  local blobs), `cloudSafe=false` and no eviction at the 40-thread limit. No
  passphrase/plaintext is logged or persisted; exported ciphertext goes only to
  the user-chosen file. Device UI on the RMX5250 opened/canceled the encrypted
  export dialog and import document picker with no data changes; a full picker
  file round-trip was not exercised on device (instrumented-tested). Keep the
  rule: never store/log/recover the passphrase, never write export plaintext to
  app storage, never import without explicit preview confirmation, never let
  imported text enter cloud context (`cloudSafe=false`), and keep the
  non-evicting capacity check.
- **2026-12-23 chat management/export/permission denial pass (superseded in part
  by the 2026-12-24 bullet above):**
  `assembleDebug`, `assembleDebugAndroidTest`, **208 JVM tests**, **43
  instrumented tests** via explicit `am instrument` with wake word off (7
  classes: 6 crypto + 4 lifecycle + 7 consent + 5 chat + 4 chat-management + 9
  voice + 8 first-cloud) and `lintDebug` (0 errors, 6 warnings) pass. Chat adds a
  confirmed per-message Delete; the history overflow has Rename, Export and
  confirmed Delete. Deletion cancels in-flight/pending cloud state, removes
  empty threads, resets active state and deletes orphaned encrypted attachments;
  rename normalizes to 80 chars. Export builds Markdown/JSON/plain text in memory
  (no reasoning, streaming placeholders or attachment bytes), warns that it is
  unencrypted, and hands text to `ACTION_SEND` with no file/storage
  permission/network path; encrypted passphrase export was still P2 at that
  point (shipped 2026-12-24 above). Permission
  denials offer **Open settings** across Chat, Live, Assistant (in-app +
  overlay), Settings wake and Privacy Hub. Device UI check on the RMX5250 opened
  the conversation menu and export/rename dialogs and canceled them without
  altering saved chats; permission-denial Open settings was not exercised on
  device. Keep the rule: deletion must check all remaining threads before
  removing attachment ciphertext; see the 2026-12-24 bullet for the current
  encrypted export/import design.
- **2026-12-23 first-cloud disclosure gate verified on RMX5250 (Android 16):**
  `assembleDebug`, `assembleDebugAndroidTest`, 197 JVM tests, 39 instrumented
  tests via explicit `am instrument` with wake word off (6 classes: 6 crypto + 4
  lifecycle + 7 consent + 5 chat + 9 voice + 8 first-cloud) and `lintDebug`
  (0 errors, 6 warnings) pass. Code: `firstCloudDisclosureAcknowledged` defaults
  false (old `cloudDisclosureAcknowledged` ignored so existing installs see the
  one-time disclosure once); `InferenceRouter` returns `CloudDisclosureRequired`
  for every optional cloud path until explicit on-screen **Acknowledge & send**;
  `CloudGateway.complete`/`stream` also refuse while false; enabling cloud,
  onboarding and voice/hands-free paths cannot set it; `VoiceConsentPolicy`
  blocks auto-approval until acknowledged and never lets voice acknowledge;
  sensitive/vision requests still stop at their own per-request cards with
  pending image/context preserved. Device-verified against a temporary local mock
  HTTP endpoint via `adb reverse` with neutral synthetic prompts (content not
  recorded): Chat first general request disclosure + **Keep local** sent zero
  requests, second prompt acknowledgement produced exactly one request/reply, a
  third general prompt skipped the disclosure; after acknowledgement a synthetic
  sensitive-category prompt and a Live camera frame still showed their
  per-request cards and declines sent nothing; after restoring pre-acknowledgement
  data the over-app Assistant inline disclosure showed “Cloud disclosure needed”
  / “Review the first-cloud disclosure on screen. Voice cannot acknowledge it.”
  and **Keep local** sent nothing. Assistant acknowledge and Live first-cloud
  card paths are instrumented-only. Temporary test provider, mock server,
  `adb reverse` and test APK were removed; original app data restored (cloud on,
  Gemini direct key preserved, Accessibility off/unbound, wake word off, TTS
  unchanged). Relay server-side testing remains deferred. Keep the rule: only
  the explicit on-screen acknowledgement sets the flag; never set it from
  onboarding, enabling cloud, voice or hands-free, and keep sensitive/vision
  per-request consent separate afterward.
- **2026-12-20 voice safety pass verified on RMX5250 (Android 16):**
  `assembleDebug`, `assembleDebugAndroidTest`, 185 JVM tests, 31 instrumented
  tests via `am instrument` with wake word off (5 classes: 6 crypto + 4
  lifecycle + 7 consent + 5 chat + 9 voice) and `lintDebug` (0 errors, 6
  warnings) pass. Code: pure `VoiceConsentPolicy` shared by Live and Assistant;
  pending in-memory vision is discarded on background/leave; backgrounding the
  Assistant during TTS clears Speaking and suspends voice replies; Live ignores
  late TTS completion after pause; microphone revocation ends an active
  Assistant voice session on START/RESUME; `SpeechPlayback` filters stale
  done/error callbacks, stops on partial `speak` failure and errors on empty
  chunks. Device-verified: Live background pause/resume; pending Live
  camera-frame vision card under hands-free cloud sends ON did not auto-send and
  was discarded on Home with the discard notice and camera release; Assistant
  background during Listening/Speaking showed “Live mode paused” and resumed to
  Listening; OS `RECORD_AUDIO` revocation (Android Settings) stopped the
  Assistant flow, killed/restarted the app and relaunched with no active voice
  session (permission restored); disabling both TTS packages temporarily made
  Live end with “Speech stopped unexpectedly. Start a new session when you're
  ready.” and “Speech output is unavailable on this device.” (both packages and
  `app.marmalade.tts` restored; changing `tts_default_synth` alone did not force
  failure). Assistant pending-vision discard and Assistant TTS-unavailable paths
  are instrumented-only. Keep the rule: voice “yes”/hands-free auto-approval
  never approves vision, background/leave discards pending images, and
  backgrounding must clear any Speaking state and ignore late TTS callbacks.
- **2026-12-20 vision upload pass verified on RMX5250 (Android 16):**
  with direct Google Gemini configured and cloud on, an approved **Send image
  once** Live camera frame returned a real Gemini visual reply and an approved
  neutral synthetic test image attached through the photo picker returned a
  correct real Gemini answer about its colors/text. After both approvals app
  storage held only encrypted files (no JPEG/data-URL markers or synthetic
  text in `files/`/`cache/`, no extra attachment, `chats.enc` unchanged by the
  approved attachment turn), logcat had zero image/credential markers, external
  app cache stayed empty, the camera was closed, and the synthetic test image
  was removed from the device/gallery. No app source changed in that pass; the
  subsequent 2026-12-20 voice safety pass changed voice code and re-ran
  build/test/lint/instrumented checks (185 JVM, 31 instrumented) above.
  Residual unverified: real relay upstream with images (no server-side
  `GEMINI_API_KEY` used) and system camera capture/return.
- **2026-12-19 vision/system-controls pass verified on RMX5250 (Android 16):**
  `assembleDebug`, `assembleDebugAndroidTest`, 180 JVM tests, 22 instrumented
  tests then current via `am instrument` (wake word off) and `lintDebug` (0
  errors, 6 warnings) passed. Real Gemini screen-screenshot approval returned a description;
  screenshot decline/failure is fail-closed (no cloud request); camera preview
  captured one frame → separate vision consent card → **Keep local** discarded it,
  and closing preview consumed ONCE; torch toggled both ways after confirmation;
  Wi-Fi panel opened with `wifi_on` remaining 0. Accessibility service config now
  includes `android:canTakeScreenshot="true"` (with
  `tools:ignore="UnusedAttribute"` because minSdk is 29); without it every
  screenshot failed closed locally. Keep this attribute and the vision consent
  gate. Never make vision auto-approvable by `voiceCloudAutoApprove` or voice
  “yes”; an image-less vision request is forbidden; capture failure must stay
  local text + `screenshotNote`.
- **Vision is one-shot cloud vision only (no on-device model):**
  `InferenceRouter.decide(..., visionKind = SCREENSHOT/CAMERA_FRAME/
  IMAGE_ATTACHMENT)` returns `CloudConsentRequired` only when cloud is
  enabled/configured/online; otherwise local with an honest reason. Only the
  explicit **Send image once** button approves one ephemeral JPEG (OpenAI data
  URL, Anthropic base64 source, Gemini `inline_data`); it attaches only to the
  final user message and is never persisted or added to cloud history. Declined,
  backgrounded or closed pending images are discarded. The relay revalidates
  images (user role only, ≤4, JPEG/PNG/WebP/GIF, valid base64, ≤2M base64 chars
  each, ≤4M total, 6 MB body) and forwards `inline_data` to Gemini. Mock-mode
  image acceptance/400 rejection and generation are tested. All three approved
  payloads (screenshot 2026-12-19; camera frame and attachment 2026-12-20) are
  device-verified against direct Gemini; a real relay upstream with an image
  remains unverified. Never log or archive image bytes.
- **System controls are limited by Android:** torch is confirmed and toggled
  directly through `CameraManager.setTorchMode` (device-verified on/off; report
  camera-in-use/missing-flash/permission failures honestly). Wi-Fi and mobile data
  open `Settings.Panel` when resolvable; Bluetooth, hotspot, location and airplane
  mode open their Settings pages and always say the user must tap the switch and
  nothing was changed automatically. Do not add `WRITE_SETTINGS`,
  `BLUETOOTH_CONNECT`, `NEARBY_WIFI_DEVICES` or location permissions to fake
  direct toggles. Screen touch/scroll/pinch automation remains deferred.
- **Wake-word device pass verified on 2026-12-18 (RMX5250, Android 16):**
  the wake sprint’s checks passed at that time (`assembleDebug`,
  `assembleDebugAndroidTest`, then-current 168 JVM tests and `lintDebug` with
  0 errors/6 warnings; 19 instrumented tests via `am instrument` with wake word
  off; now 185 JVM and 31 instrumented tests after the 2026-12-20 voice safety
  and vision passes). The physical pass verified Settings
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
  deterministic and covered by 19 tests; unknown phrasing falls through to the
  normal router. App launch uses launcher-visible activities (no
  `QUERY_ALL_PACKAGES`); ambiguous names show a label/package chooser rather than
  guessing. Reminders/alarms/timers/navigation/dialer/flashlight/system controls
  require confirmation; alarms and timers use `EXTRA_SKIP_UI=true` only after
  Lucent's own confirmation. Flashlight uses `CameraManager.setTorchMode`; radio/
  location controls only open system panels/Settings pages and say the user must
  tap the switch.
  Reminders are encrypted and use WorkManager, so Doze can delay them. The action
  receiver must call `load()` before mutating or a cold-start Done can wipe other
  reminders. Power-button hold is OEM-controlled; the corner swipe works only
  while Lucent holds `ROLE_ASSISTANT`, and the “Ask Lucent” tile is the
  role-independent entry point. Do not add click injection or broad package
  visibility without review.
- **Screen context/overlay/vision:** the service excludes Lucent's own package.
  In over-app mode the capture wrapper hides the overlay for the explicit screen
  query, waits/retries for accessibility, then restores it; do not capture on
  invocation or keep a rolling snapshot. The snapshot and optional screenshot stay
  in memory for one reply/consent. A screenshot needs Android 11+ and
  `canTakeScreenshot`; if capture fails for any reason, fail closed to the local
  text reply with `screenshotNote` and never create an image-less cloud vision
  request. With cloud off/unconfigured/offline, keep the local reply and explain
  why. Cloud vision always needs the separate on-screen card; voice auto-approval
  must not cover it. The overlay setting is off by default and requires the
  per-app Display over other apps grant; without it, the in-Lucent sheet is the
  fallback. Keep `PendingIntent` BAL opt-in for bridge/picker/settings launches
  and do not add `startActivity` directly from the service. The overlay is
  `FLAG_SECURE`; verify it with `uiautomator`, not screenshots. Device-verified
  on 2026-12-22 over a neutral third-party test activity: overlay above a
  non-Settings app, per-request vision consent decline sends nothing, password
  field redacted and typed secret absent, 300-node layout truncated (171
  elements + notice), `FLAG_SECURE` blocks screencap, and own-UI exclusion when
  Lucent is full-screen. Keyguard behavior remains unverified.
- **Voice is turn-based, not Gemini Live:** the app uses Android STT/TTS and does
  not stream audio to the relay. Barge-in is a tap that stops speech; the
  recognizer stays off during TTS to avoid echo. The recognizer may be
  network-backed and TTS may need a downloaded voice; Lucent stores neither.
  Leaving the screen must release both, and voice turns must stay memory-only
  unless history + save-voice are both enabled. Live camera capture is on-demand
  only (one `ImageCapture` frame → ephemeral JPEG → separate vision consent card;
  no recording/continuous analysis) and screen sharing is a text snapshot +
  optional screenshot via the same consent gate; an ONCE camera grant is consumed
  on preview close/session end/ON_STOP, not before preview starts. Approved
  camera-frame and attachment cloud vision were device-verified on 2026-12-20;
  the camera frame is held only in memory for the pending consent/request. Voice
  can never acknowledge the first-cloud disclosure, and hands-free auto-approval
  stays blocked until it is acknowledged.
- **Cloud path:** the first optional cloud request on any surface must pass the
  one-time on-screen disclosure gate (only explicit acknowledge sets
  `firstCloudDisclosureAcknowledged`; `CloudGateway` also refuses while false).
  Never set that flag from onboarding, enabling cloud, voice or hands-free, and
  keep sensitive/vision per-request consent separate afterward. Relay requests
  are still mock-only without a server key. Direct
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
- **Images/vision:** photo-picker persistence is encrypted; approved cloud vision
  sends at most one ephemeral JPEG and never stores it or adds it to cloud
  history. There is no on-device vision model. Screenshot approval is
  device-verified; camera capture/consent/decline and attachment payloads need
  the remaining checks above. Do not add implicit cloud paths, voice-approved
  vision, continuous capture, or a second image per app request without tests and
  disclosure.
- **Consent:** once/session/always scopes, notification denial, revoke-in-Android-
  Settings for microphone/camera and camera-prompt denial were verified on device.
  Cloud-consent decline/approve is automated in `ChatCloudConsentInstrumentedTest`
  along with three vision tests (decline sends nothing; approve sends exactly one
  image, never persisted; blocked screenshot fails closed locally with no cloud
  request). Vision consent is always separate from voice auto-approve. “remember
  to …”/“don’t forget to …” reminder phrasing stays local after the 2026-12-09
  audit; general non-sensitive prompts still use cloud after the one-time
  first-cloud disclosure (implemented and device-verified 2026-12-23;
  sensitive/vision per-request consent remains the intended policy).
- **Third-party integrations are not connected:** the assistant executes a reviewed
  local command set, but Gmail/Calendar/Photos actions have no connector.
- **Relay hardening is live-verified locally and on a LAN test VM; publicly
  trusted TLS is not yet run:** bearer auth, hashed-client rate/concurrency
  limits, aggregate-only logs and TLS/proxy examples are in place; 17
  fake-upstream Node tests pass, and with the user's key in untracked
  `relay/.env` real Gemini non-stream/SSE/image requests plus a device Chat
  through `adb reverse` with the encrypted token passed on 2026-12-26. On
  2026-12-27 a separate Debian 13 LAN test VM with Caddy internal TLS verified
  HTTPS/HSTS/TLS 1.2+1.3/SSE/image forwarding, 401s, HTTP→HTTPS redirect and
  aggregate-only relay/proxy logs. Phone HTTPS chat through that internal CA was
  verified on 2026-12-27 after adding debug-only trust for user-installed CAs
  (release stays system-CAs-only). Still unverified: a publicly trusted
  TLS/HSTS/SSE deployment on a real hostname, on-device vision through the
  relay and a device UI wrong/missing-token pass. The shared token is one
  credential for all clients (no per-device identity/attestation).
- **No secrets in repo/memory.** If you find one, remove it from history and
  rotate it.

## Safe next changes

1. Phone HTTPS chat through the LAN test VM's Caddy local CA is verified on the
   RMX5250 with the debug build's debug-only user-CA trust (release builds stay
   system-CAs-only). Next, point a real hostname at a reachable host for a
   publicly trusted certificate and verify TLS/HSTS/SSE plus aggregate-only
   logs; optionally verify approved on-device vision through the relay plus a UI
   pass for wrong/missing-token copy. Keep the server `/etc/lucent-relay.env`
   and local `relay/.env` untracked, never print secrets, and rotate
   `RELAY_AUTH_TOKEN` if exposed.
2. Verify password redaction and bounds on a real third-party screen, exercise the
   overlay over a non-Settings app, and test keyguard behavior if a temporary
   secure credential is permitted. Add a small `uiautomator` overlay smoke script
   because the window cannot be screenshotted. Residual wake-word checks:
   false-accept rate in real noise, live-call pausing on device, and successful
   on-device STT on a device whose recognizer binds.
3. Verify system camera capture/return and torch camera-in-use/blocked-hardware
   guidance if available. Voice regression coverage for background pause/resume,
   microphone revocation and TTS failure was completed and device-verified on
   2026-12-20; optionally also exercise Assistant pending-vision discard and
   Assistant TTS-unavailable on device (currently instrumented-tested).
   Optionally exercise the full encrypted export Save-to and import file-picker
   round-trip on a device (instrumented-tested; device UI check only opened and
   canceled the dialog/picker).
4. Exercise OpenAI and Anthropic direct modes with real keys when available
   (Gemini and OpenRouter are verified; mock/SSE/image payload paths cover the
   rest).
5. Obtain a publicly trusted certificate on a real hostname when available and
   verify TLS/HSTS/SSE plus aggregate-only proxy logs; rotate the shared server
   token and re-enter it on devices after any exposure, never printing it.
6. Verify the Quick Settings tile above a secure keyguard if the user permits a
   temporary lock credential; otherwise keep the limitation documented.
7. Deferred product/policy work: on-device vision, localization, AISeal/Nano
   SDKs, legal policy review, screen touch/scroll/pinch automation, and whether
   every general cloud turn needs per-request consent.
8. Keep privacy invariants intact when changing routing or storage.

## Verification etiquette

- Report exact commands and results.
- Distinguish "compiled", "unit tests passed", "lint clean", "device-tested",
  "designed only".
- Never claim feature parity with Gemini, 45+ language Live, on-device vision,
  Nano, AISeal or integrations unless the code and a device prove it. Cloud vision
  is one-shot, consent-gated and limited to one image per explicit request;
  real relay `inline_data` image forwarding has been host-side live-verified
  (local 2026-12-26 and LAN HTTPS test VM 2026-12-27), and phone HTTPS relay
  chat through the VM's internal CA was device-verified on 2026-12-27 with the
  debug build's user-CA trust; on-device vision through the relay is still
  unverified (direct-Gemini screenshot, camera-frame and attachment uploads are
  device-verified).
- Update `CHANGELOG.md` (append), `PROJECT_STATE.md`, and `FEATURES.md` when
  behavior changes.
