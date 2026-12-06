# Glossary

| Term | Meaning in Lucent |
|---|---|
| **Lucent** | This Android assistant project; package `com.lucent.assistant`. |
| **Alpha** | Source-complete but not production-verified; some features are seams. |
| **Cloud-safe** | `ChatMessage.cloudSafe == true`; eligible for a future cloud context window. Screen/attachment/local-only messages are not. |
| **Consent ledger** | In-memory map of capability → grant scope, backed by persisted always-grants. |
| **Scope** | Once / this chat / always; lifetime of an app-level capability grant. |
| **Capability** | Microphone, camera or notifications; each maps to an Android permission. |
| **RouteInfo** | Per-message label explaining how a reply was produced (on-device, local-only, cloud, demo, blocked). |
| **Local-only** | Data path with no network capability by construction. |
| **On-device** | Inference or processing on the phone; may be extractive or Nano. |
| **Extractive** | Summary built by selecting sentences from source text; not generative. |
| **Nano seam** | `GeminiNanoEngine` adapter interface; returns unavailable until a real SDK is pinned. |
| **AISeal** | Google's Android 17+/OEM hardware-isolated processing concept; documented integration point, not implemented. |
| **Relay** | Self-hosted Node server holding the model API key. The app knows only its HTTPS origin. |
| **Direct provider** | Optional mode that calls OpenRouter, Gemini, OpenAI or a custom compatible API over HTTPS, bypassing the relay. |
| **API key (direct)** | Provider credential stored only inside the encrypted settings envelope; sent only to the selected provider and cleared on provider switch. |
| **Cloud disclosure** | Human-readable statement of relay or provider host, categories, training/retention posture, shown before sending. |
| **Pending cloud consent** | `PendingCloudConsent`; a request paused until the user approves once or declines. |
| **Safety gate** | Confirmation requirement before an action; in this alpha the action is then refused because no connector exists. |
| **Screen snapshot** | Bounded, redacted, in-memory JSON of visible accessibility nodes. |
| **FLAG_SECURE** | Android window flag preventing screenshots and recents previews. |
| **StrongBox** | Hardware-backed Keystore; used when available, with fallback. |
| **AtomicFile** | AndroidX helper for atomic file replacement; prevents partial writes. |
| **Retention** | Auto-delete period: 3 months, 36 months, or manual. |
| **Activity metadata** | Event type, label, route, category, timestamp; never content. |
| **PCM16** | 16-bit little-endian PCM audio; Live uses 16 kHz mono, 100 ms frames. |
| **Mock upstream** | Relay returns a labeled placeholder because no model key/bridge is configured. |
| **Cloud transcript** | `buildCloudMessages()` output; only cloud-safe history plus the consented prompt. |
| **Project memory** | The twelve files in `.project-memory/` that carry durable context. |
| **Onboarding test** | A new agent can answer the five questions from six memory files. |
