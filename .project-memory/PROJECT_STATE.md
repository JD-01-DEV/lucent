# Project State

Last updated: 2026-12-27

## One-line status

Lucent is a privacy-first Android assistant alpha with encrypted local chat,
extractive on-device summaries/quizzes, a consent-gated cloud path (self-hosted
relay or optional direct provider), streaming Markdown-rendered replies with
provider-supplied reasoning, a curated model picker, an on-device Digital
Assistant presented as a dark frosted-glass bottom sheet with an optional
permission-gated over-app overlay, Android-default voice dictation and spoken
replies, per-message Copy/Edit/Speak tools plus Chat message delete, conversation
rename/delete, passphrase-encrypted `.lucent` export/import and unencrypted
share-sheet export (Markdown/JSON/plain text), and
permission-denial **Open settings** actions, a persistent Auto-speak toggle,
hands-free STT/TTS voice conversation on Live and in the assistant, an opt-in
on-device “Hey Lucent” wake word, and now real one-shot cloud vision on explicit
per-request approval: an Accessibility screen snapshot plus optional in-memory
screenshot, an on-demand CameraX camera frame, or an encrypted image attachment.
Flashlight is toggled directly via Android's camera torch; Wi-Fi, mobile data,
Bluetooth, hotspot, location and airplane mode open system panels/Settings pages
with honest “tap the switch” guidance.
The debug app builds, 231 JVM tests, 17 Node relay tests and 47 instrumented
tests pass on device, lint has 0 errors (6 warnings), and a broad feature pass
has run on a physical
Android 16 device, including real Gemini and OpenRouter output through
encrypted direct API keys, an explicit one-time first-cloud disclosure gate for
Chat, Digital Assistant and Live, local Ollama models (no key, installed-model picker,
unload on switch, Reasoning Markdown, local web search with sources),
incremental streaming, the collapsible Reasoning section, Stop mid-stream,
Markdown rendering, the curated model dropdown, consent scopes, encrypted
persistence, deletion, hands-free voice conversation, and assistant app
launch/reminders/alarms/timers plus the Android assistant role. The 2026-12-19
vision/controls pass added real Gemini screen-screenshot understanding after an
explicit one-time consent card, camera capture → vision consent → local discard,
fail-closed screenshot checks, torch on/off, and guided Wi-Fi panel launch. The
2026-12-18 wake-word device pass verified the opt-in “Hey Lucent” flow. The
relay validates and forwards images to Gemini in code/mock mode and now
requires a shared bearer token (fail-closed startup, `/health` unauthenticated),
enforces per-client rate/concurrency limits and logs only aggregate
status/duration; the Android app stores the matching token encrypted on-device
and sends it only as an `Authorization` header. TLS/proxy/systemd examples live
in `relay/deploy/`. The user added a real `GEMINI_API_KEY` to untracked
`relay/.env` (0600, never printed), and the relay was live-verified on
2026-12-26 against real Gemini (unauthenticated 401, non-stream, SSE and
`inline_data` image requests, aggregate-only logs) plus a device chat through
the loopback relay with the saved encrypted token. On 2026-12-27 a separate
Debian 13 minimal LAN test VM was configured as a relay server (key-only SSH,
LAN-scoped ufw allowlist, Node 20.19.2, Caddy 2.6.2 internal TLS, hardened
systemd, fresh server-side token); HTTPS `/health`, 401, real Gemini
non-stream/SSE/image requests, TLS 1.2/1.3, HSTS, HTTP→HTTPS redirect and
aggregate-only logs were verified from this workspace. On 2026-12-27 a phone
Chat over HTTPS to that VM returned `relay-ok` badged “Cloud via relay” after
adding a debug-only network security config that trusts user-installed CAs
(release builds stay system-CAs-only). A public trusted-cert hostname,
on-device vision through the relay and a device UI wrong/missing-token pass
remain unverified. The repo still defaults to
mock mode until a server key is configured. There is no on-device
vision model, Gemini Nano, AISeal, third-party OAuth integration, screen
touch/scroll/pinch automation, or direct Wi-Fi/Bluetooth/etc. toggle.

The 2026-12-19 vision/controls device pass verified on the RMX5250 (Android 16):
with cloud ready, a Settings screen question produced the vision-specific
consent card; approving **Send image once** sent one in-memory screenshot to
Gemini `gemini-3.5-flash-lite` and returned a real screen description; the
camera preview captured on demand and showed its own vision consent card while
**Keep local** discarded the frame with a local explanation; closing the preview
consumed the camera ONCE grant so the next use asked again; “turn on the
flashlight”/“turn off the flashlight” showed confirmation and toggled the torch
both ways; “turn on wifi” showed confirmation, opened the Wi-Fi panel and kept
`wifi_on` at 0 with explicit guidance. Accessibility was re-enabled after
install and reported capabilities=129 (including screenshot). `assembleDebug`,
`assembleDebugAndroidTest`, `testDebugUnitTest` (180 tests then), `lintDebug`
(0 errors, 6 warnings) and all 22 instrumented tests then current via `am instrument` pass.

The 2026-12-20 device pass completed the vision upload checks on the same
RMX5250: an on-demand Live camera frame went through app camera consent → Allow
once → **Ask what camera sees** → camera-frame consent card → **Send image once**
and returned a real Gemini visual description (frame content not recorded in
project docs); a neutral synthetic test image picked through the photo picker
was stored encrypted, showed the attachment vision card, and after **Send image
once** Gemini correctly answered the question about its colors and text. After
both approvals, `files/` and `cache/` contained only encrypted app files with no
JPEG/data-URL markers or synthetic text, logcat had zero image/credential
markers, no external app cache files were created, and the camera was closed;
the synthetic test file was removed from the device and gallery afterward.

The 2026-12-20 voice safety regression pass hardened backgrounding, revocation,
TTS failure and vision-consent behavior. A pure `VoiceConsentPolicy` now backs
hands-free auto-approval in Live and the assistant: only non-vision text consent
can be auto-sent; a spoken “yes” never approves a pending vision card.
Backgrounding Live or the assistant discards any pending in-memory vision card,
pauses live voice, clears the Speaking state and ignores late TTS completion;
leaving the assistant discards pending vision. A revoked microphone ends an
active voice session on resume (and an OS restart fails closed), and TTS
unavailability/error ends the session with a visible notice instead of leaving
the sheet stuck in Speaking. `SpeechPlayback` ignores stale error/done callbacks
after stop/release, stops the engine on a partial speak failure and reports empty
chunks as errors. Device-verified on the RMX5250 (Android 16): Live background
pause/resume; Live pending camera-frame vision card with hands-free cloud sends
ON did not auto-send and was discarded on Home with the discard notice and camera
release; Assistant background during Listening showed “Live mode paused”, during
Speaking cleared Speaking and showed “Live mode paused”, and resume returned to
Listening; revoking `RECORD_AUDIO` in Android Settings stopped the assistant
voice flow and relaunch showed no active session (permission restored after);
temporarily disabling both installed TTS packages made Live end with “Speech
stopped unexpectedly” / “Speech output is unavailable on this device.” (both
packages and `app.marmalade.tts` restored afterward). Assistant pending-vision
discard and the full voice safety matrix are also covered by instrumented tests.

The 2026-12-22 screen-context privacy pass verified the overlay and capture
guards on the RMX5250 (Android 16) against a neutral third-party test activity
(no user credentials or real apps involved; test content not recorded):
- The over-app overlay opened above the third-party app (`Lucent assistant`
  focused while the third-party activity stayed resumed) with the header “Over
  your app · nothing is read unless you ask”. With cloud enabled, the screen
  query showed the per-request vision consent card; **Keep local** produced
  “Cloud sharing was declined. Nothing was sent. This request stayed on this
  device.” and nothing was sent.
- With cloud off, the screen query read the third-party activity locally (7
  elements), redacted its password field as `[password field]`, omitted the
  typed secret entirely, and kept non-password visible text; the footer notes
  password redaction, own-UI exclusion and raw-data discard.
- A 300-node neutral test layout verified snapshot truncation: the reply
  reported 171 visible interface elements and included “The snapshot was
  truncated to protect memory and privacy.” (bounded by the 220-node / 32 KB
  caps). Bounds are collected in the ephemeral snapshot via `getBoundsInScreen`
  but are not displayed or acted on in this build, so no bounds UI is exposed.
- With the overlay visible, `screencap` produced a black 720×1570 image except
  the status bar (non-black bounds `(48,24)–(677,57)`), confirming `FLAG_SECURE`
  on the overlay. While Lucent itself was full-screen, a screen query replied
  “No other app window could be read…”, confirming Lucent never captures its
  own UI.
- A reported “Screen off” indicator during `uiautomator` dumps was traced to the
  dump command temporarily detaching the accessibility service on this ROM
  (~1.4 s); logs showed attach and the UI state flow both true, so Lucent's
  indicator is accurate. Temporary logging was reverted; no source changes were
  needed. Device state was restored afterward (cloud assistance on, Accessibility
  off/unbound, temporary test app uninstalled, `adb reverse` and test server
  removed, wake word off, TTS unchanged). Build/test/lint counts remain the
  2026-12-20 verified run (185 JVM tests, 31 instrumented tests, lint 0 errors /
  6 warnings); a debug APK was rebuilt from the clean tree for this pass.

The 2026-12-23 first-cloud-request disclosure pass added an explicit one-time gate
in `InferenceRouter` for every optional cloud path (Chat, Digital Assistant and
Live). Before the first cloud request leaves the device,
`PrivacySettings.firstCloudDisclosureAcknowledged` (default false; the old
`cloudDisclosureAcknowledged` JSON key is ignored so existing installs see the
disclosure once) must be true; the router returns `CloudDisclosureRequired`
carrying the active destination, transport, what is sent, retention and search
note, and `CloudGateway` also refuses while false. Only the explicit on-screen
**Acknowledge & send** action sets the flag; enabling cloud, onboarding and
hands-free voice cannot, and `VoiceConsentPolicy` never lets voice acknowledge it
or auto-approve while unacknowledged. After acknowledgement, sensitive and vision
requests still stop at their own per-request consent cards with the original
payload preserved. Device-verified on the RMX5250 (Android 16) against a
temporary local mock endpoint via `adb reverse` with neutral synthetic prompts
(content not recorded): the first general Chat request showed the disclosure and
**Keep local** sent zero requests; the next prompt showed it again and
**Acknowledge & send** produced exactly one mock request/reply; a third general
prompt skipped the disclosure and produced one additional request; a synthetic
sensitive-category prompt still showed its per-request consent card and declining
sent nothing; a Live camera frame still showed its per-request **Send image
once** card after acknowledgement and **Keep local** sent nothing; after restoring
pre-acknowledgement data, the over-app Assistant showed the inline disclosure
with “Cloud disclosure needed” and “Review the first-cloud disclosure on screen.
Voice cannot acknowledge it.” and **Keep local** sent nothing. Assistant
acknowledge and Live first-cloud card paths are instrumented-tested. Temporary
test provider, mock server, `adb reverse`, test APK and backups were removed and
original app data restored (cloud on, Accessibility off/unbound, wake word off,
TTS unchanged).

