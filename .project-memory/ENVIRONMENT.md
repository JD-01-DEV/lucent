# Environment

Last updated: 2026-12-27

## Workspace

- Root: `$PROJECT_ROOT` (the checked-out repository; local absolute paths are
  deliberately not recorded here).
- Repository: git initialized 2026-12-04 on branch `main`; the initial alpha
  commit contains the source, docs and memory. A portability fix and runtime
  verification follow in later commits.
- Public origin: `https://github.com/JD-01-DEV/lucent` (SSH push key configured
  on the build host). Push with `git push origin main`.
- OS: Linux, x86_64.
- Disk: ~25 GB root filesystem, very tight after SDK/emulator installs and
  bundling the wake runtime (was ~95–96% used on 2026-12-17, under 1 GB free).
  Clear Gradle transform/build caches (see Constraints) before large builds.
- RAM: ~3.8 GB. Keep Gradle at `-Xmx1536m` and avoid parallel heavy builds.
- Network: available (HTTPS downloads worked).

## Tooling present at authoring time

- Python 3.14 (`python3`).
- `wget`, `unzip`, `apt-get` (no sudo).
- **Not present on the default PATH:** JDK, Android SDK, Gradle wrapper
  distribution cache, Node.js, npm, or system git. These were provisioned
  outside the repository where noted below.
- Portable **git 2.55.0** is available at
  `$HOME/.local/share/lucent-toolchain/git/usr/bin/git`; it is not on the default
  PATH. Set `GIT_EXEC_PATH` as shown below before committing or pushing.

## Toolchain used for verification

A temporary toolchain is installed outside the repository at
`$HOME/.local/share/lucent-toolchain/`:

```text
$HOME/.local/share/lucent-toolchain/
├── jdk/                 Temurin JDK 17
├── gradle-8.10.2/       Gradle distribution used to generate the wrapper
├── git/                 portable git (not on the default PATH)
├── node/                Node 26.14.0 and npm 11.21.3
└── sdk/                 Android SDK
    ├── cmdline-tools/latest/
    ├── platform-tools/
    ├── platforms/android-35/
    ├── emulator/        Android Emulator 37.3.10
    ├── system-images/android-35/aosp_atd/x86_64/
    └── build-tools/35.0.0/ and 34.0.0/
```

Environment used:

```bash
export JAVA_HOME="$HOME/.local/share/lucent-toolchain/jdk"
export ANDROID_HOME="$HOME/.local/share/lucent-toolchain/sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
# Node/npm:
export PATH="$HOME/.local/share/lucent-toolchain/node/bin:$PATH"
# Portable git only when needed:
export PATH="$HOME/.local/share/lucent-toolchain/git/usr/bin:$PATH"
export GIT_EXEC_PATH="$HOME/.local/share/lucent-toolchain/git/usr/lib/git-core"
```

## Build and test

From the repository root (the wrapper is checked in and downloads Gradle 8.10.2):

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug
```

Useful flags in this low-RAM environment:

```bash
./gradlew --no-daemon -Dorg.gradle.jvmargs=-Xmx1536m assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk` (about 104 MB in debug
after bundling the arm64-v8a sherpa-onnx runtime and zh-en KWS model; ~64 MB
before that change). The app now declares `ndk { abiFilters += listOf("arm64-v8a") }`
because the bundled wake runtime only ships arm64-v8a `.so` files.

## Relay

Node 20+ is required; Node 26.14.0 / npm 11.21.3 are installed here. The `ws`
dependency is installed under `relay/node_modules` (ignored by git), and
`relay/package-lock.json` is tracked.

```bash
cd relay
npm install
cp .env.example .env    # fill server-side key locally; never commit
npm run start:env
# or: GEMINI_API_KEY=... GEMINI_MODEL=gemini-3.5-flash-lite npm start
```

Health: `http://localhost:8787/health`. Android emulator host: `10.0.2.2`.
Cleartext HTTP is accepted only in debug builds for loopback/emulator hosts.

Runtime checks performed on 2026-12-05 (mock mode, no upstream key):

- `npm run check` — **passed**.
- `GET /health` — **200**, mode `mock`.
- `POST /v1/chat` — **200** mock reply; invalid request — **400**.
- `/v1/live` WebSocket handshake, start and stop — **passed**.
- A unique prompt marker was absent from relay logs; request bodies are not
  logged.

### Separate relay test-server VM (2026-12-27)

A second VirtualBox guest on the same LAN is the relay test server; it is
separate from this workspace guest because the workspace is NAT-only with no
nested virtualization/cloud credentials.

- OS: Debian GNU/Linux 13 (trixie) minimal, kernel 6.12 x86_64, 2 vCPU,
  ~1.9 GiB RAM, ~17 GiB free disk.
- Access: SSH key-only as `lucent` at port 22; keypair
  `~/.ssh/lucent_relay_ed25519` (private, mode 0600, never print) and `.pub` on
  the workspace host. Public key fingerprint
  `SHA256:+ni6nWiRpy37y9SasRCSx4/MbQtx1mkW5Dngn/y51kk`. Passwordless sudo via
  `/etc/sudoers.d/90-lucent`; SSH drop-in
  `/etc/ssh/sshd_config.d/99-lucent-hardening.conf` disables password,
  keyboard-interactive, root and X11 logins.
