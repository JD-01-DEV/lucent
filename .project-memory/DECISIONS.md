# Decisions (append-only)

Add new entries at the bottom. Never rewrite or delete prior decisions. Include
date, status, context, decision and consequences.

## D-001 — Product name and package

- Date: 2026-12-01
- Status: accepted
- Decision: **Lucent**, package `com.lucent.assistant`.
- Why: short, brandable, privacy-connoting; avoids claiming affiliation with
  Google or Gemini.
- Consequence: all resources, manifest IDs, notification actions and relay docs
  use the `com.lucent.assistant` namespace.

## D-002 — One app module, manual DI

- Date: 2026-12-01
- Status: accepted
- Decision: single `:app` module and an explicit `AppContainer`.
- Why: small graph, privacy-critical construction order should be auditable;
  avoids Hilt/Koin build complexity in an alpha.
- Consequence: no multi-module scaling yet; dependency wiring remains centralized.

## D-003 — Encrypted JSON instead of Room

- Date: 2026-12-01
- Status: accepted
- Decision: AES-256-GCM encrypted JSON files + AtomicFile for settings, chats and
  activity; individual encrypted files for attachments.
- Why: chat/archive sizes are small; avoids Room/SQLCipher dependencies and keeps
  the encryption envelope easy to review.
- Consequence: no SQL querying; archives are bounded in memory (40 threads,
  200 messages/thread, 500 activity entries). Revisit for large histories.

## D-004 — No API keys on device; self-hosted relay

- Date: 2026-12-01
- Status: accepted
- Decision: all cloud/Live traffic goes through an operator-controlled relay; the
  app stores only an HTTPS origin.
- Why: prevents key extraction and enables server-side rate limiting/no-log
  policy.
- Consequence: a relay is required for cloud; reference relay is not production
  hardened (no auth/TLS termination).

## D-005 — Gemini Nano is a truthful seam, not a claim

- Date: 2026-12-01
- Status: accepted
- Decision: `GeminiNanoEngine.isAvailable()` returns `false` until a preview SDK
  is pinned and tested; AICore package detection is exposed separately.
- Why: shipping a fake "Nano" toggle would violate the honesty goal.
- Consequence: sensitive requests cannot use Nano today; they are blocked or ask
  for explicit cloud consent.

## D-006 — Real deterministic local fallback

- Date: 2026-12-01
- Status: accepted
- Decision: implement `ExtractiveOnDeviceEngine` for real local summaries and
  quizzes, labeled as extractive rather than generative.
- Why: gives genuine offline utility and a safe fallback without pretending to be
  an LLM.
- Consequence: summaries quote selected sentences; quizzes are fill-in-the-blank.

## D-007 — Screen context is local-only and ephemeral

- Date: 2026-12-01
- Status: accepted
- Decision: Accessibility snapshots are bounded (220 nodes, depth 14, 32 KB),
  password-redacted, exclude Lucent's own UI, held in memory, and never sent to
  cloud.
- Why: screen content is among the most sensitive data.
- Consequence: no cloud screen reasoning, no history, and no screen actions. The
  invocation path still needs a trigger usable from another app.

## D-008 — Consent is a second, app-level layer

- Date: 2026-12-01
- Status: accepted
- Decision: capabilities use `once` / `session` / `always`; `canUse()` requires
  both the app ledger and the Android permission.
- Why: Android's runtime prompt alone cannot express per-chat/once semantics or
  auditable revocation.
- Consequence: every protected feature must check the ledger; always-grants are
  persisted and restored at startup.

## D-009 — Cloud context is allow-listed by `cloudSafe`

- Date: 2026-12-01
- Status: accepted
- Decision: only messages marked `cloudSafe` and non-blank are included in cloud
  history; the current prompt is added after consent.
- Why: local-only screen answers and sensitive summaries must not leak through a
  later request.
- Consequence: cloud context can feel forgetful; this is intentional.

## D-010 — No fake integrations or action execution

- Date: 2026-12-01
- Status: accepted
- Decision: show proposed actions with a confirmation gate, then refuse to execute
  because no connectors exist.
- Why: simulating sends/payments/deletions is unsafe and dishonest.
- Consequence: integrations are visible as "not connected"; OAuth, scoped tokens
  and an audit trail are future work.

## D-011 — Separate history, training and cloud controls

- Date: 2026-12-01
- Status: accepted
- Decision: history can be on while cloud is off; training is locked off and
  independent; activity metadata follows the history setting.
- Why: these are commonly conflated; users deserve independent choices.
- Consequence: turning history off stops new writes but does not delete existing
  data automatically.

## D-012 — Honest status over feature parity

- Date: 2026-12-01
- Status: accepted
- Decision: mark features implemented/scaffolded/blocked in UI, docs and memory;
  never claim Live, Nano, vision, AISeal or integrations work when they do not.
- Why: trust is the product.
- Consequence: some screens say "not in alpha" explicitly.

## D-013 — Toolchain baseline

- Date: 2026-12-01
- Status: accepted
- Decision: AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01, compile/target SDK
  35, minSdk 29, Java 17.
- Why: stable combination at authoring time; modern Compose without preview-only
  dependencies.
- Consequence: requires JDK 17 and Android SDK 35 to build.

## D-014 — Live transport is mock-upstream in the reference relay

- Date: 2026-12-04
- Status: accepted
- Decision: keep `/v1/live` accepting PCM16 but discard audio; no unverified
  Gemini Live bridge.
- Why: the preview protocol, retention behavior and language metadata need review;
  forwarding audio silently would violate the privacy posture.
- Consequence: Live is a transport demo, not a working model conversation.

## D-015 — Erase on deletion, refresh the UI

- Date: 2026-12-04
- Status: accepted
- Decision: data deletion emits an in-process event; the chat ViewModel clears
  its in-memory threads; retention changes purge immediately.
- Why: files can be deleted while stale decrypted content remains visible.
- Consequence: deletion is app-wide and cannot be undone.

## D-016 — Relay URL policy uses `java.net.URI`, not `android.net.Uri`

- Date: 2026-12-04
- Status: accepted
- Context: the router unit tests run on the JVM, where `android.net.Uri` is not
  implemented. The policy was also needed by pure routing code.
- Decision: validate and normalize relay origins with `java.net.URI`; keep the
  HTTPS requirement and the debug-only loopback HTTP exception.
- Consequence: the policy is unit-testable off-device and has no Android
  framework dependency. Platform URL opening still uses Android APIs elsewhere.

## D-017 — Hydrate archives before retention purges

- Date: 2026-12-05
- Status: accepted
- Context: a cold-start device test showed chat history being replaced by an
  empty archive because retention ran before the chat repository had loaded.
- Decision: `applyRetention` always loads both chat and activity archives before
  purging, including when retention is set to manual. The ordering is covered by
  `RetentionOrderTest`.
- Why: purging an unloaded repository writes its initial empty state to disk,
  which is data loss disguised as cleanup.
- Consequence: retention and the daily worker may read both archives at startup;
  the cost is small and correctness is mandatory.

## D-018 — “Delete all local data” includes settings and consent

- Date: 2026-12-05
- Status: accepted
- Context: the previous “Delete all local data” action removed chats, activity
  and attachments but left the relay URL and always-granted consent scopes.
- Decision: the all-data action also deletes the encrypted settings file, clears
  the in-memory consent ledger and returns the app to onboarding. Content-only
  deletion remains available via “Delete chats” and “Clear activity”.
- Why: a control with that label must not leave configuration or consent behind.
- Consequence: full wipe is a first-run reset, not merely a history clear; the
  confirmation dialog states this explicitly.

## D-019 — Apache-2.0 license and explicit AI authorship

- Date: 2026-12-06
- Status: accepted
- Context: the project is intended to be completely open source and is developed
  by an AI coding agent under human direction.
- Decision: license Lucent under Apache-2.0, include the license and NOTICE files,
  and state the AI authorship prominently in the README and repository metadata.
- Why: Apache-2.0 is a permissive OSI-approved license with an explicit patent
  grant, and the disclosure avoids ambiguity about how the code was produced.
- Consequence: redistributions must retain the license and NOTICE text; human
  maintainers remain accountable for releases, security reviews and privacy
  decisions.

## D-020 — Optional direct providers with encrypted on-device keys

- Date: 2026-12-06
- Status: accepted
- Context: D-004 required a relay and no on-device model key. Device testing and
  an explicit user request showed the need to test and use cloud models without
  standing up a relay, including OpenRouter, Gemini, OpenAI and custom compatible
  endpoints.
