# Lucent

A privacy-first Android assistant built in Kotlin and Jetpack Compose. Lucent
keeps sensitive work on-device, exposes every data path, and makes cloud use an
explicit, revocable exception.

> **Developed by AI:** Lucent is built by an AI coding agent (OpenCode) under
> human direction and review. Human maintainers remain responsible for releases,
> security reviews and privacy decisions.

> **Alpha status:** the debug APK builds, 219 JVM tests pass and 46 instrumented
> tests pass on device, and a broad feature pass has run on a physical Android
> 16 device as of 2026-12-24, including chat message/conversation deletion,
> conversation rename, passphrase-encrypted `.lucent` export/import and
> unencrypted Markdown/JSON/plain-text share-sheet export,
> permission-denial **Open settings** actions, real Gemini and OpenRouter
> output through optional direct API keys, real one-shot Gemini vision (screen screenshot,
> on-demand Live camera frame and encrypted attachment) after explicit
> per-request consent, an explicit one-time first-cloud disclosure gate across
> Chat, Digital Assistant and Live (naming destination, payload and retention;
> device-verified against a local mock endpoint), voice safety checks
> (background pause/discard, microphone revocation fail-closed and
> TTS-unavailable handling), screen-context privacy
> checks (overlay above a third-party app, password redaction, snapshot
> truncation, own-UI exclusion and `FLAG_SECURE`), flashlight/system
> control guidance, local Ollama models with an installed-model picker, unload on
> switch, Reasoning Markdown and an opt-in local web-search tool, streaming
> replies, Markdown-rendered replies, the curated model picker, the frosted-glass
> assistant sheet, optional “over other apps” presentation, the floating Live
> voice surface, and the on-device Digital Assistant (app launch, reminders,
> alarms, timers and the Android assistant role). Feature parity with Gemini is
> not claimed. The reference relay requires a shared bearer token and stays
> mock-only upstream until a server key is set; with a local key it has been
> live-verified (non-stream, SSE and `inline_data` image forwarding), was
> HTTPS-verified over Caddy internal TLS on a separate LAN test VM (TLS
> 1.2/1.3, HSTS, 401s, aggregate-only logs), device chat through a loopback
> relay with the encrypted token works, and phone HTTPS chat to that test VM was
> live-verified over the user-installed local CA using the debug build's
> debug-only user-CA trust (release builds keep system CAs only). Publicly
> trusted TLS on a real hostname remains unverified. There is no
> on-device vision model, real Gemini Live audio bridge, Gemini Nano, AISeal,
> third-party OAuth integration, or screen touch/scroll/pinch automation. See
> `.project-memory/PROJECT_STATE.md` before relying on anything.

## What works

- Encrypted text chat with rich local replies (summary, quiz, screen cards).
- Assistant replies render Markdown: headings, lists, tables, fenced code,
  blockquotes, bold/italic/strikethrough, inline code and HTTPS links. Remote
  images are never fetched; image syntax appears as alt text.
- On-device extractive summarizer and quiz generator (no network).
- Digital Assistant: a dark frosted-glass bottom sheet with a draggable PEEK /
  HALF / FULL stop, inline answers and a pill composer. It runs a deterministic
  local command parser for opening apps, Settings sections, the camera, web search,
  navigation, the dialer, reminders, alarms, timers, the flashlight/torch and
  guided system controls (Wi-Fi, mobile data, Bluetooth, hotspot, location,
  airplane mode). Ambiguous app names open a
  chooser with package names instead of guessing. Low-risk actions run immediately;
  side-effecting actions show a confirmation card first. Unrecognized requests fall
  through to the normal local/cloud router. An optional, permission-gated over-app
  mode can host the same sheet in a `SYSTEM_ALERT_WINDOW`; it is off by default and
  falls back inside Lucent.