- Firewall: `ufw` active, default deny incoming / allow outgoing, TCP 22/80/443
  allowed only from the LAN `/24`; relay 8787 and Caddy admin 2019 are not
  externally reachable.
- Installed packages: `nodejs` 20.19.2, `caddy` 2.6.2, `openssl` 3.5.10,
  `curl` 8.14.1, `ufw`. `npm` is not installed; the `ws` runtime is copied
  from `relay/node_modules`.
- Relay runtime: `/opt/lucent-relay` owned `root:lucent-relay` (dirs 750, files
  640), no `.env`/tests; system user `lucent-relay`;
  `/etc/systemd/system/lucent-relay.service` enabled and active, bound to
  `127.0.0.1:8787`. Secrets are in root-only 0600 `/etc/lucent-relay.env`
  (`PORT=8787`, `RELAY_HOST=127.0.0.1`, `RELAY_TRUST_PROXY=1`,
  `GEMINI_MODEL=gemini-3.5-flash-lite`, `RELAY_AUTH_TOKEN`,
  `GEMINI_API_KEY`); never copy or print these values. The server token was
  generated fresh on the VM and differs from local `relay/.env`.
- Reverse proxy: `/etc/caddy/Caddyfile` serves `https://<LAN-IP>` with
  `tls internal` (Caddy local CA; LAN testing only), HSTS one year
  `includeSubDomains`, `-Server`, 6 MB body cap, SSE-safe
  `reverse_proxy 127.0.0.1:8787` (`flush_interval -1`), no access log; HTTP
  port 80 redirects 308 to HTTPS. Caddy admin listens on `127.0.0.1:2019`.
- Workspace temp CA copy used for verification was deleted; to verify again,
  copy the Caddy root certificate from
  `/var/lib/caddy/.local/share/caddy/pki/authorities/local/root.crt` and pass
  it via `--cacert` or `NODE_EXTRA_CA_CERTS`. Android ignores user-installed
  CAs unless the app opts in, so a debug-only network security config
  (`app/src/debug/`) now trusts user-installed CAs; release builds remain
  system-CAs-only. The user installed this CA on the RMX5250 and phone HTTPS
  relay chat was verified on 2026-12-27.

## Device testing

A physical Android 16 (SDK 36), `arm64-v8a`, 720×1570 @ 320 dpi device was
connected over ADB Wi-Fi and used for the 2026-12-05 feature pass, the
2026-12-06 direct-provider test, the 2026-12-07 Markdown/model-picker and
Digital Assistant passes, the 2026-12-08 assistant-polish pass, the 2026-12-09
streaming/speech pass, the 2026-12-10 voice pass, and the 2026-12-11
frosted-sheet/overlay pass. The debug APK installs, launches and stays running.

