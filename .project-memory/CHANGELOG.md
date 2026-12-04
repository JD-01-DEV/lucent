# Changelog (append-only)

Newest entries at the bottom. Do not rewrite history. Dates are ISO-8601.

## 2026-12-01 — Project inception

- Established Lucent, package `com.lucent.assistant`, single-module Kotlin/Compose
  Android alpha.
- Added Gradle scaffold, version catalog, manifest, resources, accessibility
  config, backup rules, icons and theme.
- Added domain models, AES-256-GCM encrypted stores, chat/settings/activity
  repositories, attachment manager, retention worker and manual `AppContainer`.
- Added consent ledger/manager, relay URL policy, sensitivity classifier,
  extractive local engine, Gemini Nano seam, inference router, cloud gateway,
  orchestrator, action proposals and screen context service.
- Added Live foreground service and in-memory session bus.
- Added unit tests for routing and the local engine (execution pending toolchain).
- Environment lacked JDK, Android SDK, Gradle and git, so no build was verified.

## 2026-12-04 — UI completion, relay, docs, memory

- Added the chat UI, onboarding, Live screen, Privacy Hub, Settings and four-tab
  shell; fixed a `ChatViewModel` syntax error and duplicate activity logging.
- Added in-process data-deletion refresh for the chat ViewModel.
- Added the Node relay reference: `/health`, `/v1/chat` with optional Gemini
  upstream, `/v1/live` mock, no prompt-body logging, size limits and generic
  errors. Documented that it lacks auth/TLS/rate limiting.
- Added technical specification (Mermaid architecture/data flows, permissions,
  protocol, threat notes, acceptance criteria) and privacy-policy outline.
- Added root README and all twelve project-memory files plus validator.
- Provisioned a temporary JDK 17, Gradle 8.10.2 and Android SDK 35 outside the
  repository; began the first build verification. Build result to be recorded in
  the next entry rather than claimed here.

## 2026-12-04 — First verified build, tests and lint

- Generated and committed the Gradle 8.10.2 wrapper (`gradlew`,
  `gradle-wrapper.jar`, `gradle-wrapper.properties`).
- `./gradlew assembleDebug` **passed**; debug APK ~58 MB.
- `./gradlew testDebugUnitTest` **passed**: 17 tests (8 router, 4 local engine,
  5 relay URL policy).
- `./gradlew lintDebug` **passed** with 0 errors.
- Fixed the debug/main manifest `usesCleartextTraffic` merge with `tools:replace`.
- Fixed Kotlin compilation: `AccessibilityServiceInfo` import and `Sequence`
  `takeLast` usage in cloud-history construction.
- Changed relay URL validation from `android.net.Uri` to `java.net.URI` so the
  privacy policy is testable off-device; added `RelayUrlPolicyTest`.
- Replaced a lint-rejected `produceState` attachment loader with
  `remember` + `LaunchedEffect`.
- Fixed the API 29 Live foreground-service path: microphone types are only passed
  on API 30+, avoiding an unsupported type constant on Android 10.
- Added notification-permission handling to the Live start flow.
- Initialized git on `main` and created the initial alpha commit.
- The Node relay was still not executed: Node/npm are unavailable in this
  environment. Device/emulator behavior remains unverified.
