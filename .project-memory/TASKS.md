# Tasks

Priorities: **P0** blocks a trustworthy alpha; **P1** important next; **P2**
future. Keep this list ordered. Mark done with a date.

## P0 — correctness and verification

- [x] (2026-12-20) Complete device verification of approved vision uploads on
      the RMX5250 (Android 16): Live camera frame → app consent/Allow once →
      **Ask what camera sees** → camera-frame vision card → **Send image once**
      → real Gemini visual reply (frame content not recorded in docs); neutral
      synthetic photo-picker test image → encrypted attachment → attachment
      vision card → **Send image once** → correct real Gemini answer about
      colors/text. Privacy scan after both: only encrypted app files, no
      JPEG/data-URL markers or synthetic text in `files/`/`cache/`, zero
      image/credential markers in app logcat, empty external app cache, camera
      closed; synthetic test image removed from device/gallery. Real relay
      upstream image forwarding remains unverified (no server key), and
      `GEMINI_API_KEY`-backed relay behavior must still be tested.
- [x] (2026-12-19) Add real one-shot cloud vision and broader system controls:
      vision-specific per-request consent for screenshots (Accessibility
      `canTakeScreenshot`, API 30+ `takeScreenshot`/API 34+
      `takeScreenshotOfWindow`, 2.5 s timeout, fail-closed local text + note),
      on-demand CameraX `ImageCapture` frames and encrypted image attachments;
      ephemeral in-memory `EncodedImage`/`ImageEncoder` JPEGs; provider-native
      image payloads and relay image validation/Gemini `inline_data` with 6 MB
      body; explicit on-screen approval that voice auto-approve/voice “yes”
      cannot bypass. Confirmed torch toggle via `CameraManager`; guided
      Wi-Fi/mobile-data panels and Bluetooth/hotspot/location/airplane-mode
      Settings pages stating the user must tap the switch. Device-verified on
      RMX5250 (Android 16): real Gemini screenshot approval → description, camera
      frame capture → consent → local discard, ONCE re-prompt, torch on/off, Wi-Fi
      panel opened with `wifi_on` unchanged; `assembleDebug`,
      `assembleDebugAndroidTest`, 180 JVM tests, 22 instrumented tests via
      `am instrument`, and `lintDebug` (0 errors, 6 warnings) pass.
- [x] (2026-12-18) Verify the opt-in “Hey Lucent” wake word on the physical
      device (RMX5250, Android 16): Settings disclosure/permission/toggle,
      screen-on/off detection, locked “Unlock to continue” with no command
      capture/activity/recognizer, unlocked overlay wake-listen with the
      on-device-only STT fail-closed notice, pause for another app recording and
      for the open assistant (live-call pause covered by policy tests only),
      Privacy Hub microphone revoke turning wake word off and stopping the
      service, no audio/transcript files, and the then-current 19 instrumented
      tests via `am instrument` with wake word disabled first (now 22 after the
      2026-12-19 vision tests). Fixed the wake-gate
      teardown race found in the pass (`WakeWordService` evaluates the trigger
      while its detecting `AudioRecord` is still active). Live all-data wipe
      was not executed to preserve the saved cloud key; the instrumented seam
      test covers `cancelWakeWord`.
