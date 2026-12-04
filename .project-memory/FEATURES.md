# Features

Status vocabulary: **implemented** (source-complete and intended to work),
**scaffolded** (seam/UI exists but no real backend), **blocked** (external
dependency or environment), **not implemented**.

| Feature | Status | Evidence / limits |
|---|---|---|
| Debug build | Verified 2026-12-04 | Wrapper + `assembleDebug` pass; APK ~58 MB; no device run. |
| Text chat with rich replies | Implemented | `ChatScreen`, `ChatViewModel`, rich summary/quiz/screen blocks. |
| Encrypted chat history | Implemented | AES-GCM store, history toggle, 40 threads / 200 messages caps. |
| Local extractive summary | Implemented | `ExtractiveOnDeviceEngine.summarize`; labeled non-generative. |
| Local quiz generation | Implemented | Fill-in-the-blank questions; interactive answer UI. |
| Cloud chat via relay | Implemented, relay unexecuted | Opt-in, HTTPS validation, no retries, route badge. |
| Per-request cloud consent | Implemented | Sensitive categories ask every time; decline sends nothing. |
| On-device defaults / sensitive blocking | Implemented | Router tests for screen, image, health, finance, messages. |
| Encrypted image attachment | Implemented | Photo picker/camera, AES-GCM file, preview, no cloud bytes. |
| Image understanding | Not implemented | No on-device vision, no cloud image path. |
| Voice dictation | Implemented | Android `SpeechRecognizer`, prefers on-device on API 31+. |
| Live voice transport | Scaffolded, unexecuted | PCM16 WebSocket + FGS notification; relay discards audio; not run here. |
| Gemini Live bidirectional model | Not implemented | No upstream bridge, no 45+ language translation. |
| Screen context snapshot | Implemented but trigger-limited | Accessibility, redaction, bounds; chat invocation reads Lucent's own UI. |
| Screen actions/automation | Not implemented | Documented only; requires reviewed executor. |
| Gemini Nano | Scaffolded | AICore detection; `isAvailable()` false. |
| AISeal | Scaffolded/documented | Android 17+ integration point; no code. |
| App integrations (Gmail, Calendar, Photos, YouTube, Search) | Not implemented | Listed as "not connected"; no OAuth/tokens. |
| Action proposals + confirmation | Implemented as safety gate | Executor refuses because no connector. |
| Privacy Hub | Implemented | Permission scopes, revocation, activity, retention, deletion, cloud disclosure. |
| Activity dashboard | Implemented | Metadata only; capped at 500; respects history toggle. |
| Auto-delete 3/36/manual | Implemented | Daily worker + immediate purge on setting change. |
| Delete chats/activity/all | Implemented | Encrypted files + attachments; in-memory refresh. |
| Onboarding | Implemented | Four pages, separate history/cloud defaults, consent explanation. |
| Persistent mic/camera/screen indicators | Implemented partially | Live FGS notification + app dots; camera uses OS indicator; screen dot only in app. |
| No trackers / ad ID | Implemented | No analytics dependencies; no ad ID permission. |
| Relay reference server | Implemented source, unexecuted | Node, health/chat/live, no body logging, limits; no auth/TLS. |
| Relay production hardening | Not implemented | Auth, rate limiting, TLS termination, monitoring needed. |
| Unit tests | Implemented, passing | 17 JVM tests: router, local engine, relay URL policy. |
| Instrumented tests | Not implemented | Needs emulator/device. |
| Lint | Passing, 0 errors | `lintDebug`; warnings remain (dependencies, Compose style). |
| CI/CD | Not implemented | No pipeline. |
| Version control | Initialized + initial commit | Git repository with the alpha source and memory. |

## Alpha acceptance snapshot

- Route transparency: every assistant message has a `RouteInfo`.
- Local-only guarantees: tests assert screen/attachment never route to cloud.
- Consent: app-level scopes + Android permission; screen has separate enablement.
- Retention: 3, 36, or manual; deletion cascades to attachments.
- Cloud: off by default; keys server-side; screen/images excluded.
- Honesty: no fake Nano/Live/vision/integration claims.