- Cloud answers through a self-hosted relay or an optional direct provider
  (OpenRouter, Google Gemini, OpenAI, Anthropic, custom OpenAI-compatible and
  custom Claude-compatible endpoints), off by default, with an explicit one-time
  first-cloud disclosure and per-request consent for sensitive categories.
  Built-in providers offer a curated model list;
  custom endpoints keep manual model entry. Direct Gemini output, the model
  picker, Markdown rendering and real approved vision (screen screenshot, Live
  camera frame and encrypted attachment) are device-verified; the reference
  relay requires a shared bearer token and is mock-only upstream until a
  server-side API key is configured (real upstream non-stream/SSE/image
  forwarding and device auth chat were live-verified locally on 2026-12-26,
  and HTTPS/HSTS/TLS 1.2+1.3/SSE through Caddy internal TLS was verified on a
  separate Debian LAN test VM on 2026-12-27; phone HTTPS chat over that VM's
  local CA was live-verified on 2026-12-27 with the debug build's
  debug-only user-CA trust, while publicly trusted TLS remains unverified).
- Before the first optional cloud request in Chat, the Digital Assistant or
  Live, a one-time disclosure card names the active destination (relay host or
  direct provider), what is sent and retention. Only an explicit on-screen
  **Acknowledge & send** sets the acknowledgement; enabling cloud, onboarding
  and hands-free voice never do. Declining sends nothing, and sensitive/vision
  requests still stop at their own per-request consent cards afterward.
- Real one-shot cloud vision for **screen screenshots**, **on-demand Live camera
  frames** and **attached images**, always behind its own explicit one-time
  consent card (**Send image once** vs **Keep local**). All three were
  device-verified with real Gemini on the RMX5250. Voice auto-approval and
  voice “yes” never approve a vision request. If cloud is off/unconfigured/offline
  or a screenshot cannot be captured (`FLAG_SECURE`, timeout, Android 10), the
  reply stays local with an honest explanation/note. Approved images are held in
  memory for that request only, never written to disk/logs/history and never
  added to future cloud context. There is no on-device vision model.
- Replies stream in incrementally instead of appearing as one finished block.
  When a provider supplies reasoning text (OpenAI-compatible reasoning fields,
  Claude thinking deltas or Gemini thought parts), Lucent shows a collapsible
  Reasoning section and streams it live; reasoning is rendered with the same
  Markdown parser as replies, and Lucent never fabricates reasoning when the
  provider exposes none. Stop cancels the HTTP call and keeps the partial text.
- Every cloud reply remains consent-gated; ordinary cloud history still excludes
  screen content, images and attachments. Only an explicitly approved vision
  request attaches one ephemeral image to that final user message.
- Voice input uses Android's default `SpeechRecognizer` (the system service may
  use the network), and replies can be read aloud with Android's default
  `TextToSpeech` engine. A persistent **Auto-speak** toggle reads new replies
  automatically, off by default and without replaying history. Neither path
  stores audio or speech in the app.
- Hands-free conversation on the **Live** tab and in the Digital Assistant:
  speak one turn, Lucent routes it through the normal privacy router, reads the
  reply with TTS, then reopens the microphone automatically. Live is a dark
  floating voice sheet over the dimmed app: a state-aware waveform, mute, typed
  turns and a compact expandable transcript. Tapping the waveform or mic while
  Lucent speaks interrupts the reply and returns to listening. The recognizer
  itself stays off while TTS plays, so speech is never fed back into the mic.
  The camera button shows a front/rear viewfinder; **Ask what camera sees**
  captures one on-demand frame and pauses for a separate one-time vision consent
  card (**Keep local** discards it). Nothing is recorded, continuously analyzed
  or stored. The screen-share switch attaches an Accessibility text snapshot plus
  an optional in-memory screenshot to the next turn with a visible “Sharing
  screen” pill; with cloud ready it uses the same one-time vision consent,
  otherwise it returns a local text reply. **Settings → Voice conversation**
  controls voice-first startup, save-vs-temporary transcripts, hands-free cloud
  sends and Auto-speak. Voice transcripts are temporary unless saving is enabled
  *and* chat history is on; hands-free cloud sends never auto-apply to vision,
  and a spoken “yes” never approves a pending vision card. Backgrounding Live
  pauses the session; backgrounding the assistant clears the Speaking state,
  stops TTS and suspends spoken replies; both surfaces discard any pending
  in-memory image card on background or leaving, and late TTS completion
  callbacks are ignored. Revoking the microphone ends active voice/dictation (an
  OS revocation kills/restarts the app so it reopens with no session). If TTS is
  unavailable or errors, the session ends with a visible notice.
