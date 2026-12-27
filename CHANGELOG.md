# Changelog

All notable changes to this project are recorded here, newest first. Format loosely follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

No version has been tagged or released yet — see [`docs/STATUS.md`](docs/STATUS.md) for what "done" currently means (almost everything below is verified by automated build/test only, not by running on real hardware).

## [Unreleased]

### Added
- "See PC screen" can now control the PC: tap to click, long press to right-click, drag, two-finger scroll, pinch to zoom, and a typing bar. Needs both apps updated.
- The Connect screen lists PCs on the same Wi-Fi, and "Reconnect" finds a paired PC whose address has changed.

### Fixed
- Valorant: added the Buy Menu button (B).
- Overwatch 2, Valorant, Apex Legends, Counter-Strike 2 and The Witcher 3: added missing ability and action buttons.
- The Connect screen now shows the real connection error while connecting or reconnecting.
- F1 24 and Assetto Corsa Competizione: steering under the left thumb, gas and brake under the right; added the missing DRS, overtake, starter, ignition, pit limiter, lights and wipers controls.
- Tilt steering in library games now presses that game's own steering keys, and is not offered where there are none.
- Smite: the mouse now aims the camera.
- A library layout you never edited now receives later catalog fixes.

### Added
- Library games show icons on common buttons (jump, reload, crouch, grenade, map and similar). Other buttons keep their text. Layouts you edited are not changed.
- Ten games: Black Myth: Wukong, Monster Hunter Wilds, Battlefield 6, ARC Raiders, Escape from Tarkov, World of Warcraft, Final Fantasy XIV, Sekiro, Euro Truck Simulator 2 (with tilt steering) and Black Desert.
- Ten games: Warframe, Destiny 2, Helldivers 2, Palworld, Hogwarts Legacy, Path of Exile 2, The Finals, Delta Force, Honor of Kings and Blood Strike.
- Ten games: PUBG: Battlegrounds, Fortnite, GTA V, Rainbow Six Siege, Marvel Rivals, Roblox, Stardew Valley, PUBG Mobile, Call of Duty: Mobile and Mobile Legends.
- Free Fire (emulator game, BlueStacks controls).
- Game library on the Games screen: search and genre filter over 50 popular PC games (batch 1), each built from one of 12 genre templates plus that game's own default key/mouse bindings from a named source. Games whose bindings could not be fully confirmed show an "Unverified" badge. Edits are saved per game. See `docs/game-library-batch1.md`.
- The phone screen opens full screen on a black background after Yes; the dashboard stays closed. Esc closes it.
- The PC program now starts with Windows in the tray and starts its agent by itself. Switch off in Task Manager > Startup apps.
- The PC asks Yes/No in a pop-up before showing the phone screen, then opens the "Phone screen" page.
- Fixed: purple buttons in the mode menu and a missing Power icon.
- Show the phone screen on the PC: "Show phone on PC" in the mode menu, "Phone screen" page on the PC. View only. Needs both apps updated.
- PC Screen view in the mode menu: see the PC's main screen on the phone (view only). Needs both apps updated.
- Tilt sensitivity: change how far the phone must tilt before the key is pressed.
- Cleaner Games screen: readable input mode names and a neutral black dark theme.
- Tilt steering in gamepad mode: tilt the phone to hold A/D or the Left/Right arrows.
- A "Control PC" card at the top of the Games screen that opens the mode menu without picking a game.

### Fixed
- Media remote: added previous/next buttons for short-video sites such as TikTok, and browser full screen (F11).

### Added
- Mode menu on Android with media remote, shortcuts, typing in any language with emoji, presentation remote and PC power controls.
- Gyro aim in gamepad mode. Needs both apps updated.

### Added
- Scrolling: two fingers or the side strip in Mouse mode, and wheel buttons for layouts. Home, End, Ins, PgUp and PgDn keys. Needs both apps updated.

### Fixed
- Shift, Ctrl and Alt can be tapped to latch; very quick key taps are no longer missed by games.
- Mouse movement on the phone no longer sticks at the start, and Wi-Fi power saving is held off while the controller is open.

### Added
- Swipe to turn the camera, fire and aim buttons that aim while held, camera speed setting and a one-tap shooter layout on Android.
- Keyboard keys, WASD / arrow / mouse joysticks and a full-keyboard mode on Android. Needs both apps updated.

### Fixed
- Fast input could arrive out of order and be dropped, which might leave a button held.
- Layout editor: dragging did not move controls, controls were off screen in portrait, changes did not reach the controller, new buttons did nothing on the PC, and Export crashed.
- D-pad directions were drawn in the wrong places.
- Android never offered updates: the updater was not connected to any screen, and it expected different field names in `android-update.json` than releases publish. The app now checks on startup and from Settings.
- Releases are no longer all marked as mandatory updates.

### Added
- Core domain model: actions, bindings, profiles, validation, key table, and an interactive key-capture wizard (`crates/core`).
- Versioned JSON-lines wire protocol over TLS, with a pairing URI format and a replay guard (`crates/protocol`).
- Input engine supporting Hold/Toggle/Tap/Repeat actions, stick-to-WASD and stick-to-mouse mapping, reference-counted key state, a release-all safety mechanism, and a Windows `SendInput` backend (`crates/input-keyboard`).
- SQLite-backed profile and layout storage with JSON import/export, backup, duplicate, and reset (`crates/profile-store`).
- Windows agent: self-signed TLS server, one-time-token pairing with a per-device secret, one-phone-at-a-time sessions with an idle-timeout release-all, a config-file scanner that only ever produces *suggested* bindings, foreground-window detection with automatic (and automatically-reverting) profile switching, a pairing-attempt rate limiter, a LAN discovery responder, and an emergency stop hotkey (Ctrl+Alt+Pause) that always works (`crates/windows-agent`).
- Android app (Kotlin + Compose): Connect, Games, Controller, Layout Editor, and Settings screens; a TLS client with certificate pinning; a Layout Editor with undo/redo and both paste-JSON and Android-share-sheet layout import; an in-app updater that verifies a downloaded release's checksum and signing certificate before ever prompting an install (which is always a user-confirmed system install, never silent).
- Windows desktop dashboard (Tauri 2): Home (pairing QR + status), paired-devices list with revoke, profile manager, the Key Capture Wizard and config-scanner UI (both require explicit confirmation before anything becomes an active binding), an emergency-stop button, a system tray with Start/Stop/Open/Quit, and diagnostics export with a preview before saving.
- CI: Rust fmt/clippy/tests on Ubuntu and Windows, `cargo audit`, an Android lint/unit-test/debug-build job, and a Windows-dashboard build job.
- A tag-triggered release pipeline (`release.yml`) that validates version numbers across the project, builds and signs both platform installers, generates update manifests and checksums, and publishes a GitHub release only once every expected file is confirmed present — not yet exercised by a real release.
- A backend-agnostic data model for a future real virtual-gamepad driver (`crates/input-gamepad`), plus a documented explanation of why no such driver is bundled yet.
- Documentation: a user guide (one page per screen), a security threat model, a beginner's guide to cutting a signed release, and this changelog.

### Known limitations
See the [README's Known Limitations section](README.md#known-limitations) — in short: no real virtual-controller output yet, Android installs are always user-confirmed (never silent), and nothing in this list has been run on real hardware yet, only built and tested automatically.