- Decision: keep the self-hosted relay as the default, but allow an opt-in direct
  mode. Store the provider key only inside the AES-256-GCM encrypted settings
  envelope; send it only to the selected provider; clear it when the provider
  changes; never log it, place it in a URL, or write it to chat/activity records.
  Direct mode remains gated by the cloud opt-in and per-request sensitive consent,
  and screen content, images and attachments still never take a cloud path.
- Why: in-app key entry makes cloud models testable without a relay. Encrypting
  the key and scoping it to one provider preserves the intent of D-004.
- Consequence: D-004's "no key on device" now applies to relay mode only. Device
  compromise can expose a direct key, provider terms and retention apply directly,
  and the app cannot enforce relay-style server-side rate limiting in direct mode.
  Key rotation/clearing must be tested, and any future export or backup must
  exclude the key.

## D-021 — Dependency-free Markdown rendering, no remote content

- Date: 2026-12-07
- Status: accepted
- Context: cloud replies commonly contain Markdown, and the chat rendered raw
  `**`, fences, pipes and backticks. Adding a third-party Markdown/Compose
  renderer risked version conflicts and might load remote images or open arbitrary
  links, which conflicts with the local-first privacy posture.
- Decision: implement a small parser and Compose renderer in
  `ui/components/MarkdownParser.kt` and `MarkdownText.kt`. Support headings,
  paragraphs, nested bullet/ordered lists, fenced code, blockquotes, tables,
  rules, emphasis, inline code and links. Render images as alt text, make only
  HTTPS links clickable, and keep user messages plain text. Cover the parser with
  JVM tests.
- Why: it avoids a new dependency, keeps rendering deterministic and offline, and
  lets the supported syntax be audited alongside the privacy rules.
- Consequence: this is a deliberate subset, not full CommonMark; unsupported or
  malformed syntax stays visible. New syntax needs parser/renderer tests. Do not
  replace it with a WebView or an image-loading library without a privacy review.

## D-022 — Curated model catalogs with a built-in provider dropdown

- Date: 2026-12-07
- Status: accepted
- Context: free-form Model ID entry produced invalid IDs and avoidable provider
  errors, while model catalogs change frequently. Custom compatible endpoints
  have provider-defined model names that the app cannot know.
- Decision: ship default-first curated `ModelOption` catalogs for OpenRouter,
  Google Gemini, OpenAI and Anthropic, and render them as a Settings dropdown.
  Preserve an unknown saved model as “Saved current model” instead of silently
  changing it. Keep manual model entry for custom OpenAI/Claude-compatible
  endpoints. Handle provider payload differences in `CloudGateway` rather than
  in the UI.
- Why: a list prevents typos and surfaces sensible defaults without adding a
  model-listing network request or requiring a provider account to browse.
- Consequence: catalogs are app-side metadata and will need periodic updates;
  unknown/custom models remain usable. A saved model is never changed implicitly,
  and adding a provider still requires both catalog and request/parse tests.

## D-023 — On-device Digital Assistant with confirmation-gated actions

- Date: 2026-12-07
- Status: accepted
- Context: the requested Gemini-like capabilities include opening apps and
  setting reminders, and Android's assistant role can invoke Lucent through a
  corner swipe or a system intent. A cloud model would add latency, cost and a new
  data path for command text, and would make device actions non-deterministic.
- Decision: implement a deterministic on-device `AssistantCommandParser` and
  `AssistantActionExecutor` behind a full-screen assistant surface. Parse command
  text locally; never send it to a cloud model. Execute low-risk actions (open
  app, Settings section, camera, web search) directly. Require a confirmation card
  for reminders, alarms, timers, navigation and the dialer. Store reminders in
  `reminders.enc` under the existing AES-256-GCM/Keystore envelope, pass only an
  opaque id to WorkManager, and do not request `SCHEDULE_EXACT_ALARM`. Request
  `ROLE_ASSISTANT` through the system dialog and also expose in-app, intent and
  notification invocation; treat power-button/corner gestures as OEM/system
  behavior. Do not request `QUERY_ALL_PACKAGES`; resolve launcher activities via
  manifest `<queries>`. Pass `AlarmClock.EXTRA_SKIP_UI=true` only after Lucent's
  own confirmation, because the clock app would otherwise ignore the requested
  hour/minute. Include reminders in the all-data wipe and exclude local assistant
  turns from cloud context unless the parser falls through to `AskAssistant`.
- Why: device actions need predictable, auditable behavior and must work offline.
  A deterministic grammar keeps the privacy posture intact, makes the command set
  testable, and avoids giving a cloud model implicit control of the device.
- Consequence: the assistant understands only its documented grammar; other
  phrasing falls back to the normal assistant. Reminders can be delayed under
  Doze, alarm/timer behavior depends on the installed clock app, and the power
  button may remain reserved by the manufacturer. Expanding the grammar or adding
  third-party actions requires parser/executor tests, a confirmation review and
  updated privacy docs.

## D-024 — Ambiguous app names open a chooser, never a silent first match

- Date: 2026-12-08
- Status: accepted
- Context: short app queries are inherently ambiguous. On the test device “open c”
  matches Calculator, Calendar, Camera, Clock and CoMaps. Silently choosing the
  first result can open the wrong app, and after choosing one, a stale choice could
  affect the next command.
- Decision: `matchApps` is pure and ranks matches in tiers: exact label or package,
  then label prefix, then substring. If the winning tier contains more than one
  app, return `Ambiguous` and render a selectable card showing each app's label and
  package name. Never auto-select. Clear the candidate list on selection, cancel,
  a new command, or conversation reset.
- Why: package names disambiguate duplicate labels, and an explicit choice keeps
  the assistant predictable without adding `QUERY_ALL_PACKAGES` or reading
  non-launcher activities.
- Consequence: ambiguous commands take one extra tap. Tests pin the tier order,
  duplicate-label handling and not-found behavior; future app actions must use the
  same matcher rather than re-implementing lookup.

## D-025 — Private reminder notifications with durable Done/Snooze

- Date: 2026-12-08
- Status: accepted
- Context: reminder text can contain health, relationship or work information, and
  the notification appears on the lock screen. Notification actions must keep
  working if Android has killed Lucent's process, and Lucent still avoids
  `SCHEDULE_EXACT_ALARM`.
- Decision: post reminders with `VISIBILITY_PRIVATE` and a public version that
  says only “Reminder / Unlock to view”. Offer **Done** (delete the reminder and
  cancel its work) and **Snooze 10 min** (clear the fired state and reschedule the
  same reminder). Retain fired reminders in the encrypted archive for at most 24
  hours so actions survive a restart, then purge them on load. The action receiver
  must load the archive before mutating the in-memory list, because a broadcast can
  cold-start the process. Keep WorkManager inexact.
- Why: Android may render notification content above the keyguard before the app
  can react, and actions must not silently lose reminders or other entries.
- Consequence: no per-reminder visibility toggle or custom snooze duration yet;
  fired reminders remain encrypted on disk for up to 24 hours; delivery can still
  be delayed under Doze; notification actions require notification permission.

## D-026 — Quick Settings tile as an additional assistant entry point

- Date: 2026-12-08
- Status: accepted
- Context: the test device's power-button long-press is reserved by the OEM, and
  the corner swipe requires Lucent to hold the assistant role. Users need a
  reliable way to open the assistant that does not depend on either gesture.
- Decision: add an “Ask Lucent” `TileService` that sends the shared
  `AssistantEntryPoints.ACTION_OPEN_ASSISTANT` intent. Use `unlockAndRun` when the
  device is locked so assistant content is never shown above the keyguard. Do not
  request the assistant role from the tile.
- Why: a tile is user-placed, works without the role, and keeps invocation local
  and explicit.
- Consequence: the user must add the tile once; locked behavior depends on the
  device keyguard and was only partially verified on a device without a secure
  lock credential; the tile does not replace the role or system gestures.

## D-027 — Stream cloud replies and show only provider-supplied reasoning

- Date: 2026-12-09
- Status: accepted
- Context: cloud replies previously appeared only after the entire HTTP body was
  read, which feels unresponsive and gives no signal that generation is still in
  progress. Some providers expose reasoning/thinking text, but many do not, and a
  reasoning trace can itself contain sensitive content.
