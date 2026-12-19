# Project status (honest)

Legend: **Verified** = unit tests pass on Linux CI-like host. **Unverified** = written but never compiled/run. **Not started**.

| Area | State | Notes |
|---|---|---|
| `ug-core` (model, key table, validation, migration, key-capture wizard) | Verified | 8 tests pass |
| `ug-protocol` (messages, pairing URI, SeqGuard, version check) | Verified | 5 tests pass |
| `ug-input-keyboard` engine (Hold/Toggle/Tap/Repeat, stick->keys, stick->mouse, refcounted keys, release_all, emergency stop) | Verified | 14 tests pass with `MockBackend` |
| `ug-input-keyboard::win` (SendInput backend, scan-code mode) | **Unverified** | `cfg(windows)` only. Could not be compile-checked on the Linux authoring host (no Windows target). Must be built and tried on Windows 11. |
| `ug-input-gamepad` | Not started (empty crate) | Phase 6. Do NOT depend on ViGEmBus (retired). |
| `ug-profile-store` | Not started (empty crate) | SQLite + JSON import/export + migration |
| `ug-windows-agent` | Not started (empty crate) | TLS server, pairing, game detection, config scanner |
| `game-profiles/` | Not started | schema + built-in profiles |
| `apps/android` | Not started | Kotlin + Compose |
| `apps/windows` (Tauri 2) | Not started | |
| `.github/workflows` (ci.yml, release.yml) | Not started | |
| Update manifests, signing, SHA256 | Not started | |

## Design decisions already made (keep them)

- Wire format: newline-delimited JSON over **one TLS TCP connection** (TCP_NODELAY). Input events share the connection, each carrying a strictly increasing `seq`; stale/replayed messages are dropped (`SeqGuard`). A separate UDP channel is a later optimisation, not required for MVP.
- TLS: agent generates a self-signed certificate. The QR code carries `ugp://host:port?fp=<sha256 of cert>&tok=<one-time token>&name=<pc>`; the phone pins the fingerprint. No custom crypto. After first pairing the agent returns a long-lived per-device secret (`device_secret`) used on reconnect.
- Axis convention: stick `y = +1.0` means up/forward. Android must invert Compose's y.
- Phone buttons send logical actions (`JUMP`); the active profile maps them to outputs. The engine is platform independent and takes `now_ms` explicitly so it is testable.
- Windows backend sends hardware scan codes (falls back to VK) so DirectInput/raw-input games react.
- Stick->mouse is time-based (`MOUSE_PX_PER_SEC = 1200 * sensitivity`), driven by `Engine::tick(now_ms)` every ~5-10 ms.
- `Output::Pad*` is only valid when `input_mode` is `gamepad` or `hybrid` (validated).
- Unconfirmed keybindings are `Suggested` / `NeedsVerification`, never shown as "Detected".

## Environment limits seen so far

- Authoring host has Rust 1.97, Node 22, Python 3.13. No Java, Gradle, Android SDK, or Windows Rust target, so Android/Tauri/Windows code can only be built in GitHub Actions or on the user's PC.
- License: `MIT` is set in `Cargo.toml` as a placeholder. No `LICENSE` file was added; the owner must choose one.