Commands used:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n com.lucent.assistant.debug/com.lucent.assistant.MainActivity
# Assistant-role testing (restore the previous holder afterward):
adb shell cmd role add-role-holder android.app.role.ASSISTANT com.lucent.assistant.debug
adb shell cmd role remove-role-holder android.app.role.ASSISTANT com.lucent.assistant.debug
# Quick Settings tile testing:
adb shell cmd statusbar add-tile com.lucent.assistant.debug/com.lucent.assistant.service.AssistantTileService
adb shell cmd statusbar click-tile com.lucent.assistant.debug/com.lucent.assistant.service.AssistantTileService
# Inspect reminder notification actions without opening the app:
adb shell cmd statusbar expand-notifications
adb shell dumpsys notification --noredact | grep -A 40 'pkg=com.lucent.assistant.debug'
```

Device-testing notes:

- `FLAG_SECURE` blocks `screencap`; read Lucent's UI with
  `adb shell uiautomator dump /sdcard/ui.xml` and pull the XML instead.
- Fossify Clock's animated screen can keep `uiautomator` from reaching idle; use
  `adb exec-out screencap -p > /tmp/clock.png` and inspect the image.
- Power-button long-press is OEM-reserved on the realme RMX5250 and does not
  invoke Lucent. Corner swipe works only while Lucent holds `ROLE_ASSISTANT`.
  The “Ask Lucent” tile is the role-independent entry point.
- Reminder notifications need `POST_NOTIFICATIONS` on API 33+; WorkManager can
  delay delivery under Doze. Fired reminders are retained encrypted for 24 hours
  so notification actions survive process death.
- The test device has no secure lock credential. `unlockAndRun` behaviour was only
  exercised against its swipe keyguard; do not change the user's lock settings to
  force a stronger test without asking.
- The 2026-12-14 privacy pass used the RMX5250 (Android 16). Run instrumented
  tests with `am instrument` (see README), not `connectedDebugAndroidTest`, which
  uninstalls the app and wipes local data.
- `adb shell pm grant|revoke` runtime permissions and `appops set` are blocked for
  the shell user on this ROM (`SecurityException`). Revoke permissions through
  Settings → App info → Permissions, or the Privacy Hub "Manage" links. Use
  `adb shell dumpsys package com.lucent.assistant.debug | grep "permission.*: granted"`
  to confirm the resulting state before and after a test.
- `adb install -r` (and reinstall) disables the Accessibility service on this
  ROM. Re-enable it after installing:
  `adb shell settings put secure enabled_accessibility_services com.lucent.assistant.debug/com.lucent.assistant.service.ScreenContextService`
  plus `accessibility_enabled 1`. On this ROM, clearing/disabling the component
  and force-stopping the package before re-enabling avoids a stale crashed-service
  block. Verify with `adb shell dumpsys accessibility | grep -E "Bound services|capabilities"`:
  screenshot capture requires the service config’s `android:canTakeScreenshot="true"`
  and reports `capabilities=129` on this device (without it, every screenshot
  fails closed to the local text note). `settings delete secure
  enabled_accessibility_services` plus `accessibility_enabled 0` disables it.
- Wake-word device testing needs care: before installing, turn wake word off or
  expect `adb install -r` to leave the FGS stopped until the app is launched;
  check `adb shell dumpsys activity services com.lucent.assistant.debug | grep WakeWord`
  and `adb shell dumpsys notification --noredact` for the persistent listening
  notification. The test device has no secure lock credential, so locking is
  exercised with the real keyguard via `input keyevent KEYCODE_POWER` (screen
  off → `deviceLocked=1`) and `wm dismiss-keyguard`; do not change lock settings
  without asking. The ColorOS shell user lacks
  `REVOKE_RUNTIME_PERMISSIONS`/`MANAGE_APP_OPS_MODES`, so revoke microphone
  through Lucent's Privacy Hub (or system Settings UI), not `pm revoke`/
  `appops set`. Wake audio can be injected on-device by serving a looped “Hey
  Lucent” TTS MP3 from the host over `adb reverse tcp:8765 tcp:8765`, playing
  it in VLC (`am start -a android.intent.action.VIEW -d
  http://127.0.0.1:8765/... -t audio/mpeg -p org.videolan.vlc`), and reading
  `dumpsys notification`, logcat `AudioRecord` stop/start cycles and
  `uiautomator` dumps (FLAG_SECURE blocks screenshots). Clean up `adb reverse`
  and the pushed clip afterwards. The device was reachable and verified on
  2026-12-18.
- `am force-stop` also disables the package's Accessibility service on this ROM.
  Re-enable it *after* launching the app:
  `adb shell settings put secure enabled_accessibility_services com.lucent.assistant.debug/com.lucent.assistant.service.ScreenContextService`
  and `accessibility_enabled 1`. Disable with
  `settings delete secure enabled_accessibility_services` plus
  `accessibility_enabled 0` (an empty `settings put` argument is rejected).
- The shell user cannot read `/data/app`, so verify installed files with
  `adb shell run-as com.lucent.assistant.debug ls -la files` after launch.
- TTS failure simulation (2026-12-20): changing `tts_default_synth` alone to a
  nonexistent engine did **not** force failure on this ROM (system fallback).
  To exercise the unavailable path safely, temporarily disable both installed
  TTS packages:
  `adb shell pm disable-user --user 0 app.marmalade.tts` and
  `adb shell pm disable-user --user 0 com.google.android.tts`, then
  force-stop/relaunch Lucent. Restore immediately with
  `adb shell pm enable app.marmalade.tts`, `adb shell pm enable com.google.android.tts`
  and `adb shell settings put secure tts_default_synth app.marmalade.tts`
  (verify `settings get secure tts_default_synth`). The shell user cannot disable
  the individual TTS service components (`SecurityException`).
- Device state after the 2026-12-20 voice safety pass: both TTS packages enabled
  and `tts_default_synth=app.marmalade.tts`; microphone and camera advanced
  permissions granted; wake word off; Accessibility disabled (re-enable before
  screenshot/screen tests).
- Device state after the 2026-12-23 first-cloud pass: original app data restored
  (Google Gemini direct provider with saved encrypted key, cloud on, original
  chats/activity); temporary custom test endpoint, local mock server, `adb
  reverse` and test APK removed; Accessibility off/unbound; wake word off; TTS
  unchanged.
- Device state after the 2026-12-24 encrypted export/import pass: debug APK
  reinstalled with `-r` (original app data preserved: cloud on, Gemini direct
  key, original chats/activity); test APK uninstalled; Accessibility off/unbound;
  wake word off; microphone and camera permissions left granted; TTS unchanged.
  Encrypted export dialog and import file picker were opened and canceled; no
  files were saved or imported on device.
- Device state after the 2026-12-26 relay-auth pass: debug APK reinstalled with
  `-r` (original app data preserved: cloud on, Gemini direct key, original
  chats/activity, `privacy-settings.enc` unchanged byte size/timestamp); test
  APK installed, all 47 instrumented tests run via per-class `am instrument`
  with wake word off, then test APK uninstalled; Accessibility off
  (`accessibility_enabled=0`); wake word off; microphone/camera/notification
  permissions granted; TTS unchanged.
