# Privacy Invariants and Data Map

## Non-negotiable invariants

1. **Screen content stays local by default and needs its own approval to use
   cloud vision.** Accessibility text snapshots and raw screenshots are held in
   memory only. A screen question returns a local text reply unless cloud is
   enabled, configured and online, a screenshot was captured, and the user taps
   **Send image once** on a vision-specific consent card. Voice auto-approval never
   covers vision. A failed/`FLAG_SECURE`/timed-out/API<30 screenshot fails closed
   to the local text reply with a note; no image-less vision request is sent.
2. **Image/attachment and camera-frame bytes stay on-device unless the user sends
   one for an approved vision request.** Attachments are encrypted at rest. On
   demand, an approved vision request may decrypt/decode one attachment or capture
   one on-demand CameraX frame and encode one ephemeral JPEG in memory; it is sent
   only for that request, never persisted, logged or added to cloud history.
   Declining or closing discards it. There is no on-device vision engine, so with
   cloud off/unconfigured/offline these payloads stay unprocessed with an honest
   explanation.
3. **Sensitive categories never auto-escalate.** With cloud off or unconfigured,
   the request is blocked; with cloud on, a fresh per-request dialog is required.
   The only exception is an explicit **Hands-free cloud sends** opt-in for voice
   turns, which must be visible in Settings next to the global cloud control.
4. **Cloud is off by default.** Two independent controls: cloud enabled + a valid
   HTTPS relay (with a valid relay access token) or configured direct provider.
   HTTP is accepted only for debug loopback or when the user explicitly turns on
   the off-by-default **Allow insecure HTTP** switch for a trusted local
   endpoint; turning it off clears saved HTTP endpoints and any relay token tied
   to one.
5. **Only cloud-safe history is sent.** Local-only replies, screen answers,
   attachment answers and stopped/error messages are excluded. An approved vision
   image/screenshot snapshot is attached only to that final user request and is
   never archived as cloud-safe context.
6. **No prompt, screen text, caption, model output or attachment is logged.**
7. **Activity is metadata only.** Type, label, route, coarse category, timestamp.
8. **Credentials are scoped to one destination.** Relay model keys live only in
   server environment variables. The shared relay access token and an optional
   direct-provider key live only inside the encrypted settings envelope, are
   sent only to their destination (the relay token only as an `Authorization:
   Bearer` header), are never logged or placed in a URL, and are cleared when the
   provider changes (the relay token also on relay clear or when insecure HTTP is
   disabled for a saved `http://` relay).
9. **No training pipeline.** `trainingOptIn` is reserved and always false.
10. **Deletion means deletion.** Content deletion removes encrypted chats,
    activity and attachment ciphertext and refreshes in-memory UI. In Chat,
    deleting a message or conversation cancels in-flight generation/streaming,
    clears pending cloud consent and first-cloud disclosure state, removes an
    emptied thread and deletes encrypted attachments only when no remaining
    message references them. “Delete all local data” also cancels reminder work,
    removes `reminders.enc`, deletes the encrypted settings file and consent
    grants, and returns to onboarding. Fired reminders are the exception only for
    24 hours, so notification actions can find them; they are then purged.
11. **Assistant commands stay local.** `AssistantCommandParser` runs on-device;
    command text is never sent to a model unless the parser returns
    `AskAssistant`, which then follows the normal router/consent rules. Reminder
    text is encrypted at rest and only an opaque id is handed to WorkManager.
12. **Assistant actions are explicit.** Low-risk intents (app, Settings, camera,
    web search) launch directly; reminders, alarms, timers, navigation and the
    dialer require confirmation. Ambiguous app names require an explicit
    label/package choice, never a silent first match. Alarms/timers use
    `EXTRA_SKIP_UI=true` only after Lucent's confirmation.
