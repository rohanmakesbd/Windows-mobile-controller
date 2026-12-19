# Universal Gamepad

Turn an Android phone into a customizable PC game controller (Windows 11 agent + Android app).

> **Status: work in progress.** See [`docs/STATUS.md`](docs/STATUS.md) for exactly what is done, what is verified and what is missing.
> Full product plan: [`docs/PRD.md`](docs/PRD.md).

## Layout

```
crates/core            actions, bindings, profiles, validation, key table, key-capture wizard
crates/protocol        versioned JSON-lines wire protocol, pairing URI, replay guard
crates/input-keyboard  input engine (hold/toggle/tap/repeat, stick->WASD/mouse, release-all) + Windows SendInput backend
crates/input-gamepad   (stub) virtual gamepad backend, planned
crates/profile-store   (stub) SQLite profile storage, planned
crates/windows-agent   (stub) network server, game detection, config scanner, planned
apps/android           (not started) Kotlin + Compose app
apps/windows           (not started) Tauri 2 dashboard
```

## Develop

```
cargo test --workspace
```