- [ ] Residual wake-word checks: measure false-accept rate in real noise,
      verify live-call pausing on device if a safe test call is permitted, and
      exercise successful on-device recognition on a device whose on-device
      recognizer service binds (the RMX5250's service errors and fails closed).
- [x] (2026-12-17) Add the opt-in “Hey Lucent” wake word: bundled arm64-v8a
      sherpa-onnx v2.0.4 AAR + zh-en KWS model assets, pure `WakeWordPolicy`,
      in-memory `WakeWordRuntime`, `SherpaWakeWordDetector`, `WakeWordService`
      microphone FGS with persistent notification/Turn off and partial wake lock
      while capturing, Settings disclosure/permission flow, Privacy Hub status
      and mic-revoke/wipe cancellation, assistant/overlay wake-listen plumbing
      with locked “Unlock to continue” and silent fallback notification, and
      on-device-only post-wake `SpeechRecognizer`. Added 20 JVM tests (168 total)
      and two instrumented assertions (19 compiled); `assembleDebug`,
      `assembleDebugAndroidTest` and `lintDebug` (0 errors, 6 warnings) pass.
      Device-verified on 2026-12-18 (see the task above).
- [x] (2026-12-04) Complete first `assembleDebug`; manifest merge and Kotlin
      compile errors fixed. APK builds.
- [x] (2026-12-04) Run `testDebugUnitTest`; 17 tests pass. Fixed relay policy to
      use `java.net.URI` so it is testable off-device.
- [x] (2026-12-04) Run `lintDebug`; 0 errors. Fixed Compose `produceState` lint
      error and the API 29 foreground-service type.
- [x] (2026-12-04) Generate and commit the Gradle 8.10.2 wrapper.
- [x] (2026-12-04) Initialize git and create the initial commit.
- [x] (2026-12-11) Rebuild the assistant as a dark frosted-glass bottom sheet and
      add the optional over-app host. `SYSTEM_ALERT_WINDOW` is permission-gated and
      off by default; a special-use FGS hosts the same sheet in a
      `TYPE_APPLICATION_OVERLAY`, with a transparent bridge for picker/permission
      results and an in-Lucent fallback. Screen context reads the app underneath
      by hiding the overlay only for that explicit capture. Device-verified over
      Settings (typing/Gemini reply, chips, mic scope, Live, photo picker, 28
      screen elements, back/close) and the in-app fallback; 96 tests, 0 lint errors.
- [x] (2026-12-22) Verify screen-context privacy on the RMX5250 (Android 16)
      against a neutral third-party test activity (test content not recorded):
      the overlay opened over a non-Settings app with “Over your app · nothing
      is read unless you ask”; cloud-enabled query showed the per-request vision
      consent card and **Keep local** sent nothing; cloud-off query read 7
      elements locally with the password field shown as `[password field]`, the
      typed secret absent and non-password text intact; a 300-node test layout
      returned 171 elements with the truncation notice; `screencap` while the
      overlay was visible was black except the status bar (`FLAG_SECURE`); a
      full-screen Lucent query read no other window (own-UI exclusion). Bounds
      are captured via `getBoundsInScreen` but not exposed in UI. No source
      changes were required; device state restored and the temporary test app,
      reverse and local test server removed. Keyguard behavior remains
      unverified (needs a temporary lock credential).
- [x] (2026-12-09) Add Android-default STT/TTS and per-message Copy/Edit/Speak
      tools to Chat and the Digital Assistant. Voice uses the system
      `SpeechRecognizer`; speech uses the system `TextToSpeech` engine and stores
      nothing. Editing truncates later turns and resubmits. Verified on the
      physical device; 5 new speech tests (96 total).
- [x] (2026-12-09) Remove Speak from user bubbles, add a persistent Auto-speak
      toggle in Chat and the Digital Assistant, and stack the Chat header label
      under the screen indicator. Device-verified new replies speak with the
      toggle on, stay silent with it off, and history is not replayed after a
      relaunch.
- [x] (2026-12-10) Replace the mock Live relay with a hands-free STT/TTS
      conversation loop, add global voice settings (voice-first assistant,
      temporary-vs-saved transcripts, hands-free cloud sends, Auto-speak), make
      the assistant voice-first, add visible phase/mic/TTS indicators, and retire
      the PCM service/bus. Device-verified consent, Listening, routed reply, TTS
      interrupt/resume, auto-listen after TTS, temporary retention, action
      confirmation gating, and voice-first startup.
- [x] (2026-12-12) Rebuild Live as a dark floating voice surface with a
      state-aware 60fps waveform, mute, text mode, expandable transcript and
      tap-to-interrupt barge-in. Add a CameraX preview-only card behind camera
      consent and local screen sharing through `includeScreen`, with a visible
      sharing pill. Device-verified mic consent, Listening/Speaking/Muted,
      mute/unmute, typed reply, interrupt, camera preview/flip, screen-share pill
      and a local screen reply; 104 tests, 0 lint errors.
- [ ] Decide whether to add a true open-microphone barge-in path after measuring
      TTS echo with the device's echo canceller; keep the recognizer off during
      TTS until then.
- [x] (2026-12-19) Camera preview and on-demand capture verified in Live:
      front/rear lens flip and preview teardown after the camera consent flow
      were exercised; **Ask what camera sees** captures one `ImageCapture` frame
      into the one-time vision consent card and **Keep local** discards it.
      Closing the preview consumes an ONCE grant and the next preview re-prompts.
      An approved camera-frame upload from the device was completed on
      2026-12-20 with a real Gemini reply (JVM/MockWebServer payload tests also
      pass; no recording/continuous capture exists).
- [x] (2026-12-20) Add voice safety regression coverage and fixes for
      background pause/resume, pending vision, microphone revocation and TTS
      failure. `VoiceSafety.kt` (`VoiceConsentPolicy`) is shared by Live and the
      assistant so hands-free auto-approval covers non-vision text only and
      spoken “yes” never approves vision; background/leave discards pending
      in-memory vision in both surfaces; backgrounding the assistant clears
      Speaking and suspends voice replies; Live ignores late TTS completion after
      pause; `SpeechPlayback` filters stale callbacks, stops on partial speak
      failure and errors on empty chunks; microphone revocation ends an active
      assistant voice session on START/RESUME. Tests: 5 JVM
      `VoiceConsentPolicyTest` (185 JVM total) and 9 instrumented
      `VoiceSafetyInstrumentedTest` (31 instrumented total across 5 classes).
      Device-verified on RMX5250 (Android 16): Live background pause/resume;
      pending camera-frame vision card under hands-free cloud sends ON did not
      auto-send and was discarded on Home with notice/camera release; Assistant
      background during Listening and Speaking showed “Live mode paused” and
      resumed to Listening; OS `RECORD_AUDIO` revocation stopped the assistant
      flow and relaunch showed no active session (permission restored);
      temporarily disabling both TTS packages produced the visible “Speech
      stopped unexpectedly”/“Speech output is unavailable” notices and ended the
      session (packages and `app.marmalade.tts` restored). Assistant
      pending-vision discard and TTS-unavailable paths remain instrumented-only.
- [x] (2026-12-26) Verify real relay upstream with image forwarding using the
      user's key in untracked `relay/.env`: host-side real Gemini non-stream,
      SSE streaming and `inline_data` image forwarding passed, plus a device
      Chat through `adb reverse tcp:8787 tcp:8787` with the saved encrypted token
      returned a real reply (“Cloud via relay”). Scans of relay log, logcat and
      raw settings showed no token/key/prompt/image/header; device data restored
      byte-for-byte. Still open: on-device vision through the relay and public
      TLS deployment.
- [x] (2026-12-09) Audit the observed malformed reminder-like fallback: general
      prompts use cloud under the one-time disclosure (per-request consent is for
      sensitive categories), and the likely phrasing was a reminder synonym the
      parser missed. Added “remember to …” and “don’t forget to …” reminder
      parsing with a missing-time clarification; device-verified that “remember to
      water the plants” stays local and asks for a time. 17 parser tests. The open
      product question is whether every general cloud turn should ask again.
- [x] (2026-12-05) Verify consent once/session/always scopes on the physical
      device: once was consumed, session ended on a new chat, always persisted
      across restarts. Revoke-in-Android-Settings fail-closed still needs a test.
- [x] (2026-12-17) Verify revoke-in-Android-Settings and Android-permission denial
      fail-closed behavior for microphone and camera (notification denial was
      verified earlier). Revoking mic/camera in Android Settings updated Privacy
      Hub to “Revoked in Android Settings” / “Not granted”. Starting Live with the
      mic revoked stopped at the consent dialog and started nothing. With the OS
      camera permission denied, photo consent -> Android runtime prompt ->
      “Don't allow” stayed in Chat with “Permission was not granted. Nothing was
      captured.” and opened no camera activity. Permissions were restored.
- [x] (2026-12-05) Verify deletion removes chat files, activity and attachment
      ciphertext, and that the UI clears immediately. “All local data” now also
      removes consent and relay settings and returns to onboarding.
- [x] (2026-12-05) Verify Live start, STOP, microphone foreground notification and
      service teardown on Android 16 against the mock relay.
- [x] (2026-12-10) Remove the unused Live PCM transport, FGS microphone
      permission and notification path after replacing it with system STT/TTS.
- [x] (2026-12-05) Run the Node relay (26.14.0) and verify health, mock chat,
      invalid-request 400, live framing and absence of prompt-body logging.
      Size-limit behavior is covered by code review, not an explicit test.
- [x] (2026-12-05) Install and launch the debug APK on a physical Android 16
      device; complete onboarding and verify a local chat reply, Privacy Hub and
      Settings navigation with no crash.
- [x] (2026-12-05) Fix the startup crash in retention
      (`Instant.minus(..., MONTHS)`) with a UTC calendar-month helper and 3
      regression tests; 20 unit tests pass.
- [x] (2026-12-05) Fix cold-start chat data loss: retention now hydrates chat and
      activity archives before purging. Added `RetentionOrderTest` (2 tests);
      22 unit tests pass and a chat survived force-stop/relaunch on device.
- [x] (2026-12-05) Fix “Delete all local data” to wipe encrypted settings and the
      in-memory consent ledger as well as chats, activity and attachments; the app
      returns to onboarding. Verified on device.
- [x] (2026-12-06) Add optional direct providers (OpenRouter, Gemini, OpenAI,
      custom OpenAI-compatible, custom Claude-compatible) with encrypted on-device
      keys, provider-switch key clearing, URL policy, redacted errors and 14
      provider tests. Verified real Gemini output and sensitive consent on device.
- [x] (2026-12-06) Tighten the sensitivity classifier for medication names and
      common health terms without flagging “Spain”/“pillow”; 6 classifier tests.
- [x] (2026-12-07) Render assistant replies as Markdown (tables, lists, code,
      quotes, emphasis, HTTPS links) with no remote image fetch; verified table,
      lists, inline code and a fenced block on the physical device.
- [x] (2026-12-07) Replace manual model-ID entry with a curated dropdown for
      built-in providers, preserve unknown saved models, and keep manual entry
      for custom endpoints. Updated OpenAI reasoning payloads and Anthropic
      sampling/API version; device-verified the Gemini dropdown.
- [x] (2026-12-07) Add the on-device Digital Assistant: deterministic parser,
      action executor, assistant surface, assistant-role request, in-app and
      notification invocation, confirmed side-effecting actions, and 16 parser
      tests. Device-verified app launch, reminders, alarm, timer and corner swipe.
- [x] (2026-12-07) Add encrypted reminders scheduled with WorkManager, a reminder
      notification channel, list/delete, fired-record purge, and inclusion in the
      all-data wipe. Device-verified delivery and notification tap.
- [x] (2026-12-08) Polish the assistant edge cases: ambiguous app names now show a
      label + package chooser (7 matcher tests); reminder notifications are private
      with working Done/Snooze and 24-hour encrypted retention (4 tests); the
      action receiver hydrates the archive before mutating on a cold start; and an
      “Ask Lucent” Quick Settings tile opens the assistant. Device-verified all of
      the above plus notification-permission denial and the saved-reminder warning.
- [x] (2026-12-08) Verify reminder delivery under Doze with the screen off and
      deep idle forced: delivery was deferred until forced idle was released.
- [x] (2026-12-08) Verify notification denial through the Android notification
      settings toggle and the runtime dialog; the reminder saved with an explicit
      “Notifications are off…” warning, and delivery resumed after re-granting
      before the due time.
- [ ] Verify the Quick Settings tile’s locked-device path above a secure keyguard
      if the user permits a temporary lock credential; keep the current limitation
      documented otherwise.
- [x] (2026-12-09) Add provider-native SSE streaming and a collapsible
      reasoning display. Chat and assistant text now grow incrementally; Gemini
      thought parts are shown only when supplied; Stop keeps the partial reply and
      cancels the call; placeholders are excluded from the encrypted archive.
      Added `CloudStreamingTest` (9 tests) and relay SSE mode; 90 unit tests pass.
      Device-verified with a real Gemini key: incremental growth, reasoning
      expand/collapse, Stop mid-stream, and persistence exactly once after a cold
      start. OpenAI/Anthropic reasoning on device and real relay streaming remain
      open.

## P1 — alpha hardening

- [x] (2026-12-14) Add instrumented privacy tests (16) for the consent ledger,
      encryption round-trip and tamper/wrong-key rejection, attachment validation,
      retention ordering and one-tap deletion, using randomized cache roots and
      Keystore aliases. Passed on the physical device via `am instrument`; the
      ViewModel cloud-consent decline flow remains in the manual pass.
- [x] (2026-12-14) Fail-closed device sweep: deny mic/camera prompts, background
      while listening/speaking/camera-on, and revoke Accessibility during screen
      sharing. Fixed the Paused-vs-Muted label, stale notices on background, a mic
      re-check on resume, and added hysteresis to screen-share revocation. No audio,
      frame, screen text or attachment plaintext is stored.
- [x] (2026-12-14) Add GitHub Actions CI for JVM unit tests, lint and debug
      assemble; instrumented tests stay device-only.
- [x] (2026-12-26) Harden the self-hosted relay and Android client with a shared
      bearer token: `RELAY_AUTH_TOKEN` is required at startup (32–512 visible
      ASCII, placeholder rejected), `/v1/chat` and `/v1/live` require
      `Authorization: Bearer` with constant-time SHA-256 comparison while
      `/health` stays unauthenticated; in-memory hashed-client rate limits
      (default 30/60 s, bounded map, bad auth counted) and concurrency caps (16
      global/2 per client chat → `503`/`429`; Live 16/2), 6 MiB body/30 s body
      timeout, `RELAY_HOST=127.0.0.1` default, `RELAY_TRUST_PROXY=1` opt-in last
      `X-Forwarded-For`, placeholder key → mock, aggregate-only logs with no
      prompt/image/token/key/IP leakage; `relay/deploy/Caddyfile`,
      `nginx.conf` and `lucent-relay.service` examples. Android adds encrypted
      `relayAuthToken: Secret` with matching `RelayAuthTokenPolicy`,
      `resolveCloudTarget`/routing refusal when missing/invalid, header-only
      `Authorization: Bearer` in `RelayCloudGateway`, 401/403/429/503 copy, a
      masked Settings token field with save/clear and clearing on provider
      switch/relay clear/insecure-HTTP disable. Tests: 17 Node tests
      (`relay/test/relay.test.mjs`, fake upstream + `ws`), 231 JVM tests
      (`RelayGatewayTest` 7 plus token policy/target/redaction/blocks) and 47
      instrumented tests (including encrypted-at-rest reload). Untracked
      `relay/.env` is mode 0600 with the generated token (never printed) and the
      user's real `GEMINI_API_KEY` added locally; live verification on
      2026-12-26 passed host-side real non-stream/SSE/`inline_data` image
      requests and a device Chat via `adb reverse` with the saved token. A
      separate Debian 13 LAN test VM with Caddy internal TLS was configured and
      HTTPS-verified on 2026-12-27 (TLS 1.2/1.3, HSTS, 401s, real
      non-stream/SSE/image, aggregate-only logs, key-only SSH, LAN ufw). On
      2026-12-27 phone HTTPS relay chat through the VM's Caddy internal CA was
      also verified on the RMX5250 after adding a debug-only network security
      config trusting user-installed CAs (release builds keep system CAs only).
      A publicly trusted TLS host, on-device vision through the relay, a
      device wrong/missing-token UI pass and per-device identity/attestation
      remain open; monitoring stays aggregate-log only.
- [x] (2026-12-23) Add an explicit cloud disclosure screen before the first
      optional request, with relay host/provider, transport, what-is-sent and
      retention statement. `InferenceRouter` gates every cloud path (Chat,
      Digital Assistant, Live) with `CloudDisclosureRequired` until
      `firstCloudDisclosureAcknowledged` is true; only explicit on-screen
      **Acknowledge & send** sets it (enabling cloud, onboarding and voice never
      do), `CloudGateway` also refuses while false, and sensitive/vision requests
      still use their own per-request cards. Added
      `FirstCloudDisclosureInstrumentedTest` (8 tests); 197 JVM and 39
      instrumented tests pass, lint 0 errors/6 warnings; device-verified on the
      RMX5250 (Android 16) against a local mock endpoint with neutral synthetic
      prompts (Chat decline/ack/one-time, per-request sensitive/vision after ack,
      Assistant voice-cannot-acknowledge card; no content recorded). Relay
      server-side testing remains deferred.
- [x] (2026-12-17) Add an instrumented cloud-consent test using the real
      `ChatViewModel` and `AppContainer` with an isolated storage root, injected
      online override and local MockWebServer endpoint: declining sends zero
      requests and records a blocked local turn; approving sends exactly one
      request (no `Authorization` header when the custom key is blank) and records
      the disclosure. All 18 instrumented tests pass via `am instrument`.
- [x] (2026-12-17) Local-model polish: Ollama installed-model picker via `/api/tags`
      for local/private endpoints (device-verified listing and selection),
      relevance filtering for Google News results with a fallback, and fixed
      cancellation so Stop closes an in-flight search or follow-up HTTP call
      (two MockWebServer tests). 148 JVM tests pass.
- [x] (2026-12-23) Add per-message and per-conversation deletion, conversation
      rename/export, and permission-denial “Open settings” polish. Chat messages
      have a confirmed **Delete** (Assistant’s shared row omits it); the history
      sheet’s conversation overflow has **Rename**, **Export** and confirmed
      **Delete**. Deleting cancels in-flight generation/streaming, clears pending
      cloud consent/first-cloud disclosure, removes an emptied thread, resets the
      active view/composer/pending attachment, and deletes encrypted attachments
      no longer referenced anywhere. `ChatRepository` persists rename/delete/
      message-delete; titles normalize to 80 chars. Export builds in memory via
      `ChatExporter` in Markdown (`.md`), JSON (`.json`) and plain text (`.txt`),
      excludes reasoning and streaming placeholders, includes attachment metadata
      only, warns that the export is unencrypted, and hands it to Android’s share
      sheet with no file/storage permission and no new network path. Permission
      denials now show **Open settings** in Chat, Live, Assistant (in-app and
      overlay), Settings wake-word notice and Privacy Hub, with permanent-denial
      copy. Added `ChatExportTest` (6), `ChatMaintenanceTest` (3),
      `PermissionNoticeTest` (2) — 208 JVM tests total — and
      `ChatManagementInstrumentedTest` (4) — 43 instrumented tests across 7
      classes. Offline build/AndroidTest assemble, tests and lint (0 errors,
      6 existing warnings) pass; the RMX5250 UI check opened the conversation
      menu and export/rename dialogs without modifying saved chats. Encrypted
      export with a user passphrase remains the separate P2 item below.
- [ ] Verify accessibility service is not used for automation and document the
      review.
- [ ] Replace the privacy-policy outline placeholders and obtain legal review.
- [x] (2026-12-05) Verify secure-window behavior: `screencap` showed a black
      frame except the status bar because of `FLAG_SECURE`.
- [x] (2026-12-17) Handle configuration changes for the Live/assistant voice loop
      (rotation, process death) without leaving the recognizer or TTS active.
      Rotating the device during a Live listening session ended it cleanly
      (Ready, recognizer/TTS released, no crash); process death kills the process,
      so no recognizer survives. Session resume after rotation is not implemented.
- [x] (2026-12-04) Add notification permission handling to the Live start flow
      (request at first use, continue with OS-only FGS indicator if denied).
- [x] (2026-12-05) Exercise app-to-relay cloud requests from the device in mock
      mode, including the general path and sensitive approve/decline consent.
- [x] (2026-12-06) Exercise a direct Gemini request on device with a real key,
      including the sensitive one-time consent and an attachment staying local.
- [ ] Exercise OpenAI and Anthropic direct modes with real keys, including their
      model dropdowns and payload compatibility. Gemini and OpenRouter are
      device-verified with real keys (`openrouter/free` and a curated free model
      streamed with reasoning, model attribution and no key leakage); OpenAI and
      Anthropic keys were unavailable. The mock/SSE paths are covered for all.
- [x] (2026-12-26) Exercise a real relay upstream after the user added
      `GEMINI_API_KEY` to untracked `relay/.env`: local live verification passed
      (401 without token, real non-stream/SSE/images, device loopback Chat with
      saved token, aggregate-only logs, device data restored).
- [x] (2026-12-27) Deploy the relay + Caddy internal-TLS/systemd hardening on a
      separate Debian 13 LAN test VM: key-only SSH, passwordless sudo, LAN-only
      ufw allowlist, Node 20.19.2/Caddy 2.6.2, dedicated `lucent-relay` user,
      root-only 0600 `/etc/lucent-relay.env` with a fresh server-side token and
      transferred Gemini key (never printed), runtime at `/opt/lucent-relay`,
      Caddy HTTPS with HSTS/6 MB cap/SSE proxy/no access log. Verified HTTPS
      `/health`, 401s, real non-stream/SSE/`inline_data` image, TLS 1.2/1.3
      (1.1 rejected), HTTP→HTTPS 308, external 8787/2019 blocked, and
      aggregate-only logs with no secret/prompt/header/IP leakage. Still open:
      publicly trusted TLS hostname/cert, on-device vision through the relay,
      UI wrong/missing-token copy (phone HTTPS over the internal CA verified
      separately below).
- [x] (2026-12-27) Verify phone HTTPS relay chat on the RMX5250 against the
      Debian LAN test VM: the user installed Caddy's local root CA and entered
      `https://<LAN-IP>` plus the encrypted relay token. The first attempt
      failed before reaching relay because targetSdk 35 ignores user CAs without
      a network security config; added `app/src/debug/AndroidManifest.xml` and
      `app/src/debug/res/xml/network_security_config.xml` to trust system+user
      CAs in debug builds only (release merged manifest has no config; system
      CAs only), with intentional debug lint warnings scoped out. Offline
      `assembleDebug`, `assembleDebugAndroidTest`, `testDebugUnitTest` (231
      tests) and `lintDebug` (0 errors, 6 existing warnings) pass on 2026-12-27;
      the 47 instrumented tests were last run on 2026-12-26 (not re-run after
      this debug-manifest-only change). Chat over HTTPS returned `relay-ok` badged
      “Cloud via relay” (`gemini-3.5-flash-lite`, aggregate relay `status=200`);
      app logcat, encrypted settings, relay journal and Caddy journal scans
      found no token/key/prompt/Authorization/Bearer (only unrelated ColorOS
      `play.googleapis.com` system-logcat telemetry matched `googleapis`), and
      Caddy had zero access-log lines; device data was restored byte-for-byte from the
      pre-test backup (debug APK remains installed), temp files deleted and
      logcat cleared. Still open: publicly trusted hostname certificate,
      on-device vision through the relay, wrong/missing-token UI copy.
- [ ] Complete system-camera capture/return verification (system camera launched;
      shutter review did not return a bitmap during the test). Live CameraX frame
      capture itself is now device-verified through the vision consent card.
- [x] (2026-12-26) Exercise approved cloud-vision uploads for an attached image
      and a Live camera frame on a device, and verify real relay upstream image
      forwarding (direct Gemini camera frame and attachment completed
      2026-12-20; screen-screenshot approval device-verified 2026-12-19; host
      real relay `inline_data` image forwarding live-verified 2026-12-26;
      JVM/MockWebServer payload tests and relay mock validation pass; on-device
      vision through the relay remains unverified).

## P1 — product gaps

- [x] (2026-12-19) Design and implement one-shot cloud vision with explicit
      per-request consent, disclosure, ephemeral image handling, fail-closed
      screenshot behavior, provider payloads and relay validation. On-device
      vision is still absent and stays listed as a separate future gap.
- [ ] Evaluate an on-device vision model with a pinned SDK, device-support matrix
      and failure tests; keep cloud vision one-shot/consent-gated until then.
- [ ] Verify torch failure guidance (camera-in-use, missing flash, OEM block) on
      hardware if available; the direct torch toggle itself is device-verified.
- [ ] Pin a Gemini Nano/ML Kit GenAI preview SDK, implement generation, add
      device-support matrix and failure tests.
- [ ] Implement a reviewed Live upstream bridge with explicit disclosure, language
      metadata, and audio-retention guarantees.
- [ ] Implement OAuth-brokered integrations one at a time (Calendar read first),
      with per-scope consent and an audit trail.
- [ ] Design third-party screen automation behind AISeal + confirmation + dry-run
      preview; the current assistant only launches standard intents and does not
      click or type into another app. Do not ship click injection without review.
- [ ] Add 45+ language metadata and localization for the UI.

## P2 — scale and operations

- [ ] Consider Room/SQLCipher if archives outgrow JSON.
- [x] (2026-12-24) Add encrypted export/import with a user-held passphrase.
      `EncryptedChatExport` builds an AAD-authenticated `.lucent` envelope
      (`lucent-encrypted-chat` v1, PBKDF2-HMAC-SHA256 210,000 iterations,
      AES-256-GCM, random salt/IV) around the sanitized structured export; the
      Export dialog defaults to **Encrypted file (recommended)** with
      passphrase/confirm fields and saves via Android’s `CreateDocument` picker
      (no storage permission; passphrase never stored/recovered), while **Share
      as text** keeps the warning-labeled plaintext flow. Chat history adds
      **Import encrypted conversation** (`OpenDocument`, ≤16 MiB, local
      decryption, fail-closed retryable errors, preview) that creates a new
      encrypted thread with fresh ids, 200-message cap, attachment metadata only
      and `cloudSafe=false`, refusing at the 40-thread limit. Added
      `EncryptedChatExportTest` (11) — then 219 JVM tests — and
      `EncryptedChatExportInstrumentedTest` (3) — then 46 instrumented tests
      across 8 classes (now 231 JVM / 47 instrumented after the 2026-12-26
      relay-auth pass); offline build/assemble/lint pass. Device UI opened/canceled the
      encrypted export dialog and import picker without data changes; full
      picker file round-trip remains optional device verification.
- [ ] Add a formal threat model review and third-party security assessment.
- [ ] Add CI (build, tests, lint, secret scanning, memory validator).
- [ ] Add Play Store data-safety draft and privacy-policy publication.
- [ ] Add accessibility and internationalization audits.

## Definition of done for a task

- Code matches existing style and privacy invariants.
- Tests or a documented manual check exist.
- `PROJECT_STATE.md`, `FEATURES.md` and `CHANGELOG.md` are updated honestly.
- No secrets, PII, prompts or screen content enter the repository or memory.