13. **Voice audio is transient and fails closed.** `SpeechRecognizer` audio and
    `TextToSpeech` output are handled by Android's system services; Lucent never
    writes audio, recordings or synthesized speech to disk. Voice transcripts are
    memory-only unless the user turns on both history and **Save voice
    conversations**, in which case the text joins the same encrypted Chat
    archive. Leaving Live or the assistant stops the recognizer and speech;
    backgrounding pauses Live, clears the assistant's Speaking state and stops
    TTS, and discards any pending in-memory vision card. Late TTS completion
    callbacks after stop/background are ignored. Microphone revocation ends an
    active voice session/dictation on resume (and an OS restart fails closed),
    and TTS unavailable/error ends the session with a visible notice. Voice
    transcripts and spoken “yes” never approve a pending cloud vision card, and
    hands-free auto-approval covers non-vision text only.
14. **Reminder notifications are private by default.** The lock screen sees only
    “Reminder / Unlock to view”; the text is in the private notification. Done and
    Snooze act without opening the conversation. The Quick Settings tile uses
    `unlockAndRun`, so assistant content is not shown above the keyguard.
15. **Wake word is opt-in, memory-only and local-only.** The bundled
    sherpa-onnx “Hey Lucent” detector is off by default and requires the
    Settings disclosure, microphone consent as Allow always, Android
    `RECORD_AUDIO` and (API 33+) notification permission. Audio is converted to
    floats in memory and discarded; no recording, transcript, account, API key
    or network request is involved. Listening pauses during calls, other-app
    recording, assistant visibility or missing permission. A locked wake posts
    a public “Unlock to continue” notification and captures no command audio.
    After wake, `SpeechRecognizer` is created on-device-only and fails closed if
    unavailable; there is no network fallback. Device-verified 2026-12-18: the
    locked prompt captured no command audio and started no recognizer/activity,
    other-app microphone and open-assistant pauses stopped capture, and no
    audio/transcript files were written.
16. **Over-app presentation is opt-in and non-invasive.** The overlay requires
    Android's per-app Display over other apps permission and an off-by-default
    setting; either being absent keeps the sheet inside Lucent. The overlay window
    is `FLAG_SECURE`, shows a generic ongoing notification, and does not read the
    app underneath. A screen read still requires an explicit screen chip; only
    then is the overlay hidden briefly so the AccessibilityService can read the
    topmost non-Lucent application window and optionally capture one screenshot,
    and the result is memory-only until a separate vision approval sends it.
17. **Vision consent is explicit and per request.** `InferenceRouter` never
    returns plain `Cloud` for a screenshot, camera frame or attachment; it returns
    `CloudConsentRequired` only when cloud is enabled, configured and online, with
    a disclosure naming the payload, destination, transport, one-time memory
    retention and exclusion from future context. Voice auto-approve, voice “yes”
    and other implicit gates cannot approve it; only the on-screen dialog does.
    Only one vision consent is pending at a time.
18. **Device controls are confirmed and honest.** Torch is toggled directly via
    `CameraManager.setTorchMode` only after the confirmation card. Wi-Fi, mobile
    data, Bluetooth, hotspot, location and airplane mode open the closest official
    panel/Settings page and state that the user must tap the switch and nothing
    was changed automatically. No `WRITE_SETTINGS`, `BLUETOOTH_CONNECT`,
    `NEARBY_WIFI_DEVICES`, location or broad-package permission is requested.
19. **The first optional cloud request requires an explicit one-time on-screen
    disclosure.** `PrivacySettings.firstCloudDisclosureAcknowledged` defaults to
    false; the legacy `cloudDisclosureAcknowledged` JSON key is ignored so existing
    installs see it once. `InferenceRouter` returns `CloudDisclosureRequired` for
    every optional cloud path on Chat, Digital Assistant and Live until it is
    true, naming the active destination (relay host or direct provider),
    transport, what is sent and retention; `CloudGateway.complete`/`stream` also
    refuse while false. Only the explicit on-screen **Acknowledge & send** action
    sets the flag; enabling cloud, onboarding, hands-free voice and spoken “yes”
    never acknowledge it (`VoiceConsentPolicy.canVoiceAcknowledgeFirstCloudDisclosure()
    = false`). Declining sends nothing and keeps the flag false; after
    acknowledgement, sensitive categories and vision still require their own
    per-request consent cards with payloads preserved.
