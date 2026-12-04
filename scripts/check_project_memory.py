#!/usr/bin/env python3
"""Validate Lucent's project memory.

Checks:
  * exactly the twelve required files exist;
  * each file is non-trivial;
  * six key files contain the sections needed for onboarding;
  * memory.json parses and has the expected top-level keys;
  * append-only files have ordered ISO dates;
  * no obvious credentials or private keys are present.

Exit code 0 means the structural checks pass. It does not prove the claims are
true and it does not replace reading the files.
"""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MEMORY = ROOT / ".project-memory"

EXPECTED = [
    "README.md",
    "PROJECT_STATE.md",
    "ARCHITECTURE.md",
    "DECISIONS.md",
    "FEATURES.md",
    "PRIVACY.md",
    "TASKS.md",
    "ENVIRONMENT.md",
    "GLOSSARY.md",
    "CHANGELOG.md",
    "HANDOFF.md",
    "memory.json",
]

SIX_KEY_FILES = [
    "PROJECT_STATE.md",
    "ARCHITECTURE.md",
    "PRIVACY.md",
    "FEATURES.md",
    "TASKS.md",
    "ENVIRONMENT.md",
]

REQUIRED_MARKERS = {
    "README.md": ["Read order", "Rules", "Six-file onboarding test"],
    "PROJECT_STATE.md": ["Build and test verification", "Implemented", "Next move"],
    "ARCHITECTURE.md": ["Component boundaries", "Key invariants", "State and threading"],
    "PRIVACY.md": ["Non-negotiable invariants", "Network map", "Known privacy gaps"],
    "FEATURES.md": ["Status vocabulary", "Implemented", "Alpha acceptance snapshot"],
    "TASKS.md": ["P0", "P1", "Definition of done"],
    "ENVIRONMENT.md": ["assembleDebug", "testDebugUnitTest", "lintDebug"],
}

ONBOARDING_TERMS = ["privacy", "screen", "cloud", "consent", "assembleDebug", "testDebugUnitTest"]

SECRET_PATTERNS = [
    ("Google API key", re.compile(r"AIza[0-9A-Za-z_\-]{35}")),
    ("Private key", re.compile(r"BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY")),
    ("GitHub token", re.compile(r"\bghp_[A-Za-z0-9]{20,}")),
    ("OpenAI-style key", re.compile(r"\bsk-[A-Za-z0-9]{20,}")),
    (
        "assigned secret",
        re.compile(
            r"(?i)\b(api[_-]?key|secret|password|token)\s*[:=]\s*[\"']?"
            r"(?!replace|your|example|placeholder|redacted|\$|\[|<|\.\.\.)"
            r"[A-Za-z0-9_\-]{16,}"
        ),
    ),
]

errors: list[str] = []
warnings: list[str] = []


def read(name: str) -> str:
    return (MEMORY / name).read_text(encoding="utf-8")


present = sorted(p.name for p in MEMORY.iterdir() if p.is_file())
missing = [name for name in EXPECTED if name not in present]
extra = [name for name in present if name not in EXPECTED]
if missing:
    errors.append(f"missing memory files: {', '.join(missing)}")
if extra:
    errors.append(f"unexpected files in .project-memory: {', '.join(extra)}")

texts: dict[str, str] = {}
for name in EXPECTED:
    path = MEMORY / name
    if not path.is_file():
        continue
    text = read(name)
    texts[name] = text
    if len(text.strip()) < 180:
        errors.append(f"{name} is too short to be useful ({len(text.strip())} chars)")

for name, markers in REQUIRED_MARKERS.items():
    text = texts.get(name, "")
    for marker in markers:
        if marker.lower() not in text.lower():
            errors.append(f"{name} is missing required marker: {marker!r}")

six_text = "\n".join(texts.get(name, "") for name in SIX_KEY_FILES).lower()
for term in ONBOARDING_TERMS:
    if term.lower() not in six_text:
        errors.append(f"six key files do not cover onboarding term: {term!r}")

# memory.json shape
try:
    data = json.loads(texts.get("memory.json", "{}"))
    required_keys = {
        "schemaVersion",
        "project",
        "currentFocus",
        "verification",
        "implemented",
        "scaffoldedOrMissing",
        "privacyInvariants",
        "defaults",
        "nextTasks",
        "keyFiles",
    }
    missing_keys = sorted(required_keys - set(data))
    if missing_keys:
        errors.append(f"memory.json missing keys: {', '.join(missing_keys)}")
    if data.get("project", {}).get("name") != "Lucent":
        errors.append("memory.json project.name must be 'Lucent'")
    if not isinstance(data.get("privacyInvariants"), list) or not data["privacyInvariants"]:
        errors.append("memory.json privacyInvariants must be a non-empty list")
    if data.get("verification", {}).get("buildVerified") not in (True, False):
        errors.append("memory.json verification.buildVerified must be boolean")
except json.JSONDecodeError as exc:
    errors.append(f"memory.json is not valid JSON: {exc}")

# Append-only files should have ascending ISO dates.
for name in ("DECISIONS.md", "CHANGELOG.md"):
    dates = re.findall(r"\b20\d{2}-\d{2}-\d{2}\b", texts.get(name, ""))
    if not dates:
        warnings.append(f"{name} has no dated entries")
    elif dates != sorted(dates):
        errors.append(f"{name} has dates out of order; append new entries at the bottom")

# Credential scan across the memory directory only.
for name, text in texts.items():
    for label, pattern in SECRET_PATTERNS:
        if pattern.search(text):
            errors.append(f"{name} appears to contain a {label}")

print(f"Checked {len(texts)}/{len(EXPECTED)} memory files in {MEMORY}")
if warnings:
    for warning in warnings:
        print(f"WARN: {warning}")
if errors:
    for error in errors:
        print(f"FAIL: {error}")
    sys.exit(1)

print("PASS: structure, onboarding markers, memory.json, dates and credential scan")
print("Reminder: this validator proves structure, not the truth of the claims.")
