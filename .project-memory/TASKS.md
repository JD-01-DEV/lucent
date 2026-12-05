# Tasks

Priorities: **P0** blocks a trustworthy alpha; **P1** important next; **P2**
future. Keep this list ordered. Mark done with a date.

## P0 — correctness and verification

- [x] (2026-12-04) Complete first `assembleDebug`; manifest merge and Kotlin
      compile errors fixed. APK builds.
- [x] (2026-12-04) Run `testDebugUnitTest`; 17 tests pass. Fixed relay policy to
      use `java.net.URI` so it is testable off-device.
- [x] (2026-12-04) Run `lintDebug`; 0 errors. Fixed Compose `produceState` lint
      error and the API 29 foreground-service type.
- [x] (2026-12-04) Generate and commit the Gradle 8.10.2 wrapper.
- [x] (2026-12-04) Initialize git and create the initial commit.
- [ ] Make screen context invocation usable while a third-party app is foreground
      (accessibility shortcut, notification action, or reviewed overlay) without
      background capture.
- [ ] Verify consent once/session/always flows on the physical device, including
      revoke-in-Android-Settings fail-closed behavior.
- [ ] Verify deletion removes chat files, activity and attachment ciphertext, and
      that the UI clears immediately on the physical device.
- [ ] Test Live foreground service on Android 13+/16, including notification
      permission denial, audio framing and STOP.
- [x] (2026-12-05) Run the Node relay (26.14.0) and verify health, mock chat,
      invalid-request 400, live framing and absence of prompt-body logging.
      Size-limit behavior is covered by code review, not an explicit test.
- [x] (2026-12-05) Install and launch the debug APK on a physical Android 16
      device; complete onboarding and verify a local chat reply, Privacy Hub and
      Settings navigation with no crash.
- [x] (2026-12-05) Fix the startup crash in retention
      (`Instant.minus(..., MONTHS)`) with a UTC calendar-month helper and 3
      regression tests; 20 unit tests pass.

## P1 — alpha hardening

- [ ] Add instrumented tests for consent ledger, encryption round-trip, retention,
      deletion, and ViewModel cloud-consent flows on the physical device.
- [ ] Add relay authentication (signed install token or attestation), rate
      limiting, HSTS/TLS deployment example, and health/readiness monitoring.
- [ ] Add an explicit cloud disclosure screen before the first optional request,
      with relay host and retention statement.
- [ ] Add per-message "delete this message"/"delete this conversation" actions.
- [ ] Verify accessibility service is not used for automation and document the
      review.
- [ ] Replace the privacy-policy outline placeholders and obtain legal review.
- [ ] Add screenshot-free secure-window behavior verification (FLAG_SECURE).
- [ ] Handle configuration changes for the Live UI and active session state.
- [x] (2026-12-04) Add notification permission handling to the Live start flow
      (request at first use, continue with OS-only FGS indicator if denied).
- [x] (2026-12-05) Exercise cloud relay mock mode and document that the Android
      client-to-relay path is still unexercised.

## P1 — product gaps

- [ ] Decide and document cloud-vision design; keep images local until reviewed.
- [ ] Pin a Gemini Nano/ML Kit GenAI preview SDK, implement generation, add
      device-support matrix and failure tests.
- [ ] Implement a reviewed Live upstream bridge with explicit disclosure, language
      metadata, and audio-retention guarantees.
- [ ] Implement OAuth-brokered integrations one at a time (Calendar read first),
      with per-scope consent and an audit trail.
- [ ] Design screen actions behind AISeal + confirmation + dry-run preview; do not
      ship click injection without review.
- [ ] Add 45+ language metadata and localization for the UI.

## P2 — scale and operations

- [ ] Consider Room/SQLCipher if archives outgrow JSON.
- [ ] Add encrypted export/portability with user-held passphrase.
- [ ] Add a formal threat model review and third-party security assessment.
- [ ] Add CI (build, tests, lint, secret scanning, memory validator).
- [ ] Add Play Store data-safety draft and privacy-policy publication.
- [ ] Add accessibility and internationalization audits.

## Definition of done for a task

- Code matches existing style and privacy invariants.
- Tests or a documented manual check exist.
- `PROJECT_STATE.md`, `FEATURES.md` and `CHANGELOG.md` are updated honestly.
- No secrets, PII, prompts or screen content enter the repository or memory.