20. **Export is explicit and local; encrypted by default, plaintext only with a
    warning.** A conversation export runs only when the user chooses **Export**.
    The default **Encrypted file (recommended)** mode requires a confirmed
    non-blank passphrase (`validateNewPassphrase`), builds a versioned
    `lucent-encrypted-chat` JSON envelope (PBKDF2-HMAC-SHA256, 210,000 iterations,
    random 16-byte salt, AES-256-GCM with random 12-byte IV and 128-bit tag, AAD
    binding format/version/KDF/iterations/cipher/salt) around the sanitized
    structured JSON export, and hands only ciphertext bytes to Android’s **Save
    to** picker (`CreateDocument`) with `lucent-<slug>-YYYY-MM-DD.lucent` and no
    storage permission, `FileProvider` or network path. Lucent never stores,
    displays or recovers the passphrase; passphrase `CharArray`s, derived key
    bytes and plaintext buffers are cleared after use. **Share as text** formats
    Markdown/JSON/plain text in memory only after an explicit unencrypted-copy
    warning and hands text to Android’s share sheet. Both modes exclude provider
    reasoning and streaming placeholders and include attachment metadata only —
    never image bytes; neither writes plaintext to app storage.
21. **Import is local, fail-closed and non-destructive.** **Import encrypted
    conversation** in the Chat history sheet reads a user-picked file (≤16 MiB)
    into memory, asks for the passphrase, and decrypts only on-device. Wrong
    passphrases and any tampered header/IV/salt/ciphertext fail closed with
    “Couldn’t decrypt this file. Check the passphrase and try again.” and import
    nothing; repeated attempts are allowed and nothing is logged. A successful
    decryption shows a title/message-count preview before confirmation. Import
    creates a new encrypted thread with fresh thread/message/attachment ids,
    strips reasoning/streaming state, caps at 200 messages, keeps attachment
    metadata only with new ids (local blobs are never linked/restored), forces
    `cloudSafe=false` so imported text never enters future cloud context, refuses
    at the 40-conversation limit instead of evicting existing chats, and clears
    passphrase and file byte buffers after use.

## Data categories

| Category | Examples | Allowed path |
|---|---|---|
| Screen | visible text, controls, optional screenshot | Local text by default; screenshot cloud vision only after cloud opt-in + per-request explicit approval |
| Image | camera frame / photo attachment | Encrypted at rest; one ephemeral JPEG to cloud vision only after cloud opt-in + per-request explicit approval; otherwise local/unprocessed |
| Messages | email/DM drafts | Sensitive: local or per-request cloud |
| Health | symptoms, medication | Sensitive: local or per-request cloud |
| Finance | bank, payment, salary | Sensitive: local or per-request cloud |
| Contacts | names, phone numbers | Sensitive: local or per-request cloud |
| Location | address, GPS | Sensitive: local or per-request cloud |
| Notes | journal, personal notes | Sensitive: local or per-request cloud |
| Assistant commands | app names, reminder text, destinations, numbers | Local only; reminders encrypted at rest |
| General | public/how-to questions | Local demo or opt-in cloud after the one-time first-cloud disclosure |
| Voice transcript | recognized speech, spoken reply text | Memory only by default; encrypted Chat only with history + save-voice enabled; no audio stored |
| Wake-word audio | 16 kHz PCM16 microphone buffer for “Hey Lucent” detection | Memory only; never stored, logged or uploaded; processed by the bundled on-device model while the opt-in foreground service is listening |
| Exported conversation | encrypted `.lucent` file or unencrypted Markdown/JSON/plain text of one thread plus attachment metadata | Encrypted by default with a user-held passphrase via Android’s Save-to picker (passphrase never stored/logged; no storage permission or network path); plaintext Share-as-text only after an explicit warning; never written to app storage, never includes reasoning, streaming placeholders or attachment bytes; the recipient controls any shared copy |
| Imported conversation | decrypted `.lucent` payload after local passphrase entry and preview | Read from the user-picked file (≤16 MiB) into memory, stored only in Lucent’s encrypted chat archive after confirmation as a new thread with fresh ids, attachment metadata only, 200-message cap and `cloudSafe=false`; passphrase/file buffers cleared; wrong passphrase/tamper imports nothing |

