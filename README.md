# Lucent

A privacy-first Android assistant built in Kotlin and Jetpack Compose. Lucent
keeps sensitive work on-device, exposes every data path, and makes cloud use an
explicit, revocable exception.

> **Developed by AI:** Lucent is built by an AI coding agent (OpenCode) under
> human direction and review. Human maintainers remain responsible for releases,
> security reviews and privacy decisions.

> **Alpha status:** the debug APK builds, 22 JVM tests pass, and a broad feature
> pass has run on a physical Android 16 device as of 2026-12-05. Feature parity
> with Gemini is not claimed. Real model output, Live upstream, Gemini Nano,
> cloud vision, AISeal and app integrations are scaffolded or documented only.
> See `.project-memory/PROJECT_STATE.md` before relying on anything.

## What works

- Encrypted text chat with rich local replies (summary, quiz, screen cards).
- On-device extractive summarizer and quiz generator (no network).
- Cloud answers through a self-hosted relay, off by default, with per-request
  consent for sensitive categories. The reference relay is mock-only until a
  server-side API key is configured.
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
  src/test/java/     JVM unit tests for routing and local engine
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

Never put a model API key in the Android app, this repository, or project memory.
The reference relay intentionally has no authentication or TLS termination; add
both before exposing it.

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