The 2026-12-23 chat-management/permission-denial pass added Chat message delete;
conversation rename, export and delete from the history overflow; in-memory
Markdown/JSON/plain-text export with an unencrypted-copy warning via Android’s
share sheet; orphan encrypted-attachment cleanup on delete; and shared **Open
settings** actions for permission-denial notices across Chat, Live, Assistant
(in-app and overlay), Settings wake notice and Privacy Hub. On the RMX5250
(Android 16) the history actions menu, export dialog (formats, MIME types,
warning) and rename dialog were opened and canceled without changing saved
chats, and the Chat per-message Delete action was visible; the permission-denied
Open settings path was not exercised on device. The temporary test APK was
uninstalled, Accessibility stays off, wake word off and mic/camera permissions
remain granted. Counts are now 208 JVM tests, 43 instrumented tests across 7
classes, lint 0 errors / 6 warnings. Relay server-side testing remains deferred;
encrypted passphrase export was still open as a P2 item at that point (shipped
2026-12-24, below).

The 2026-12-24 encrypted export/import pass added passphrase-protected `.lucent`
export and import. `EncryptedChatExport` builds an authenticated versioned
envelope (`format=lucent-encrypted-chat`, version 1, PBKDF2-HMAC-SHA256 with
210,000 iterations, random 16-byte salt, AES-256-GCM with 12-byte IV and 128-bit
tag, header/salt bound through AAD), encrypts the same sanitized structured JSON
export (non-streaming messages, no reasoning, attachment metadata only), and
clears passphrase chars, derived key bytes and plaintext buffers after use. The
Export dialog defaults to **Encrypted file (recommended)** with passphrase and
confirm fields, a visibility toggle and the warning that Lucent never stores or
recovers the passphrase; **Save to** uses Android’s `CreateDocument` picker with
`lucent-<slug>-YYYY-MM-DD.lucent` and no storage permission. **Share as text**
keeps the plaintext Markdown/JSON/plain-text share export with its unencrypted
warning. **Import encrypted conversation** in the Chat history sheet launches
the system `OpenDocument` picker (16 MiB cap), decrypts locally after a passphrase
prompt, fails closed on wrong passphrase or tamper with nothing imported, previews
the title/message count, and adds a new encrypted thread with fresh thread,
message and attachment ids, a 200-message cap, attachment metadata only and
`cloudSafe=false` so imported text never enters future cloud context; import at
the 40-thread limit refuses instead of evicting existing chats. Tests:
`EncryptedChatExportTest` (11 JVM tests) and
`EncryptedChatExportInstrumentedTest` (3: encrypted import round-trip with fresh
ids/cloudSafe checks and a storage/log marker scan; wrong/tampered/blank
passphrases leaving history untouched; 40-thread limit with no eviction). Counts
were 219 JVM tests, 46 instrumented tests across 8 classes, lint 0 errors / 6
warnings at that point (now 231/47 after the 2026-12-26 relay-auth pass).
Device UI on the RMX5250 (Android 16): the encrypted export dialog
showed both modes, passphrase/confirm fields, visibility toggle, no-recovery
warning and disabled-by-default actions; the import system file picker opened
and canceled cleanly with no data changes. A full Save-to/import file round-trip
through the device picker was not exercised (covered by instrumented tests).
Test APK uninstalled; original app data preserved (cloud on, Gemini direct key,
chats/activity), wake word off, Accessibility off, mic/camera granted.

The 2026-12-26 relay-auth/self-hosted hardening pass added fail-closed shared
bearer auth and abuse limits to `relay/server.mjs` and matching encrypted
relay-token support in the Android app. Server: `RELAY_AUTH_TOKEN` is required
(32–512 visible ASCII, placeholder rejected) and `/v1/chat` plus `/v1/live`
require `Authorization: Bearer` with constant-time SHA-256 comparison; `/health`
stays unauthenticated; defaults bind `127.0.0.1`; `RELAY_TRUST_PROXY=1` opts
into the last `X-Forwarded-For` entry; placeholder `GEMINI_API_KEY` stays mock;
in-memory hashed-client rate limits (default 30/60 s, bounded map) and
concurrency caps (16 global/2 per client chat, 16/2 live) return `429`/`503`
with `Retry-After`; 6 MiB body, 30 s body timeout, 75 s upstream, 180 s stream;
generic errors, abort on client close and aggregate-only logs. Client:
`PrivacySettings.relayAuthToken: Secret` encrypted by the existing
AES-256-GCM settings envelope; `RelayAuthTokenPolicy` matches server policy;
routing blocks with Settings copy when missing/invalid; `RelayCloudGateway`
sends the token only as an `Authorization` header, validates before any request
and maps 401/403/429/503 to actionable copy without echoing bodies or tokens;
Settings shows a masked token field with visibility toggle/save/clear and clears
the token on provider switch, relay clear or disabling insecure HTTP for a saved
`http://` relay; Privacy Hub/status/first-cloud copy name the encrypted token.
Deployment examples `relay/deploy/Caddyfile`, `nginx.conf` and
`lucent-relay.service`; `relay/.env.example`, `relay/README.md`, `README.md`,
`docs/TECHNICAL_SPEC.md` and `docs/PRIVACY_POLICY_OUTLINE.md` updated.
Untracked `relay/.env` was created mode 0600 with a generated token and
placeholder Gemini key; the token was not printed or committed.

Verification: `npm test` in `relay/` — 17 Node tests pass against a fake local
Gemini upstream and real WebSocket client (config fail-closed, health, auth
rejections, validation/body/image limits, rate limiting per hashed client,
proxy-trust behavior, global/per-client concurrency, mock + real non-stream and
SSE, `inline_data` image forwarding and reasoning separation, generic upstream
errors/timeouts/client aborts, Live auth/caps/discard, CLI fail-closed startup,
and no prompt/token/key/IP leakage in logs). Offline `assembleDebug`,
`assembleDebugAndroidTest`, `testDebugUnitTest` (**231 JVM tests**, including
new `RelayGatewayTest` 7 tests plus relay-token additions in
`CloudProvidersTest`/`InferenceRouterTest`) and `lintDebug` (0 errors, 6 existing
warnings) pass. All **47 instrumented tests across 8 classes** passed on the
RMX5250 (Android 16) via explicit per-class `am instrument` with wake word off,
including the new `DataLifecycleInstrumentedTest.relayTokenIsEncryptedAtRestAndSurvivesReload`.
Test APK uninstalled afterward; original app data preserved (cloud on, Gemini
direct key, chats/activity), Accessibility off, wake word off, mic/camera
granted.

Live relay verification (2026-12-26, after the user pasted a real
`GEMINI_API_KEY` into untracked `relay/.env`): `npm run start:env` bound
`127.0.0.1:8787`, `/health` returned `mock:false`/`authRequired:true`, and
host-side requests with the generated token produced `401` without auth, a real
non-stream Gemini `200` reply, a real SSE stream (`text/event-stream`, text
deltas + `done`, `mock:false`) and a real `inline_data` image request (neutral
in-memory 32×32 blue PNG answered “Blue”). The relay log held only aggregate
`route`/`status`/`durationMs` lines and rejection reason; scans found no token,
API key, prompt marker, image data, Authorization header, `googleapis` URL or
client IP in request log lines. On the RMX5250 (Android 16), with
`adb reverse tcp:8787 tcp:8787`, **Allow insecure HTTP** enabled for the
loopback test, origin `http://127.0.0.1:8787` and the token pasted into the
masked **Relay access token** field, **Save relay** showed “A relay token is
saved…” and a new Chat turn returned the real relay reply badged “Cloud via
relay” with model `gemini-3.5-flash-lite` (no first-cloud/vision consent card
because the restored data already had the disclosure acknowledged). Scans of
the relay log, `logcat -d` and raw `privacy-settings.enc` found no token,
`Authorization` or `Bearer` bytes. Device data was then restored exactly from
the pre-test tar backup (sha256 of `activity.enc`, `chats.enc` and
`privacy-settings.enc` match pre-test; original Google Gemini direct provider
with saved key and cloud on; relay token/insecure-HTTP changes gone),
`adb reverse --remove-all` was run, the relay was stopped and temporary files
were deleted. Still unverified: on-device vision through the relay (host-side
real image forwarding and direct-Gemini device vision are verified separately),
a public trusted-certificate TLS/HSTS/SSE deployment on a real hostname, and a
device UI pass for wrong/missing-token copy (JVM/MockWebServer-tested). Relay
`.env` secrets were never logged or committed.