## Consent scopes

| Scope | Lifetime | Revocation |
|---|---|---|
| Once | consumed when protected work starts | automatic |
| This chat | until new chat/end session | manual or session end |
| Always | until revoked | Privacy Hub or Android Settings |
| First-cloud disclosure | once per install/settings reset until explicitly acknowledged | explicit on-screen acknowledgement only; all-data wipe resets settings |
| Vision payload (screenshot / camera frame / attachment) | one pending request, explicit approval only; never persisted or added to history | decline, leaving the screen/backgrounding, or session end discards it |

`canUse()` requires both an app grant and the Android permission. Revoking either
fails closed. First-cloud acknowledgement is separate from app-level mic/camera
grants, per-request sensitive consent and vision approval; it is never
auto-approved by voice or hands-free sends. Vision approval is separate from
app-level mic/camera grants and from **Hands-free cloud sends**.

## Storage map

- `privacy-settings.enc` — settings, always-grants, relay origin, the relay
  access token, and an optional direct-provider key. The whole envelope is
  AES-256-GCM encrypted; no plaintext credential is written (verified by
  `relayTokenIsEncryptedAtRestAndSurvivesReload`).
- `chats.enc` — threads/messages, encrypted, only if history is enabled. Saved
  voice turns use the same archive and honor the same retention/deletion rules.
- `activity.enc` — metadata archive, encrypted, capped 500 entries.
- `attachments/<id>.enc` — per-image AES-GCM ciphertext. Decrypted/encoded to an
  ephemeral JPEG only for an approved vision request; the original stays
  encrypted and unmodified.
- Screenshots and camera frames — memory only for one pending request/consent.
  No file, log, activity or chat-history write. `EncodedImage.toString()` redacts
  the base64 payload.
- Exported conversations — the encrypted `.lucent` file is written only where the
  user chooses in Android’s **Save to** picker (`CreateDocument`), never to app
  storage; the passphrase is never stored and cannot be recovered. Plaintext
  Share-as-text stays in memory for the share-sheet handoff; `ChatExporter` writes
  no file and includes no attachment bytes. Android and the app/person the user
  shares to control any unencrypted copy.
- Imported conversations — the user-picked `.lucent` file is read into memory,
  decrypted in memory, and stored only in `chats.enc` after explicit preview
  confirmation with fresh ids and attachment metadata only. No export/import
  file, passphrase or decrypted payload is logged or written elsewhere.
- `reminders.enc` — reminder text, trigger time and fired state; encrypted. Only
  an opaque id goes to WorkManager. Fired records are retained for 24 hours so
  notification Done/Snooze survive a process restart, then purged.
- Keystore aliases — per-file AES-256 keys; StrongBox preferred, fallback allowed.
- Backups/device transfer — disabled.
- Screenshots/recents — blocked by `FLAG_SECURE`.

## Network map

- `POST https://<relay>/v1/chat` with `Authorization: Bearer <relay access
  token>` — only after policy, the one-time first-cloud acknowledgement and
  explicit consent where required. The token is validated (32–512 visible ASCII)
  before any request and is never placed in a URL or log. An approved vision
  request adds one image (max 4 protocol allowance; JPEG/PNG/WebP/GIF valid
  base64, ≤2,000,000 base64 chars each, ≤4,000,000 total, body ≤6 MB) to the
  final user message; the relay forwards it to Gemini as `inline_data`. On the
  server, `/health` is unauthenticated metadata only; `/v1/chat` and `/v1/live`
  require bearer auth and are limited per hashed client key with bounded
  in-memory counters. Logs are aggregate-only (`route`, `status`,
  `durationMs`, rejection reason). Android debug builds opt into a debug-only
  network security config trusting user-installed CAs in addition to system CAs
  for private LAN/internal-TLS testing; release builds trust system CAs only.