- Opt-in wake word: **“Hey Lucent”**, off by default. Settings → Wake word shows
  a disclosure, requests microphone and notification permission, keeps
  microphone consent as Allow always, and runs a foreground service with a
  persistent notification (plus Turn off). Any voice can trigger it. The bundled
  open-source sherpa-onnx detector processes 16 kHz audio in memory only — no
  account, API key, network call, recording or transcript storage. It listens
  with the screen on or off (partial wake lock while capturing) and pauses
  during calls, while another app records, while the assistant is on screen, or
  when consent/permission is missing. A locked device shows “Unlock to continue”
  and captures no command audio. After wake, the assistant opens (in-app or
  over-app when enabled) and listens for a turn using Android's on-device
  `SpeechRecognizer` only; if on-device recognition is unavailable it fails
  closed with a notice instead of using the network. Privacy Hub shows a Wake
  word dot and revoking microphone turns wake word off and stops the service.
- User prompts have **Copy**, **Edit** and (in Chat) **Delete**; assistant
  replies have **Copy**, **Speak/Stop** and (in Chat) **Delete**. Editing
  replaces that prompt and everything after it, then resubmits through the same
  routing and streaming path. Deleting cancels any in-flight generation or
  pending consent/disclosure, clears an emptied conversation, and removes
  encrypted attachments no remaining thread uses.
- The Chat history sheet’s conversation menu offers **Rename**, **Export** and
  **Delete**, and the sheet has **Import encrypted conversation**. Export offers
  **Encrypted file (recommended)**: a passphrase-confirmed `.lucent` file
  (PBKDF2-HMAC-SHA256 210,000 iterations, AES-256-GCM) saved through Android’s
  **Save to** picker with no storage permission; Lucent never stores or recovers
  the passphrase. **Share as text** keeps the in-memory Markdown/JSON/plain-text
  share-sheet export with an unencrypted-copy warning. Both modes omit reasoning,
  streaming placeholders and attachment bytes (names/sizes only). Import picks a
  `.lucent` file through Android’s file picker, decrypts locally with the
  passphrase, previews the title and message count, and adds it as a new
  encrypted conversation without overwriting existing chats; wrong-passphrase or
  tampered files import nothing, and imported messages are never included in
  future cloud context. There is no network path.
- Permission-denial notices across Chat, Live, Assistant (in-app and over-app),
  Settings wake word and Privacy Hub include **Open settings** to reach this
  app’s Android permission page.
- Screen context through an AccessibilityService, bounded and redacted, with an
  optional in-memory screenshot on Android 11+ (`canTakeScreenshot`). “Ask about
  this screen” reads the app underneath the sheet on demand, including in
  over-app mode by briefly hiding the sheet; nothing is captured in the
  background. Screenshot failure, `FLAG_SECURE`, timeout or Android 10 fails
  closed to the local text reply with a note. A cloud vision reply requires the
  separate one-time **Send image once** approval; local text replies never send
  anything.
- Encrypted image attachments that can be sent for one approved cloud vision
  request (decrypted/encoded to an ephemeral in-memory JPEG only then; originals
  stay encrypted and unmodified).
- System controls: **“turn on/off the flashlight”** confirms and toggles the torch
  directly; Wi-Fi/mobile-data/Bluetooth/hotspot/location/airplane-mode commands
  confirm, open the closest system panel or Settings page, and state honestly
  that the user must tap the switch and nothing was changed automatically. Screen
  touch/scroll/pinch automation is not implemented.
