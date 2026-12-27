# Privacy Policy Outline — Lucent

> **This is an outline, not legal advice.** It must be reviewed by qualified
> counsel and adapted to the operator, jurisdiction, and actual relay deployment
> before publication. Placeholders are marked in `[brackets]`.

## 1. Who we are

- Product: Lucent, a privacy-first Android assistant.
- Data controller / operator: `[legal entity]`, `[address]`.
- Contact: `[privacy email]`.
- Effective date / version: `[date]`, `[version]`.

## 2. Summary

- Lucent works on-device by default.
- Cloud processing is off until you turn it on.
- Before the first optional cloud request leaves the device, Lucent shows a
  one-time disclosure naming the active destination, what is sent and retention,
  and requires an explicit on-screen acknowledgement. Enabling cloud, onboarding
  and hands-free voice never acknowledge it.
- Sensitive requests ask for fresh permission before leaving the device.
- Screen content, camera frames and image attachments are not sent to cloud
  implicitly. In this version, real one-shot cloud vision is available only when
  cloud is enabled, a provider/relay is configured, the device is online and you
  explicitly approve a separate one-time **Send image once** card for that single
  image. Otherwise these requests stay local with an honest explanation.
- You can use a self-hosted relay or optionally store a provider API key encrypted
  on this device.
- We do not sell data, show ads, use an advertising ID, or train models on your
  content.
- You can delete individual Chat messages, whole conversations, chats, activity
  metadata and attachments at any time; attachments no remaining conversation
  uses are removed with their message/conversation.
- You can export one conversation as a passphrase-protected `.lucent` file
  through Android’s file picker (PBKDF2-HMAC-SHA256 + AES-256-GCM; Lucent does
  not store, log or recover the passphrase) or share it as unencrypted Markdown,
  JSON or plain text through Android’s share sheet after a clear warning. Both
  are built in memory, exclude provider reasoning and image contents (attachments
  appear as name/type/size metadata only), and add no network path. You can import
  a `.lucent` file by entering its passphrase locally; it is added as a new
  encrypted conversation with fresh identifiers, wrong-passphrase or tampered
  files import nothing, and imported messages stay out of future cloud context.

## 3. Data we process

### 3.1 On-device only

- Chat prompts and replies (if history is enabled), encrypted with Android
  Keystore.
- Encrypted image attachments you choose. On an approved vision request, one
  attachment may be decrypted and encoded in memory to an ephemeral JPEG for that
  request only; the original stays encrypted and unmodified.
- Screen snapshots: Accessibility text plus an optional in-memory screenshot,
  held only for the reply or pending vision consent, then discarded.
- Camera preview frames: no recording. An on-demand single frame is held in
  memory only for a pending vision consent and discarded on decline or leaving
  the surface.
- Microphone audio for dictation, handled by the Android speech service; Lucent
  does not record or store it.
- Spoken replies, synthesized by Android's default TTS engine on explicit request;
  Lucent does not store audio or synthesized speech.
- Clipboard copies, written only when you tap Copy; Lucent does not retain them.
- Voice conversation transcripts: memory only by default. If you enable
  **Save voice conversations** *and* chat history, completed text turns are
  written to the same encrypted Chat archive. Raw audio and synthesized speech
  are never stored by Lucent.
- Activity metadata (event type, route, coarse category, time), if history is on.
- App settings, consent scopes, relay URL and relay access token, and, if you opt
  in, an encrypted direct-provider API key. Both credentials are AES-256-GCM
  encrypted on-device with Android Keystore keys.

### 3.2 Sent to your relay or chosen provider (only with consent)

- The current prompt and selected cloud-safe conversation history. Ordinary cloud
  context excludes screen content, camera frames and attachments.
- On an approved vision request only: one ephemeral JPEG (screenshot, on-demand
  camera frame or decoded attachment) attached to that final user message, never
  added to chat history or future cloud context.
- Coarse data categories (for example `HEALTH`), used for policy enforcement.
- Client version.
- Network metadata inherent to any request (IP address, TLS termination logs at
  the relay or provider).
- In relay mode, the shared relay access token is sent as an `Authorization:
  Bearer` header to your relay only, never in a URL or log.
