# Features

Status vocabulary: **implemented** (source-complete and intended to work),
**scaffolded** (seam/UI exists but no real backend), **blocked** (external
dependency or environment), **not implemented**.

| Feature | Status | Evidence / limits |
|---|---|---|
| Debug build | Verified 2026-12-08 | Wrapper + `assembleDebug` pass; APK ~58 MB; installed and launched on a physical Android 16 device. |
| Digital Assistant | Implemented, device-verified | Dark frosted-glass bottom sheet with PEEK/HALF/FULL stops, aura, header controls, inline answers, screen chips and a pill composer (photo, dictation, Live). Deterministic on-device parser, assistant role, Settings/Chat/notification/Quick Settings invocation, app/Settings/camera/web-search launch, confirmed reminders/alarms/timers/navigation/dialer, ambiguity chooser showing label + package. Reminder forms include “remind me…”, “set a reminder…”, “remember to…” and “don’t forget to…” so device-like phrasing stays local, including a missing-time clarification. Power-button hold is OEM-controlled on the test device; corner swipe works with the role. Locked-tile behavior verified only on the device's non-secure keyguard. |
| Assistant over other apps | Implemented, device-verified | Optional, off-by-default “Show over other apps” setting. Enabling it requests Android’s per-app Display over other apps permission; `AssistantOverlayService` (special-use FGS + `TYPE_APPLICATION_OVERLAY`, `FLAG_SECURE`, ongoing notification) hosts the same sheet over the caller. Without the grant or setting, invocation falls back in-app. Activity results use `AssistantBridgeActivity` + PendingIntent BAL opt-in. Verified over Settings: typing/reply, chips, mic scope, Live, photo picker round-trip and screen context all worked while Settings stayed resumed. Keyguard behavior unverified. |
| Reminders | Implemented, device-verified | Encrypted `reminders.enc`, WorkManager scheduling with opaque id, notification permission handling, list/delete, all-data wipe cancellation. Private lock-screen notification (“Unlock to view”) with Done and Snooze 10 min; fired reminders retained encrypted for 24 hours so actions survive process death, then purged; receiver hydrates the archive before mutating. Delivery can be delayed under Doze; no exact-alarm permission. |
| Direct provider cloud chat | Implemented, device-verified | OpenRouter, Gemini, OpenAI, Anthropic, custom OpenAI-compatible and custom Claude-compatible protocols; encrypted key, provider switch clears it, errors redacted. Built-in providers show a curated model dropdown; custom endpoints keep manual model entry. Real Gemini (`gemini-3.5-flash-lite`) output, streaming, reasoning and the model picker verified on device. |
| Streaming replies with reasoning | Implemented, device-verified (Gemini) | Provider-native SSE for OpenAI-compatible, Anthropic, Gemini and the relay. Text grows incrementally; a collapsible Reasoning section shows only provider-supplied thinking (OpenAI reasoning fields, Claude `thinking_delta`, Gemini thought parts) and is never synthesized or sent back as cloud context. Stop cancels the call, keeps the partial text and marks the turn “Stopped by you”. Placeholders are excluded from the encrypted archive; the finalized reply persists once. Stream parsers are unit-tested; OpenAI/Anthropic reasoning on device and a real relay upstream remain unverified. |
| Text chat with rich replies | Implemented, device-verified | `ChatScreen`, `ChatViewModel`, rich summary/quiz/screen blocks; local reply verified on device. |
| Markdown-rendered replies | Implemented, device-verified | `MarkdownParser`/`MarkdownText` render headings, lists, tables, fenced code, quotes, rules, emphasis, inline code and HTTPS links; images render as alt text and are never fetched. Device test showed no raw `**`/fence markers. |
| Encrypted chat history | Implemented, device-verified | AES-GCM store; persistence across force-stop/relaunch verified after fixing a retention startup data-loss bug. |
| Local extractive summary | Implemented, device-verified | `ExtractiveOnDeviceEngine.summarize`; labeled non-generative; reply stated no text left the device. |
| Local quiz generation | Implemented, device-verified | Three-question cloze quiz rendered; correct answer selection showed “Correct.” |
| Cloud chat via relay | Implemented, device-verified in mock mode | Opt-in, HTTPS validation, no retries, route badge; app-to-relay requests returned mock replies with no model call. Relay real upstream still unverified. |
| Per-request cloud consent | Implemented, device-verified | Health request showed the one-time dialog; “Keep local” sent nothing and “Send once” used the relay, then a direct Gemini request. |
| On-device defaults / sensitive blocking | Implemented | Router tests for screen, image, health, finance, messages. |
| Encrypted image attachment | Implemented, photo-picker verified | Photo picker → encrypted file → preview; no cloud bytes. Camera launched, capture/return not completed. |
| Image understanding | Not implemented | No on-device vision, no cloud image path; UI says so explicitly. |
| Voice dictation | Implemented, device-verified | Android's default `SpeechRecognizer` behind the microphone consent ledger; the dialog opened and returned the transcript “hello”. The system service may use the network; Lucent stores no audio. |
| Speech output | Implemented, device-verified | Android's default `TextToSpeech`; assistant-only Speak/Stop started Marmalade TTS and stopped cleanly. Nothing is written to disk. |
| Auto-speak | Implemented, device-verified | Persistent off-by-default toggle in the Chat and Assistant composers. Spoke a new local reply automatically with the toggle on and stayed silent with it off; history was not replayed after a force-stop/relaunch. |
| Message tools | Implemented, device-verified | Copy/Edit on user prompts and Copy/Speak/Stop on assistant replies in both surfaces; user prompts no longer show Speak. Clipboard paste returned the copied text, and edit/resend replaced the later turns. |
| Hands-free voice conversation | Implemented, device-verified | Live tab and Digital Assistant use Android STT/TTS in a continuous turn loop: speak, route, speak the reply, listen again. Live is a dark floating sheet with Ready/Listening/Speaking/Muted waveform states, mute, typed turns and an expandable transcript. Tapping the waveform or mic while Lucent speaks stops the reply and returns to listening. Transcripts stay in memory unless saving is enabled. |
| Live camera preview | Implemented, device-verified | CameraX front/rear viewfinder in the Live sheet behind the camera consent ledger and runtime permission. Preview only; no capture, recording, storage or upload. Verified local preview and lens flip on the physical device. |
| Live screen sharing | Implemented, device-verified | Toggle shows a “Sharing screen · local only” pill, attaches a bounded Accessibility snapshot to the next turn and returns a local screen summary. No pixel stream and no cloud path. |
| Voice settings | Implemented, device-verified | Settings → Voice conversation: voice-first assistant startup, save-vs-temporary transcripts, hands-free cloud sends, and Auto-speak. Device-tested toggles persisted and the default temporary mode showed no save. |
| Gemini Live bidirectional model | Not implemented | Voice is turn-based STT/TTS, not a Gemini Live audio bridge; no 45+ language translation. |
| Screen context snapshot | Implemented, device-verified | Accessibility with password redaction, node/byte/depth bounds and own-package exclusion. “Ask about this screen” reads the app underneath the sheet; in over-app mode Lucent hides its own overlay for that explicit capture, then restores it. Verified reading 28 Settings elements locally; nothing is captured in the background or sent to cloud. No area selection or automation. |
| Screen actions/automation | Not implemented | The assistant launches standard intents but cannot tap, type into, or automate another app's UI. |
| Gemini Nano | Scaffolded | AICore detection; `isAvailable()` false. |
| AISeal | Scaffolded/documented | Android 17+ integration point; no code. |
| App integrations (Gmail, Calendar, Photos, YouTube, Search) | Not implemented | No OAuth/tokens; “not connected” in the UI. |
| Action proposals + confirmation | Implemented | The Digital Assistant executes a reviewed local command set; side-effecting actions show a confirmation card. Third-party content actions still have no connector. |
| Privacy Hub | Implemented, device-verified | Permission scopes, revocation, activity, retention, deletion, cloud disclosure. |
| Activity dashboard | Implemented, device-verified | Metadata only; capped at 500; entries and “Clear activity” verified. |
| Auto-delete 3/36/manual | Implemented, startup regression fixed | Daily worker + immediate purge; UTC calendar-month cutoff + 5 retention tests; archives now load before purge. |
| Delete chats/activity/all | Implemented, device-verified | Chats/attachments and activity clear verified; “all” now also wipes consent and relay settings and returns to onboarding. |
| Onboarding | Implemented, device-verified | Four pages, separate history/cloud defaults; completed first-run and after a full wipe. |
| Persistent mic/camera/screen indicators | Implemented partially | Live FGS notification verified; camera uses OS indicator; screen dot only in app and can read stale during `uiautomator` dumps. |
| No trackers / ad ID | Implemented | No analytics dependencies; no ad ID permission. |
| Screenshot protection | Implemented, verified | `FLAG_SECURE` produced a black frame except the status bar. |
| Relay reference server | Verified 2026-12-05 | Node 26.14.0, health/chat/live mock passed, no prompt logging, limits; no auth/TLS. |
| Relay production hardening | Not implemented | Auth, rate limiting, TLS termination, monitoring needed. |
| Unit tests | Implemented, passing | 104 JVM tests: router (8), cloud providers (19), streaming (9), local engine/classifier (6), relay URL policy (5), retention cutoff (3), retention load order (2), Markdown parser (7), Markdown inline (4), speech text/chunking (5), Digital Assistant parser/action (17), app matcher (7), reminder retention/snooze (4), Live visual-state (8). |
| Instrumented tests | Not implemented | Manual device pass only; emulator unusable without KVM. |
| Device feature test | Verified 2026-12-12 | Physical Android 16: onboarding, local chat/summary/quiz, relay mock + consent, consent scopes, encrypted photo attachment, persistence, activity/deletion, hands-free voice conversation, screen exclusion; direct Gemini key entry, real cloud reply, sensitive approve/decline, provider switch/key clearing and no plaintext/key/log leakage. The 2026-12-07 pass verified the Gemini model dropdown, Markdown rendering, and the Digital Assistant. The 2026-12-08 pass verified the ambiguity chooser, private reminder actions, notification denial, Doze delivery and the Quick Settings tile. The 2026-12-09 pass verified streaming, provider reasoning, Stop mid-stream, reminder synonyms, Android default STT/TTS, message Copy/Edit/Speak on both surfaces, assistant-only Speak, the persistent Auto-speak toggle (on and off, with no history replay), and the stacked Chat header label. The 2026-12-10 pass exercised mic consent, Listening, routed reply, TTS interrupt/resume, auto-listen after TTS, temporary retention, the action confirmation card, and voice-first assistant startup with the visible status bar. The 2026-12-11 pass verified the frosted sheet and stops, chips, inline screen-access card, photo attach/remove, over-app overlay over Settings (top activity stayed Settings), typing + real Gemini reply, mic scope, Live, picker round-trip, back/close, screen capture over another app (28 elements, local-only), the Settings toggle, and the in-app fallback. The 2026-12-12 pass verified the floating Live surface, waveform states, mute, text mode, typed reply, tap barge-in, CameraX front/rear preview, local screen sharing and the ended state. Power-button hold stayed OEM-reserved; secure-keyguard tile and overlay behavior are unverified. |
| Lint | Passing, 0 errors | `lintDebug` on 2026-12-12; 42 warnings remain (dependencies including CameraX version availability, Compose style). |
| CI/CD | Not implemented | No pipeline. |
| Version control | Initialized + commits | Git repository with the alpha source, runtime verification and memory. |

## Alpha acceptance snapshot

- Route transparency: every assistant message has a `RouteInfo`.
- Local-only guarantees: tests assert screen/attachment never route to cloud.
- Consent: app-level scopes + Android permission; screen has separate enablement.
- Retention: 3, 36, or manual; deletion cascades to attachments.
- Cloud: off by default; relay keys server-side; optional direct keys encrypted
  on-device and scoped to the selected provider; screen/images excluded.
- Markdown: assistant replies render common formatting; remote images are never
  fetched and only HTTPS links are clickable.
- Speech: voice input and spoken replies use Android's defaults; audio is never
  stored. User prompts offer Copy/Edit, assistant replies offer Copy/Speak, and
  the persistent Auto-speak toggle reads only new replies. Hands-free voice is
  voice-first for the assistant, temporary by default, and stops at any
  side-effecting action for an on-screen confirmation.
- Deletion: chats/activity/all verified; “all” also removes reminders, consent and
  relay configuration and returns to onboarding.
- Assistant: commands parse on-device; side-effecting actions require confirmation;
  reminders are encrypted and scheduled without exact-alarm permission.
- Honesty: no fake Nano/Live/vision/integration claims; mock-mode cloud is
  labeled as such.