- Decision: add `CloudGateway.stream()` using provider-native SSE while keeping the
  same target resolution, cloud switch and consent gates. Parse OpenAI-compatible
  `delta.content` plus reasoning fields, Anthropic `text_delta`/`thinking_delta`,
  Gemini thought parts (`thought: true`), and the relay's JSON SSE frames.
  Accumulate text and reasoning with a 512,000-character cap; expose deltas through
  a suspend callback to the chat and assistant ViewModels; render an in-flight
  placeholder and replace it with the final reply. Show a collapsible “Reasoning”
  section only when the provider actually sent reasoning, and never synthesize a
  trace. Request Gemini thoughts only for Gemini 3/4 (`includeThoughts`), which is
  the only place Lucent asks for them. Treat `reasoning` as display/encrypted
  history only: it is never added to future cloud context. Exclude streaming
  placeholders from the encrypted archive until the final message replaces them.
  Stop cancels the OkHttp call and keeps the partial text with a “Stopped by you”
  route.
- Why: incremental output makes latency visible without weakening consent, and a
  strict “provider-or-nothing” rule avoids pretending the app can see a model's
  hidden chain of thought. Keeping reasoning out of cloud history prevents a
  second, unintended disclosure of derived sensitive content.
- Consequence: provider-specific stream parsers must be maintained and tested;
  reasoning appears only for providers/models that expose it; a stream has no
  overall call timeout (the 120 s read timeout and cancellation still bound it);
  long replies continue to render after the user leaves the screen because the
  ViewModel owns the flow, while the archive only receives the finalized message.

## D-028 — Reminder synonyms stay on-device; general cloud consent stays global

- Date: 2026-12-09
- Status: accepted
- Context: a malformed reminder-like assistant command was once observed reaching
  cloud without a per-request dialog. The audit showed this was not a bypass:
  non-sensitive prompts use cloud under the one-time cloud disclosure, while
  per-request consent applies to sensitive categories. The likely trigger was a
  reminder phrasing (“remember to …”) that the deterministic parser did not
  recognize, so it fell through as a general prompt.
- Decision: extend the local reminder grammar to “remember to …” and “don’t forget
  to …”, including the existing missing-time clarification, so common device-like
  phrasings cannot enter the cloud path. Do not silently broaden per-request
  consent to every general cloud turn in this change.
- Why: device-command text should stay local whenever Lucent can recognize the
  intent, and the parser is the right place to widen that recognition. Changing
  the consent model is a visible product-policy decision, not an implementation
  detail.
- Consequence: the tested parser now covers 17 cases; “remember to water the
  plants” asks for a time locally and never reaches a model. General non-sensitive
  prompts still use cloud without a fresh dialog after the global disclosure; that
  distinction remains documented and is queued for an explicit policy decision.


## D-029 — Use Android-default speech services and non-destructive message tools

- Date: 2026-12-09
- Status: accepted
- Context: Lucent already had a consented `SpeechRecognizer` dialog and a mock
  Live transport, but no spoken replies or per-message utilities. The user asked
  for Android's default STT/TTS and Copy/Edit/Speak under chat bubbles.
- Decision: use the system default `SpeechRecognizer` and `TextToSpeech` engine
  rather than bundling a model or forcing offline recognition. Speak starts only
  on an explicit tap and toggles to Stop. Copy writes to the system clipboard.
  Edit is limited to user prompts and replaces that turn plus all later turns
  before resubmitting through the normal privacy router and streaming path.
- Why: Android defaults respect the user's chosen engine, language and voice,
  avoid a large model download, and keep the implementation auditable. The
  conversation remains the source of truth; editing is explicit rather than
  silently mutating hidden history.
- Consequence: the system recognizer and TTS engine may be cloud-backed or need a
  downloaded voice; Lucent says so and stores no audio or synthesized speech.
  Copy leaves the app's control once the clipboard is written. The speech path has
  no app-level network guarantee beyond Android's service choice.

## D-030 — Make auto-speak a persistent, non-replaying opt-in

- Date: 2026-12-09
- Status: accepted
- Context: the first speech pass exposed **Speak** on every bubble. User prompts
  already show their text, and repeat listening needed a per-message tap. The
  user asked to remove Speak from user bubbles and add a toggle that reads new
  replies automatically.
- Decision: store `autoSpeakReplies` in `PrivacySettings`, default `false`, and
  expose an **Auto-speak** chip in both composers. Only newly finalized,
  non-error assistant replies are spoken. Enabling the setting, opening a
  conversation or remounting a surface records the latest reply as a baseline, so
  history is never replayed. Assistant replies keep **Speak/Stop**; user prompts
  keep only **Copy/Edit**.
- Why: a persistent toggle matches a listening preference without surprising the
  user with old messages, while keeping a manual per-reply control. Hiding Speak
  on user prompts reduces redundant actions and preserves the same Copy/Edit
  workflow.
- Consequence: auto-speak is app-wide and uses the same Android-default TTS
  engine, so it inherits the engine's network/voice limitations. The toggle
  writes only a boolean to encrypted settings; no audio or transcript copy is
  stored by this path. Stopping playback remains available through the speaking
  reply's **Stop** button.

## D-031 — Hands-free voice conversation replaces the relay PCM mock

- Date: 2026-12-10
- Status: accepted
- Context: the Live tab only streamed PCM to a mock relay and required an
  external server, so it could not answer. The user asked for a working
  hands-free voice conversation as the default Digital Assistant interaction.
- Decision: use Android's default `SpeechRecognizer` and `TextToSpeech` in a
  turn-based loop shared by Live and the assistant. After a reply finishes
  speaking, start the next listening turn. Cancel the recognizer whenever TTS is
  speaking (no barge-in). A tap stops speech or ends the session. Retire the PCM
  service/bus and the foreground microphone notification.
- Why: system speech keeps the app dependency-free, matches the existing consent
  ledger, and avoids a relay prerequisite. A turn-based loop is predictable and
  keeps microphone use visible.
- Consequence: voice is not a bidirectional Gemini Live audio bridge; latency and
  language support depend on the system service. Leaving the surface must always
  release STT/TTS.

## D-032 — Global voice retention and hands-free cloud policy

- Date: 2026-12-10
- Status: accepted
- Context: voice turns need a clear save policy, and per-turn cloud dialogs break
  a hands-free loop. The existing invariant requires per-request consent for
  sensitive cloud content.
- Decision: add one global **Save voice conversations** setting, effective only
  when chat history is on; otherwise voice turns are memory-only. Add
  **Hands-free cloud sends**, default on, which lets voice turns auto-approve
  sensitive cloud requests; the global cloud opt-in and the one-time cloud
  disclosure still apply, and the exception is stated in Settings. Typed turns
  keep the normal per-request consent behavior. Side-effecting actions still stop
  for an on-screen confirmation.
- Why: the user asked for no per-turn approval interruptions while keeping cloud
  off by default and visible. A single global setting is easier to audit than a
  per-session toggle.
- Consequence: voice transcripts can be persisted only by explicit opt-in, and
  sensitive voice content can leave the device without a per-turn prompt when the
  user enables hands-free cloud sends. Both choices are revocable in Settings.

## D-033 — Over-app assistant uses a permission-gated system overlay

- Date: 2026-12-11
- Status: accepted
- Context: a translucent activity opened from `ACTION_ASSIST` still brings its
  own task forward, so the caller's window disappears behind it. The user asked
  for a genuinely translucent assistant over other apps and approved asking for
  Android's **Display over other apps** permission.
- Decision: keep the in-Lucent sheet as the default host and add an optional
  `SYSTEM_ALERT_WINDOW` host. A `specialUse` foreground service owns a
  `TYPE_APPLICATION_OVERLAY` ComposeView with `FLAG_SECURE`, the same
  `AssistantScreen` and view model. The setting is off by default; enabling it
  opens the per-app overlay permission screen and only persists after the grant.
  Without the permission, invocation falls back in-app. Activity-result APIs go
  through a transparent `AssistantBridgeActivity`, and all activity launches use
  a PendingIntent with the Android 14+ creator BAL opt-in.
- Why: this is the only ordinary third-party mechanism that can draw over another
  app without hiding it. Reusing the sheet avoids a second UI and keeps consent,
  voice and privacy behavior identical.
- Consequence: the overlay requires a foreground notification and the special-use
  FGS declaration. OEMs may gate the permission. The overlay cannot be shown on
  the lock screen and that remains unverified without a secure credential.

## D-034 — Hide Lucent's overlay only for an explicit screen read

- Date: 2026-12-11
- Status: accepted
- Context: once a full-screen application overlay is visible, accessibility
  reports the covered app window as non-interactive, so the screen chip returned
  “no other app window”.