- In direct mode, the API key itself is sent as an authentication header to the
  selected provider only. It is not sent to the relay or any other destination.
- The reference relay validates image MIME type, base64 validity and size limits
  before forwarding images to Gemini and does not log request bodies or image
  data.

### 3.3 Not collected

- Name, email, phone number or account (there is no account).
- Advertising ID, device fingerprint for advertising, contacts, location, SMS,
  call log, broad photo library, or installed-app inventory.
- Analytics or crash-reporting SDK data.

## 4. Purposes and legal bases

| Purpose | Data | Basis (example) |
|---|---|---|
| Provide chat and local features | Prompts, replies, attachments | Performance of the service / consent |
| Optional cloud answers | Prompt, cloud-safe history | Explicit consent |
| Optional one-shot cloud vision | One screenshot / camera frame / attachment approved per request | Separate explicit per-request consent |
| Voice dictation | Microphone audio | Explicit consent |
| Speech output | Selected message text | User action |
| Hands-free voice conversation | Microphone audio (system STT), transcript text | Explicit consent |
| Safety and abuse prevention | Coarse categories, relay metadata | Legitimate interests / legal obligation |
| User controls and deletion | Settings, activity metadata | Consent / legal obligation |

`[Confirm jurisdiction-specific bases, including GDPR/UK GDPR, CCPA/CPRA, and
local requirements.]`

## 5. Consent and controls

- Per-use scopes: once, this chat, always.
- Android runtime permissions are requested lazily, with an in-app explanation.
- Cloud has a separate opt-in; sensitive categories normally require a one-time
  approval for every request. Hands-free voice can skip the per-turn prompt only
  when the user enables **Hands-free cloud sends** in Settings; the global cloud
  opt-in still applies, and the setting is disclosed next to the control. It never
  auto-approves vision.
- Before any optional cloud request in Chat, the Digital Assistant or Live, the
  first cloud request requires an explicit one-time on-screen disclosure
  acknowledgement naming the active relay host or direct provider, what is sent
  and retention. Declining sends nothing. This acknowledgement is separate from,
  and never replaces, per-request sensitive or vision consent.
- Real cloud vision (one screenshot, on-demand camera frame or image attachment)
  always requires a separate on-screen one-time **Send image once** approval naming
  the payload, destination, transport, one-time memory-only use and exclusion from
  future context. Voice “yes” and hands-free auto-approval cannot approve it. If
  cloud is off/unconfigured/offline, or screenshot capture fails or is blocked
  (`FLAG_SECURE`, timeout, Android 10), the request stays local with an honest
  explanation or note and no image is sent.
- The privacy hub shows active indicators, permission state, route receipts and
  deletion controls.
- Ending a session revokes "this chat" grants; leaving Live or the assistant
  stops the recognizer and any spoken reply.
- Withdrawing consent prevents future processing; it does not erase data already
  processed by an independent relay operator, except as described below.

## 6. Retention

- Chats and attachments: auto-delete after 3 months, 36 months, or keep until you
  delete them.
- Activity metadata: same retention setting; capped on-device.
- Screen snapshots and camera frames: memory only, held for the local reply or
  one pending vision consent, and discarded on decline or leaving the surface.
- Approved vision images: memory only for that single request; never written to
  chat history, activity, logs or files.
- Voice transcripts: memory only unless saving is enabled; audio and synthesized
  speech are never stored by Lucent.
- Spoken replies: not stored by Lucent; the system TTS engine governs any
  downloaded voice or network use.
- Clipboard copies: not retained by Lucent; Android and the receiving app control
  the clipboard.
- Conversation exports: an encrypted `.lucent` file is created only when you
  choose Export, confirm the passphrase and pick a destination in Android’s file
  picker; Lucent keeps no copy of the file, passphrase or plaintext and cannot
  recover a lost passphrase. Unencrypted Share-as-text copies are held in memory
  only for the share-sheet handoff and are controlled by Android and the app or
  person you share it with. Imported conversations are written to Lucent’s
  encrypted chat archive only after you confirm the preview as a new conversation.
  Attachment bytes and provider reasoning are not included in exports or
  restored on import.