- The legacy `WSS /v1/live` relay endpoint is unused by the app; voice uses
  Android's system speech services, which may have their own network behavior.
- Direct mode (opt-in): `POST https://<provider>/...` to the selected
  OpenAI-compatible, Anthropic or Gemini endpoint, with the same first-cloud
  disclosure and consent rules (or a user-enabled HTTP local endpoint). An
  approved vision request carries one
  image as an OpenAI data URL, Anthropic base64 source or Gemini `inline_data`.
- Local Ollama admin (only for local/private custom endpoints; no prompt, history
  or key): `GET <origin>/api/tags` when the user taps **Load installed models**,
  and a best-effort `POST <origin>/api/generate` with `keep_alive: 0` when the
  model ID changes. Public hosts are refused.
- Local web search (off by default, custom OpenAI-compatible endpoints only, and
  only when the model requests the `web_search` tool): query-only requests to
  Wikipedia's search API and Google News RSS leave the device directly; results
  are labelled untrusted and capped. No prompt, key or device identifier is sent.
- Wake word: no network destination at all. Detection uses the bundled
  sherpa-onnx model in `assets/wake/`; the post-wake recognizer is created with
  `createOnDeviceSpeechRecognizer` / `EXTRA_PREFER_OFFLINE` and fails closed
  when on-device recognition is unavailable.
- No other network destinations. No analytics, ads, crash reporting, fonts or
  remote config. Screen content, images and attachments use only the explicit
  one-time vision approval path above, never ordinary cloud chat, history or
  background requests.
- Assistant actions leave Lucent through standard Android intents (for example a
  browser for web search or a maps app for navigation). Those apps have their own
  privacy policies; Lucent does not add a network path for the command itself.
- Reminder notifications are rendered by Android and are private on the lock
  screen: the public version says only “Reminder / Unlock to view”. Done/Snooze
  perform local store and WorkManager changes only.
- Markdown rendering is local: image syntax is shown as alt text and never
  fetched, and only HTTPS links are clickable.

## User controls

- Privacy Hub: active indicators, permission scopes, revoke, screen access,
  history toggle, training status (locked off), auto-delete, clear activity,
  delete chats, delete all (including reminders), cloud toggle/disclosure.
- Chat history: per-message confirmed Delete; per-conversation Rename, Export
  (encrypted `.lucent` by default via Save-to picker, or plaintext Share as text
  with an unencrypted-copy warning) and confirmed Delete with orphaned encrypted
  attachments removed; **Import encrypted conversation** opens a `.lucent` file
  through the system picker, asks for the passphrase and previews before adding a
  new thread. Permission-denial notices across Chat, Live, Assistant, Settings
  wake word and Privacy Hub offer **Open settings**.
- Settings: relay origin or direct provider, encrypted key entry/clear, curated
  model dropdown (manual model/base URL for custom endpoints), assistant role
  status/request, open assistant, end session, build/status disclosure.
- Digital Assistant: confirmation cards for reminders, alarms, timers, navigation,
  dialer, flashlight and system controls; ambiguity chooser for app names;
  reminder list with per-item delete; private reminder notifications with
  Done/Snooze; “Ask Lucent” Quick Settings tile; local-only command parsing.
- Voice: backgrounding Live pauses the session; backgrounding the assistant
  clears Speaking/TTS; leaving either surface or backgrounding discards a pending
  in-memory vision card; microphone revocation ends active voice/dictation; TTS
  failure ends the session with a visible notice. Voice cannot approve vision.
- First cloud request: a one-time on-screen card on Chat, Digital Assistant or
  Live naming the active destination, transport, what is sent and retention;
  **Acknowledge & send** vs **Keep local**. Voice cannot acknowledge it, and
  declining sends nothing while keeping the flag false.
- Vision: a separate on-screen consent card for one screenshot, camera frame or
  attachment, showing the payload, destination, transport and one-time use;
  **Send image once** vs **Keep local**. Closing the sheet/Live or backgrounding
  discards the pending image.
- Onboarding: local/cloud explanation and initial defaults (never acknowledges
  the first-cloud disclosure).

## Known privacy gaps