- Decision: `ScreenContextProvider` exposes a capture wrapper. Only while a
  screen query explicitly runs, the overlay service sets its ComposeView to
  `GONE`, waits for accessibility to expose the caller, captures the topmost
  non-Lucent application window (with a few short retries), then restores and
  refocuses the sheet. There is still no background capture or timer.
- Why: it preserves the local-only, on-demand invariant while making over-app
  screen questions work. Capturing before the chip tap or keeping a rolling
  snapshot would violate the explicit-user-action rule.
- Consequence: the user may see a brief flash of the app underneath during the
  read. The snapshot stays in memory for one reply and is never persisted or sent
  to cloud.

## D-035 — Live as an in-app floating voice surface with tap barge-in

- Date: 2026-12-12
- Status: accepted
- Context: the Live tab was a full-page conversation list with a minimal voice
  bar. It did not show a meaningful listening signal, had no mute or text mode,
  and could not show a camera viewfinder or a clear screen-sharing state.
- Decision: present Live as a dark floating sheet inside the tab, above the
  bottom navigation, over a dimmed ambient stage. Use a 60fps multi-bar
  waveform driven by state and microphone RMS, a compact expandable transcript
  drawer, and one control row for camera, screen share, mic, text mode and end.
  Barge-in is an explicit tap on the waveform or mic while TTS speaks; the
  recognizer remains off during TTS to avoid acoustic feedback.
- Why: it gives the voice loop an obvious live signal and reachable privacy
  controls without a system-overlay permission or a second host surface. Tap
  barge-in is predictable with Android's turn-based STT/TTS engine and avoids
  the misrecognition loop that an open mic during playback would create.
- Consequence: true open-microphone barge-in and a bidirectional Gemini Live
  audio bridge are still not implemented. The sheet sits inside Lucent, so the
  over-app assistant remains the only surface that can float above other apps.

## D-036 — Camera preview and screen share are local-only Live extras

- Date: 2026-12-12
- Status: accepted
- Context: users asked for a camera viewfinder and screen-context sharing in
  Live, but Lucent has no vision model and screen content must never reach cloud.
- Decision: the camera uses CameraX Preview only, gated by the existing camera
  consent ledger and Android runtime permission, with no capture or image
  analysis pipeline. Screen sharing toggles `includeScreen` on the next request;
  the orchestrator answers with a bounded Accessibility snapshot and a local
  summary. A visible pill keeps the sharing state on screen.
- Why: it adds the requested context without creating a recording, storage,
  upload, or cloud path for frames or screen pixels, and it reuses the privacy
  router's existing local-only screen route.
- Consequence: the camera cannot answer questions about what it sees, and screen
  sharing requires Android Accessibility access. Screen text is not streamed;
  only the next turn reads a snapshot, in memory.

## D-037 — Provider keys are cleared on switch and redacted in every error path

- Date: 2026-12-15
- Status: accepted
- Context: direct-provider keys are encrypted at rest, but a key echoed in a
  provider error (HTTP status body or an SSE error event) could reach the UI, and
  the provider-switch clearing logic lived inside a composable and was untested.
- Decision: extract `settingsAfterProviderSwitch` as a pure function that clears
  the key, resets the model, and seeds custom base URLs; use two layers of
  redaction (`sanitizeProviderError`) for both HTTP-status and mid-stream errors,
  redacting before truncation. Keep custom-provider model IDs editable after the
  first save; only built-in providers use the read-only curated dropdown.
- Why: a key must never be carried to another company, appear in a surfaced
  error, or be frozen to a single model on a custom endpoint.
- Consequence: every direct-provider switch still requires re-entering the key,
  which is intentional. Mid-stream SSE failures may show partial progress before
  the terminal error, and the reply is marked “Cloud • not completed”.

## D-038 — HTTP is a per-device opt-in for trusted local endpoints

- Date: 2026-12-15
- Status: accepted
- Context: self-hosted Ollama and some LAN relays expose only plaintext HTTP, but
  the alpha policy required HTTPS everywhere except debug loopback. Blocking all
  HTTP makes local-model testing impossible without a proxy.
- Decision: add an off-by-default `allowInsecureHttp` setting in Cloud AI. When
  on, `ApiUrlPolicy`/`RelayUrlPolicy` accept HTTP for any host; when off, HTTPS
  is required and any saved HTTP endpoint is cleared. The cloud disclosure names
  the connection as unencrypted rather than claiming TLS. Cleartext is permitted
  in the manifest so the opt-in works outside debug builds; the URL policy
  remains the gate.
- Why: local models are a legitimate privacy-preserving path, and an explicit,
  reversible, clearly warned switch keeps the default secure.
- Consequence: a user can deliberately send prompts and a provider key over
  plaintext to an endpoint they configure; this is documented in the warning and
  the consent dialog. Integrations that are not user-configured still use HTTPS
  (built-in providers have fixed HTTPS bases).

## D-039 — Release an Ollama model when the user switches models

- Date: 2026-12-16
- Status: accepted
- Context: local Ollama keeps a model resident after a request. Switching to a
  different model left the previous one in memory, which wastes RAM on a phone
  host or LAN box and can make the next model slow to load.
- Decision: before persisting a changed model ID for a custom OpenAI-compatible
  endpoint, derive the server origin from the saved base URL and post
  `{"model":"<previous>","keep_alive":0}` to `<origin>/api/generate`. Only do this
  for plain HTTP or loopback/private/`.local` hosts, so a public HTTPS provider
  never receives an unexpected admin request. Treat the call as best effort with
  short timeouts; it carries no prompt, history or key.
- Why: Ollama exposes no OpenAI-compatible unload route, and failing the save
  because a non-Ollama server does not implement `/api/generate` would be worse
  than leaving a model resident.
- Consequence: only model *switches* unload; closing the app or stopping a reply
  leaves the selected model loaded for fast follow-ups. The success notice is
  shown only when the server acknowledged the unload.

## D-040 — Local web search is an explicit, keyless, untrusted-data tool

- Date: 2026-12-16
- Status: accepted
- Context: local models have no browsing ability, and adding a hosted search API
  would introduce another account, key and data processor into a local-first
  path.
- Decision: add an off-by-default `localWebSearch` setting for custom
  OpenAI-compatible endpoints. Offer an OpenAI `web_search` tool; execute it
  against Wikipedia's public search API and Google News RSS with query-only
  requests; cap rounds, queries and results; feed results back as labelled
  untrusted tool messages; show titles/URLs as sources. Never offer the tool to
  hosted providers.
- Why: keyless public endpoints keep the path usable without new credentials,
  and the caps plus untrusted labelling limit prompt-injection and context
  flooding. An explicit switch preserves the privacy default.
- Consequence: enabling the switch discloses that search queries leave the
  device directly (not through the model endpoint), and results may be stale or
  wrong. Search is skipped when the model chooses not to call the tool.

## D-041 — Show Ollama's installed models only for local endpoints

- Date: 2026-12-17
- Status: accepted
- Context: typing an exact Ollama model ID is error-prone, but Lucent
  deliberately keeps the provider catalog app-side and does not call hosted
  model-listing endpoints.
- Decision: for custom OpenAI-compatible endpoints whose normalized base URL is
  local/private (same `isLocalOrigin` rule as D-039), Settings offers a **Load
  installed models** button that GETs `<origin>/api/tags`, parses sorted unique
  model names and fills the editable Model ID field. Public hosts are refused
  before any request; no prompt, history or key is sent.
- Why: this removes typing mistakes for local models without adding a network
  destination for hosted providers or changing the curated built-in dropdowns.
- Consequence: the picker is advisory; the Model ID field stays editable so a
  server that does not implement `/api/tags` can still be configured manually.

## D-042 — Filter news results by query tokens, with a fallback

- Date: 2026-12-17
- Status: accepted
- Context: Google News RSS can return loosely related headlines (for example
  unrelated rumour pieces) alongside matches, which pollutes the local model's
  untrusted tool results and displayed sources.
- Decision: drop news items whose title/snippet shares no meaningful lowercase
  token with the query (stop words and tokens under three characters ignored),
  but keep the unfiltered list when fewer than two items match.
- Why: token overlap is cheap, transparent and dependency-free; the fallback
  avoids discarding all news when the query and headlines use different wording.
- Consequence: Wikipedia results are unchanged; relevance is approximate and
  still labelled untrusted and dated.

## D-043 — Cancel in-flight HTTP via a cancellation watcher