The 2026-12-27 relay test-VM deployment set up a dedicated VirtualBox guest
chosen by the user as the separate test server: Debian GNU/Linux 13 (trixie)
minimal, 2 vCPU, ~2 GiB RAM, 20 GB disk, non-root `lucent` with passwordless
sudo. The agent SSH public key was installed in `lucent`'s
`~/.ssh/authorized_keys`; the matching private key stays only in the workspace
host's `~/.ssh/lucent_relay_ed25519` (mode 0600, never printed or committed).
SSH hardening drop-in `/etc/ssh/sshd_config.d/99-lucent-hardening.conf` disables
password, keyboard-interactive, root and X11 logins and keeps key-only access;
`sshd -t` passed and `ssh` reloaded. `ufw` was installed and enabled with
default deny incoming, allow outgoing, and TCP 22/80/443 allowed only from the
LAN `/24`. APT installed `nodejs` 20.19.2, `caddy` 2.6.2, `openssl`, `curl` and
`ufw` (`npm` is not installed on the server; the `ws` module is copied with the
runtime). A dedicated `lucent-relay` system user was created; `server.mjs`,
`package.json`, `package-lock.json` and `node_modules` (`ws`) were copied to
`/opt/lucent-relay` owned `root:lucent-relay` with group read-only permissions
(no `.env`, tests or secrets copied). `relay/deploy/lucent-relay.service` was
installed to `/etc/systemd/system/` and enabled/running; the relay listens only
on `127.0.0.1:8787`. A root-only 0600 `/etc/lucent-relay.env` contains
`PORT=8787`, `RELAY_HOST=127.0.0.1`, `RELAY_TRUST_PROXY=1`,
`GEMINI_MODEL=gemini-3.5-flash-lite`, a fresh 64-hex server-side
`RELAY_AUTH_TOKEN` generated with `crypto.randomBytes(32)` (never printed), and
the user's `GEMINI_API_KEY` transferred over SSH stdin from local untracked
`relay/.env` (never printed; remote temp file removed). `/etc/caddy/Caddyfile`
serves `https://<LAN-IP>` with `tls internal` (Caddy local CA; LAN-test only —
use a real hostname for a public cert), a one-year HSTS header with
`includeSubDomains`, `-Server`, 6 MB request-body cap, `reverse_proxy
127.0.0.1:8787` with `flush_interval -1`, and no access-log directive; HTTP port
80 redirects 308 to HTTPS and Caddy admin stays on `127.0.0.1:2019`. External
port 8787 and Caddy admin 2019 were blocked/filtered; port 443 and 22 reachable
from the LAN. From this workspace, trusting the temporary Caddy root CA
(copied over SSH and deleted afterward): `/health` returned HTTP/2 200 with HSTS
and `mock:false`/`authRequired:true`; missing and wrong bearer tokens returned
401 with a Bearer challenge; real Gemini non-stream returned 200 with
`mock:false` (`gemini-3.5-flash-lite`); real SSE returned 200
`text/event-stream` with text deltas and final `done`/`mock:false`; a neutral
in-memory 32×32 blue PNG `inline_data` request returned 200 and answered
“Blue”. TLS 1.2 and TLS 1.3 accepted, TLS 1.1 rejected. Relay journal entries
were aggregate-only (`route`/`status`/`durationMs` and rejection reason); Caddy
journal had zero access-log lines; scans found no token, Gemini key, prompt
marker, Authorization/Bearer text, upstream URL or client IP. No Android code
changed for the host-side VM verification; the later phone HTTPS pass below
added the debug-only network security config and re-ran the offline Gradle
checks. Still unverified: a publicly trusted TLS hostname/certificate,
on-device vision through the relay, and device UI wrong/missing-token copy. The
relay token is stored only on the server (and not in repo/memory); it can be
read locally on the VM for entry into the app and must never be printed in chat
or committed.

Phone HTTPS relay chat (later on 2026-12-27): the user installed the Caddy local
root CA on the RMX5250 and saved the relay origin `https://<LAN-IP>` and access
token in Lucent. The first live Chat attempt returned “Could not reach cloud
relay” and never reached Caddy: targetSdk 35 apps ignore user-installed CAs
unless they opt in via a network security config. Added a debug-only overlay
(`app/src/debug/AndroidManifest.xml` pointing at
`app/src/debug/res/xml/network_security_config.xml`, base-config trusting
`system` and `user` CAs with `cleartextTrafficPermitted="true"` matching the
existing manifest policy, and `tools:ignore` for the intentional debug warnings
`AcceptsUserCertificates`/`InsecureBaseConfiguration`). Release builds keep the
platform default and the merged release manifest has no `networkSecurityConfig`
(checked with `processReleaseMainManifest`). Rebuilt offline on 2026-12-27:
`assembleDebug`, `assembleDebugAndroidTest`, `testDebugUnitTest` (231 tests),
`lintDebug` (0 errors, 6 existing warnings) passed; the 47 instrumented tests
last passed on 2026-12-26 and were not re-run after this debug-manifest-only
change. Installed the debug APK with `adb install -r`, launched, and sent a Chat
turn through the relay; the reply was `relay-ok` badged “Cloud via relay”
(`gemini-3.5-flash-lite`), with relay journal lines aggregate-only
(`route=chat status=200 durationMs=...`). Scans of app logcat, encrypted
`privacy-settings.enc`, relay journal and Caddy journal found no token, Gemini
key, prompt marker, Authorization/Bearer text or upstream URL; Caddy had zero
access-log lines. (A workspace-wide logcat scan matched unrelated ColorOS
`play.googleapis.com/generate_204` telemetry lines, and Caddy's startup journal
shows its own configured listen address; neither was from app/relay traffic.)
Device data was restored byte-for-byte from the pre-test tar backup (sha256 of
`activity.enc`, `chats.enc` and `privacy-settings.enc` match pre-test; the
debug APK remains installed), temporary files were deleted and logcat cleared.
Still unverified: a publicly trusted TLS hostname/certificate,
approved on-device vision through the relay, and device UI wrong/missing-token
copy.

The 2026-12-18 wake-word device pass verified the opt-in “Hey Lucent” flow on
the RMX5250 and fixed a gate/teardown race found during that pass.

## Build and test verification

Verified on 2026-12-26 and re-verified on 2026-12-27 in this workspace with a
temporary JDK 17 / Android SDK 35 toolchain and the checked-in Gradle 8.10.2
wrapper:

- **2026-12-27 debug-only user-CA trust pass:** after adding
  `app/src/debug/AndroidManifest.xml` + `app/src/debug/res/xml/network_security_config.xml`,
  offline `assembleDebug`, `assembleDebugAndroidTest`, `testDebugUnitTest`
  (**231 tests**) and `lintDebug` (0 errors, 6 existing warnings) passed;
  `processReleaseMainManifest` confirmed the release manifest has no
  `networkSecurityConfig`. The 47 instrumented tests last passed on 2026-12-26
  and were not re-run after this debug-manifest-only change.
- `./gradlew assembleDebug` — **passed** on 2026-12-26 after the relay-token
  changes; debug APK ~104 MiB (~109 MB) at
  `app/build/outputs/apk/debug/app-debug.apk` (bundles the arm64-v8a
  sherpa-onnx runtime and zh-en KWS model: ~14 MB AAR, ~5.3 MB assets).
- `./gradlew testDebugUnitTest` — **passed** on 2026-12-26, **231 tests**,
  including new `RelayGatewayTest` (7 MockWebServer tests: bearer header
  placement and body/URL exclusion, missing/malformed token refusal before any
  request, 401/429/503/500 copy without token echo, SSE stream header/deltas and
  401 copy, CloudGateway settings wiring and missing-token failure, generic
  status copy) plus relay-token policy/target/redaction/provider-switch tests in
  `CloudProvidersTest` and missing/invalid token blocks plus first-cloud token
  note in `InferenceRouterTest`; and previously encrypted export/import (11
  tests), chat export formats, chat maintenance, permission-notice matching,
  router/vision-consent disclosure, first-cloud disclosure gates, CloudGateway
  first-disclosure refusal, cloud-provider/URL policy/image payload validation,
  MockWebServer direct SSE and tool-loop cancellation, streaming parser/request,
  local engine/classifier, Markdown, speech, Digital Assistant/app
  matcher/reminders/flashlight and system controls, Live visual-state, web-search
  parsing/relevance filtering, Ollama tag listing, VoiceConsentPolicy (8 tests)
  and 20 wake tests.
- `./gradlew lintDebug` — **passed** on 2026-12-26 with 0 errors and 6 existing
  warnings (see `ENVIRONMENT.md`), keeping `canTakeScreenshot` with
  `tools:ignore="UnusedAttribute"` in the accessibility config. Re-run after UI
  changes.
- **Relay Node suite — 17 passed** on 2026-12-26 via `npm test` in `relay/`
  (Node 26.14.0, built-in `node:test`, fake local Gemini upstream, `ws` client):
  config fail-closed, health, auth/query-token rejection, body/schema/image
  validation, per-hashed-client rate limits, proxy-trust gating, global and
  per-client concurrency, mock + real non-stream/SSE, `inline_data` forwarding
  and reasoning separation, generic upstream errors, timeouts, client aborts,
  Live auth/caps/discard, CLI startup, and log-leak assertions.
- **Instrumented suite — 47 passed** on 2026-12-26 via `am instrument` with wake
  word off: `EncryptedStoresInstrumentedTest` (6), `DataLifecycleInstrumentedTest`
  (5, including the encrypted relay-token at-rest/reload test),
  `ConsentManagerInstrumentedTest` (7), `ChatCloudConsentInstrumentedTest`
  (5), `ChatManagementInstrumentedTest` (4: rename persistence/blank rejection;
  message delete clears orphan attachment and resets an emptied thread;
  shared-attachment retention when deleting a conversation; pending
  consent/disclosure clearing with zero requests), `VoiceSafetyInstrumentedTest`
  (9), `FirstCloudDisclosureInstrumentedTest` (8) and
  `EncryptedChatExportInstrumentedTest` (3: encrypted export → decrypt → import
  as a new persisted thread preserving existing chats, fresh ids, attachment
  metadata with unlinked fresh id, `cloudSafe=false`, no plaintext/passphrase
  marker in any file under the storage root or logcat; wrong/tampered/blank
  passphrase leaving history untouched; 40-thread limit refusing without
  eviction), using isolated cache roots
  and Keystore aliases. Includes the two wake assertions and the vision checks
  (declining screen vision sends nothing, approving sends exactly one image and
  never persists it, a failed/blocked screenshot fails closed to local text
  without a consent card or cloud request), 9 voice safety tests (Live
  hands-free never auto-approves camera vision and spoken “yes” cannot approve;
  Live background discards pending vision, pauses and ignores late TTS; Live
  background stops speech and clears partial listening; TTS unavailable/error
  ends the session with a visible notice; microphone permission error ends the
  session; hands-free text consent still auto-approves; Assistant pending vision
  is discarded without sending; Assistant text consent is left for explicit tap)
  and 8 first-cloud tests (enabling cloud never acknowledges; Chat general
  decline/ack/one-time/second-request; sensitive and vision first-request paths
  keep per-request consent and in-memory image after acknowledgement; Assistant
  sensitive request; Live hands-free never acknowledges/auto-approves sensitive
  text; Live general request sends only after explicit acknowledgement).