- Relay logs: `[state actual retention]`; the reference relay is designed for zero
  prompt/image logging and short-lived operational metadata. `[Confirm with
  operator.]` An image approved for cloud vision is processed by the selected
  relay/provider under its retention terms; the app never archives it.

## 7. Sharing and subprocessors

- By default, cloud requests go to the self-hosted relay you configure. The relay
  operator may forward the request to `[Gemini API / other model provider]`.
- If you opt into a direct provider, requests go straight to that provider
  (OpenRouter, Google Gemini, OpenAI, or a custom compatible endpoint) and the
  relay is bypassed.
- Categories of recipients: hosting provider, model provider, TLS/CDN provider,
  security/abuse providers. `[List names, locations, safeguards.]`
- We do not sell or share personal information for cross-context behavioral
  advertising.
- International transfers: `[mechanism, e.g. SCCs]`.

## 8. Security

- TLS 1.2+ for relay traffic; cleartext only for loopback in debug builds.
  Debug builds opt into trusting user-installed CAs for private LAN test CAs;
  release builds trust system CAs only.
- AES-256-GCM at rest with Android Keystore keys.
- Backups and device transfer disabled.
- `FLAG_SECURE` for screenshots and recents.
- No keys are bundled in the APK. Relay model keys live on the server; the relay
  access token and optional direct-provider keys are encrypted with Android
  Keystore, never logged, and cleared when the provider is changed, the relay is
  cleared, insecure HTTP is disabled for a saved `http://` relay, or the key is
  removed.
- Encrypted conversation exports use PBKDF2-HMAC-SHA256 (210,000 iterations) with
  a random salt and AES-256-GCM with a random IV and 128-bit authentication tag
  bound to the envelope header; passphrase and plaintext buffers are cleared after
  use in memory. Passphrase strength is the user’s responsibility and Lucent
  cannot recover a lost passphrase.
- Relay: bearer-token authentication on chat/Live (unauthenticated `/health`),
  in-memory hashed-client rate limits and concurrency caps, body-size limits (6
  MB; optional images limited to four per request on user messages,
  JPEG/PNG/WebP/GIF, valid base64, bounded size), request timeouts, generic
  errors, and aggregate-only logs (no prompts, image bytes, tokens, Authorization
  headers or full client IPs). TLS 1.2+ is terminated at the operator's reverse
  proxy; the reference Caddy deployment was verified with TLS 1.2/1.3, HSTS
  and HTTP→HTTPS redirect on a private LAN test VM, including a phone Chat over
  internal TLS using the debug build's user-CA trust (public hostname
  certificates remain operator-specific, and release builds trust system CAs
  only).
- Residual risks: compromised device, malicious accessibility abuse, relay
  operator logs, upstream model-provider retention, and network metadata. An
  approved image leaves the device for the selected destination and is subject to
  that operator's retention; the app does not persist it. There is no on-device
  vision model; on-device screen context is text-only unless the user approves
  one image for cloud vision.

## 9. Your rights

Depending on your location: access, correction, deletion, restriction,
portability, objection, withdrawal of consent, and complaint to a supervisory
authority. Because Lucent has no account, most rights are exercised in-app:
delete data, clear activity, revoke permissions, turn off cloud. Contact
`[privacy email]` for relay-side requests or assistance.

## 10. Children

Lucent is not directed to children under `[13/16]`. Do not use it to process a
child's sensitive data without appropriate authorization.

## 11. International users

`[Describe data residency and transfer safeguards for relay and model provider.]`

## 12. Changes

We will post a new version with a changed effective date and, where required,
request renewed consent. Material changes to cloud or training use will be
opt-in, not silent.

## 13. Third-party trademarks

Gemini and Android are trademarks of Google LLC. Lucent is an independent
project and is not affiliated with or endorsed by Google.

## 14. Publication checklist

- [ ] Replace all placeholders.
- [ ] Identify the legal entity and contact channel.
- [ ] Verify relay logs and subprocessor list against the deployed server.
- [ ] Confirm model-provider data-use terms and retention.
- [ ] Add jurisdiction-specific rights and transfer mechanisms.
- [ ] Legal review and versioned publication.
- [ ] Link the policy in onboarding, Settings, and the store listing.
- [ ] Add a data-deletion request path for relay-side data.