- Date: 2026-12-17
- Status: accepted
- Context: an in-flight SSE `execute()` or `readUtf8Line()` blocks the
  coroutine; `Job.invokeOnCompletion` handlers only run once the coroutine body
  has finished, so Stop could not close the socket until data arrived or the
  120 s read timeout expired.
- Decision: start a small child coroutine in `collectSse` that awaits
  cancellation and calls `call.cancel()` in its `finally`, cancelling that child
  when the response ends normally.
- Why: it uses public coroutine APIs and guarantees socket closure as soon as the
  collector is cancelled, including the second and later rounds of the
  `web_search` tool loop.
- Consequence: Stop/mid-stream cancellation is prompt for direct and relay
  streams; two MockWebServer tests lock in search-loop and follow-up-stream
  cancellation.

## D-044 — Opt-in wake word with bundled sherpa-onnx and on-device-only STT

- Date: 2026-12-17
- Status: accepted (physical-device verification pending)
- Context: the user asked for always-on “Hey Lucent” listening with the screen on
  or off, no account/API key, any voice, unlock required, no command audio while
  locked, and on-device-only speech recognition after wake, while keeping
  Lucent's privacy invariants.
- Decision: bundle the Apache-2.0 sherpa-onnx v2.0.4 Android runtime (slimmed to
  arm64-v8a) and the the zh-en 3M zipformer KWS model (named in THIRD_PARTY_NOTICES.md) model in
  `assets/wake/`; use the phoneme keyword
  `HH EY1 L UW1 S AH0 N T @HEY_LUCENT` (score 1.5, threshold 0.25). Run it in
  an opt-in microphone foreground service with persistent notification/Turn off
  and a partial wake lock only while capturing, pausing via pure
  `WakeWordPolicy` on calls, other-app recording, assistant visibility, missing
  consent/permission or engine failure. Locked wakes post a public “Unlock to
  continue” notification and capture no command audio. After wake, create an
  on-device-only `SpeechRecognizer` and fail closed if unavailable. Keep the
  feature off by default, memory-only, network-free, and cleared on microphone
  revoke or all-data wipe.
- Why: a bundled open-source KWS engine avoids accounts, keys and cloud calls;
  sensor-only foreground service + explicit disclosure keeps the always-on
  microphone visible and revocable. Locked-device and on-device-STT fail-closed
  rules prevent command capture or silent network fallback.
- Consequence: APK grows to ~104 MB and supports arm64-v8a only; the model's
  training-data provenance is not separately documented upstream (recorded in
  `THIRD_PARTY_NOTICES.md`). Physical-device wake/STT/lock behavior and false
  accept rate still need verification.


## D-045 — Evaluate the wake gate before releasing the detecting AudioRecord

- Date: 2026-12-18
- Status: accepted (device-verified on RMX5250, Android 16)
- Context: on 2026-12-18 the physical wake pass found real “Hey Lucent”
  detections restarting `AudioRecord` without showing the unlock prompt or
  opening the assistant. `handleWakeDetected` ran after the capture loop's
  `finally` cleared `ownSessionId` while `record.stop()` was still tearing
  down; the service's own stopping recording then appeared in
  `audioManager.activeRecordingConfigurations`, so `isOtherAppRecording()`
  returned true and `WakeWordPolicy.onWake` returned IGNORE.
- Decision: compute the `WakeTrigger` in the capture loop while the detecting
  `AudioRecord` (and its `ownSessionId`) is still active, then dispatch
  `handleWakeDetected(trigger)` to the main service scope; it re-checks
  suppression before stopping capture or showing notifications/opening the
  assistant.
- Why: the detection itself proves Lucent owned the microphone at that moment;
  evaluating the gate before teardown avoids misclassifying our own record
  without weakening the other-app-recording pause check in the periodic gate.
- Consequence: real detections trigger the locked/unlocked paths reliably; the
  periodic 250 ms gate still pauses and releases capture whenever another app
  records. Verified on device for locked and unlocked wakes.

## D-046 — Vision is a one-shot per-request cloud consent, never an implicit path

- Date: 2026-12-19
- Status: accepted (device-verified screen screenshot; camera capture/consent/decline verified; attachment upload JVM/MockWebServer-tested)
- Context: the user asked for real visual understanding of the screen, the Live
  camera and attached images, superseding the earlier local-only screen/image
  rule (D-007, D-020, D-036). The app has no on-device vision model, while screen
  content, camera frames and attachments are among the most sensitive payloads.
- Decision: `InferenceRouter` never returns a plain `Cloud` decision for a
  screenshot, camera frame or image attachment. With cloud off, unconfigured or
  offline it returns a local explanatory reply. With cloud enabled, a valid
  target configured and network online it returns `CloudConsentRequired` with a
  vision-specific disclosure naming the payload, destination, transport, one-time
  in-memory use and exclusion from future context. The UI requires an explicit
  on-screen **Send image once** vs **Keep local** tap. Voice auto-approval
  (`voiceCloudAutoApprove`) is gated to non-vision turns, and voice “yes” cannot
  approve a vision card. An image-less vision request is forbidden: if screenshot
  capture fails (`FLAG_SECURE`, timeout, API < 30, missing access, encode error),
  the request fails closed to the local text reply with `screenshotNote`. An
  approved image is attached only to that final user message, is never archived
  in the `ChatMessage`, never added to cloud history/context and is never logged.
- Why: real vision requires sending an image in this alpha, and the only honest
  way to preserve the product's consent posture is a fresh, explicit, per-request
  approval that cannot be bypassed by hands-free voice defaults.
- Consequence: this deliberately supersedes the local-only image/screen rules in
  D-007/D-020/D-036 for one explicitly approved request. There is still no
  on-device vision, continuous analysis, video or multi-image request from the
  app, and cloud vision stays unavailable unless cloud is configured and online.
  Any future vision path must keep the fail-closed and explicit-consent tests.

## D-047 — Ephemeral image pipeline and relay image validation

- Date: 2026-12-19
- Status: accepted (relay mock runtime and validation tested; real relay upstream image forwarding unverified)
- Context: screenshots, CameraX frames and decrypted attachments must be bounded
  and must not leave extra copies, while direct providers and the Gemini relay
  expect different image wire formats.
- Decision: add `EncodedImage` / `ImageEncoder` in `core/media/ImageEncoding.kt`.
  Images are JPEG-encoded in memory (max 1280 px edge, stepped quality, 1.2 MB
  cap) with a redacted `toString()`. `CloudGateway` attaches one image to the
  final user message as an OpenAI-compatible data URL, Anthropic base64 image
  source or Gemini `inline_data`, and revalidates MIME/base64/size. The relay
  accepts optional `images` only on user messages (at most 4 per request;
  JPEG/PNG/WebP/GIF; valid base64; ≤2,000,000 base64 chars each and ≤4,000,000
  total), caps request bodies at 6 MB, and forwards accepted images to Gemini as
  `inline_data`. Validation rejects bad MIME, invalid base64, non-user images and
  empty messages with HTTP 400 (verified in mock mode); a valid mock image request
  returned HTTP 200 without calling a model.
- Why: a single bounded in-memory representation keeps screenshots, frames and
  decoded attachments ephemeral and makes both direct-provider and relay payloads
  auditable. Server-side revalidation prevents the relay from blindly forwarding
  malformed or oversized image data.
- Consequence: approved images are transient and never persisted, including as
  chat attachments. Any provider or relay format change needs unit/MockWebServer
  tests and matching disclosure updates. Real relay upstream image forwarding and
  approved camera-frame/attachment uploads from a device remain unverified.

## D-048 — On-demand camera capture, with ONCE consent consumed at session end

- Date: 2026-12-19
- Status: accepted (device-verified capture → consent card → local discard; approved frame upload not sent from device)
- Context: the earlier Live camera was preview-only (D-036), which meant the
  camera could not answer questions; the camera consent flow also consumed a
  ONCE app grant before the preview actually started and needed clearer system
  permission denial handling.
- Decision: keep the CameraX front/rear viewfinder, and add **Ask what camera
  sees** which captures exactly one frame on demand via `ImageCapture`, converts
  it off the main thread, encodes an ephemeral JPEG and submits it through the
  same `CAMERA_FRAME` vision consent path as screenshots. No recording, rolling
  capture, storage or background capture. The app-level camera ONCE grant is
  consumed when the preview closes, the Live session ends or the app goes to
  background (`ON_STOP`), not before preview startup; permission denial explains
  the permission/settings path.
- Why: on-demand capture is the smallest change that makes the camera genuinely
  useful without creating a recording or continuous-analysis pipeline, and
  consuming ONCE at teardown prevents a premature prompt loop while still
  re-prompting on the next use.