- Voice conversations are owned by the screen: leaving Live or the assistant
  stops the recognizer and any spoken reply, backgrounding pauses Live or clears
  the assistant's Speaking state, and pending in-memory vision is discarded on
  background/leave. The legacy relay PCM transport was removed.
- Privacy Hub: per-use scopes, permission revocation, activity receipts, retention
  (3/36 months / manual), chat/activity/all-data deletion, cloud disclosure.
- Onboarding with local-first explanation and separate history/cloud controls.
- No analytics, no ad ID, no training pipeline.

## Digital Assistant

Lucent can act as the Android digital assistant. It opens as a dark frosted-glass
bottom sheet from:

- the Android assistant role (corner swipe verified; power-button behavior is
  controlled by the device manufacturer and did not invoke Lucent on the realme
  test device);
- Settings → Digital assistant → “Open assistant”, the Chat top-bar button, or an
  `ACTION_ASSIST` / `ACTION_VOICE_COMMAND` intent;
- the “Ask Lucent” Quick Settings tile (requires an unlocked device);
- a reminder notification, whose Done and Snooze 10 min actions work without
  opening the app.

The sheet leaves most of the app visible, dims the background, and expands with
inline answers. **Ask about this screen** and **Summarize** use local screen
context; **Select area** explains that area selection is not available yet. The
composer attaches a photo with **+**, dictates one message with the mic, or starts
the hands-free Live loop with the sparkle. The top-right control expands or
collapses the sheet, and a back gesture closes it.

When microphone consent is already granted, the assistant opens in hands-free
mode: it listens, speaks each reply, and listens again. Typing remains available
and pauses the voice loop. The **Voice conversation** settings can disable
voice-first startup. Side-effecting actions still stop for an on-screen
confirmation card even when the request arrived by voice, and an ambiguous app
choice still requires an explicit tap.

### Over other apps

By default the sheet is drawn inside Lucent. Settings → Assistant presentation →
**Show over other apps** is optional and off by default. Turning it on asks
Android for the per-app **Display over other apps** permission (the app never
forces it). With the permission, an assistant invocation from another app opens
the sheet in a `TYPE_APPLICATION_OVERLAY` hosted by a foreground service, so the
caller stays visible underneath. Without the permission the same invocation falls
back to the in-Lucent sheet. The overlay is `FLAG_SECURE`, shows an ongoing
low-importance notification while open, and is dismissed by close or back.

Over-app mode does not grant access to the other app. Screen context remains a
separate, explicit AccessibilityService permission, is read only when the person
taps a screen chip, and is answered locally by default. To read the app
underneath, Lucent's own overlay is hidden for a moment during that explicit
capture, then restored. Raw window data is never persisted. If cloud is enabled,
configured and online, a screen question stops for a separate one-time vision
card: **Send image once** attaches one ephemeral in-memory screenshot to that
final request only; **Keep local** sends nothing. A failed or protected
screenshot falls back to the local text reply with a note. Device-verified on a
physical Android 16 device over a non-Settings app: the overlay stays above the
app, the password field is redacted, long snapshots are truncated, Lucent never
captures its own UI, and `FLAG_SECURE` keeps overlay pixels out of screenshots.

### Wake word (“Hey Lucent”)

Wake word is opt-in and off by default (`wakeWordEnabled = false` in the
encrypted settings store). Turning it on in Settings shows a disclosure, then
asks for microphone and notification permission, grants microphone consent as
Allow always in Lucent's ledger, persists the setting and starts
`WakeWordService` as a `microphone` foreground service with a persistent
notification. Revoking microphone in Privacy Hub, tapping Turn off on the
notification, or wiping all local data stops the service and clears the
setting. Android 13+ notification permission is required so the listening
indicator stays visible; if either permission is denied, wake word stays off.

