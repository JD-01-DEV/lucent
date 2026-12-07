# Features

Status vocabulary: **implemented** (source-complete and intended to work),
**scaffolded** (seam/UI exists but no real backend), **blocked** (external
dependency or environment), **not implemented**.

| Feature | Status | Evidence / limits |
|---|---|---|
| Debug build | Verified 2026-12-07 | Wrapper + `assembleDebug` pass; APK ~58 MB; installed and launched on a physical Android 16 device. |
| Direct provider cloud chat | Implemented, device-verified | OpenRouter, Gemini, OpenAI, Anthropic, custom OpenAI-compatible and custom Claude-compatible protocols; encrypted key, provider switch clears it, errors redacted. Built-in providers show a curated model dropdown; custom endpoints keep manual model entry. Real Gemini (`gemini-3.5-flash-lite`) output and the model picker verified on device. |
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
| Voice dictation | Implemented, not output-verified | Consent dialog works; `SpeechRecognizer` opened and reported “Nothing captured” on this device. |
| Live voice transport | Scaffolded, lifecycle device-verified | PCM16 WebSocket + FGS notification and STOP verified against the mock relay; audio is discarded upstream, no device audio-quality test. |
| Gemini Live bidirectional model | Not implemented | No upstream bridge, no 45+ language translation. |
| Screen context snapshot | Implemented but trigger-limited | Accessibility, redaction, bounds; own-package exclusion verified. Chat invocation cannot capture a third-party app yet. |
| Screen actions/automation | Not implemented | Documented only; requires reviewed executor. |
| Gemini Nano | Scaffolded | AICore detection; `isAvailable()` false. |
| AISeal | Scaffolded/documented | Android 17+ integration point; no code. |
| App integrations (Gmail, Calendar, Photos, YouTube, Search) | Not implemented | Listed as “not connected”; no OAuth/tokens. |
| Action proposals + confirmation | Implemented as safety gate | Executor refuses because no connector. |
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
| Unit tests | Implemented, passing | 54 JVM tests: router (8), cloud providers (19), local engine/classifier (6), relay URL policy (5), retention cutoff (3), retention load order (2), Markdown parser (7), Markdown inline (4). |
| Instrumented tests | Not implemented | Manual device pass only; emulator unusable without KVM. |
| Device feature test | Verified 2026-12-07 | Physical Android 16: onboarding, local chat/summary/quiz, relay mock + consent, consent scopes, encrypted photo attachment, persistence, activity/deletion, Live start/stop, screen exclusion; direct Gemini key entry, real cloud reply, sensitive approve/decline, provider switch/key clearing and no plaintext/key/log leakage. The 2026-12-07 pass verified the Gemini model dropdown and Markdown table/lists/inline-code/fenced-code rendering with no raw markers. No crashes. |
| Lint | Passing, 0 errors | `lintDebug` on 2026-12-07; 27 warnings remain (dependencies, Compose style). |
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
- Deletion: chats/activity/all verified; “all” also removes consent and relay
  configuration and returns to onboarding.
- Honesty: no fake Nano/Live/vision/integration claims; mock-mode cloud is
  labeled as such.