- Consequence: frames are held only in memory for the pending consent and
  discarded on **Keep local** or leaving the surface. A real camera frame was
  deliberately not sent to cloud during device verification; its approved upload
  path is covered by JVM/MockWebServer payload tests.

## D-049 — Confirm device controls; toggle torch directly, guide all other radios

- Date: 2026-12-19
- Status: accepted (torch on/off and Wi-Fi panel guidance device-verified; Bluetooth/hotspot/location/mobile-data/airplane-mode guidance code/JVM-tested)
- Context: the user asked for broader system-function control, but modern Android
  does not let ordinary third-party apps toggle Wi-Fi, mobile data, Bluetooth,
  hotspot, location or airplane mode. Claiming a toggle or requesting privileged
  permissions would be dishonest and risky.
- Decision: add deterministic commands for flashlight/torch and system controls.
  All go through the existing confirmation card (`pendingAction` before
  execution) and `describeAction`/`recordAction` labels. Torch is toggled with
  `CameraManager.setTorchMode` after selecting a flash-capable camera (preferring
  back-facing); camera-in-use, missing flash, blocked torch and permission errors
  are reported honestly without claiming a change. Wi-Fi and mobile data launch
  `Settings.Panel` when resolvable (Wi-Fi panel / internet connectivity); Bluetooth,
  hotspot, location and airplane mode launch their official Settings pages.
  Guidance and result text state that the user must tap the switch and nothing
  was changed automatically. No `WRITE_SETTINGS`, `BLUETOOTH_CONNECT`,
  `NEARBY_WIFI_DEVICES`, location or broad-package permission is added.
- Why: torch is the one requested radio-like control Android exposes directly to
  apps, and guided system panels are the only honest fallback for the rest.
  Explicit confirmation keeps side effects reviewable.
- Consequence: turning on Wi-Fi via voice/text opens the panel and may leave
  `wifi_on` unchanged until the user taps it (verified at 0 on device). Torch
  requires no extra permission but can still be blocked by camera use/OEM policy.
  Screen touch/scroll/pinch automation remains deliberately deferred.

## D-050 — Approved camera-frame and attachment vision verified on device

- Date: 2026-12-20
- Status: accepted (device-verified against direct Google Gemini on the RMX5250,
  Android 16; no app source changes)
- Context: D-046/D-047/D-048 left an approved camera-frame upload and attachment
  upload covered only by JVM/MockWebServer tests. The user asked to proceed with
  device verification using neutral targets only.
- Decision: verify the existing consent-gated flow without weakening it. In Live,
  grant app camera consent Once and Android Allow once, start preview, tap **Ask
  what camera sees**, review the camera-frame vision card and tap **Send image
  once**. For attachments, push a synthetic test image (`LUCENT TEST 2026-12-20`
  with shapes) to `/sdcard/Pictures`, pick it through the photo picker, ask a
  simple visual question and tap **Send image once** on the attachment vision
  card. Keep frame/image content out of project docs; record only that real
  Gemini replies and privacy checks succeeded.
- Why: closes the last vision-path verification gap without changing privacy
  behavior, adding permissions or persisting any image.
- Consequence: all three approved vision payloads (screenshot, on-demand camera
  frame, encrypted attachment) are now device-verified with direct Gemini. After
  both approvals, app storage held only encrypted files (no `/9j/`, `data:image/`,
  `base64,` or synthetic-text markers), `files/attachments/` held only the one
  encrypted original, `chats.enc` was unchanged by the attachment turn, logcat
  had zero image/credential markers, external app cache was empty, the camera
  was closed, and the synthetic test file/gallery entry was deleted. Real relay
  upstream image forwarding remains unverified without a server-side
  `GEMINI_API_KEY`; do not treat this as relay verification.

## D-051 — Voice safety is fail-closed across vision, lifecycle, microphone and TTS

- Date: 2026-12-20
- Status: accepted (unit and instrumented tests; Live/Assistant flows
  device-verified on the RMX5250, Android 16)
- Context: the hands-free review needed regression coverage for backgrounding,
  microphone revocation, TTS failure and pending vision. Several edge cases were
  unsafe or ambiguous: backgrounding the assistant during a spoken reply could
  leave the sheet in Speaking; a pending in-memory vision card could survive a
  background pause; a late TTS completion callback could reopen the microphone;
  `SpeechPlayback` could act on stale errors or leave a partially started
  utterance running; and the hands-free vision rule lived inline in multiple
  screens.
- Decision: add pure `VoiceConsentPolicy` in `core/voice/VoiceSafety.kt` as the
  single rule for both surfaces — hands-free auto-approval covers non-vision
  text only, and spoken transcripts/“yes” never approve a pending vision card.
  Backgrounding or leaving Live/the assistant discards pending in-memory vision
  (text consent stays for explicit tap); Live ignores late TTS completion after
  pause; the assistant clears Speaking when backgrounded, suspends voice replies
  and ignores late completion; microphone revocation on START/RESUME ends an
  active voice session or dictation; TTS unavailable/error ends the voice
  session with a visible notice; `SpeechPlayback` filters stale callbacks, stops
  on partial speak failure and reports empty chunks as errors.
- Why: explicit per-request vision consent and privacy guarantees must not
  depend on lifecycle timing, stale callbacks or duplicate inline conditions.
  Failing closed is preferable to a dormant approval card or a stuck voice
  state.
- Consequence: backgrounding never auto-approves or sends a pending image, voice
  can never approve vision by speech, and voice failures release the session and
  show a notice. The rules are locked in by 5 JVM policy tests and 9
  instrumented voice-safety tests; device verification covered Live background
  pause/resume and vision discard, Assistant backgrounding from Listening and
  Speaking, OS microphone revocation (fail-closed process restart), and Live TTS
  unavailability simulated by temporarily disabling both installed TTS packages
  (restored afterward). The Assistant pending-vision and Assistant
  TTS-unavailable paths remain instrumented-only.

## D-052 — First optional cloud request requires explicit one-time on-screen disclosure

- Date: 2026-12-23
- Status: accepted (device-verified on the RMX5250, Android 16; JVM and
  instrumented coverage; relay server-side testing deferred)
- Context: cloud is opt-in, but a general non-sensitive request could leave the
  device as soon as cloud was enabled and a target configured. The user asked for
  an explicit disclosure screen before the first optional cloud request naming
  the active destination, what is sent and retention, with no implicit
  acknowledgement.
- Decision: add `PrivacySettings.firstCloudDisclosureAcknowledged` (default
  false; legacy `cloudDisclosureAcknowledged` JSON key ignored so existing
  installs see it once). `InferenceRouter` gates every optional cloud path
  (Chat, Digital Assistant, Live) with `CloudDisclosureRequired` carrying
  `CloudFirstUseDisclosure` (destination, transport, what is sent, retention,
  direct-endpoint/search note); `CloudGateway.complete`/`stream` also refuse while
  false. Only the explicit on-screen **Acknowledge & send** action sets the flag;
  enabling cloud, onboarding, hands-free voice and spoken “yes” cannot, and
  `VoiceConsentPolicy` blocks auto-approval until acknowledged and exposes
  `canVoiceAcknowledgeFirstCloudDisclosure() = false`. Declining sends nothing and
  leaves the flag false. Pending state preserves vision image/context;
  sensitive/vision requests still require their own per-request consent cards
  after acknowledgement, and a Live acknowledgement never auto-approves sensitive
  text even when `voiceCloudAutoApprove` is on.
- Why: the user must see the active destination and retention before any
  optional request leaves the device, and an explicit on-screen acknowledgement
  is the only reliable record of that disclosure. Centralizing the gate in the
  pure router and double-checking in the gateway prevents any surface from
  bypassing it; ignoring the old preference key errs toward showing the
  disclosure again.
- Consequence: all three surfaces add an explicit first-cloud card/dialog; general
  cloud turns proceed without a per-request dialog only after acknowledgement,
  while sensitive and vision consent are untouched. The 12 new JVM tests and
  8-test `FirstCloudDisclosureInstrumentedTest` lock the behavior in (197 JVM,
  39 instrumented). Device verification used a temporary local mock endpoint and
  neutral synthetic prompts (no content recorded): Chat decline/ack/one-time flow,
  synthetic sensitive and Live camera per-request cards after acknowledgement, and
  Assistant voice-cannot-acknowledge card; temporary provider/server/reverse/test
  APK were removed and original app data restored. Relay server-side testing
  remains deferred by the user.

