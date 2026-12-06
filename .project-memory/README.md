# Lucent — Project Memory

This directory is the durable context for any agent or contributor picking up
Lucent. It is intentionally concise and free of secrets, credentials, personal
data, raw conversations and screenshots.

## Required files (exactly these twelve)

| File | Purpose | Update style |
|---|---|---|
| `README.md` | How to use this memory | Living |
| `PROJECT_STATE.md` | Current verified state, next move | Living |
| `ARCHITECTURE.md` | Components, boundaries, data flow | Living |
| `DECISIONS.md` | Durable decisions and rationale | **Append-only** |
| `FEATURES.md` | Honest feature matrix | Living |
| `PRIVACY.md` | Privacy invariants and data map | Living |
| `TASKS.md` | Prioritized backlog | Living |
| `ENVIRONMENT.md` | Toolchain and commands | Living |
| `GLOSSARY.md` | Shared vocabulary | Living |
| `CHANGELOG.md` | Dated change history | **Append-only** |
| `HANDOFF.md` | First-hour guidance and risks | Living |
| `memory.json` | Machine-readable summary | Living |

## Read order for a new agent

1. `PROJECT_STATE.md` — what exists now and what is blocked.
2. `ARCHITECTURE.md` — where code lives and which invariants cross modules.
3. `PRIVACY.md` — non-negotiable data rules.
4. `FEATURES.md` — what is real vs. scaffolded.
5. `TASKS.md` — what to do next.
6. `ENVIRONMENT.md` — how to build and test.

After these six, an agent should be able to answer:

- What is Lucent, and what is the alpha's scope?
- What is implemented, scaffolded, and blocked?
- What is the next engineering task?
- Which data paths are local-only and which require explicit consent?
- How do I build, test, and run the relay?

If any answer is missing or stale, fix this memory before continuing.

## Rules

- Never store API keys, tokens, signing material, `.env` contents, personal data,
  raw prompts, screen captures or URLs containing credentials. Direct-provider
  keys belong only in the app's encrypted settings, never in this memory.
- Record facts, not aspirations. Use `implemented`, `scaffolded`, `blocked`, or
  `not implemented` deliberately.
- `DECISIONS.md` and `CHANGELOG.md` are append-only. Add entries; do not rewrite
  history.
- Update `PROJECT_STATE.md` and `CHANGELOG.md` after meaningful work.
- Keep the memory version-controlled with the code. See `ENVIRONMENT.md`.
- Validate structure/content with:

```bash
python3 scripts/check_project_memory.py
```

## What not to put here

- Raw conversations or model output.
- Screenshot contents or accessibility snapshots.
- Credentials or relay secrets.
- User-specific identifiers.
- Unverified claims of successful builds or feature parity.

## Six-file onboarding test

A fresh agent should be given only the six files above and asked the five
questions. Passing means it can name: privacy-first Android assistant; chat,
local screen context, summaries/quizzes, relay/direct cloud path, consent
controls, and the honest gaps; the next task; the local-only/consent rules; and
the build/test commands. The validator checks the presence of the key sections that support
these answers.
