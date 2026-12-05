# Architecture

## Shape

Single `:app` Android module, Kotlin 2.0.21, Jetpack Compose Material 3,
minSdk 29 / target 35. Manual dependency injection via `AppContainer` in
`LucentApp.kt`. No DI framework, no multi-module split, no web client.

```text
UI (Compose)
  ├── ChatScreen + ChatViewModel
  ├── LiveScreen (LiveSessionBus/Service)
  ├── PrivacyHubScreen
  ├── SettingsScreen
  └── OnboardingScreen
        │
        ▼
AssistantOrchestrator ── InferenceRouter (pure policy)
  ├── ExtractiveOnDeviceEngine (local summaries/quizzes)
  ├── GeminiNanoEngine (seam, unavailable)
  ├── ScreenContextProvider ← ScreenContextService (Accessibility)
  └── RelayCloudGateway → self-hosted relay → optional Gemini API
        │
        ▼
Encrypted stores (settings, chats, activity, attachments)
```

## Component boundaries

- **UI** never decides routing. It displays `RouteInfo` and collects consent.
- **ChatViewModel** owns thread state, persistence and consent-dialog state.
- **AssistantOrchestrator** is the only class that calls engines. It enforces
  screen/attachment local-only paths, action proposals and cloud consent.
- **InferenceRouter** is pure and unit-tested. It receives settings, on-device
  availability and network state; it returns Local / Cloud / CloudConsentRequired
  / Blocked. It never performs I/O.
- **ConsentManager** intersects the app ledger with Android runtime permissions.
- **Repositories/stores** encrypt at rest and expose StateFlows.
- **Services** own OS integration: Accessibility snapshots and Live foreground
  audio. They publish only in-memory state.

## Key invariants

1. Screen content and attachments never have a cloud path in this build.
2. Sensitive categories never auto-escalate to cloud. If cloud is disabled or
   unconfigured, they are blocked, not silently downgraded.
3. Cloud is off by default and requires a valid HTTPS relay (loopback HTTP only in
   debug builds).
4. Only `cloudSafe` history is sent; local-only replies and screen data are
   structurally excluded.
5. Prompts, screen text, captions, model output and attachments are never logged.
6. Activity records metadata only.
7. No secret is stored on the device; the relay holds the model key.
8. Retention and content deletion apply to encrypted files and attachment
   ciphertext; an all-data wipe also removes encrypted settings and consent.

## State and threading

- Repositories use `StateFlow`; UI uses `collectAsStateWithLifecycle`.
- `AppContainer.appScope` is `SupervisorJob + Dispatchers.IO` for settings load
  and retention.
- Store reads/writes use a per-store `Mutex` and `Dispatchers.IO`.
- `ChatViewModel` launches generation in `viewModelScope`; STOP cancels the job and
  appends a local "stopped" message.
- `LiveSessionService` runs its own `SupervisorJob + Dispatchers.IO`, streams
  100 ms PCM16 frames, and keeps transcripts only in `LiveSessionBus` memory.
- The Activity-scoped `ChatViewModel` survives tab switches.

## Storage

- `EncryptedJsonStore`: `"LCNT" | version | IV length | IV | AES-GCM ciphertext`,
  key alias per file, StrongBox when available, AtomicFile replace.
- `EncryptedAttachmentStore`: one encrypted file per attachment, ID validated.
- Files live in app-private `filesDir`; backup/device transfer disabled.
- `DataLifecycleManager` loads archives before retention, coordinates
  chats/activity/attachment deletion, and performs the settings+consent wipe for
  “Delete all local data”.

## Relay

Node 20+ HTTP + WebSocket server in `relay/`. `/v1/chat` forwards a bounded
conversation to Gemini only when `GEMINI_API_KEY` is server-side; otherwise it
returns a labeled mock. `/v1/live` accepts the handshake and discards audio. No
request-body logging. TLS/auth/rate limiting are deployment responsibilities and
are not included.

## Known architectural gap

Screen capture is invoked from the chat, which puts Lucent in the foreground; the
service excludes Lucent's own package, so the useful target screen is not active.
The snapshot engine is correct, but the trigger needs an accessibility shortcut,
notification action, or overlay that captures while another app is foreground.