## D-053 — Chat delete/rename, unencrypted in-memory export and shared permission-denial action

- Date: 2026-12-23
- Status: accepted (JVM + instrumented tests; UI dialogs/menu checked on the
  RMX5250, permission-denial button not exercised on device)
- Context: the P1 list called for per-message and per-conversation delete
  actions, product polish needed rename and export, and permission denials left
  the user with no direct path to Android Settings. The P2 list separately asks
  for encrypted export with a user-held passphrase.
- Decision: implement all three together without weakening existing privacy
  boundaries.
  - **Delete:** Chat message Delete (not exposed in the shared Assistant row)
    and conversation Delete from the history overflow both confirm first.
    Deletion cancels generation/streaming, clears pending cloud consent and
    first-cloud disclosure state, removes an emptied thread, resets active
    view/composer/pending attachment where appropriate, persists through
    `ChatRepository`, and deletes encrypted attachments only when no remaining
    thread references their id. Rename trims/collapses/limits titles to 80
    characters and rejects blank titles.
  - **Export:** `ChatExporter` formats one thread in memory as Markdown
    (`text/markdown`), JSON (`application/json`, versioned envelope) or plain
    text (`text/plain`), excluding reasoning and streaming placeholders and
    emitting attachment metadata only. The dialog warns the copy is unencrypted;
    the app hands it to `ACTION_SEND` with text extras and no file write,
    `FileProvider`, storage permission or network request. Encrypted
    passphrase export stays the separate P2 task.
  - **Permission denial:** a shared `PermissionDenial.kt` provides the
    app-settings intent, `isPermissionPermanentlyDenied` advisory copy and
    `permissionNoticeOffersSettings` keyword matching so existing plain-string
    notices can show **Open settings** without restructuring every state. It is
    wired into Chat, Live, Assistant (in-app and overlay service) Settings wake
    notice and Privacy Hub.
- Why: deletion should leave no orphaned ciphertext and must cancel any pending
  cloud/vision state before removing the message that held it; export should
  stay an explicit, warning-labeled action with no implicit persistence or new
  permissions until passphrase encryption exists; a single settings intent keeps
  every permission notice consistent.
- Consequence: per-message/per-conversation cleanup and rename are covered by
  `ChatExportTest` (6), `ChatMaintenanceTest` (3), `PermissionNoticeTest` (2)
  and `ChatManagementInstrumentedTest` (4), bringing totals to 208 JVM and 43
  instrumented tests. The device check verified the conversation menu and
  export/rename dialogs on the RMX5250 without altering saved chats. Unencrypted
  export is available now with a clear warning; the encrypted export requirement
  remains open.

## D-054 — Passphrase-encrypted `.lucent` export and import

- Date: 2026-12-24
- Status: accepted (JVM + instrumented tests pass; encrypted export dialog and
  import system picker checked on the RMX5250, full picker file round-trip not
  exercised on device)
- Context: D-053 shipped explicit in-memory plaintext export with a warning and
  left encrypted export as the P2 portability item. Users need a portable,
  passphrase-protected file that can be moved between devices, and any import
  must not overwrite existing chats or weaken cloud-context/attachment privacy.
- Decision:
  - **Envelope:** versioned JSON `format="lucent-encrypted-chat"`, `version=1`,
    `kdf="PBKDF2-HMAC-SHA256"`, `iterations=210000`, `cipher="AES-256-GCM"`,
    random 16-byte salt, random 12-byte IV, 128-bit GCM tag, base64 `salt`/`iv`/
    `ciphertext`. AAD binds format, version, KDF, iterations, cipher and salt so
    header tampering fails closed. Payload is the existing sanitized structured
    JSON export (non-streaming messages, reasoning stripped, attachment metadata
    only, title/timestamps, versioned thread envelope).
  - **Export UX:** the Export dialog defaults to **Encrypted file (recommended)**
    with passphrase + confirm fields, visibility toggle, `validateNewPassphrase`
    (blank/mismatch), and a warning that Lucent does not store or recover the
    passphrase. It uses Android’s `CreateDocument` Save-to picker with
    `lucent-<slug>-YYYY-MM-DD.lucent` and `application/octet-stream`, adding no
    storage permission, `FileProvider` or network path. **Share as text** keeps
    the D-053 unencrypted Markdown/JSON/plain-text warning flow.
  - **Import UX:** **Import encrypted conversation** in the Chat history sheet
    launches `OpenDocument`, reads at most 16 MiB, asks for the passphrase,
    decrypts on `Dispatchers.Default`, and warns on failure with “Couldn’t decrypt
    this file. Check the passphrase and try again.” while importing nothing and
    allowing retry. Success previews title and message count (“Attachments won’t
    be restored because the export contains metadata only.”) before confirming.
    Import creates a new thread with fresh thread/message/attachment ids, strips
    reasoning/streaming, caps at 200 messages, keeps attachment metadata unlinked
    from local blobs, forces `cloudSafe=false` so imported text never enters cloud
    context, and `ChatViewModel.importConversation` refuses at the 40-thread limit
    instead of evicting existing chats.
  - **Memory hygiene:** `EncryptedChatExport` clears derived key bytes,
    plaintext arrays and `PBEKeySpec` passwords; UI callers zero passphrase
    `CharArray`s and pending file byte arrays on cancel/complete. Nothing is
    logged or persisted except the user-chosen ciphertext file and the encrypted
    chat archive after confirmation. Java `Base64` is used in core so the code is
    JVM-testable and works on API 29+.
- Why: a user-held passphrase gives real at-rest portability with no key escrow
  and no new permissions/network path; reusing the sanitized JSON payload keeps
  one export schema; fresh ids, `cloudSafe=false`, unlinked attachment metadata
  and a non-evicting capacity check keep import from bypassing deletion/cloud
  invariants or clobbering local data.
- Consequence: `EncryptedChatExportTest` (11 JVM tests) and
  `EncryptedChatExportInstrumentedTest` (3 tests) bring totals to 219 JVM and 46
  instrumented tests across 8 classes; offline build/assemble/lint pass (0
  errors, 6 warnings). The encrypted export dialog and import picker were checked
  on device (opened/canceled, no data change); full Save-to/import file round-trip
  through the device picker remains optional device verification. Residual
  security note: passphrase strength is user-controlled and there is no recovery
  or rate limiting beyond PBKDF2 cost; the envelope header fields are
  cleartext/authenticated.

## D-055 — Shared relay bearer token (fail-closed) and relay abuse limits

- Date: 2026-12-26
- Status: accepted (17 Node tests, 231 JVM tests, 47 instrumented tests and
  lint pass; live-verified locally on 2026-12-26 against real Gemini
  non-stream/SSE/image and a device loopback Chat with the saved token; public
  TLS host, on-device vision through the relay and a device wrong-token UI pass
  remain pending)
- Context: the reference relay had no authentication, rate limiting or
  concurrency controls, and the Android client knew only the relay origin. A
  self-hosted operator needs a simple way to keep the relay from being an open
  proxy for their server-side model key without adding accounts to the app. The
  user selected option A (a shared relay access token entered in Settings).