- **Device UI — verified** on 2026-12-05, 2026-12-06, 2026-12-07, 2026-12-08,
  2026-12-09, 2026-12-10, 2026-12-11, 2026-12-12, 2026-12-23 and 2026-12-24
  (including the conversation actions menu, export dialog and rename dialog
  opened and canceled without modifying saved chats, and on 2026-12-24 the
  encrypted export dialog with passphrase/confirm fields and no-recovery warning
  plus the import file picker opened and canceled cleanly) on a physical Android 16 (SDK 36),
  arm64-v8a device over ADB Wi-Fi.
  Onboarding,
  local chat, local summary/quiz, cloud disclosure, general and sensitive cloud
  consent, relay validation/clear, direct-provider selection and key entry, real
  Gemini output, the Gemini model dropdown, Markdown-rendered replies, encrypted
  photo attachment, history persistence, activity, chats/activity/all-data
  deletion, screen-context own-package exclusion, and the Digital Assistant (invocation,
  app launch and ambiguity chooser, reminders, alarms, timers, assistant role,
  notification actions, permission denial, Doze delay, Quick Settings tile,
  Android default STT/TTS and per-message Copy/Edit/Speak) were exercised with no
  crash-buffer entries after the fixes below. The later 2026-12-09 polish pass
  verified the assistant-only Speak row, the persistent Auto-speak toggle (new
  reply spoken with it on, silence with it off, no history replay after relaunch)
  and the Chat header label stacked below the screen indicator. The later
  2026-12-10 pass verified the Live hands-free loop end-to-end with typed input for
  deterministic testing: consent, Listening, routed reply, TTS interrupt/resume,
  automatic listening after TTS, temporary retention, the action confirmation
  card, and voice-first assistant startup with a visible voice-status bar.
- **Relay runtime — verified** on 2026-12-05 with Node 26.14.0: health, mock chat,
  invalid-request handling and Live WebSocket start/stop passed, and prompt
  content did not appear in logs. **App-to-relay requests verified** in mock mode
  through the debug loopback relay; no real relay upstream was called.
- **Direct provider — verified** on 2026-12-06 with a real Google Gemini API key:
  encrypted key save, cloud opt-in, real replies, route badge, per-request
  sensitive consent (approve and decline), model change, and a local-only image
  attachment. No plaintext key appeared in app-private files or logcat. The
  2026-12-07 build added the model dropdown and Markdown rendering (below).
- **2026-12-11 assistant-sheet pass — verified** on the physical device: the
  frosted PEEK/HALF/FULL sheet, chips, inline screen-access card, local timer
  confirmation, photo attach/remove with encrypted preview, sheet expand/close,
  back, the Settings toggle, and the overlay over Settings. With the overlay open,
  Settings stayed the top resumed activity with `mViewVisibility=0x0`; typing and
  a real Gemini reply, inline scope cards, Live listening/stop, the photo-picker
  round-trip, screen-context capture (28 Settings elements, local-only) and
  back-to-Settings all worked. Turning the setting off reopened the in-Lucent
  sheet and started no overlay service; a cold-start overlay no longer leaks a
  queued sheet into the next in-app launch.
- **2026-12-12 Live-surface pass — verified** on the physical device: the dark
  floating sheet and backdrop, Ready/Listening/Speaking/Muted waveform states,
  mic consent and session start, mute/unmute, text-mode pause and typed turn
  with spoken reply, tap-to-interrupt from Speaking back to Listening, the
  CameraX preview card with front/rear flip (local-only; camera permission was
  granted), the “Sharing screen” pill and a local screen reply for an
  `includeScreen` turn, and the ended state. Accessibility was re-enabled after
  reinstall. Frames, audio and screen text were not stored.
- **2026-12-18 wake-word pass — verified** on the physical RMX5250 (Android 16)
  over ADB: Settings disclosure + microphone (Allow always) + notification
  permission, toggle on, and persistent public “Listening for ‘Hey Lucent’”
  notification; external “Hey Lucent” TTS-loop playback detected with the
  screen on and (asleep) off; locked wake posted public notification 7303
  “Unlock to continue” with no Lucent activity start, no recognizer and no
  command capture, cleared on unlock; unlocked wake opened the over-app
  assistant with a wake-listen turn that started the on-device-only
  `SpeechRecognizer` path and failed closed with “On-device speech recognition
  stopped. No network fallback was used; typing still works.” (the device's
  system recognition service fails to bind); pausing showed “Another app is
  using the microphone” while an STT activity recorded and “Lucent is open”
  while the assistant was up, resuming after each; Privacy Hub microphone
  revoke turned wake word off, stopped `WakeWordService`, removed its
  notifications and released the partial wake lock; no audio/transcript files
  appeared under `files/` or `cache/`. The pass found and fixed a teardown
  race: `WakeWordService` now evaluates the gate/trigger in the capture loop
  while the detecting `AudioRecord` (and its session id) is still active.
- **2026-12-23 first-cloud disclosure pass — verified** on the physical RMX5250
  (Android 16): against a temporary local mock HTTP endpoint via `adb reverse`
  with neutral synthetic prompts (content not recorded), Chat showed the
  one-time disclosure for the first general request (decline: zero requests),
  showed it again on the next request, then sent exactly one mock request and
  reply on **Acknowledge & send**, and skipped it on a third general request;
  after acknowledgement a synthetic sensitive-category prompt and a Live camera
  frame still showed their per-request consent cards and declines sent nothing;
  after restoring pre-acknowledgement data, the over-app Assistant showed the
  inline disclosure with the voice-cannot-acknowledge notice and **Keep local**
  sent nothing. Assistant acknowledge and Live first-cloud card paths are
  instrumented-tested. Temporary test provider/mock server/reverse/test APK were
  removed and original app data restored (cloud on, Accessibility off/unbound,
  wake word off, TTS unchanged).
- **2026-12-19 vision/system-controls pass — verified** on the physical RMX5250
  (Android 16):
  - Added real one-shot cloud vision for screenshots, camera frames and image
    attachments, each with a vision-specific one-time consent card; voice
    auto-approve/voice “yes” never approves vision. Screen capture now uses
    `android:canTakeScreenshot="true"` (the service had capabilities 129 after
    reinstall), `ScreenContextService.takeScreenshot`/`takeScreenshotOfWindow`,
    in-memory JPEG encoding (`ImageEncoder`), and fail-closed local text plus
    `screenshotNote` on failure/protected/API 29/timeout.
  - Device-verified: with cloud enabled and Google Gemini configured, a Settings
    screen question showed the full vision disclosure; approving **Send image
    once** sent one screenshot to `gemini-3.5-flash-lite` and returned a real
    screen description; footer/route noted “one screenshot sent once” and “Cloud
    • Google Gemini”. Local/decline paths are covered by passing instrumented
    tests.
  - Device-verified camera: app-level consent → preview; **Ask what camera sees**
    captured a frame and showed the camera-frame consent card while the footer
    read “Hands-free cloud for text · vision always asks”; **Keep local** produced
    “Okay, I didn't send that to the cloud. Nothing left this device.”; closing
    the preview consumed ONCE and the next preview request showed consent again.
    No camera frame was sent to cloud during this 2026-12-19 pass; an approved
    camera-frame upload was completed on 2026-12-20 (above).
  - Device-verified controls: “turn on the flashlight” / “turn off the
    flashlight” presented confirmation and toggled the torch both ways; “turn on
    wifi” presented confirmation, opened the Wi-Fi panel
    (`com.oplus.wirelesssettings`), showed the honest tap-the-switch guidance,
    and left `wifi_on` at 0.
  - Relay runtime: `node --check relay/server.mjs` passed and mock-mode
    `POST /v1/chat` accepted valid base64 image input (HTTP 200 mock) while
    rejecting bad MIME, invalid base64, image on non-user roles and empty
    messages with HTTP 400. Real relay upstream with images remains unverified.