- Relay operator logs and upstream model-provider retention are outside app
  control; disclosure says so. In direct mode the selected provider's terms and
  retention apply, and the provider sees the device's network address. The
  relay's shared bearer token is a single credential for all clients (no
  per-device identity/attestation): rotate it in `RELAY_AUTH_TOKEN` and on each
  device; the operator must keep TLS 1.2+ termination at the reverse proxy and
  ensure proxy logs omit Authorization headers and full IPs. Local live
  verification on 2026-12-26 confirmed that relay request logs, app logcat and
  the raw `privacy-settings.enc` file contained no token, API key,
  Authorization/Bearer header, prompt marker or image data. A separate Debian
  13 LAN test VM with Caddy internal TLS was verified on 2026-12-27: HTTPS
  `/health`, 401s, real Gemini non-stream/SSE/image requests, TLS 1.2/1.3,
  HSTS, HTTP→HTTPS redirect, key-only SSH, LAN-scoped ufw and aggregate-only
  relay/Caddy logs (zero access-log lines; no token/key/prompt/header/upstream
  URL/client IP found). Phone HTTPS relay chat through that internal CA was
  verified on the RMX5250 on 2026-12-27 after adding debug-only trust for
  user-installed CAs (release builds stay system-CAs-only); app logcat,
  encrypted settings, relay journal and Caddy journal scans found no secret or
  prompt/header leakage and no app-originated upstream URL (only unrelated
  ColorOS system-logcat telemetry matched `googleapis`); device data was
  restored byte-for-byte.
  Publicly trusted TLS on a real hostname, on-device vision through the relay
  and a device UI wrong/missing-token pass remain unverified.
- Device compromise or a malicious enabled accessibility service is outside the
  threat model.
- Over-app screen capture hides Lucent's overlay for the explicit read. A user may
  see a brief flash of the app underneath, and an OEM may gate or hide overlay
  windows differently. There is still no background capture, shortcut trigger or
  area selection; overlay over a non-Settings app and password redaction on a
  third-party screen were device-verified on 2026-12-22 (redacted value,
  truncated long snapshots, own-UI excluded, `FLAG_SECURE` verified), while
  keyguard
  behavior remains unverified. Screenshots require Android 11+; protected,
  timed-out or otherwise unavailable captures fail closed to the local text note.
- Vision is one-shot cloud vision only: there is no on-device vision model, no
  continuous analysis, no video and no multi-image request from the app. An
  approved image leaves the device for the selected provider/relay and is subject
  to that operator's retention; the app never archives the image in chat history.
  The relay's image validation/mock path is tested, and real host-side
  `inline_data` forwarding to Gemini was live-verified locally on 2026-12-26
  and over HTTPS on the LAN test VM on 2026-12-27; an approved on-device image
  through the relay remains unverified. The
  2026-12-19/2026-12-20 device passes approved
  real Gemini screen-screenshot, on-demand Live camera-frame and encrypted
  attachment uploads (**Send image once**) and a camera-frame **Keep local**
  discard, with no plaintext image bytes, data-URL markers or synthetic text
  appearing in app storage, logs or extra attachments afterward.
- System controls are limited by Android: only the camera torch can be toggled
  directly. Wi-Fi, mobile data, Bluetooth, hotspot, location and airplane mode
  open system panels/Settings pages; the user must tap the switch. A camera-in-use
  or OEM-blocked torch reports failure without claiming a change. Screen
  touch/scroll/pinch automation is deliberately not implemented.
- Wake-word path behavior, locked/unlocked handling, pause conditions, mic-revoke
  stop and no-storage were verified on the RMX5250 on 2026-12-18. False-accept
  rate in real noise, live-call pausing on device (policy-tested only) and
  successful on-device wake STT on a device whose recognizer binds remain
  unverified; the bundled model is an upstream open-source zh-en KWS model whose
  training-data provenance is not separately documented (see
  `THIRD_PARTY_NOTICES.md`). Only arm64-v8a devices are supported by the bundled
  runtime.