The service feeds 16 kHz mono PCM16 audio from `AudioRecord` into the bundled
sherpa-onnx `KeywordSpotter` using the phoneme keyword
`HH EY1 L UW1 S AH0 N T @HEY_LUCENT` and config `wake/keywords.txt`. Audio is
converted to floats in memory and discarded; nothing is written to disk, logged
or uploaded. The service acquires a partial wake lock only while capturing so
the detector stays responsive with the screen off, and pauses/releases the
microphone during calls (`AudioManager.mode`), when another app has an active
recording configuration, while the assistant sheet/overlay is actually on
screen, or when microphone consent/permission is missing. Session and overlay
lifecycle state is tracked in `WakeWordRuntime`.

On an unlocked wake, the service stops wake capture and opens the assistant
through the assistant invocation bus (in-app) or `AssistantOverlayService` with
a wake-listen request (over-app when enabled and permitted). Android 16 may
block background activity starts, so the service also posts a silent high-
priority “Lucent is ready — Tap to speak” notification if the assistant does not
acknowledge within 2 seconds. The assistant then starts a voice turn with
`VoiceRecognizer.start(onDeviceOnly = true)`, which requires
`SpeechRecognizer.isOnDeviceRecognitionAvailable` and
`createOnDeviceSpeechRecognizer`, sets `EXTRA_PREFER_OFFLINE`, and never falls
back to a network recognizer; if on-device recognition is unavailable the turn
fails closed with an inline notice. On a locked device the service does not
start the activity or any command recognizer; it posts “Unlock to continue”
(public, no command audio captured) whose PendingIntent opens the assistant for
a wake-listening turn after unlock. Unlocking clears the alert.

The bundled runtime and model are documented in `THIRD_PARTY_NOTICES.md`
(sherpa-onnx Apache-2.0, model Apache-2.0 per upstream ModelScope repository,
ONNX Runtime MIT). Only arm64-v8a native libraries are packaged.

Device-verified on the RMX5250 (Android 16) on 2026-12-18: screen-on/off
detection, locked “Unlock to continue” with no command capture, unlocked
overlay wake-listen, the on-device-STT fail-closed notice, other-app-mic and
open-assistant pause, Privacy Hub microphone revoke stopping the service, and
no audio/transcript files. Live-call pause (policy-tested only), successful
on-device recognition and false-accept rate in noise remain unverified.

Commands are parsed on-device by `AssistantCommandParser`; command text is never
sent to a cloud model. Examples: “open calculator”, “open Wi-Fi settings”,
“remind me to call Sam at 6 pm”, “set an alarm for 7:30 am”, “set a timer for
10 minutes”, “navigate to the station”, “call 555-0100”, “turn on the
flashlight”, “turn on Wi-Fi”, “search for …”.

- Opening an app, a Settings section, the camera or a web search runs directly.
  If multiple installed apps match, Lucent shows a selectable list with each
  app’s package name instead of choosing one silently.
- Reminders, alarms, timers, navigation, the dialer, the flashlight and system
  controls require a confirmation card
  before anything changes. The dialer is prefilled only; Lucent never places a
  call, and navigation leaves the route choice to the maps app.
- Flashlight toggles the camera torch directly through `CameraManager` after
  confirmation; camera-in-use, missing flash and blocked-hardware failures are
  reported honestly. Wi-Fi and mobile data open the closest official system
  panel when available; Bluetooth, hotspot, location and airplane mode open the
  relevant Settings page. Lucent states that you must tap the switch and nothing
  was changed automatically. It requests no extra Wi-Fi, Bluetooth, location or
  write-settings permission, and screen touch/scroll/pinch automation is not
  implemented.
- Reminder text is stored encrypted in `reminders.enc` and scheduled with
  WorkManager. Lucent does not request exact-alarm permission, so a reminder can
  be delayed under Doze. Notifications are private on the lock screen (a generic
  “Unlock to view” line is public), and offer Done / Snooze 10 min actions. Fired
  reminders are retained encrypted for 24 hours so those actions survive a
  restart, then purged. “Delete all local data” removes reminders too.
