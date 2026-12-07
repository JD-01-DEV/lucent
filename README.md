# Lucent

A privacy-first Android assistant built in Kotlin and Jetpack Compose. Lucent
keeps sensitive work on-device, exposes every data path, and makes cloud use an
explicit, revocable exception.

> **Developed by AI:** Lucent is built by an AI coding agent (OpenCode) under
> human direction and review. Human maintainers remain responsible for releases,
> security reviews and privacy decisions.

> **Alpha status:** the debug APK builds, 54 JVM tests pass, and a broad feature
> pass has run on a physical Android 16 device as of 2026-12-07, including real
> Gemini output through an optional direct API key, Markdown-rendered replies and
> the curated model picker. Feature parity with Gemini is not claimed. The
> reference relay is still mock-only until a server key is set; Live upstream,
> Gemini Nano, cloud vision, AISeal and app integrations are scaffolded or
> documented only. See `.project-memory/PROJECT_STATE.md` before relying on
> anything.

## What works

- Encrypted text chat with rich local replies (summary, quiz, screen cards).
- Assistant replies render Markdown: headings, lists, tables, fenced code,
  blockquotes, bold/italic/strikethrough, inline code and HTTPS links. Remote
  images are never fetched; image syntax appears as alt text.
- On-device extractive summarizer and quiz generator (no network).
- Cloud answers through a self-hosted relay or an optional direct provider
  (OpenRouter, Google Gemini, OpenAI, Anthropic, custom OpenAI-compatible and
  custom Claude-compatible endpoints), off by default, with per-request consent
  for sensitive categories. Built-in providers offer a curated model list;
  custom endpoints keep manual model entry. Direct Gemini output, the model
  picker and Markdown rendering are device-verified; the reference relay is
  mock-only until a server-side API key is configured.
- Local-only screen context through an AccessibilityService, bounded and redacted.
  Capturing a third-party app on demand is still a known gap.
- Encrypted image attachments (stored, not yet understood).
- Live voice transport to a relay mock, with a foreground microphone indicator.
- Privacy Hub: per-use scopes, permission revocation, activity receipts, retention
  (3/36 months / manual), chat/activity/all-data deletion, cloud disclosure.
- Onboarding with local-first explanation and separate history/cloud controls.
- No analytics, no ad ID, no training pipeline.

## Layout

```text
app/                 Android application
  src/main/java/     Kotlin source
  src/test/java/     JVM unit tests for routing, providers, retention and Markdown
docs/                Technical spec and privacy-policy outline
relay/               Self-hosted Node relay reference
scripts/             Project-memory validation
.project-memory/     Persistent project context for future agents
```

## Build

Requirements: JDK 17 and Android SDK 35. The checked-in Gradle wrapper downloads
Gradle 8.10.2.

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. This
environment's exact verification results are recorded in
`.project-memory/PROJECT_STATE.md` and `.project-memory/ENVIRONMENT.md`.

## Relay

```bash
cd relay
npm install
cp .env.example .env    # set GEMINI_API_KEY server-side only
npm run start:env
```

Never commit a model API key to this repository or project memory. The relay keeps
its key in the server environment. The app can optionally store a direct-provider
key encrypted with Android Keystore; that key is sent only to the selected
provider, is never placed in a URL or log, and is cleared when you switch
providers or tap “Clear key”. The reference relay intentionally has no
authentication or TLS termination; add both before exposing it.

The relay remains the default cloud destination. Direct providers are opt-in per
device and are not used for screen content, images or attachments.

## Direct providers

Settings → Cloud AI can bypass the relay with a key stored on the device:

| Provider | Default model |
|---|---|
| OpenRouter | `openrouter/free` |
| Google Gemini | `gemini-3.5-flash-lite` |
| OpenAI | `gpt-6-luna` |
| Anthropic Claude | `claude-haiku-5-5` |
| Custom OpenAI-compatible | user-supplied base URL and model |
| Custom Claude-compatible | user-supplied base URL and model |

Built-in providers show a curated dropdown of current models with a short note;
an unknown model saved by an earlier build stays selectable as “Saved current
model”, so upgrades never silently change it. Custom endpoints keep manual model
entry because their catalog is provider-defined.

The key is encrypted in `privacy-settings.enc` with AES-256-GCM and an Android
Keystore key. It is never logged, never placed in a URL, and is cleared when the
provider is switched. Cloud assistance stays off until enabled in Privacy Hub;
sensitive prompts still require a fresh approval every time. Screen content,
images and attachments never take this path.

## Privacy rules for contributors

- Do not log prompts, screen text, captions, model output or attachments.
- Do not add analytics, crash reporting or an ad ID.
- Do not add a cloud path for screen data or images without a design review and a
  new consent disclosure.
- Do not commit secrets, credentials, keystores, `.env`, local paths or personal
  data.
- Keep `.project-memory/` current; append-only files are `DECISIONS.md` and
  `CHANGELOG.md`.

## License

Lucent is completely open source under the
[Apache License 2.0](LICENSE). See [NOTICE](NOTICE) for copyright and authorship
attribution.

Copyright 2026 JD-01-DEV and Lucent contributors.