- Decision:
  - **Server auth:** `RELAY_AUTH_TOKEN` is mandatory at startup (32–512 visible
    ASCII characters, placeholder rejected; generated with `openssl rand -hex
    32`). `/v1/chat` and `/v1/live` require `Authorization: Bearer <token>`,
    compared in constant time over SHA-256 digests; missing/wrong/query-string
    credentials get `401` with `WWW-Authenticate: Bearer`. `/health` stays
    unauthenticated and exposes only service/model/mock/liveUpstream/authRequired.
    Config is parsed by exported `loadConfig`/`createRelay`, with errors naming
    the setting and never its value. `RELAY_HOST` defaults to `127.0.0.1`;
    `RELAY_TRUST_PROXY=1` is an explicit opt-in to the last `X-Forwarded-For`
    entry; an untouched `GEMINI_API_KEY` placeholder runs in mock mode.
  - **Relay limits and hygiene:** bounded in-memory rate windows keyed by a
    truncated SHA-256 hash of the client address (default 30 requests/60 s; bad
    auth counted) return `429` + `Retry-After`; chat concurrency is 16 global/2
    per client (`503`/`429`), Live sockets 16 global/2 per client; 6 MiB body
    cap, 30 s body timeout, `application/json` required, existing message/image
    validation, 75 s upstream timeout, 180 s stream cap, client disconnect
    aborts upstream, no retries, generic errors only, mock/real non-stream and
    SSE with `inline_data` image forwarding and reasoning separation. Logs are
    aggregate-only (`route`, `status`, `durationMs`, rejection reason) and never
    contain prompts, replies, image data, tokens, API keys, Authorization
    headers or full client IPs.
  - **Android side:** `PrivacySettings.relayAuthToken: Secret` is encrypted by
    the existing AES-256-GCM settings envelope (no new storage file).
    `RelayAuthTokenPolicy` mirrors the server's 32–512 visible-ASCII policy.
    `resolveCloudTarget` refuses relay without a valid token and
    `cloudTargetProblem`/routing explain missing or invalid tokens with Settings
    copy (no silent fallback to local/direct). `RelayCloudGateway` validates
    before any request and sends the token only as an `Authorization: Bearer`
    header (never body/URL/log); 401/403 maps to “update the access token”,
    429/503 to “rate limited or busy”, with no automatic retry and no body echo.
    Settings adds a masked token field with visibility toggle and Save/Clear;
    the token is cleared on provider switch, relay clear and disabling insecure
    HTTP when an `http://` relay was saved. Settings status, Privacy Hub and the
    first-cloud destination note mention the encrypted relay token.
  - **Deployment and secrets:** `relay/deploy/Caddyfile`, `nginx.conf` and
    `lucent-relay.service` provide TLS 1.2+/HSTS, streaming SSE, overwritten
    `X-Forwarded-For`, body caps, no request buffering and hardened systemd
    defaults. `.env` stays gitignored; untracked `relay/.env` is mode 0600 with
    a generated token (never printed) and the user's real `GEMINI_API_KEY`
    added locally (never printed or committed).
- Why: a shared bearer token is the smallest fail-closed control that prevents
  anonymous use of the relay; hashed in-memory counters and concurrency caps
  resist abuse without retaining client identities; header-only encrypted token
  handling keeps the existing privacy invariant that credentials never enter
  URLs, logs, chat history or the repository.
- Consequence: tests now total 17 Node, 231 JVM and 47 instrumented across 8
  classes; offline assemble/assembleAndroidTest/testDebugUnitTest/lint pass (0
  errors, 6 existing warnings). Live-verified locally on 2026-12-26: unauthorized
  401, real Gemini non-stream/SSE/`inline_data` image requests, aggregate-only
  log scan clean, and a device Chat through `adb reverse` with the saved token
  returned a real reply; relay log/logcat/raw settings scans found no token/key/
  prompt/image/header, and device data was restored byte-for-byte. TLS on a
  public hostname, on-device vision through the relay and a device UI
  wrong/missing-token pass remain unverified. Residual risk: the shared token is
  one credential for all clients (no per-device identity/attestation or
  per-client revocation beyond rotation), and the operator’s proxy logs must be
  configured to omit Authorization headers and full IPs. Relay server-side
  testing is no longer deferred: the Node suite passes against a fake upstream
  and the real upstream has been exercised locally.

## D-056 — Dedicated LAN relay test VM with internal TLS for integration testing

- Date: 2026-12-27
- Status: accepted (deployed and host-verified over HTTPS on a separate Debian
  13 VirtualBox guest; publicly trusted hostname certificate and phone HTTPS
  test remain pending)
- Context: the workspace itself runs inside a NAT-only Xubuntu VirtualBox guest
  with no nested virtualization or cloud credentials, so a separate VM was
  used as the relay server to test the deploy/systemd/Caddy path and TLS/SSE
  behavior without exposing the relay or secrets to the public internet.
- Decision:
  - **Host isolation:** Debian 13 minimal VM, non-root `lucent` with
    passwordless sudo, key-only SSH via a dedicated agent keypair (public key
    installed on the VM; private key only in the workspace host, never
    printed/committed), SSH drop-in disabling password/kbd-interactive/root/X11
    logins, and `ufw` deny-incoming with TCP 22/80/443 allowed only from the
    LAN `/24`.
  - **Relay runtime:** Node 20.19.2 + Caddy 2.6.2 from Debian APT, dedicated
    `lucent-relay` system user, runtime copied without `.env`/tests to
    `/opt/lucent-relay` owned `root:lucent-relay`, `lucent-relay.service`
    enabled on `127.0.0.1:8787`, and root-only 0600 `/etc/lucent-relay.env`
    with a fresh server-side 64-hex `RELAY_AUTH_TOKEN`, loopback bind,
    `RELAY_TRUST_PROXY=1`, the user's Gemini key transferred over SSH stdin,
    and no secrets in repo/memory/docs.
  - **LAN TLS:** Caddy `https://<LAN-IP>` with `tls internal` (local CA),
    HSTS, `-Server`, 6 MB body cap, SSE-safe reverse proxy and no access log,
    HTTP→HTTPS 308 redirect; loopback-only Caddy admin and firewalled
    relay/admin ports. Internal TLS is explicitly a LAN-test configuration;
    public deployment must replace it with a real hostname and publicly
    trusted certificate.
  - **Verification:** host-side HTTPS `/health`, 401s, real Gemini
    non-stream/SSE/image forwarding, TLS 1.2/1.3 acceptance, TLS 1.1
    rejection, and aggregate-only relay/proxy log scans pass. Android code is
    unchanged; the prior 231 JVM / 17 Node / 47 instrumented / lint results
    remain current.
- Why: tests the actual reverse-proxy + systemd + firewall deployment while
  keeping the relay private to the LAN and secrets out of chat, docs and git;
  the internal CA avoids needing public DNS during integration testing.
- Consequence: phone HTTPS over this proxy requires trusting the Caddy local
  root CA on the device (or moving to a publicly trusted hostname). The
  server token exists only in `/etc/lucent-relay.env`; the user reads it
  locally on the VM to paste into Lucent and it is never printed in chat. Open
  items: public trusted TLS, phone HTTPS, on-device vision through the relay,
  and device wrong/missing-token UI copy. Residual risk: shared token remains
  one credential for all clients; remove the agent key from the VM when the
  test server is retired.

## D-057 — Debug-only user-CA trust for LAN relay HTTPS testing

- Date: 2026-12-27
- Status: accepted (phone HTTPS relay chat live-verified on the RMX5250)
- Context: after installing the Caddy local root CA on Android and saving the
  LAN HTTPS relay origin/token, the first Chat attempt failed with “Could not
  reach cloud relay” and Caddy/relay received no request. targetSdk 35 apps
  ignore user-installed CA certificates unless they opt in through a network
  security config, so the private LAN CA was untrusted by the app.
- Decision:
  - Add `app/src/debug/AndroidManifest.xml` setting
    `android:networkSecurityConfig="@xml/network_security_config"` and
    `app/src/debug/res/xml/network_security_config.xml` with a base config that
    trusts both `system` and `user` CAs and keeps
    `cleartextTrafficPermitted="true"` (matching the existing manifest/policy).
    Scope `AcceptsUserCertificates`/`InsecureBaseConfiguration` lint warnings
    with `tools:ignore` only in the debug-only XML.
  - Release builds keep the platform default (system CAs only); no network
    security config is added to `app/src/main`, and the merged release manifest
    has no `networkSecurityConfig` (verified via `processReleaseMainManifest`).
  - LAN testing requires the user to install the Caddy local root CA on the
    phone; public deployments still use a real hostname and publicly trusted
    certificate.
  - Verification: offline `assembleDebug`, `assembleDebugAndroidTest`,
    `testDebugUnitTest` (231 tests) and `lintDebug` (0 errors, 6 existing
    warnings) passed; phone Chat over `https://<LAN-IP>` returned `relay-ok`
    badged “Cloud via relay” (`gemini-3.5-flash-lite`, relay aggregate
    `status=200`). App logcat, encrypted settings, relay journal and Caddy
    journal scans found no token, Gemini key, prompt marker,
    Authorization/Bearer text or upstream URL; Caddy had zero access-log lines.
    Device data was restored byte-for-byte from the pre-test tar backup
    (hashes match; debug APK remains installed). The 47 instrumented tests last
    passed prior to this debug-manifest-only change and were not re-run.
- Why: Android's default system-only trust blocks private LAN CAs, and a
  debug-only overlay enables integration testing without weakening release
  builds or adding a user-CA exception to production.
- Consequence: phone HTTPS through the LAN test VM is verified; public trusted
  hostname TLS, approved on-device vision through the relay, and a device UI
  wrong/missing-token pass remain open. Debug builds trust user-installed CAs
  by design (test-only risk); release builds do not. Keep the server token and
  local `.env` secrets out of chat, docs and git.
