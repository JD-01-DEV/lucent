# Privacy Invariants and Data Map

## Non-negotiable invariants

1. **Screen content stays on-device.** No network call may include it. Raw screen
   snapshots are in memory only.
2. **Image/attachment bytes stay on-device.** They are encrypted and never sent to
   cloud in this build.
3. **Sensitive categories never auto-escalate.** With cloud off or unconfigured,
   the request is blocked; with cloud on, a fresh per-request dialog is required.
   The only exception is an explicit **Hands-free cloud sends** opt-in for voice
   turns, which must be visible in Settings next to the global cloud control.
4. **Cloud is off by default.** Two independent controls: cloud enabled + a valid
   HTTPS relay or configured direct provider. HTTP is accepted only for debug
   loopback or when the user explicitly turns on the off-by-default **Allow
   insecure HTTP** switch for a trusted local endpoint; turning it off clears
   saved HTTP endpoints.
5. **Only cloud-safe history is sent.** Local-only replies, screen answers,
   attachment answers, stopped/error messages are excluded.
6. **No prompt, screen text, caption, model output or attachment is logged.**
7. **Activity is metadata only.** Type, label, route, coarse category, timestamp.
8. **Keys are scoped to one destination.** Relay keys live only in server
   environment variables. An optional direct-provider key lives only inside the
   encrypted settings envelope, is sent only to that provider, is never logged or
   placed in a URL, and is cleared when the provider changes.
9. **No training pipeline.** `trainingOptIn` is reserved and always false.
10. **Deletion means deletion.** Content deletion removes encrypted chats,
    activity and attachment ciphertext and refreshes in-memory UI. “Delete all
    local data” also cancels reminder work, removes `reminders.enc`, deletes the
    encrypted settings file and consent grants, and returns to onboarding. Fired
    reminders are the exception only for 24 hours, so notification actions can
    find them; they are then purged.
11. **Assistant commands stay local.** `AssistantCommandParser` runs on-device;
    command text is never sent to a model unless the parser returns
    `AskAssistant`, which then follows the normal router/consent rules. Reminder
    text is encrypted at rest and only an opaque id is handed to WorkManager.
12. **Assistant actions are explicit.** Low-risk intents (app, Settings, camera,
    web search) launch directly; reminders, alarms, timers, navigation and the
    dialer require confirmation. Ambiguous app names require an explicit
    label/package choice, never a silent first match. Alarms/timers use
    `EXTRA_SKIP_UI=true` only after Lucent's confirmation.
13. **Voice audio is transient.** `SpeechRecognizer` audio and `TextToSpeech`
    output are handled by Android's system services; Lucent never writes audio,
    recordings or synthesized speech to disk. Voice transcripts are memory-only
    unless the user turns on both history and **Save voice conversations**, in
    which case the text joins the same encrypted Chat archive. Leaving Live or
    the assistant stops the recognizer and speech.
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
    topmost non-Lucent application window, and the snapshot is memory-only.

## Data categories

| Category | Examples | Allowed path |
|---|---|---|
| Screen | visible text, controls | Local only |
| Image | camera/photo attachment | Local encrypted only |
| Messages | email/DM drafts | Sensitive: local or per-request cloud |
| Health | symptoms, medication | Sensitive: local or per-request cloud |
| Finance | bank, payment, salary | Sensitive: local or per-request cloud |
| Contacts | names, phone numbers | Sensitive: local or per-request cloud |
| Location | address, GPS | Sensitive: local or per-request cloud |
| Notes | journal, personal notes | Sensitive: local or per-request cloud |
| Assistant commands | app names, reminder text, destinations, numbers | Local only; reminders encrypted at rest |
| General | public/how-to questions | Local demo or opt-in cloud |
| Voice transcript | recognized speech, spoken reply text | Memory only by default; encrypted Chat only with history + save-voice enabled; no audio stored |
| Wake-word audio | 16 kHz PCM16 microphone buffer for “Hey Lucent” detection | Memory only; never stored, logged or uploaded; processed by the bundled on-device model while the opt-in foreground service is listening |

