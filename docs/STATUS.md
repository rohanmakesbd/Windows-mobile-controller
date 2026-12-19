# Project status (honest)

Legend: **Verified** means the stated tests/build were actually run. **Prototype** means implementation exists but verification/production readiness is incomplete. **Planned/Blocked** means not implemented or dependent on unavailable hardware/signing.

| Area | State | Notes |
|---|---|---|
| `ug-core` model, validation, migration, key-capture wizard | Previously Verified | Existing baseline status documented 8 tests; not rerun in this environment. |
| `ug-protocol` messages, pairing URI, SeqGuard, version check | Previously Verified | Existing baseline status documented 5 tests; not rerun in this environment. |
| `ug-input-keyboard` engine | Previously Verified | Existing baseline status documented 14 mock tests; not rerun in this environment. |
| `ug-input-keyboard::win` SendInput | Unverified | Must compile and be exercised on Windows 11. |
| `ug-profile-store` SQLite persistence, layouts, versioned JSON import/export, duplicate/reset, backup, built-in loading | Prototype | Implemented in this branch; requires Cargo build/test. SQLite schema version currently 1. |
| Built-in profiles | Prototype | Six general templates; their bindings are suggestions, not verified game mappings. JSON deserialization and core validation test added, not executed here. |
| `ug-windows-agent` TLS/pairing/session/discovery/detection/scanner | Not started | Existing crate is still empty. |
| `ug-input-gamepad` | Blocked | No maintained, safely shippable signed driver selected; ViGEm is not used. |
| OCR assist | Planned | No OCR implementation or fake UI. |
| Android app and updater | Not started | No Kotlin application or Gradle wrapper exists. |
| Windows Tauri dashboard and updater | Not started | No dashboard implementation exists. |
| CI/release automation | Not started | No CI workflows yet. |
| Docs/release instructions, threat model, install guide | Not started | Partial existing PRD/STATUS docs only. |
| License file | Planned | Cargo metadata says MIT, but owner decision/file is still needed. |

## Verification in this environment

Attempted baseline `cargo test --workspace` before editing; it could not start because `cargo` is not installed (`/bin/bash: cargo: command not found`). Consequently no build, test, clippy, Android, Windows or CI success is claimed. Java, Gradle, Android SDK, and Windows targets are unavailable per the prior environment notes. Run CI on hosted Linux/Windows/Android-capable runners before treating the prototype code as verified.

## Kept design decisions

- Newline-delimited JSON over one TLS TCP connection, strict sequence checking, self-signed certificate fingerprint pinning and one-time pairing token.
- Stick Y axis +1 means up; Windows keyboard backend uses scan codes where possible.
- Unconfirmed mappings remain Suggested/NeedsVerification, never Detected.
- No anti-cheat bypass, keylogging, custom cryptography, silent Android installation, or ViGEmBus dependency.