- Unrecognized requests fall through to the existing local/cloud router. Cloud is
  still off by default and sensitive requests still require per-request consent;
  vision never uses voice auto-approval and always needs its own one-time card.
- Lucent requests Android’s `ROLE_ASSISTANT`; it never forces the role. The app
  does not request `QUERY_ALL_PACKAGES`; manifest `<queries>` covers launcher apps
  and the intents the assistant uses.

## Layout

```text
app/                 Android application
  libs/              Slim arm64-v8a sherpa-onnx v2.0.4 AAR (Apache-2.0)
  src/main/assets/wake/  Bundled zh-en KWS model, tokens and “Hey Lucent” keywords
  src/main/java/     Kotlin source
  src/test/java/     JVM unit tests for routing, providers, retention, Markdown, chat export/import/maintenance, permission notices, assistant commands, voice consent policy and wake gating
  src/androidTest/   Instrumented privacy, cloud-consent, chat-management/encrypted-export and voice-safety tests (isolated roots, unique Keystore aliases)
docs/                Technical spec and privacy-policy outline
relay/               Self-hosted Node relay reference
scripts/             Project-memory validation
.project-memory/     Persistent project context for future agents
```

## Build

Requirements: JDK 17 and Android SDK 35. The checked-in Gradle wrapper downloads
Gradle 8.10.2.

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. This
environment's exact verification results are recorded in
`.project-memory/PROJECT_STATE.md` and `.project-memory/ENVIRONMENT.md`.

CI (`.github/workflows/android-ci.yml`) runs the JVM unit tests, lint and a debug
assemble on every push and pull request. Instrumented tests need a device:

```bash
./gradlew assembleDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.lucent.assistant.debug.test/androidx.test.runner.AndroidJUnitRunner
```

Run them with `am instrument` rather than `connectedDebugAndroidTest`: the Gradle
task uninstalls the app when it finishes, which wipes the user's local data.
The tests write only to randomized cache roots and Keystore aliases, so they
never read or modify real chat, activity, settings or attachment files.

For direct-provider wire checks without a real key, `tools/mock_provider.py`
serves OpenAI- and Anthropic-compatible SSE on the workstation:

```bash
python3 tools/mock_provider.py          # terminal 1
adb reverse tcp:8099 tcp:8099          # terminal 2
```

Point a **Custom OpenAI-compatible** provider at `http://127.0.0.1:8099/v1` (the
debug build allows loopback HTTP only). Model IDs select a scenario: `miderr-*`
partially streams then errors, `httperr-*` returns HTTP 500, `reasoning-*` sends
a reasoning delta first, `empty-*` sends no second chunk. The mock records the
request shape (auth header kind, model, sampling fields, whether the key appeared
in the URL) to `provider-requests.jsonl`, never the key itself.

## Relay

```bash
cd relay
npm install
cp .env.example .env    # set RELAY_AUTH_TOKEN and GEMINI_API_KEY server-side only
npm run start:env
npm test
```

Never commit a model API key or relay token to this repository or project memory.
The relay keeps its keys in its server environment and refuses to start without a
32–512 character `RELAY_AUTH_TOKEN` (generate with `openssl rand -hex 32`).
`/v1/chat` and `/v1/live` require `Authorization: Bearer <token>`, are rate
limited and concurrency-capped, and log only aggregate route/status/duration;
`/health` stays unauthenticated. TLS termination belongs at a reverse proxy
(examples in `relay/deploy/`), and the relay binds `127.0.0.1` by default. For
LAN-only testing, Caddy's `tls internal` works with a local CA. Debug builds
opt into a debug-only network security config that trusts user-installed CAs
(needed for a private LAN CA); release builds stay system-CAs-only, so install
the local CA on the phone for LAN testing and use a real hostname with a
publicly trusted certificate for release deployments.

