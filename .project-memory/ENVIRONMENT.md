# Environment

Last updated: 2026-12-04

## Workspace

- Root: `$PROJECT_ROOT` (the checked-out repository; local absolute paths are
  deliberately not recorded here).
- Repository: git initialized 2026-12-04 on branch `main`; the initial alpha
  commit contains the source, docs and memory. Local absolute paths are
  deliberately not recorded.
- OS: Linux, x86_64.
- Disk: ~25 GB root filesystem, roughly 4–5 GB free after SDK install.
- RAM: ~3.8 GB. Keep Gradle at `-Xmx1536m` and avoid parallel heavy builds.
- Network: available (HTTPS downloads worked).

## Tooling present at authoring time

- Python 3.14 (`python3`).
- `wget`, `unzip`, `apt-get` (no sudo).
- **Not present:** JDK, Android SDK, Gradle wrapper distribution cache, Node.js,
  npm, or system git. Git was provisioned as a portable binary outside the repo.
- The relay was **not executed** because Node/npm were unavailable.

## Toolchain used for verification

A temporary toolchain was installed outside the repository at
`$HOME/.local/share/lucent-toolchain/`:

```text
$HOME/.local/share/lucent-toolchain/
├── jdk/                 Temurin JDK 17
├── gradle-8.10.2/       Gradle distribution used to generate the wrapper
├── git/                 portable git (not on the default PATH)
└── sdk/                 Android SDK
    ├── cmdline-tools/latest/
    ├── platform-tools/
    ├── platforms/android-35/
    └── build-tools/35.0.0/ and 34.0.0/
```

Environment used:

```bash
export JAVA_HOME="$HOME/.local/share/lucent-toolchain/jdk"
export ANDROID_HOME="$HOME/.local/share/lucent-toolchain/sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
# Portable git only when needed:
export PATH="$HOME/.local/share/lucent-toolchain/git/usr/bin:$PATH"
export GIT_EXEC_PATH="$HOME/.local/share/lucent-toolchain/git/usr/lib/git-core"
```

## Build and test

From the repository root (the wrapper is checked in and downloads Gradle 8.10.2):

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug
```

Useful flags in this low-RAM environment:

```bash
./gradlew --no-daemon -Dorg.gradle.jvmargs=-Xmx1536m assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk` (about 58 MB in debug).

## Relay

Node 20+ is required. It was not available here, so the relay is unexecuted.

```bash
cd relay
npm install
cp .env.example .env    # fill server-side key locally; never commit
npm run start:env
# or: GEMINI_API_KEY=... GEMINI_MODEL=gemini-2.5-flash npm start
```

Health: `http://localhost:8787/health`. Android emulator host: `10.0.2.2`.
Cleartext HTTP is accepted only in debug builds for loopback/emulator hosts.

## Verification results

- `assembleDebug`: **passed** on 2026-12-04 (Gradle 8.10.2, JDK 17, SDK 35).
- `testDebugUnitTest`: **passed**, 17 tests: 8 router, 4 local-engine,
  5 relay-URL-policy.
- `lintDebug`: **passed**, 0 errors (remaining warnings are dependency updates,
  a Compose modifier-order style warning, and a frequently-changing-state
  performance warning).
- Device/emulator UI and permission flows: **not verified** (no device).
- Relay runtime: **not verified** (Node absent).

## Constraints and gotchas

- The temporary toolchain path is machine-specific and must not be hard-coded
  into the app or committed as a build requirement.
- Do not commit `local.properties`, `.gradle/`, `build/`, `.env`, keystores or
  generated APKs.
- Android SDK licenses were accepted only for the temporary SDK.
- If the wrapper distribution has not been cached, the first `./gradlew` run
  downloads Gradle 8.10.2.