- **Not verified:** direct OpenAI/Anthropic requests with real keys (Gemini and
  OpenRouter are device-verified), real relay upstream including image
  forwarding (approved screenshot, camera-frame and attachment uploads were
  verified with direct Gemini on 2026-12-19/2026-12-20, and JVM/MockWebServer
  tests cover the payloads), an open-microphone barge-in/Gemini Live audio
  bridge, power-button
  assistant invocation (OEM-reserved on the test device), Quick Settings tile
  behavior above a secure keyguard (the test device has no secure lock
  credential), system camera capture/return, overlay or screen-context behavior
  above a secure keyguard (overlay over a non-Settings app and third-party
  password redaction are now device-verified; 2026-12-22),
  relay auth/TLS/rate limiting, real Nano/on-device vision/OAuth/AISeal,
  localization, release signing, Wi-Fi/Bluetooth/hotspot/location/mobile-data/
  airplane-mode direct toggling (blocked by Android; app guides the user), and
  screen touch/scroll/pinch automation (deferred). Wake-word residuals:
  live-call pausing on device (policy-tested only), successful on-device wake
  STT (the test device's recognizer fails to bind) and false-accept rate in
  noise. TTS engine unavailability was reproduced on device in Live by
  temporarily disabling both installed TTS engines; the assistant's
  TTS-unavailable path is covered by instrumented ViewModel tests. Assistant
  pending-vision discard under backgrounding is instrumented-tested (the Live
  path is device-verified). All-data wipe on the live device was skipped to
  preserve the saved cloud key; the instrumented data-lifecycle seam test covers
  its `cancelWakeWord` call.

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
- **Reminder Done cold-start race:** the notification action receiver could run
  after Android started a fresh process, so its in-memory reminder list was empty.
  `remove()` then rewrote the encrypted archive with that empty list, which could
  delete every other reminder. The receiver now calls `load()` before any
  mutation. Device-verified by killing the process, pressing **Done**, and
  confirming a second scheduled reminder survived.
- A failed encrypted-store read now logs only the filename and exception class,
  never plaintext, to make future key/envelope mismatches diagnosable.
- **Overlay cold-start false negative:** an assistant invocation right after a
  cold start read the default `assistantOverOtherApps=false` before the encrypted
  settings finished loading, so it silently opened in Lucent. `MainActivity` now
  waits for `PrivacySettingsRepository.awaitLoaded()` before choosing the host.
- **Background activity starts from the overlay:** launching the photo picker or
  Accessibility settings from the service was blocked by Android 14+ BAL rules.
  Those user actions now go through `PendingIntent.getActivity` with the creator
  opt-in, and a transparent `AssistantBridgeActivity` handles activity results.
- **Over-app screen read:** accessibility hid the app window under the full-screen
  overlay, so a screen chip returned “no other app window”. The capture wrapper
  hides Lucent's overlay for the explicit read, retries briefly, then restores it.
- **Screenshot capability missing (2026-12-19):** `accessibility_service_config.xml`
  lacked `android:canTakeScreenshot="true"`, so every screenshot attempt failed
  and fell back locally. Added it (with `tools:ignore="UnusedAttribute"` for
  minSdk 29, since the attribute is API 30+); device capabilities now report 129
  and approved screen vision works.
- **Camera ONCE consumed too early / denial flow (2026-12-19):** the Live camera
  permission flow consumed ONCE before preview started and did not distinguish
  system-permission denial from app consent. Now ONCE is consumed on preview
  close/session end/ON_STOP, denial explains permission/settings, and the app
  consent card re-prompts after consumption.
- **Voice auto-approval could bypass vision consent (2026-12-19):** hands-free
  auto-approve is now gated to non-vision turns (`visionKind == null`), and voice
  “yes” cannot approve a pending vision card. Only the explicit on-screen
  **Send image once** button approves it.
- **Voice safety regressions (2026-12-20):** backgrounding the assistant during a
  spoken reply left the sheet in Speaking because stopping TTS cleared its
  completion callback without resetting local state; it now clears `voiceSpeaking`,
  suspends voice replies and ignores late TTS completion. Live ignores late
  speech callbacks after a background pause, and backgrounding/resuming or
  leaving the surface discards any pending in-memory vision card instead of
  keeping a dormant approval card. `SpeechPlayback` ignores stale
  `onError`/`onDone` callbacks after stop/release, stops the engine on a partial
  `speak` failure and reports empty chunks as errors. A revoked microphone ends
  an active assistant voice session instead of leaving the loop paused.
  `VoiceConsentPolicy` centralizes the rule that hands-free auto-approval covers
  only non-vision text and spoken “yes” never approves a pending vision card.
  TTS unavailable/error now ends the session with a visible notice instead of
  staying in Speaking (verified in Live with both TTS engines disabled, then
  restored).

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
  node/byte/depth bounds, own-package exclusion, and one optional in-memory
  screenshot (`canTakeScreenshot`; API 30+ `takeScreenshot`, API 34+
  `takeScreenshotOfWindow`, 2.5 s timeout, JPEG encode off main thread).
  Fail-closed local text plus `screenshotNote` if capture is unavailable. In
  over-app mode the overlay is hidden only for the explicit capture, then
  restored. No background capture, area selection or automation.
- First-cloud-request disclosure: `PrivacySettings.firstCloudDisclosureAcknowledged`
  defaults to false (legacy `cloudDisclosureAcknowledged` JSON ignored so existing
  installs see it once); `InferenceRouter` returns `CloudDisclosureRequired`
  with a structured `CloudFirstUseDisclosure` (destination, transport, what is
  sent, retention, direct-endpoint/search note) for every optional cloud path on
  Chat, Digital Assistant and Live until acknowledged. Explicit on-screen
  **Acknowledge & send** or **Keep local**; enabling cloud, onboarding and
  hands-free voice never acknowledge; `VoiceConsentPolicy` blocks auto-approval
  until acknowledged and voice cannot acknowledge; `CloudGateway.complete`/
  `stream` also refuse while false. Pending state preserves vision image/context;
  sensitive/vision requests still stop at their per-request consent afterward.
- Chat management, export and import: `ChatViewModel`/`ChatRepository` support
  per-message delete, conversation rename and conversation delete; deleting
  cancels generation/streaming, clears pending consent/disclosure, removes empty
  threads, resets active state and deletes orphaned encrypted attachments.
  `ChatExporter` formats Markdown/JSON/plain text in memory without reasoning,
  streaming placeholders or attachment bytes; **Share as text** warns that the
  share-sheet copy is unencrypted. `EncryptedChatExport` encrypts the structured
  export into a versioned, AAD-authenticated `.lucent` envelope
  (PBKDF2-HMAC-SHA256 210,000 iterations + AES-256-GCM with random salt/IV),
  wipes passphrase/key/plaintext buffers after use, and writes only the chosen
  file through Android’s `CreateDocument` Save-to picker with no storage
  permission. Import from Chat history uses `OpenDocument` (16 MiB cap), decrypts
  locally, fails closed on wrong passphrase or tamper without importing, shows a
  title/message-count preview, and adds a new encrypted thread with fresh ids,
  200-message cap, attachment metadata only and `cloudSafe=false`;
  `ChatViewModel.importConversation` refuses at the 40-thread limit instead of
  evicting existing chats. No export/import network path exists.
- Permission-denial polish: shared `PermissionDenial.kt` app-settings intent,
  permanent-denial advisory copy and notice matching; **Open settings** actions in
  Chat, Live, Assistant (in-app + overlay service), Settings wake notice and
  Privacy Hub.
- One-shot cloud vision consent: `InferenceRouter` returns a vision-specific
  `CloudConsentRequired` only with cloud enabled/configured/online, otherwise a
  local explanation. Explicit on-screen **Send image once** vs **Keep local** for
  one screenshot, on-demand camera frame or encrypted attachment; voice
  auto-approve and voice “yes” never approve vision. `EncodedImage`/
  `ImageEncoder` keep the single JPEG in memory (1280 px max edge, stepped JPEG
  quality, 1.2 MB cap, redacted `toString`). `CloudGateway` validates and sends
  provider-native image payloads (OpenAI data URL, Anthropic base64 source,
  Gemini `inline_data`) only on that final user message; never persisted or
  added to cloud history. Relay validates images (≤4, user role, allowed MIME,
  valid base64, ≤2M chars each, ≤4M total, 6 MB body) and forwards Gemini
  `inline_data`; mock-mode image acceptance and invalid-shape rejection verified.
- On-demand Live camera capture: `LiveCameraPreview` CameraX viewfinder plus
  **Ask what camera sees** (`ImageCapture`), off-main-thread bitmap/JPEG encode
  and recycle; no recording, continuous analysis or storage. Camera ONCE consent
  is consumed on preview/session end/ON_STOP without early consumption; frame →
  vision consent card → **Keep local** discard and **Send image once** → real
  Gemini reply were device-verified.
- System controls: confirmed torch toggle via `CameraManager.setTorchMode`
  (device-verified on/off, camera-in-use/missing-flash/permission failures
  reported); Wi-Fi/mobile data open `Settings.Panel` when resolvable, and
  Bluetooth/hotspot/location/airplane mode open their Settings pages, stating
  the user must tap the switch and nothing was changed automatically; no extra
  radio/location/`WRITE_SETTINGS` permissions.
- Dark frosted-glass assistant sheet: draggable PEEK/HALF/FULL stops, aura,
  header controls, screen chips, inline notices/answers and a pill composer with
  photo, dictation and Live actions. Same sheet and voice stack in both hosts.
- Optional over-app host: `SYSTEM_ALERT_WINDOW` gated by the user’s Display over
  apps permission and an off-by-default setting; `AssistantOverlayService`
  (special-use FGS + Compose overlay, FLAG_SECURE, ongoing notification),
  transparent `AssistantBridgeActivity` for picker/permission/deep-link results
  with PendingIntent BAL opt-in, and an in-Lucent fallback.
- Hands-free voice conversation: Android `SpeechRecognizer` loop, Android
  `TextToSpeech` playback with completion callbacks, tap-to-interrupt/stop,
  lifecycle pause, silence retry with Resume, visible phase bar, and a shared
  in-memory `VoiceSessionBus` used by Privacy Hub/Settings indicators. The Live
  tab now owns this loop; the old PCM relay service and bus were removed.
- Voice safety: `core/voice/VoiceSafety.kt` (`VoiceConsentPolicy`) is shared by
  Live and the assistant: hands-free cloud auto-approval covers only non-vision
  text, and spoken transcripts/“yes” never approve vision. Backgrounding Live
  pauses and discards pending vision; backgrounding the assistant during TTS
  clears Speaking and late TTS callbacks are ignored; leaving the assistant
  discards pending vision. Microphone revocation ends active voice/dictation on
  resume, and TTS unavailable/error ends the session with a visible notice.
  `SpeechPlayback` filters stale callbacks, stops on partial speak failure and
  errors on empty chunks. Covered by 5 JVM policy tests and 9 instrumented
  `VoiceSafetyInstrumentedTest` tests; Live background/pending-vision/TTS
  unavailable, Assistant background during Speaking, and microphone revocation
  were also exercised on the RMX5250 (Android 16).
- Chat ViewModel: threads, encryption, screen questions, cloud consent,
  action confirmation, cancellation, attachments, data-deletion refresh.
- Compose UI: chat with rich cards/image attachments/history sheet, onboarding,
  Live, Privacy Hub, Settings, shared components and privacy dialogs.
- On-device Digital Assistant: deterministic command/time parser, action executor,
  frosted-glass bottom sheet with PEEK/HALF/FULL stops, suggestions, confirmation
  cards and an ambiguity chooser, optional over-app overlay host,
  assistant-role request/status, `ACTION_ASSIST` /
  `ACTION_VOICE_COMMAND`, Settings/Chat/notification and “Ask Lucent” Quick
  Settings invocation. App/Settings/camera/web search launch directly; ambiguous
  app names require a label/package choice; reminders, alarms, timers, navigation,
  dialer, flashlight and Wi-Fi/mobile-data/Bluetooth/hotspot/location/airplane
  controls are confirmed. No `QUERY_ALL_PACKAGES`; app lookup uses launcher
  activities.
- Encrypted reminders (`reminders.enc`) scheduled with WorkManager using an opaque
  id; notification channel, permission-aware delivery with an explicit saved-
  reminder warning, list/delete, all-data-wipe inclusion. Notifications are
  private on the lock screen with a generic public version, Done and Snooze
  actions, and 24-hour encrypted retention of fired reminders so actions survive
  process death; the action receiver hydrates the archive before mutating.
- Self-hosted Node relay: `/health` (unauthenticated metadata), `/v1/chat` with
  optional Gemini upstream (6 MB body, image schema validation, Gemini
  `inline_data` forwarding), `/v1/live` mock, no prompt logging. Required
  `RELAY_AUTH_TOKEN` bearer auth (constant-time SHA-256), hashed-client
  in-memory rate limits (30/60 s default), concurrency caps (16 global/2 per
  client chat; 16/2 live), aggregate-only logs, loopback default bind and
  `RELAY_TRUST_PROXY` opt-in are implemented and covered by 17 Node tests with a
  fake upstream (2026-12-26); `relay/deploy/` has Caddy/nginx/systemd examples.
  With the user's real key in untracked `relay/.env`, real Gemini non-stream,
  SSE streaming and `inline_data` image forwarding plus a device chat through
  `adb reverse` with the encrypted token were live-verified on 2026-12-26. A
  separate Debian 13 LAN test VM with Caddy internal TLS verified HTTPS/HSTS/
  TLS1.2+1.3/SSE/image forwarding and aggregate-only logs on 2026-12-27, and a
  phone Chat over that VM's internal CA returned `relay-ok` badged “Cloud via
  relay” after adding debug-only trust for user-installed CAs (release stays
  system-CAs-only). Public trusted-certificate TLS deployment, on-device vision
  through the relay and a device UI wrong/missing-token pass remain unverified.
- Retention cutoff uses a tested UTC calendar-month helper. This fixes a real
  device startup crash caused by `Instant.minus(..., MONTHS)`.
- Opt-in “Hey Lucent” wake word (off by default): encrypted `wakeWordEnabled`,
  Settings disclosure and microphone (ALWAYS grant) + notification permission
  flow, `WakeWordPolicy` pure gating (feature, mic consent, OS permission, call
  mode, other-app recording, assistant visibility, engine ready), in-memory
  `WakeWordRuntime` status/visibility/start-ack bus, and `WakeWordService`
  microphone FGS with persistent notification/Turn off, partial wake lock only
  while capturing, 16 kHz PCM16 in-memory `AudioRecord` → bundled sherpa-onnx
  v2.0.4 `KeywordSpotter` (slim arm64-v8a AAR; zh-en KWS model in
  `assets/wake/`), wake → assistant/overlay wake-listen request or “Unlock to
  continue” notification when locked (no command capture), silent fallback
  “Lucent is ready — Tap to speak” notification after 2 s without assistant ack,
  and post-wake `SpeechRecognizer` on-device-only path with fail-closed notice.
  Revoking microphone clears the flag; wake service is cancelled on all-data
  wipe. Runtime/model licenses in `NOTICE` and `THIRD_PARTY_NOTICES.md`.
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
  “Ask about this screen” correctly refused Lucent's own package. (The third-party
  trigger was later addressed by the 2026-12-11 sheet/overlay pass and verified
  over Settings.) `uiautomator dump` temporarily unbinds accessibility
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
  needs an explicit device test. *(Verified in the 2026-12-14/15 provider trust
  pass: switching Custom OpenAI-compatible → Self-hosted relay cleared the saved
  key and no plaintext key remained in app storage.)*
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
- The 17 parser tests cover apps, Settings, camera, relative/compound/tomorrow/
  noon/tonight reminders, “remember to”/“don’t forget to” reminders, alarms,
  timers, search, navigation, dialer, informational commands, fallback, wake
  prefixes and duration parsing.