In **Settings → Cloud AI**, enter the relay origin and the matching **Relay
access token**. The token is stored AES-256-GCM encrypted on-device, sent only as
an `Authorization` header to your relay, and cleared when you switch providers,
clear the relay, or disable insecure HTTP for a saved `http://` relay. The app
can optionally store a direct-provider key the same way; that key is sent only to
the selected provider, is never placed in a URL or log, and is cleared when you
switch providers or tap “Clear key”.

The relay remains the default cloud destination. Direct providers are opt-in per
device; on an approved vision request, the one ephemeral image is sent to the
selected destination (relay or direct provider) only for that final user message
and is never stored in chat history or future cloud context.

## Direct providers

Settings → Cloud AI can bypass the relay with a key stored on the device:

| Provider | Default model |
|---|---|
| OpenRouter | `openrouter/free` |
| Google Gemini | `gemini-3.5-flash-lite` |
| OpenAI | `gpt-6-luna` |
| Anthropic Claude | `claude-haiku-5-5` |
| Custom OpenAI-compatible | user-supplied base URL and model |
| Custom Claude-compatible | user-supplied base URL and model |

Custom endpoints and the relay normally require HTTPS. For a local model such as
Ollama, Settings → Cloud AI has an off-by-default **Allow insecure HTTP** switch;
when it is on, `http://` endpoints are accepted (the consent dialog then says the
request is unencrypted). Turning it off clears any saved HTTP endpoint.

A custom OpenAI-compatible endpoint may also run without an API key, which is the
normal Ollama setup. Saving a different model ID asks a local/LAN Ollama server
to release the previous model (`keep_alive: 0`) before switching, so only one
local model stays in memory. The unload is best effort and is skipped for public
HTTPS hosts: if the server is not Ollama or the model is already gone, saving
still succeeds.

For local/private custom OpenAI-compatible endpoints, **Load installed models**
reads the Ollama server’s `/api/tags` list (no prompt or key, refused for public
hosts) and lets you pick a model instead of typing its exact ID; the Model ID
field stays editable.

Local models can opt into a **Web search for this model** switch (off by
default). When it is on, Lucent offers a `web_search` tool to the model; if the
model asks for it, the query goes directly from the device to keyless public
endpoints (Wikipedia search and Google News RSS). Search results are labelled
untrusted, capped, news results with no query overlap are filtered out (with a
fallback so the news side cannot empty), and titles/links are shown as sources
under the reply. Prompts and history are still sent only to the configured local
endpoint; this path is not available to hosted providers.

Built-in providers show a curated dropdown of current models with a short note;
an unknown model saved by an earlier build stays selectable as “Saved current
model”, so upgrades never silently change it. Custom endpoints keep manual model
entry because their catalog is provider-defined (with the local Ollama picker
above as an optional shortcut).

The key is encrypted in `privacy-settings.enc` with AES-256-GCM and an Android
Keystore key. It is never logged, never placed in a URL, and is cleared when the
provider is switched. Cloud assistance stays off until enabled in Privacy Hub;
sensitive prompts still require a fresh approval every time. Screenshots, camera
frames and attachments require their own explicit one-time vision approval and a
non-null image; declined, failed or local-only requests stay off the network.

## Privacy rules for contributors

- Do not log prompts, screen text, captions, model output or attachments.
- Do not add analytics, crash reporting or an ad ID.
- Do not add a cloud path for screen data, camera frames or images without
  explicit per-request consent, vision-specific disclosure, ephemeral handling,
  fail-closed capture, and tests.
- Keep voice fail-closed: voice “yes”/hands-free sends never approve vision,
  background/leave discards pending images, backgrounding clears Speaking and
  ignores late TTS callbacks, and microphone revocation or TTS failure ends the
  session with a visible notice.
- Do not commit secrets, credentials, keystores, `.env`, local paths or personal
  data.
- Keep `.project-memory/` current; append-only files are `DECISIONS.md` and
  `CHANGELOG.md`.

## License

Lucent is completely open source under the
[Apache License 2.0](LICENSE). See [NOTICE](NOTICE) for copyright and authorship
attribution.

Copyright 2026 JD-01-DEV and Lucent contributors.
