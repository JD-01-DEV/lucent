# Privacy Invariants and Data Map

## Non-negotiable invariants

1. **Screen content stays on-device.** No network call may include it. Raw screen
   snapshots are in memory only.
2. **Image/attachment bytes stay on-device.** They are encrypted and never sent to
   cloud in this build.
3. **Sensitive categories never auto-escalate.** With cloud off or unconfigured,
   the request is blocked; with cloud on, a fresh per-request dialog is required.
4. **Cloud is off by default.** Two independent controls: cloud enabled + a valid
   HTTPS relay or configured direct provider. Debug loopback HTTP is the only
   exception.
5. **Only cloud-safe history is sent.** Local-only replies, screen answers,
   attachment answers, stopped/error messages are excluded.
6. **No prompt, screen text, caption, model output or attachment is logged.**
7. **Activity is metadata only.** Type, label, route, coarse category, timestamp.
8. **Keys are scoped to one destination.** Relay keys live only in server
   environment variables. An optional direct-provider key lives only inside the
   encrypted settings envelope, is sent only to that provider, is never logged or
   placed in a URL, and is cleared when the provider changes.
9. **No training pipeline.** `trainingOptIn` is reserved and always false.
10. **Deletion means deletion.** Content deletion removes encrypted chats,
    activity and attachment ciphertext and refreshes in-memory UI. “Delete all
    local data” also removes the encrypted settings file and consent grants and
    returns to onboarding.

## Data categories

| Category | Examples | Allowed path |
|---|---|---|
| Screen | visible text, controls | Local only |
| Image | camera/photo attachment | Local encrypted only |
| Messages | email/DM drafts | Sensitive: local or per-request cloud |
| Health | symptoms, medication | Sensitive: local or per-request cloud |
| Finance | bank, payment, salary | Sensitive: local or per-request cloud |
| Contacts | names, phone numbers | Sensitive: local or per-request cloud |
| Location | address, GPS | Sensitive: local or per-request cloud |
| Notes | journal, personal notes | Sensitive: local or per-request cloud |
| General | public/how-to questions | Local demo or opt-in cloud |

## Consent scopes

| Scope | Lifetime | Revocation |
|---|---|---|
| Once | consumed when protected work starts | automatic |
| This chat | until new chat/end session | manual or session end |
| Always | until revoked | Privacy Hub or Android Settings |

`canUse()` requires both an app grant and the Android permission. Revoking either
fails closed.

## Storage map

- `privacy-settings.enc` — settings, always-grants, relay origin, and an optional
  direct-provider key. The whole envelope is AES-256-GCM encrypted; no plaintext
  key is written.
- `chats.enc` — threads/messages, encrypted, only if history is enabled.
- `activity.enc` — metadata archive, encrypted, capped 500 entries.
- `attachments/<id>.enc` — per-image AES-GCM ciphertext.
- Keystore aliases — per-file AES-256 keys; StrongBox preferred, fallback allowed.
- Backups/device transfer — disabled.
- Screenshots/recents — blocked by `FLAG_SECURE`.

## Network map

- `POST https://<relay>/v1/chat` — only after policy + explicit consent.
- `WSS wss://<relay>/v1/live` — microphone session; relay mock discards audio.
- Direct mode (opt-in): `POST https://<provider>/...` to the selected
  OpenAI-compatible, Anthropic or Gemini endpoint, with the same consent rules.
- No other network destinations. No analytics, ads, crash reporting, fonts or
  remote config. Screen content, images and attachments never use any of these.
- Markdown rendering is local: image syntax is shown as alt text and never
  fetched, and only HTTPS links are clickable.

## User controls

- Privacy Hub: active indicators, permission scopes, revoke, screen access,
  history toggle, training status (locked off), auto-delete, clear activity,
  delete chats, delete all, cloud toggle/disclosure.
- Settings: relay origin or direct provider, encrypted key entry/clear, curated
  model dropdown (manual model/base URL for custom endpoints), end session,
  build/status disclosure.
- Onboarding: local/cloud explanation and initial defaults.

## Known privacy gaps

- Relay operator logs and upstream model-provider retention are outside app
  control; disclosure says so. In direct mode the selected provider's terms and
  retention apply, and the provider sees the device's network address.
- Device compromise or a malicious enabled accessibility service is outside the
  threat model.
- Screen capture trigger currently runs from Lucent's foreground UI, so the
  intended third-party screen is not captured; fix the trigger without introducing
  background capture.
- No independent security audit, penetration test, or legal review.
- Privacy policy is an outline with placeholders, not publishable legal text.

## Contributor checklist

- [ ] Does this change add a new network destination? If yes, stop and review.
- [ ] Does it include screen/image data in cloud context? If yes, reject.
- [ ] Does it log prompt/output/screen/audio? If yes, reject.
- [ ] Does Markdown or rich text introduce a remote fetch? Reject; render locally
      and keep image syntax as text.
- [ ] Does it store a secret or personal identifier? Reject, except the reviewed
      encrypted direct-provider key path; never log or URL-encode the key.
- [ ] Does it update the consent UI and memory? If not, incomplete.