- Encrypted export uses a user-held passphrase and standard JCA primitives
  (PBKDF2-HMAC-SHA256, 210,000 iterations, AES-256-GCM); the envelope header
  (format/version/KDF/iterations/cipher/salt) is cleartext but authenticated via
  AAD. Passphrase strength is the user's responsibility; Lucent stores neither
  the passphrase nor recovery data, and a lost passphrase cannot be recovered.
  Plaintext **Share as text** exports remain intentionally unencrypted and leave
  Lucent’s encrypted storage once the user confirms Share; the share-sheet
  recipient and Android clipboard/recents may retain or expose that copy.
  Imported conversations and attachment metadata are written to Lucent’s
  encrypted archive only after preview confirmation; attachment bytes are never
  restored.
- No independent security audit, penetration test, or legal review.
- Privacy policy is an outline with placeholders, not publishable legal text.
- Reminder notifications are private on the lock screen, but there is no
  per-reminder visibility toggle or custom snooze duration. WorkManager may
  deliver late under Doze (verified once on the test device). Secure-keyguard
  behavior of the Quick Settings tile is unverified on this device.
- A malformed reminder-like command was once observed reaching cloud without a
  visible per-request consent dialog; reproduce and audit the fallback path before
  treating assistant fallthrough as consent-safe.

## Contributor checklist

- [ ] Does this change add a new network destination? If yes, stop and review.
- [ ] Can backgrounding, leaving a surface, microphone revocation, a late TTS
      callback, or a spoken “yes” approve or send vision, leave a microphone or
      speaker active, or leave the sheet stuck in Speaking? Enforce
      `VoiceConsentPolicy`, discard pending in-memory images, clear Speaking/TTS
      and fail closed on revoked permission or TTS failure.
- [ ] Can enabling cloud, onboarding, a spoken “yes”, hands-free auto-approval
      or any implicit path set `firstCloudDisclosureAcknowledged` or bypass the
      first-cloud disclosure gate? Only the explicit on-screen acknowledge action
      may set it, and `CloudGateway` must still refuse while false.
- [ ] Does it include screen/image data in ordinary cloud context, or send a
      screenshot/camera frame/attachment without cloud opt-in + explicit
      per-request consent + a non-null image + disclosure and without voice
      auto-approval? If yes, reject.
- [ ] Does the new vision path keep screenshots/frames/decoded attachments out of
      disk, logs, activity and chat history, discard on decline/leave, and fail
      closed when capture is unavailable? If not, reject.
- [ ] Does it log prompt/output/screen/audio? If yes, reject.
- [ ] Does deletion remove orphaned attachment ciphertext only after checking
      remaining threads, and clear pending consent/disclosure state? Does export
      default to passphrase-encrypted `.lucent` through Android’s Save-to picker
      (passphrase never stored/logged, random salt/IV, AAD-bound header, no
      storage permission/network path) and keep plaintext Share-as-text in memory
      behind an explicit warning? Do both exclude reasoning, streaming placeholders
      and image bytes? Does import fail closed on wrong passphrase/tamper with no
      partial import, create fresh ids, keep attachment metadata unlinked, set
      `cloudSafe=false`, avoid evicting existing chats, and never log or persist
      the passphrase or plaintext file bytes?
- [ ] Does wake-word code stay off by default, memory-only, paused on
      calls/other recording/assistant visibility/locked device, and on-device
      only after wake? If not, reject.
- [ ] Does Markdown or rich text introduce a remote fetch? Reject; render locally
      and keep image syntax as text.
- [ ] Does it store a secret or personal identifier? Reject, except the reviewed
      encrypted direct-provider key and reminder paths; never log or URL-encode
      the key, and keep reminder text encrypted.
- [ ] Does an assistant action change device state without confirmation, claim a
      radio/location toggle it cannot perform, or add a broad package-visibility/
      alarm/write-settings/Bluetooth/location permission? Reject and review.
- [ ] Does it claim on-device vision, screen automation, or relay image/upstream
      behavior beyond what was actually verified? Reject or mark honestly.
- [ ] Does it update the consent UI, tests and memory? If not, incomplete.