## Speech and message tools device test (2026-12-09)

- **Voice input:** the microphone consent dialog offered once/this chat/always;
  after granting, Android's runtime prompt appeared and the system
  `SpeechRecognizer` dialog opened. It returned “hello”. The dialog states that
  the default system service may use the network and that Lucent stores no audio.
- **Speech output:** **Speak** under a message started the installed default TTS
  engine (`app.marmalade.tts` according to logcat) and the button became **Stop**;
  Stop ended playback. A reply that produced only 11 characters finished before
  the next UI dump, which is expected.
- **Copy:** tapping Copy then pasting into the composer returned the exact message
  text, proving the system clipboard path.
- **Edit:** editing the user prompt “what day is it” to “reply with exactly one
  word” removed the later reply and its reasoning, then streamed a fresh
  assistant reply. The action row survived on both Chat and Digital Assistant
  user and assistant bubbles.
- **Unit tests:** `SpeechTextTest` covers Markdown flattening, code fences,
  blank input and long-message chunk boundaries (5 tests; 96 total).

## Auto-speak and header polish device test (2026-12-09)

- **Assistant-only Speak:** after the tweak, the Chat user prompt showed only
  **Copy** and **Edit**; its assistant reply still showed **Copy** and
  **Speak**. The Digital Assistant user turn showed **Copy** and **Edit**;
  its reply showed **Copy** and **Speak**.
- **Persistence:** the **Auto-speak** chip was enabled in Chat, survived a
  force-stop and relaunch, and still reported `checked=true` in the Assistant
  composer. It is off by default on a fresh install.
- **Automatic playback:** with Auto-speak on, sending “battery level” in the
  Digital Assistant produced “Battery is 99%” and started/finished a system TTS
  session (`app.marmalade.tts`) without tapping **Speak**. Logcat showed the
  session being created and removed after the reply finalized.
- **No replay:** force-stopping and relaunching with Auto-speak on produced no
  TTS session in the first five seconds, so existing history was not read again.
- **Off behavior:** toggling Auto-speak off and asking “what time is it” produced
  the reply with no TTS session at all.
