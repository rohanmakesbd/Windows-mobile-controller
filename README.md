# Universal Gamepad

Turn an Android phone into a custom game controller for a Windows PC — no extra hardware, just the phone you already have and this app.

> **Status: work in progress, not yet released.** Nothing below has been tested on a real Windows PC or a real Android phone — only by automated builds and tests. See [Known Limitations](#known-limitations) before you try it, and [`docs/STATUS.md`](docs/STATUS.md) for the full, detailed state of every piece.

## What it does

- Your phone shows on-screen buttons, sticks, a d-pad, and triggers.
- A small app on your Windows PC ("the agent") receives what you press and turns it into real keyboard/mouse input (or, in future, a real game controller — see Known Limitations).
- You can create your own button layout and your own key bindings per game, or let the PC scan a game's config files for suggested bindings (you always confirm before they're used).
- Everything talks over your own local network (Wi-Fi), directly between your phone and your PC — nothing goes over the internet, and nothing needs an account or sign-in.

## Quick start

You'll need:
- A Windows 11 PC.
- An Android phone, on the **same Wi-Fi network** as the PC.

Steps:

1. **On your PC**, download and run the latest Windows installer from this project's [Releases page](../../releases) (once a release exists — see the status note above). This installs "Universal Gamepad" and opens its dashboard.
2. **On your phone**, download and install the latest Android app from the same Releases page (also not published yet). You'll need to allow "install from unknown sources" the first time, since this isn't on the Play Store.
3. On the PC dashboard's **Home** screen, you'll see a QR code and a "Start" button. Press Start, then scan the QR code with the phone app's **Connect** screen (or type in the connection details by hand if you can't scan it).
4. Once connected, pick a game profile on your phone (or use a default one) and start playing. Press **Ctrl+Alt+Pause** on the PC's physical keyboard at any time to immediately release every held key/button — this always works, whether or not the dashboard is open.

For a walkthrough of every screen, see [`docs/user-guide`](docs/user-guide). For how pairing and security work, see [`docs/security/threat-model.md`](docs/security/threat-model.md).

## Known Limitations

Read this before relying on the app for anything important:

- **No real virtual game-controller output yet.** Only keyboard/mouse output is implemented. A phone stick can be mapped to WASD or mouse movement, and buttons to key presses — but a game that specifically requires "a real Xbox controller" won't see one yet. See [`docs/architecture/gamepad.md`](docs/architecture/gamepad.md) for exactly why, and what it would take to add.
- **Android can't install itself.** The in-app updater checks for new versions, downloads, and verifies them, but Android always requires you to confirm the install yourself through the system's own installer screen — this is deliberate (so nothing on your phone is ever installed silently) and can't be changed.
- **Nothing has been tested on real hardware by an AI.** Every piece of this project so far has been verified only by automated builds and tests (shown in detail in [`docs/STATUS.md`](docs/STATUS.md)) — never by actually running the Windows app on a Windows PC or the Android app on a phone. Treat the first real run as the actual first test of this software, not a formality.
- **Unconfirmed key bindings are never auto-applied.** Anything suggested by the config-file scanner, or captured by the key-capture wizard, is labeled "Suggested" or "Needs verification" and only becomes a real, active binding once you explicitly confirm it.
- No anti-cheat bypass, no keylogging, and no custom cryptography are used anywhere in this project, by design.

## Project layout

```
crates/core            actions, bindings, profiles, validation, key table, key-capture wizard
crates/protocol        versioned JSON-lines wire protocol, pairing URI, replay guard
crates/input-keyboard   input engine (hold/toggle/tap/repeat, stick->WASD/mouse, release-all) + Windows SendInput backend
crates/input-gamepad    virtual-gamepad data model + trait (no real driver backend yet — see docs/architecture/gamepad.md)
crates/profile-store    SQLite profile/layout storage, import/export, backup
crates/windows-agent    TLS network server, pairing, game detection, config scanner, LAN discovery
apps/android            Kotlin + Compose Android app
apps/windows            Tauri 2 desktop dashboard wrapping the Windows agent
```

## Documentation

- [`docs/STATUS.md`](docs/STATUS.md) — the honest, detailed state of every piece: what's verified, what's unverified, what's blocked.
- [`docs/PRD.md`](docs/PRD.md) — the full product plan (in Bengali).
- [`docs/user-guide`](docs/user-guide) — a page per screen, for end users.
- [`docs/security/threat-model.md`](docs/security/threat-model.md) — what this project protects against, and what it doesn't.
- [`docs/architecture/gamepad.md`](docs/architecture/gamepad.md) — why there's no virtual-controller driver yet, and what adding one would take.
- [`docs/release-process`](docs/release-process) — for the project owner: how to cut a real signed release.
- [`CHANGELOG.md`](CHANGELOG.md) — what's changed, in order.

## Develop

```
cargo test --workspace
```

Android and the Windows Tauri dashboard each have their own build instructions inside `apps/android` and `apps/windows` respectively; see `docs/STATUS.md` for exactly how each has (and hasn't) been verified so far.