## Consent scopes

| Scope | Lifetime | Revocation |
|---|---|---|
| Once | consumed when protected work starts | automatic |
| This chat | until new chat/end session | manual or session end |
| Always | until revoked | Privacy Hub or Android Settings |

`canUse()` requires both an app grant and the Android permission. Revoking either
fails closed.

## Storage map

- `privacy-settings.enc` — settings, always-grants, relay origin, and an optional
  direct-provider key. The whole envelope is AES-256-GCM encrypted; no plaintext
  key is written.
- `chats.enc` — threads/messages, encrypted, only if history is enabled. Saved
  voice turns use the same archive and honor the same retention/deletion rules.
- `activity.enc` — metadata archive, encrypted, capped 500 entries.
- `attachments/<id>.enc` — per-image AES-GCM ciphertext.
- `reminders.enc` — reminder text, trigger time and fired state; encrypted. Only
  an opaque id goes to WorkManager. Fired records are retained for 24 hours so
  notification Done/Snooze survive a process restart, then purged.
- Keystore aliases — per-file AES-256 keys; StrongBox preferred, fallback allowed.
- Backups/device transfer — disabled.
- Screenshots/recents — blocked by `FLAG_SECURE`.

## Network map

- `POST https://<relay>/v1/chat` — only after policy + explicit consent.
- The legacy `WSS /v1/live` relay endpoint is unused by the app; voice uses
  Android's system speech services, which may have their own network behavior.
- Direct mode (opt-in): `POST https://<provider>/...` to the selected
  OpenAI-compatible, Anthropic or Gemini endpoint, with the same consent rules
  (or a user-enabled HTTP local endpoint).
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
  remote config. Screen content, images and attachments never use any of these.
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
- Settings: relay origin or direct provider, encrypted key entry/clear, curated
  model dropdown (manual model/base URL for custom endpoints), assistant role
  status/request, open assistant, end session, build/status disclosure.
- Digital Assistant: confirmation cards for reminders, alarms, timers, navigation
  and the dialer; ambiguity chooser for app names; reminder list with per-item
  delete; private reminder notifications with Done/Snooze; “Ask Lucent” Quick
  Settings tile; local-only command parsing.
- Onboarding: local/cloud explanation and initial defaults.

## Known privacy gaps

- Relay operator logs and upstream model-provider retention are outside app
  control; disclosure says so. In direct mode the selected provider's terms and
  retention apply, and the provider sees the device's network address.
- Device compromise or a malicious enabled accessibility service is outside the
  threat model.
- Over-app screen capture hides Lucent's overlay for the explicit read. A user may
  see a brief flash of the app underneath, and an OEM may gate or hide overlay
  windows differently. There is still no background capture, shortcut trigger or
  area selection; password redaction on a real third-party screen and keyguard
  behavior remain unverified.
- Wake-word hardware behavior and false-accept rate in noise are not yet
  verified on the physical device; the bundled model is an upstream open-source
  zh-en KWS model whose training-data provenance is not separately documented
  (see `THIRD_PARTY_NOTICES.md`). Only arm64-v8a devices are supported by the
  bundled runtime.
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
- [ ] Does it include screen/image data in cloud context? If yes, reject.
- [ ] Does it log prompt/output/screen/audio? If yes, reject.
- [ ] Does wake-word code stay off by default, memory-only, paused on
      calls/other recording/assistant visibility/locked device, and on-device
      only after wake? If not, reject.
- [ ] Does Markdown or rich text introduce a remote fetch? Reject; render locally
      and keep image syntax as text.
- [ ] Does it store a secret or personal identifier? Reject, except the reviewed
      encrypted direct-provider key and reminder paths; never log or URL-encode
      the key, and keep reminder text encrypted.
- [ ] Does an assistant action change device state without confirmation, or add a
      broad package-visibility/alarm permission? Reject and review.
- [ ] Does it update the consent UI and memory? If not, incomplete.