- **Header:** the Chat top bar now stacks **Lucent**, the screen on/off dot, and
  the **Cloud opt-in**/**Local-first** label; a screenshot and the UI dump both
  showed the label below the screen indicator.

## Digital Assistant polish device test (2026-12-08)

Physical Android 16, same device, final debug build:

- **App ambiguity:** “open c” returned five candidates with labels and package
  names (Calculator, Calendar, Camera, Clock, CoMaps) instead of opening one.
  Selecting Clock launched `org.fossify.clock`; cancelling cleared the chooser
  and reported “No app was opened.”
- **Private reminder notification:** a delivered reminder had
  `vis=PRIVATE` with a public version titled “Reminder” and text “Unlock to
  view”; the real text appeared only in the unlocked/private content, and two
  action buttons were present.
- **Snooze:** pressing **Snooze 10 min** on the posted notification removed it and
  rescheduled the same encrypted reminder. It re-fired about ten minutes later
  (plus normal WorkManager batching).
- **Done after process death:** the app process was killed while the notification
  remained. Pressing **Done** cold-started the receiver, removed only that fired
  reminder and notification, and left a control reminder scheduled for 13:09.
  Before the fix this action could have wiped the control reminder.
- **Notification denial:** the Android notification toggle was turned off and the
  runtime “Don’t allow” button chosen. The reminder still saved and the result
  said “Notifications are off, so this reminder is saved in Lucent. Turn on
  notifications to be alerted at that time.” Re-granting before the due time
  restored delivery.
- **Doze:** with the screen off and deep idle forced, a reminder due at 10:24 was
  still absent at 10:24:41. After `dumpsys deviceidle unforce`, it posted at
  10:25:40. A first attempt with the screen on delivered on time, so screen-off is
  needed for a meaningful Doze check; WorkManager remains inexact.
- **Quick Settings tile:** “Ask Lucent” was added with
  `cmd statusbar add-tile`; clicking it while Settings was foreground opened the
  assistant. The test device has no secure lock credential, so the secure-keyguard
  path is not claimed.
- No crash-buffer entries; test reminders were deleted and no reminder jobs
  remained.

## Streaming and reasoning device test (2026-12-09)

Physical Android 16, same device, final debug build with a real Google Gemini
direct key (`gemini-3.5-flash-lite`) and cloud assistance enabled:

- **Incremental chat streaming:** a short answer was already readable while the
  reply was still arriving. A longer eight-paragraph request grew from ~479 to
  ~841 rendered characters within about three seconds, then stabilized; the UI
  showed no separate full-body swap at the end.
- **Reasoning:** the same request displayed a collapsed **Reasoning** row before
  the answer. Expanding it showed Gemini's own planning text ("Analyzing the
  structural requirements…"); the answer paragraphs remained separate. Collapsing
  restored the answer-only view. Reasoning text never appeared inside the answer.
- **Assistant surface streaming:** a three-paragraph water-cycle request in the
  Digital Assistant grew from ~280 to ~1,113 characters across two dumps and
  finished with the same direct-provider detail line.
- **Stop mid-stream:** a long request was stopped while text was arriving. The
  turn ended with “Stopped. No further processing will continue for this turn.”,
  kept the partial text, recorded “Stopped by you”, and stopped generating.
- **Persistence:** after `am force-stop` and relaunch, the stopped partial reply
  and its “Stopped by you” metadata were present exactly once. Conversation
  history showed one thread and no duplicate placeholder row.
- **Protocol-level relay check:** the mock relay streamed JSON SSE text chunks and
  a terminal `{"done":true,...}` frame under `curl`; `CloudStreamingTest` covers
  SSE parsing, reasoning separation, the streaming request flags and the
  non-streaming path. A real relay upstream was not exercised, and the device
  relay path was not re-tested in this pass to avoid clearing the just-entered
  direct key.
- Not verified: provider reasoning for OpenAI/Anthropic on device, a real relay
  upstream, mid-stream HTTP error rendering on device, and streamed replies across
  a process death while the placeholder is still in flight.

## Trust audit — command-like fallback (2026-12-09)

- **Finding:** general, non-sensitive prompts intentionally use cloud without a
  per-request dialog once cloud assistance is globally enabled; per-request consent
  is reserved for sensitive categories. A reminder-like phrase that the
  deterministic parser did not recognize therefore fell through as a general
  prompt and was eligible for cloud. That matches the documented model, but it is
  not obvious to a user who typed something that looked like a device command.
- **Hardening:** the parser now treats “remember to …” and “don’t forget to …” as
  reminder intents, including the missing-time clarification, so these common
  phrasings never enter the cloud path.
- **Device verification:** “remember to water the plants” replied “When should I
  remind you?” with no cloud badge. Supplying “in 1 minute” confirmed the pending
  reminder for “water the plants” at the stated time without a model call;
  **Cancel** left no scheduled job.
- **Residual:** a general non-sensitive question still goes to cloud without a
  per-request dialog after the one-time disclosure. Requiring consent for every
  cloud turn would be a product-policy change, not a bug fix; keep the current
  sensitive-only model unless the policy is revisited.

## Privacy tests and fail-closed pass (2026-12-14)

- **Harness:** `EncryptedJsonStore`, `EncryptedAttachmentStore`,
  `PrivacySettingsRepository`, `ChatRepository` and `ActivityRepository` accept
  an optional storage root, and `ConsentManager` accepts a test-only
  permission override. Production wiring is unchanged.
- **Instrumented suite:** 16 tests in `app/src/androidTest/` cover AES-GCM
  round-trips and ciphertext-only files, tamper/wrong-key rejection, attachment
  id validation and deletion, consent once/session/always scopes, denied OS
  permission failing closed, session isolation, retention order,
  hydrate-before-purge, and deletion of archives, attachments and settings. Each
  test uses a random cache root and Keystore alias and deletes them afterwards.
  A test also asserts that a retention pass with nothing expired leaves the
  encrypted files byte-identical. Passed on the RMX5250 (Android 16) via
  `am instrument`; a before/after hash check of the real stores was unchanged and
  no randomized cache roots remained.
- **Do not** run `connectedDebugAndroidTest`: it uninstalls the app at the end and
  wiped local data during the first attempt. Use the manual `am instrument`
  sequence in the README.
- **Fail-closed device results:** denied microphone prompt shows the requirement
  notice and starts nothing; backgrounding releases the recognizer and camera,
  and returning shows a new distinct “Paused / Resume listening” state instead of
  “Muted” with a stale “Listening again” notice; revoking Accessibility during a
  screen share clears the pill and `includeScreen` with a notice; no audio,
  frame, screen text or attachment plaintext appears in app storage.
- **Startup hardening:** `AppContainer` no longer runs retention at process start
  or rewrites archives during initialization. Startup only reads settings,
  consent, activity and reminders; retention runs from `LucentRoot` and the daily
  worker, and purge paths skip the write when nothing is removed. This keeps an
  instrumentation-only process strictly read-only.
- **Fixed during the sweep:** a pause due to background now clears transient
  notices; a mic permission re-check on resume ends any session that lost access;
  screen-share revocation uses two consecutive misses (~3s) so a stale
  AccessibilityManager read cannot cancel a just-enabled share.
- **Still manual:** cloud-consent decline needs an injected fake container for
  UI automation; it stays in the manual pass. Camera-prompt denial was not
  repeated on device because it mirrors the verified mic path.

## Provider trust pass (2026-12-14/15)

- **Network-path tests:** `DirectGatewayStreamTest` (7 tests, OkHttp MockWebServer)
  covers partial SSE deltas followed by one done event, a mid-stream error after
  partial text, HTTP 500 detail surfacing, key redaction in both error paths,
  Anthropic thinking-vs-answer separation, and auth placement (Bearer only; no
  key in the URL). `CloudProvidersTest` gained provider-switch coverage: switching
  clears the saved key, resets the model, seeds custom base URLs, drops the key
  when returning to relay, and leaves the key untouched on re-selection.
- **Device mock pass:** with a local mock endpoint (`tools/mock_provider.py`,
  `adb reverse tcp:8099`) and a fake 18-character key entered through Settings,
  the app streamed `Partial answer. Second part.` with a `Cloud • Custom
  OpenAI-compatible` badge; a mid-stream error showed `Cloud • not completed` with
  the provider message; an HTTP 500 showed “declined the request (HTTP 500) …
  Nothing was retried.”; a reasoning scenario rendered the separate Reasoning
  section. The mock recorded `Authorization: Bearer …` with
  `key_in_url=false`; app-private files contained no plaintext key and logcat had
  no app entry with it (the only match was `adbd` echoing the test command).
- **Fixed:** custom-provider Model ID became a read-only dropdown after the first
  save (the saved model was the only option), so it could not be changed. Custom
  providers now always keep the editable Model ID field; built-in providers keep
  the curated dropdown.
- **Fixed:** mid-stream provider errors now redact the key before truncation via
  `sanitizeProviderError`, matching the HTTP-status path; previously a key echoed
  in an SSE error could surface verbatim.
- **Restored:** provider switched back to Self-hosted relay (key cleared), cloud
  assistance turned off, and the mock test conversations deleted. Accessibility
  left enabled as before the pass.
- **Still pending:** real-key OpenRouter, OpenAI and Anthropic calls (the user
  must supply keys through Settings), and a real Claude/GPT model-list refresh.

## OpenRouter real-key and insecure-HTTP pass (2026-12-15)

- **OpenRouter:** selected in Settings, saved the user’s real key, and completed
  real streaming requests through `https://openrouter.ai/api/v1` with the
  `openrouter/free` router. A second turn used
  `nvidia/nemotron-3.5-lightning:free` selected from the curated dropdown; both
  replies streamed, showed `Cloud • OpenRouter`, appeared in the Reasoning
  section, and attributed the model in the route detail. The key survived a
  reinstall, and `sk-or-v1-` did not appear in app-private files or app logcat.
- **Model catalog:** removed the stale `baidu/ernie-5.5-flash-preview:free`
  entry and added `z-ai/glm-5.3:free`; all other curated OpenRouter IDs matched
  the live public catalog.
- **Insecure HTTP opt-in:** added **Allow insecure HTTP** in Cloud AI settings
  (off by default). Policies accept `http://` only when it is on (or for debug
  loopback), the consent copy says “unencrypted HTTP connection”, and turning it
  off clears saved HTTP endpoints. Manifest cleartext is enabled at the platform
  level so the opt-in can reach a local model; the app policy remains the gate.
  Covered by policy/router tests; Ollama end-to-end pending its LAN URL.
- **Not attempted:** OpenAI and Anthropic real-key calls, because the user does
  not have free keys for them.

## Local model pass (2026-12-16)

- **Ollama verified end-to-end:** selected Custom OpenAI-compatible with base
  `http://10.70.123.145:11434/v1`, an empty key and insecure HTTP on. Streaming
  replies arrived from `qwen3.5:4b` with `Cloud • Custom OpenAI-compatible`, no
  `Authorization` header, and route detail “no API key used”. The endpoint sent
  reasoning deltas and tool calls compatible with the OpenAI wire format.
- **Auto-unload:** saving a different custom-model ID now calls Ollama's native
  `<origin>/api/generate` with `keep_alive: 0` for the previous model before the
  settings write. Device check: while `qwen3.5:4b` was loaded, switching the
  model and saving emptied `/api/ps` and showed “The previous model was released
  from memory”; the failed target (`qwen2.5:3b`, not installed) did not prevent
  the settings change. Returned the device to `qwen3.5:4b`.
- **Markdown reasoning:** the Reasoning section renders through
  `MarkdownText(compact = true)` instead of plain `Text`. Device check with
  thinking enabled produced a Reasoning section whose bullets and paragraphs
  rendered as separate parsed nodes, plus the correct answer `391`.
- **Local web search:** off-by-default **Web search for this model** switch for
  custom OpenAI-compatible endpoints. The model receives a `web_search` tool;
  Lucent runs up to two rounds of keyless Wikipedia + Google News RSS searches,
  appends untrusted tool messages, and asks for a final answer. Device check
  produced six source links under the reply and a route detail ending in
  “• web search”. No prompt text is sent to the search endpoints.
- **Fixed during the pass:** `streamWithSearch` initially ran OkHttp on the main
  thread (`NetworkOnMainThreadException`); added `flowOn(Dispatchers.IO)`. Tool
  messages were also being dropped by the shared blank-text filter, so assistant
  tool-call turns now survive request sanitisation. Both paths have JVM tests.
- **Totals:** 141 JVM tests pass, lint reports 0 errors (6 warnings, 4 info),
  debug APK builds and installs. Accessibility re-enabled after install; the
  web-search switch is on and model thinking is disabled again, matching the
  intentional device state.

## Trust verification and local-model polish (2026-12-17)

- **Cloud-consent instrumentation:** added `ChatCloudConsentInstrumentedTest`
  (2 tests) driving the real `ChatViewModel` and `AppContainer` with an isolated
  storage root, an injected online override and a loopback MockWebServer as a
  custom OpenAI-compatible endpoint. Declining cloud consent sent zero requests
  and recorded a blocked local turn; approving sent exactly one request (with no
  `Authorization` header because the custom key was blank) and recorded the
  disclosure. Production wiring is unchanged (`storageRoot` defaults to
  `filesDir`, `networkOnlineOverride` defaults to the platform check).
- **Fail-closed device checks:** revoking microphone and camera in Android
  Settings updated Privacy Hub to “Revoked in Android Settings” / “Not granted”.
  Starting Live with the microphone revoked stopped at the consent dialog and
  started nothing. With OS camera permission denied, “Take photo” → app consent
  “Allow once” → Android runtime prompt → “Don't allow” stayed in Chat with
  “Permission was not granted. Nothing was captured.” and opened no camera
  activity. Permissions were restored to “Allow only while using the app”.
- **Voice config change:** rotating the device during a Live listening session
  ended the session cleanly with the waveform back at Ready, no active
  recognizer/TTS, and no crash. Session resume after rotation is not implemented.
- **Ollama installed-model picker:** local/private custom OpenAI-compatible
  endpoints show **Load installed models**, which GETs `<origin>/api/tags`,
  refuses public hosts, and offers sorted unique names in a dropdown that fills
  the editable Model ID field. Device check listed all nine installed models;
  selecting `qwen3.5:9b` saved it and released the previously loaded model
  (`/api/ps` empty).
- **News relevance filter:** Google News RSS items are filtered by meaningful
  query-token overlap (stop words/short tokens ignored), falling back to the
  unfiltered list when fewer than two items match. Five new JVM tests cover
  relevance, fallback, tokenization, Ollama tag parsing and local-only listing.
- **Stop cancellation fix:** `collectSse` now uses a cancellation-watcher child
  coroutine that calls `call.cancel()` immediately on cancellation; the previous
  `invokeOnCompletion` handler only ran after the blocking call finished, so Stop
  could leave an HTTP read/execute pending until the server spoke or timed out.
  Two MockWebServer tests verify that stopping during a web search prevents the
  next request and stopping during the follow-up stream cancels the pending call.
- **Totals:** 148 JVM tests, 18 instrumented tests, lint 0 errors (6 warnings),
  `assembleDebug` passes and installs. Accessibility was re-enabled after install.

## Wake-word pass (2026-12-17 built/JVM-tested; 2026-12-18 device-verified)

- **Bundled engine and model:** slimmed `sherpa-onnx` v2.0.4 Android AAR
  (arm64-v8a only, ~14 MB) in `app/libs/` and the int8 chunk-8
  `sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20` model, `tokens.txt` and
  `keywords.txt` (`HH EY1 L UW1 S AH0 N T @HEY_LUCENT`, score 1.5, threshold
  0.25) in `app/src/main/assets/wake/` (~5.3 MB). The older Linux KWS CLI in
  `/tmp/opencode/wake` validated the keyword line with synthetic positive and
  negative audio; that is not a substitute for on-device verification.
- **Privacy design:** audio is converted to floats in memory and discarded, no
  account/key/network, no audio/transcript storage, listening pauses during
  calls, other-app recording, while the assistant surface is STARTED, and on
  missing consent/permission, locked wake shows a public “Unlock to continue”
  notification without starting a recognizer, and post-wake STT uses
  `createOnDeviceSpeechRecognizer` only.
- **Race fix and tests:** On 2026-12-18 the physical pass found real detections
  being ignored because the gate ran after the capture loop cleared
  `ownSessionId` while `record.stop()` was still tearing down, so Lucent's own
  record looked like another app's recording. `WakeWordService` now computes
  the `WakeTrigger` in the capture loop while the detecting `AudioRecord` is
  still active and dispatches `handleWakeDetected(trigger)` to the main scope.
  Verified on device (locked prompt and unlocked overlay wake-listen both
  fired). 20 wake JVM tests (185 JVM tests total as of 2026-12-20), 31
  instrumented tests passing on device as of 2026-12-20 (22 at the time of the
  wake pass), `assembleDebug`, `assembleDebugAndroidTest` and `lintDebug`
  (0 errors, 6 warnings) pass. Live-call pausing remains policy-tested only;
  successful on-device recognition and false-accept rate in noise remain
  unverified.

## Partial / scaffolded

- **Voice conversation:** turn-based STT/TTS verified on the physical device,
  including automatic listening after TTS, tap-to-interrupt, background
  pause/resume with pending-vision discard, Assistant backgrounding during TTS,
  microphone revocation fail-closed, and TTS-unavailable session ending with a
  visible notice. Barge-in is tap-driven: the recognizer stays off while TTS
  speaks, so there is no open-microphone barge-in, bidirectional Gemini Live
  audio, or 45+ language translation, and the recognizer/TTS quality depends on
  the system service selected in Android. Live offers on-demand CameraX capture
  into one-time cloud vision consent and screen-share consent for a text snapshot
  + optional screenshot.
- **Gemini Nano:** seam exists; `isAvailable()` false; AICore presence only.
- **Images / vision:** photo-picker attachments remain encrypted at rest;
  approved cloud vision encodes one ephemeral JPEG and attaches it only to that
  request. All three vision paths were device-verified with real Gemini on the
  RMX5250: screenshot (2026-12-19), on-demand Live camera frame and encrypted
  image attachment (2026-12-20); local discard/decline and fail-closed capture
  paths are also device-verified. There is no on-device vision model, continuous
  frame analysis, video or multi-image request from the app. System camera
  capture/return was not completed.
- **Screen context:** the snapshot + optional screenshot engine works, excludes
  Lucent and reads the app underneath the sheet on demand, including in over-app
  mode by hiding the overlay for that capture. Screenshots need Android 11+
  (`canTakeScreenshot`); failures fail closed to local text with a note. Still
  triggered only by explicit screen chips; no background capture, accessibility
  shortcut, area selection or automation.
- **Cloud:** direct Gemini is device-verified end-to-end, including sensitive
  consent, encrypted key storage, the model dropdown, streaming replies, provider
  reasoning and a real approved screenshot vision request. OpenRouter is
  device-verified with a real key (`openrouter/free` and a curated free model).
  Local Ollama is device-verified keyless over the insecure-HTTP opt-in, with
  auto-unload, Reasoning Markdown, local web search and an installed-model
  picker; the mock-based OpenAI-compatible SSE path, key redaction and mid-stream
  errors are also verified. The relay path is mock-verified only, including its
  SSE framing and image validation/forwarding code (a mock-mode valid image request
  returned HTTP 200; invalid shapes returned 400). Anthropic thinking deltas,
  OpenAI tool/stream paths and provider image payloads are covered by
  JVM/MockWebServer tests. Direct OpenAI/Anthropic real-key calls, OAuth, user
  auth, real relay upstream image forwarding and production relay hardening are
  not done.
- **System controls:** torch is toggled directly via `CameraManager` after
  confirmation. Wi-Fi/mobile-data/Bluetooth/hotspot/location/airplane mode cannot
  be toggled by the app; Lucent opens system panels/Settings pages and states
  nothing was changed. No screen touch/scroll/pinch automation.
- **Third-party integrations:** no OAuth. The Digital Assistant executes standard
  Android intents and local reminders, but it cannot read or modify another app's
  content or automate its UI.
- **Speech limits:** voice input and speech output use whichever recognizer and
  TTS engine the user has selected in Android Settings. The recognizer may be
  cloud-backed, and TTS may need a network voice download. Auto-speak and the
  hands-free loop use the same system engine and speak only newly finished
  replies. Lucent stores no audio or synthesized speech, but it cannot guarantee
  the system service is offline. If the TTS engine is unavailable or errors, the
  voice session ends with a visible notice. Voice transcripts are memory-only
  unless the user turns on both chat history and **Save voice conversations**.
- **Digital Assistant limits:** deterministic command set only; unknown phrasing
  falls back to the normal assistant. Power-button/corner gestures are OEM/system
  controlled; the Quick Settings tile is the role-independent entry point, but
  secure-keyguard behavior is unverified. Ambiguous app names require an explicit
  choice. Reminders use WorkManager, so Doze can delay them (verified once on the
  test device); alarm/timer behavior depends on the installed clock app. Reminder
  notifications have no per-reminder visibility toggle or custom snooze duration.
- **AISeal:** documented integration point only.

## Blocked

- **Emulator:** no `/dev/kvm`/VMX/SVM; TCG runs ANR and segfault. Use the
  physical device or a KVM-capable host.
- **Real Nano / Live / on-device vision:** external SDK work and a privacy review
  are required. Cloud vision is one-shot and consent-gated; on-device vision is
  not implemented.
- **Screen automation:** screen touch/scroll/pinch automation stays deferred; no
  accessibility gesture injection.
- **Overlay on constrained devices:** some OEMs may additionally gate
  `TYPE_APPLICATION_OVERLAY`; without the grant Lucent falls back in-app.
- **Production relay:** bearer auth, rate limiting and TLS deployment examples
  are built and tested; real Gemini relay non-stream/SSE/image requests and a
  device chat through the loopback relay were live-verified locally on
  2026-12-26 using the user's key in untracked `relay/.env`; a separate
  Debian 13 LAN test VM was configured on 2026-12-27 and verified over
  Caddy internal TLS (HTTPS/HSTS/TLS 1.2+1.3/SSE/image forwarding,
  aggregate-only logs, key-only SSH, LAN-scoped ufw), and phone HTTPS chat over
  the user-installed local CA was verified on the RMX5250 with debug-only
  user-CA trust (release builds stay system-CAs-only). A publicly trusted TLS
  hostname/certificate, on-device vision through the relay, a device UI
  wrong/missing-token pass and per-device identity/attestation remain open; the
  shared token is one credential for all clients.

## Next move

1. Phone HTTPS chat through the LAN test VM's Caddy local CA is verified on the
   RMX5250 using the debug build's debug-only user-CA trust (release builds stay
   system-CAs-only). Next, point a real hostname at a reachable host for a
   publicly trusted certificate and re-verify TLS/HSTS/SSE plus aggregate-only
   logs; optionally verify approved on-device vision through the relay and a UI
   pass for wrong/missing-token copy. Keep the server
   `/etc/lucent-relay.env` and local `relay/.env` untracked and never print
   secrets; rotate `RELAY_AUTH_TOKEN` if exposed.
2. Residual wake-word checks: measure false-accept rate in real noise, verify
   live-call pausing on a device if a safe test call is permitted (policy-tested
   only so far), and exercise successful on-device wake STT on a device whose
   recognizer service binds (the RMX5250 fails closed).
3. Verify screen-context/overlay behavior above a secure keyguard if a
   temporary credential is permitted (overlay over a non-Settings app,
   third-party password redaction, truncation, own-UI exclusion and
   `FLAG_SECURE` were device-verified on 2026-12-22).
4. System camera capture/return and torch failure guidance on
   camera-in-use/blocked OEM hardware (voice regression coverage for background
   pause/resume, microphone revocation and TTS failure was completed on
   2026-12-20).
5. Exercise OpenAI and Anthropic direct modes with real keys when available
   (Gemini and OpenRouter are verified; mock/SSE/image payload paths cover the
   rest).
6. Obtain a publicly trusted certificate on a real hostname when available and
   confirm HTTPS/HSTS/SSE streaming plus aggregate-only proxy logs; keep the
   shared server token rotated, out of docs/chat, and never logged.
7. Decide whether general (non-sensitive) cloud turns should also require
   per-request consent; keep the sensitive-only model unless deliberately changed.
8. Deferred: localization/45+ languages, on-device vision, AISeal/Nano SDKs,
   legal policy review, screen touch/scroll/pinch automation, exercising the full
   encrypted export Save-to/import picker round-trip on a device if desired
   (covered by instrumented tests; device UI check opened the dialog/picker and
   canceled), and removing or documenting the legacy `/v1/live` relay endpoint.
9. If the user permits a temporary secure lock credential, verify the Quick
   Settings tile’s `unlockAndRun` behavior above a secure keyguard and the overlay
   not appearing above the keyguard; otherwise keep the limitation documented.

## Defaults

- Cloud off, history on, auto-delete 3 months, training off, no telemetry;
  first-cloud disclosure starts unacknowledged. The first optional cloud request
  on Chat, Digital Assistant or Live stops for explicit on-screen
  acknowledgement; voice, onboarding and enabling cloud never acknowledge it.
  After acknowledgement, sensitivity and vision consent still apply per request.
- Voice-first assistant on; voice transcripts temporary unless the user enables
  saving; hands-free cloud sends on, but only after the global cloud opt-in and
  the one-time first-cloud acknowledgement. Sensitive text/typed cloud requests
  ask every time; a hands-free voice turn may auto-send when **Hands-free cloud
  sends** is enabled, but screenshots, camera frames and attachments always stop
  for their own one-time vision consent.
  Ordinary cloud context never includes screen/image data; an approved image is
  attached only to that final request. With cloud off/unconfigured/offline,
  vision stays local with an honest explanation.
- Voice safety: spoken “yes” and hands-free cloud sends never approve a pending
  vision card; backgrounding Live/the assistant or leaving the assistant
  discards any pending in-memory image. Backgrounding pauses voice and clears any
  Speaking state; revoking the microphone ends the voice session on resume; a TTS
  unavailable/error ends the session with a visible notice.
- Relay model keys server-side; the relay access token and optional direct keys
  are encrypted on-device and cleared on provider switch (and relay token on
  relay clear or disabling insecure HTTP for a saved `http://` relay). Cloud
  endpoints require HTTPS by default; HTTP is accepted only for debug loopback or
  when the user explicitly enables insecure HTTP for a trusted local endpoint.
  The relay requires a 32–512 character bearer token; missing/invalid tokens
  block cloud routing. Local web search and “Disable model thinking” are off by
  default.
- Assistant commands parse on-device; side-effecting actions require confirmation.
  Ambiguous app names require an explicit choice. Torch is confirmed and toggled
  via `CameraManager`; Wi-Fi/mobile-data/Bluetooth/hotspot/location/airplane mode
  open system panels/Settings pages and state that the user must tap the switch.
  Reminder text is encrypted and delivered through WorkManager (possibly delayed
  under Doze).
- Reminder notifications are private on the lock screen (“Unlock to view”);
  fired reminders stay encrypted for 24 hours so Done/Snooze survive a restart.
  The Quick Settings tile requires an unlocked device.
- “Delete all local data” removes content, reminders, consent and relay settings
  and returns to onboarding.
- Auto-speak is off by default, is persisted with the other privacy settings, and
  never replays existing history when enabled or when a conversation is opened.
- Wake word (`wakeWordEnabled`) is off by default. Turning it on requires the
  disclosure, microphone consent as Allow always, Android `RECORD_AUDIO` and
  (API 33+) `POST_NOTIFICATIONS`. Wake-initiated STT is on-device only. The
  wake-word flow is device-verified (2026-12-18); leaves the feature off by
  default after verification.