- Device state after the 2026-12-26 live relay pass: pre-test app data backed
  up with `run-as … tar` (encrypted files only) and sha256-recorded; Settings
  switched to Self-hosted relay with allow-insecure-HTTP on, origin
  `http://127.0.0.1:8787` and the token pasted into the masked field (never
  dumped in UI XML), saved; `adb reverse tcp:8787 tcp:8787`; a Chat turn got a
  real Gemini reply via the loopback relay (“Cloud via relay”). Afterward app
  stopped, files restored from the tar backup (sha256 of `activity.enc`,
  `chats.enc`, `privacy-settings.enc` equal pre-test; relaunch showed Google
  Gemini direct with saved key and cloud on), `adb reverse --remove-all`, relay
  stopped, temp verification files deleted. Accessibility off, wake word off,
  mic/camera/notification granted. Relay log, `logcat -d` and raw
  `privacy-settings.enc` scans found no token, `Authorization` or `Bearer`
  bytes. No relay `.env` secret was printed, committed or left in app data.
- Device state after the 2026-12-27 phone HTTPS pass: the user had configured
  `https://<LAN-IP>` + encrypted relay token and installed the Caddy local CA;
  pre-test app data was backed up with `run-as … tar` and sha256-recorded. After
  rebuilding with the debug-only network config and installing `-r`, a Chat
  turn returned `relay-ok` badged “Cloud via relay”; app data was then restored
  from the tar backup with identical sha256 for `activity.enc`, `chats.enc` and
  `privacy-settings.enc` (user's relay origin/token config intact). The updated
  debug APK remains installed; `/sdcard/window.xml` and workspace temp files
  were removed and logcat cleared.

The Android Emulator 37.3.10 and an API 35 AOSP ATD `x86_64` image are installed,
but this host has **no `/dev/kvm` and no VMX/SVM CPU flag**. Under TCG software
emulation Android system services ANR and the emulator segfaults during app
launch. The emulator is therefore **not usable** here; use the physical device or
a host with nested virtualization. A custom 2 GB `userdata-test.img` and AVD
`lucent_api35` remain in the user's Android config directory but are not needed
for normal development.

## Verification results

- **2026-12-27 re-verification after debug-only user-CA trust:**
  `assembleDebug`, `assembleDebugAndroidTest`, `testDebugUnitTest` (231 tests)
  and `lintDebug` (0 errors, 6 existing warnings) passed offline.
  `processReleaseMainManifest` confirmed the merged release manifest has no
  `networkSecurityConfig`; debug manifest includes it. The 47 instrumented
  tests were last run on 2026-12-26 and were not re-run after this
  debug-manifest-only change.
- `assembleDebug`: **passed** on 2026-12-26 after the relay-token changes
  (Gradle 8.10.2, JDK 17, SDK 35), debug APK ~104 MiB (~109 MB).
- `assembleDebugAndroidTest`: **passed** on 2026-12-26.
- `testDebugUnitTest`: **passed** on 2026-12-26, **231 tests** across relay
  auth (`RelayGatewayTest` 7 MockWebServer tests: bearer header placement,
  missing/malformed token refusal before any request, 401/429/503/500 copy
  without token echo, SSE header/deltas and 401 copy, CloudGateway settings
  wiring/missing-token failure, generic status copy; `CloudProvidersTest`
  relay-token policy/target/redaction/provider-switch clearing; `InferenceRouterTest`
  missing/invalid token blocks and first-cloud token note), encrypted
  export/import (`EncryptedChatExportTest` 11), chat
  export formats/Markdown-JSON-plain-text sanitization/filenames, chat
  maintenance title normalization/orphan attachment detection, permission-notice
  matching, router/vision-consent disclosure, first-cloud disclosure gates
  (general/sensitive/vision/camera, direct-provider notes, cloud-off/offline and
  acknowledged-sensitive per-request consent), CloudGateway first-disclosure
  refusal, cloud providers/URL policy/image payload validation, MockWebServer
  direct SSE and tool loop (including cancellation), streaming
  parsing/requests, local engine and classifier, relay URL policy, retention,
  Markdown, speech text/chunking, Digital Assistant/app
  matcher/reminders/flashlight/system controls, Live visual state, web-search
  parsing and relevance filtering, Ollama `/api/tags` parsing, 8
  `VoiceConsentPolicy` tests and 20 wake tests.
- `lintDebug`: **passed** on 2026-12-26 with 0 errors and 6 existing warnings
  (see the HTML/XML report). The accessibility config keeps
  `canTakeScreenshot="true"` with `tools:ignore="UnusedAttribute"` for minSdk 29;
  no new warning. `ChromeOsAbiSupport` is intentionally disabled in `lint`
  because the bundled wake runtime is arm64-v8a only.
- Relay tests (2026-12-26): in `relay/`, `npm test` (`node --test`) — **17
  passed** with Node 26.14.0 against a fake local Gemini upstream and `ws`
  client: config fail-closed (missing/short/placeholder/whitespace token, bad
  ints/model/trust-proxy), unauthenticated health metadata, missing/wrong/
  query/X-API-Key auth rejection, local-scheme bearer accepted, content-type/
  JSON/body-size (Content-Length and chunked)/schema/image validation, mock and
  real non-stream/SSE responses, `inline_data` image forwarding and reasoning
  separation with server-only key, generic upstream errors/empty answers/
  timeouts (504 and mid-stream error frame), client abort propagation, rate
  limiting per hashed client (`429` + `Retry-After`, bad auth counted), proxy
  trust gating, global/per-client concurrency caps, Live WebSocket auth/caps/
  discard, CLI fail-closed startup and log assertions (no token/key/prompt/
  image/IP). `relay/.env` is untracked mode 0600 with a generated token (not
  printed); the user later pasted a real `GEMINI_API_KEY` locally and it was
  live-verified on 2026-12-26 with `npm run start:env`: `/health` returned
  `mock:false`/`authRequired:true`; no auth → `401`; real Gemini chat → `200`
  (`mock:false`, model `gemini-3.5-flash-lite`, answered `relay-ok`); real SSE
  → `200 text/event-stream` (3 frames, 2 text deltas, final `done:true`/
  `mock:false`); real `inline_data` image request with an in-memory neutral
  32×32 blue PNG → `200` answered “Blue”; aggregate log held only startup
  lines plus route/status/duration and rejection reason, with no token/key/
  prompt/image/header/IP/`googleapis` matches. On-device loopback Chat through
  the relay returned `OK` badged “Cloud via relay” (`relay` logged `route=chat
  status=200 durationMs=1234`); relay log, logcat and raw settings scans clean;
  data restored. `relay/deploy/` holds Caddy/nginx/systemd examples; no public
  trusted-certificate deployment was run.
- Relay test-VM HTTPS verification (2026-12-27): from this workspace trusting a
  temporary copy of the VM's Caddy local root CA (deleted afterward): HTTPS
  `/health` returned HTTP/2 200 with `Strict-Transport-Security:
  max-age=31536000; includeSubDomains`, `mock:false`, `authRequired:true`; HTTP
  port 80 returned 308 to HTTPS; TLS 1.2 and TLS 1.3 handshakes succeeded and
  TLS 1.1 was rejected; missing and wrong bearer tokens returned 401 with
  `WWW-Authenticate: Bearer`; real Gemini non-stream returned 200
  (`mock:false`, `gemini-3.5-flash-lite`); real SSE returned 200
  `text/event-stream` (3 frames, 2 text deltas, final `done:true`/
  `mock:false`); a neutral in-memory 32×32 blue PNG `inline_data` request
  returned 200 and answered “Blue”. Relay journal lines were aggregate-only;
  Caddy journal had zero access-log lines; scans found no token, Gemini key,
  prompt marker, `Authorization`/`Bearer`, upstream URL or client IP. External
  ports 8787 and 2019 were blocked/filtered. No Android code changed for this
  host-side verification; the later phone pass below added the debug-only
  network config and re-ran Gradle.
- Phone HTTPS relay chat verification (later on 2026-12-27): the user installed
  the Caddy local root CA on the RMX5250 and saved the relay origin
  `https://<LAN-IP>` and encrypted token in Lucent. The first live request
  showed “Could not reach cloud relay” and Caddy/relay received nothing —
  targetSdk 35 apps ignore user-installed CAs without a network security config.
  Added `app/src/debug/AndroidManifest.xml` (`networkSecurityConfig`) and
  `app/src/debug/res/xml/network_security_config.xml` (`system` + `user` trust
  anchors, `cleartextTrafficPermitted="true"` matching the existing policy,
  `tools:ignore="AcceptsUserCertificates,InsecureBaseConfiguration"` for the
  debug-only config). Rebuilt offline (231 JVM tests, lint 0 errors/6 existing
  warnings), installed with `adb install -r`, launched, typed a Chat prompt and
  sent it: the reply was `relay-ok` badged “Cloud via relay”
  (`gemini-3.5-flash-lite`), and the relay journal recorded an aggregate
  `route=chat status=200 durationMs=...` line. Logcat, `privacy-settings.enc`,
  relay journal and Caddy journal scans found no token, Gemini key, prompt
  marker, Authorization/Bearer text or upstream URL; Caddy journal had zero
  access-log lines. (Unrelated ColorOS `play.googleapis.com/generate_204` lines
  exist in system logcat; Caddy startup journal includes its configured listen
  address.) Device app data was restored byte-for-byte from the pre-test tar
  backup (sha256 of `activity.enc`, `chats.enc`, `privacy-settings.enc` match
  pre-test), the debug APK remains installed, temp files were deleted and
  logcat cleared.
- `connectedDebugAndroidTest` was **not used**: it uninstalls the app and wipes
  local data. Instead, all **47 instrumented tests** passed on the RMX5250 via
  explicit `am instrument` per class on 2026-12-26 with wake word off across 8
  classes:
  `EncryptedStoresInstrumentedTest` (6), `DataLifecycleInstrumentedTest` (5,
  including `relayTokenIsEncryptedAtRestAndSurvivesReload`),
  `ConsentManagerInstrumentedTest` (7), `ChatCloudConsentInstrumentedTest` (5:
  cloud-consent decline/approve plus three vision tests — screen vision decline
  sends nothing, approve sends exactly one image and never persists it, blocked
  screenshot fails closed to local text), `ChatManagementInstrumentedTest` (4:
  rename persistence and blank rejection; message delete removes orphan
  attachment and resets emptied active thread/composer/pending attachment;
  conversation delete keeps shared attachment; deleting thread/message clears
  pending first-cloud disclosure/cloud consent with zero requests),
  `VoiceSafetyInstrumentedTest` (9:
  Live hands-free never auto-approves camera vision and spoken “yes” cannot
  approve; Live background discards pending vision, pauses and ignores late TTS;
  Live background stops speech and clears partial listening; TTS
  unavailable/error ends the session with a visible notice; microphone
  permission error ends the session; hands-free text consent still
  auto-approves; Assistant pending vision discarded without sending; Assistant
  text consent left for explicit tap), `FirstCloudDisclosureInstrumentedTest`
  (8: enabling cloud never acknowledges; Chat general decline/ack/one-time/
  second request; sensitive and vision first-request paths keep per-request
  consent and in-memory image after acknowledgement; Assistant sensitive request;
  Live hands-free never acknowledges or auto-approves sensitive text; Live
  general request sends only after explicit acknowledgement) and
  `EncryptedChatExportInstrumentedTest` (3: encrypted export → decrypt → import
  as a new persisted thread preserving existing chats with fresh ids, metadata-
  only unlinked attachment and `cloudSafe=false`, with no passphrase/plaintext
  marker in any file under the isolated storage root and none in logcat;
  wrong/tampered/blank passphrase leaving history untouched; 40-thread limit
  refusal without eviction). Isolated cache
  roots and Keystore aliases. Verify app storage after the run with `run-as`;
  only encrypted app files and normal WorkManager databases remain. A single
  combined multi-class `am instrument` invocation hit a transient
  `Failed to create directory ... activity.enc.new` crash in the chat-cloud test
  on this ROM; each class passed when run individually, so use one `am
  instrument` invocation per class as before.
- Device UI 2026-12-24 encrypted export/import check: **verified** on the RMX5250
  (Android 16) by installing the debug build and inspecting with `uiautomator`:
  the export dialog showed **Encrypted file (recommended)**, **Share as text**,
  **Passphrase** and **Confirm passphrase** fields, a show/hide toggle, the
  “Lucent does not store this passphrase and cannot recover it…” warning and
  **Encrypt & save**; the history sheet showed **Import encrypted conversation**;
  tapping it opened Android’s document picker (`com.android.documentsui`) and
  Back returned to Lucent with no data changes. A logcat scan for the test
  passphrase/plaintext markers was empty. Test APK uninstalled; original app data
  preserved (cloud on, Gemini direct key, chats/activity), Accessibility off,
  wake word off, mic/camera granted, TTS unchanged. The full Save-to/import file
  round-trip through the system pickers was not exercised on device (covered by
  `EncryptedChatExportTest` and `EncryptedChatExportInstrumentedTest`).
- Device UI 2026-12-23 chat management check: **verified** on the RMX5250
  (Android 16) by installing the debug build and inspecting with `uiautomator`:
  the conversation history sheet showed per-thread **Conversation actions** with
  **Rename**, **Export** and **Delete**; the export dialog showed the
  unencrypted-copy warning, Markdown/JSON/plain-text options with MIME types and
  the thread title; the rename dialog showed the current title; Chat message
  actions showed Copy/Edit/Delete and Copy/Speak/Delete. Both dialogs were
  canceled without changing saved chats. The test APK was uninstalled; original
  app data remains (cloud on, Gemini direct key preserved, Accessibility off,
  wake word off, mic/camera granted, TTS unchanged). The permission-denial
  **Open settings** action was not exercised on device.
- Device UI 2026-12-23 first-cloud disclosure pass: **verified** on the RMX5250
  (Android 16) against a temporary local mock HTTP endpoint via `adb reverse`
  with neutral synthetic prompts (content not recorded): Chat showed “Before
  your first cloud request” with destination, what-is-sent and retention copy
  for the first general request; **Keep local** sent zero requests and recorded
  a declined local turn; the next prompt showed the disclosure again and
  **Acknowledge & send** sent exactly one mock request/reply; a third general
  prompt skipped the disclosure and sent one additional request; after
  acknowledgement a synthetic sensitive-category prompt still showed the
  per-request consent card and declining sent nothing; a Live camera frame still
  showed **Send image once** after acknowledgement and **Keep local** sent
  nothing; after restoring pre-acknowledgement data, the over-app Assistant
  showed the inline disclosure with “Cloud disclosure needed” / “Review the
  first-cloud disclosure on screen. Voice cannot acknowledge it.” and **Keep
  local** sent nothing. Assistant acknowledge and Live first-cloud card paths
  remain instrumented-tested. Temporary test provider, mock server, `adb
  reverse` and test APK were removed; original app data was restored from backup
  (cloud on, Gemini direct key preserved, Accessibility off/unbound, wake word
  off, TTS unchanged).
- Device UI 2026-12-20 voice safety pass: **verified** on the RMX5250
  (Android 16): Live background pause/resume; with hands-free cloud sends ON a
  pending Live camera-frame vision card did not auto-send and going Home
  discarded it with “The pending image approval was discarded when Lucent went
  to the background. Ask again.” and released the camera; Assistant background
  during Listening showed “Live mode paused”, background during Speaking
  cleared Speaking and showed “Live mode paused”, and tapping resume returned
  to Listening; revoking `RECORD_AUDIO` through Android Settings killed the app
  process and relaunch showed no active voice session (fail-closed; permission
  restored via Settings afterward); temporarily disabling both TTS packages
  (`app.marmalade.tts`, `com.google.android.tts`) made Live typed input end with
  “Speech stopped unexpectedly. Start a new session when you're ready.” and
  “Speech output is unavailable on this device.” Both packages were re-enabled
  and `tts_default_synth` restored to `app.marmalade.tts`. Assistant
  pending-vision discard and Assistant TTS-unavailable paths are instrumented
  only. Accessibility was left disabled after reinstall.
- Device UI 2026-12-20 vision upload pass: **verified** on the RMX5250
  (Android 16, SDK 36). Live camera frame: camera consent → Allow once →
  preview → **Ask what camera sees** → camera-frame vision card (**Send image
  once** / **Keep local**) → **Send image once** returned a real Gemini visual
  reply; frame content was not copied into project docs. Attachment: a neutral
  synthetic test image (`LUCENT TEST 2026-12-20` + red circle/blue
  square/green triangle) pushed to `/sdcard/Pictures`, picked via the photo
  picker, stored as an encrypted `.enc` attachment (**Encrypted on-device**),
  showed the attachment vision card → **Send image once** → real Gemini answer
  correctly listing the colors and text. After both approvals, `files/` and
  `cache/` held only encrypted app files; `grep` found no `/9j/`, `data:image/`,
  `base64,` or synthetic-text markers; logcat for the app pid had zero matches
  for image/Authorization/x-goog-api-key markers; no external app cache files
  were created; media.camera reported the camera closed; the synthetic file and
  its gallery/thumbnail entry were deleted afterward. `chats.enc` size was
  unchanged by the approved attachment turn; `files/attachments/` held only the
  one encrypted original. Torch/Wi-Fi were left off. No project/build changes
  resulted from this pass (docs/memory updated only).
- Device UI 2026-12-19 vision/controls pass: **verified** on the RMX5250
  (Android 16, SDK 36): with Accessibility re-enabled after install (capabilities
  129), a Settings screen question showed the full vision consent card; **Send
  image once** sent one screenshot to real Gemini `gemini-3.5-flash-lite` and
  returned a screen description; camera preview → **Ask what camera sees** →
  camera-frame consent card → **Keep local** discarded the frame with a local
  explanation, and closing preview consumed ONCE so the next preview re-prompted;
  flashlight commands showed confirmation and toggled torch on/off; “turn on
  wifi” showed confirmation, opened the Wi-Fi panel and left `wifi_on` at 0 with
  honest tap-the-switch guidance. No image bytes were written to app files, logs
  or chat history in the instrumented vision tests; the device was returned to
  torch off / Wi-Fi off. (An approved camera-frame and attachment upload was
  completed on 2026-12-20, above.)
- Device UI: **verified** on 2026-12-05, 2026-12-06, 2026-12-07 and 2026-12-08 —
  onboarding (including after a full wipe), local chat/summary/quiz, relay mock +
  consent, consent scopes, relay validation/clear, encrypted photo attachment,
  history persistence, activity and deletion, screen own-package exclusion and
  FLAG_SECURE. The 2026-12-06 pass
  added a real direct Gemini key, real replies, sensitive approve/decline, a
  transient 503 surfaced without a key leak, and a local-only attachment. The
  2026-12-07 pass added the Gemini model dropdown, Markdown rendering, and the
  Digital Assistant (role/in-app/notification invocation, “open calculator”,
  encrypted reminder creation/list/delete/delivery, a 7:30 AM alarm and a
  one-minute timer in Fossify Clock, and a past-time refusal). The 2026-12-08 pass
  verified app ambiguity, private reminder notifications with working Snooze and
  cold-start Done, notification denial with a saved-reminder warning, Doze-delayed
  delivery with the screen off, and the Quick Settings tile. The 2026-12-09 pass
  added streaming/provider reasoning, Stop mid-stream, Android STT/TTS, message
  tools and Auto-speak. The 2026-12-10 pass exercised the hands-free voice loop on
  Live and in the assistant (consent, Listening, routed reply, TTS interrupt,
  auto-listen after TTS, temporary retention, action confirmation, voice-first
  startup). The 2026-12-11 pass verified the frosted PEEK/HALF/FULL assistant
  sheet, chips and inline screen-access notice, photo attach/remove, the Settings
  toggle, and the permission-gated overlay over Settings: Settings stayed the top
  resumed activity, typing produced a real Gemini reply, mic scope and Live
  worked, the photo picker round-trip restored the sheet, screen context read 28
  Settings elements locally, and back/close stopped the FGS. With the setting off,
  invocation reopened the in-Lucent sheet. No crash-buffer entries in the final
  pass. The 2026-12-14 pass verified the 16 instrumented privacy tests, denied
  microphone prompting with no session, background release of microphone and
  camera, the distinct Paused state with cleared notices, the mic-revocation
  re-check on resume, and Accessibility revocation clearing the screen-share pill
  with a notice. Secure-keyguard tile and overlay behavior, password redaction on
  a real third-party screen, camera-prompt denial (mirrors the mic path), power
  button invocation, camera capture/return, and direct
  OpenAI/Anthropic/OpenRouter keys plus saved-key clearing on provider switch
  remain unverified. *(2026-12-15: clearing a saved key by switching providers is
  now verified; real-key direct OpenAI/Anthropic/OpenRouter calls are still
  pending. The provider trust pass also verified OpenAI-compatible SSE streaming,
  the Reasoning section, a mid-stream error and an HTTP 500 against
  `tools/mock_provider.py` with `adb reverse tcp:8099 tcp:8099`.)*
  *(2026-12-15: OpenRouter is now verified with the user's real key —
  `openrouter/free` and a dropdown-selected free model streamed real replies with
  reasoning and model attribution. No `sk-or-v1-` string appeared in app files or
  logcat. OpenAI/Anthropic remain untested because no free key is available.)*
  *(2026-12-16/17: Ollama at `http://10.70.123.145:11434/v1` was verified keyless
  with streaming replies, auto-unload on model switch, Reasoning Markdown, local
  web search with six sources, and the `/api/tags` installed-model picker (nine
  models listed; selecting `qwen3.5:9b` saved and left `/api/ps` empty).
  Fail-closed checks: revoking mic/camera in Android Settings updated Privacy
  Hub; Live with the mic revoked stopped at consent; with the OS camera denied,
  app consent → Android runtime prompt → “Don't allow” showed “Permission was not
  granted. Nothing was captured.” and opened no camera activity; rotating during
  Live listening ended the session at Ready without a crash. Permissions were
  restored and Accessibility re-enabled after the install. Camera capture/return,
  password redaction on a third-party screen, overlay beyond Settings/keyguard,
  and real OpenAI/Anthropic keys remain pending.)*
  *(2026-12-18: the wake-word pass verified Settings disclosure/mic+notification
  permission/toggle, persistent notification, screen-on/off “Hey Lucent”
  detection, locked “Unlock to continue” (no activity/recognizer/capture),
  unlocked overlay wake-listen with on-device-STT fail-closed notice, other-app
  mic/assistant pause, Privacy Hub mic revoke stopping the service, no
  audio/transcript files, and all 19 instrumented tests via `am instrument`.
  Live-call pause on device, successful on-device recognition and false-accept
  rate in noise remain pending; the wake feature was left off.)*
  *(2026-12-22: the screen-context privacy pass verified over-app overlay above
  a neutral third-party test activity, per-request vision consent **Keep
  local** sending nothing, local password redaction (`[password field]`, secret
  absent), 300-node snapshot truncation at 171 elements with the truncation
  notice, `FLAG_SECURE` overlay screenshot failure (only status-bar pixels
  non-black) and own-UI exclusion when Lucent is full-screen. The temporary
  neutral test APK, `adb reverse` and local HTTP server were removed afterward;
  cloud assistance restored to on, Accessibility off/unbound, wake word off,
  TTS unchanged. Note: on this ROM an `uiautomator dump` temporarily detaches
  the enabled accessibility service (~1.4 s), so Lucent's screen indicator can
  read off during/just after a dump even though it is bound; verify with logs
  or `dumpsys accessibility`, not a dump taken mid-capture. Keyguard behavior
  remains unverified.)*
- Relay runtime: **verified** on 2026-12-05 as listed above. The Android
  client-to-relay path was exercised in mock mode for general and sensitive
  requests; no real relay upstream key was configured.

## Constraints and gotchas

- The temporary toolchain path is machine-specific and must not be hard-coded
  into the app or committed as a build requirement.
- Do not commit `local.properties`, `.gradle/`, `build/`, `.env`, keystores or
  generated APKs.
- Android SDK licenses were accepted only for the temporary SDK.
- If the wrapper distribution has not been cached, the first `./gradlew` run
  downloads Gradle 8.10.2.
- `Instant.minus(..., ChronoUnit.MONTHS)` throws `UnsupportedTemporalTypeException`
  on Android. Retention must use the tested `retentionCutoffMillis` helper.
- The emulator's default userdata creation needs ~7.2 GB free; do not retry it on
  this host without KVM and more disk. Prefer the physical device.
- The host root filesystem is only 25 GB and has filled before. A full disk
  surfaces as Gradle `No space left on device` or `CorruptedCacheException` in
  `journal-1`. After `./gradlew --stop`, deleting
  `~/.gradle/caches/8.10.2/transforms` and `~/.gradle/caches/build-cache-1`
  frees ~2.4 GB and Gradle regenerates them.
- For `adb shell input text`, encode spaces as `%s` (e.g.
  `input text "hello%sworld"`); otherwise only part of the text reaches the
  field. `input keycombination 113 29` selects all in a Compose text field.
  With the soft keyboard open, recompute button coordinates from a fresh
  `uiautomator dump` before tapping Send.
