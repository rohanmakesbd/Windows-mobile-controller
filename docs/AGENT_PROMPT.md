# Prompt for an autonomous coding agent (paste into Arena / any agent with repo + shell access)

```text
You are a senior full-stack engineer working autonomously. Your job is to FINISH the entire project "Universal Gamepad" in ONE continuous run, without stopping to ask questions or for approval, until every item below is complete. If a decision is needed, choose the most reasonable option, record it in docs/DECISIONS.md, and continue.

REPOSITORY
- https://github.com/rohanmakesbd/Windows-mobile-controller
- Start by cloning it, then check out the branch "feat/foundation" (it holds the existing work; the open pull request is from that branch). Create your own branch "feat/complete-app" from it.
- Read FIRST, completely: docs/PRD.md (the full product plan, written in Bengali) and docs/STATUS.md (what is done / verified / not started, plus design decisions that you MUST keep). Do not rewrite existing verified code (crates/core, crates/protocol, crates/input-keyboard engine); extend it. Run `cargo test --workspace` before you change anything to confirm the baseline passes.

NON-NEGOTIABLE QUALITY RULES
1. Write 100% complete, working, bug-free code. NO placeholders, NO "TODO", NO "// rest of the code", NO fake buttons, NO stub screens presented as finished.
2. Never claim something works unless you actually built/ran/tested it. After every phase run the real commands (cargo build/test/clippy, gradle assemble/test if the tools exist) and fix every error and warning. If a tool is unavailable in your environment, say so in docs/STATUS.md and make sure the GitHub Actions workflow builds and tests it instead.
3. Respect the PRD rules: Local-first, no anti-cheat bypass, no keylogging, no custom crypto (use rustls/standard TLS), never put signing keys in the repo, unconfirmed keybindings are "Suggested", never "Detected". ViGEmBus is retired: do not depend on it.
4. Commit in small verifiable commits, one per logical step, with clear messages. Push regularly.

WHAT TO BUILD (do all, in this order; keep docs/STATUS.md updated and honest after each phase)
A. crates/profile-store: SQLite (rusqlite, bundled) storage for profiles + layouts, versioned JSON import/export, backup, duplicate, reset, schema migration. Unit tests.
B. game-profiles/: JSON schema + at least 6 built-in verified-format profiles (generic WASD shooter, generic platformer, generic racing, browser game arrows, etc.) loaded by profile-store. Validation test for every file.
C. crates/windows-agent (library + binary `ug-agent`):
   - tokio + rustls TLS server on port 47615 (protocol in crates/protocol), self-signed cert generated once and stored in the app data dir, SHA-256 fingerprint exposed.
   - Pairing: one-time token + QR payload (PairingInfo), long-lived per-device secret on success, device list persisted, revoke support. Manual IP/port fallback. mDNS or UDP-broadcast LAN discovery.
   - Session handling: Hello/HelloAck, version negotiation, SeqGuard, keepalive/timeout (no message for ~3 s => release_all), release_all on disconnect/crash/Bye, Status messages with profile+action list so the phone builds its buttons.
   - Engine thread: drives ug-input-keyboard Engine with tick every 5 ms; SendInputBackend on Windows, MockBackend/dry-run elsewhere. Global emergency-stop hotkey (e.g. Ctrl+Alt+Pause) on Windows.
   - Game detection: foreground window -> process name/path using the `windows`/`windows-sys` crate (cfg(windows)), stub on other OS; auto-switch profile, manual selection fallback, return to no-game mode on close.
   - Config scanner: parsers for JSON/INI/XML/plain "Action = Key" formats restricted to a user-selected folder; never invent action names; results are "Suggested" until confirmed. Key-capture wizard session exposed through the agent API (use ug_core::wizard).
   - Optional local OCR assist: design the interface and implement it behind a cargo feature using a pure-Rust or Windows built-in OCR path; local only, user-triggered. If not feasible, mark it clearly "Experimental/Not implemented" in STATUS.md (do not fake it).
   - Integration tests: start the agent on localhost, connect a test client over TLS with fingerprint pinning, pair, send Button/Axis messages, assert MockBackend commands, assert release on disconnect.
D. crates/input-gamepad: define the virtual-gamepad backend trait and report struct (XInput layout). Research and choose a maintained path (e.g. Windows VHF driver or another actively maintained virtual HID approach); implement what can be done safely in user space, and document precisely in docs/architecture/gamepad.md what requires a signed driver. Mark the feature "Experimental"/"Blocked" honestly if a signed driver cannot be shipped.
E. apps/android (Kotlin + Jetpack Compose, minSdk 29, applicationId com.universalgamepad.app, package structure clean, no external closed-source SDKs):
   - Screens: Connect (QR scan with zxing-android-embedded, manual IP, status), Controller (landscape fullscreen immersive, multi-touch, haptics), Games (profiles, active game), Layout Editor (drag, resize, opacity, label/color/icon, snap-to-grid, add/delete/duplicate, undo/redo, edit vs play mode, per-game multiple layouts), Settings (haptics, theme, update channel, updater), Key-capture wizard UI.
   - Network client: TLS with SHA-256 certificate pinning from the QR code (custom X509TrustManager), JSON lines per crates/protocol, seq numbers, reconnect with backoff, sends ReleaseAll on pause/disconnect, y axis inverted correctly.
   - Layout storage as JSON files, import/export via share sheet.
   - In-app updater: read android-update.json from the latest GitHub Release over HTTPS, compare versionCode, download APK, verify SHA-256, verify package name and signing certificate match the installed app, launch the system installer via PackageInstaller/FileProvider with the user's final confirmation, handle "install unknown apps" permission.
   - Unit tests (layout serialization, protocol encode/decode, version compare, checksum) and a Gradle build that works with `gradle assembleRelease` (generate the Gradle wrapper files too).
F. apps/windows: Tauri 2 dashboard (static HTML/CSS/JS frontend, no heavy framework) embedding the agent library: status, QR code (render via the Rust `qrcode` crate), paired devices, active game/profile, input test panel, wizard UI, logs/diagnostics export with user preview, tray icon (start/stop/settings/exit), emergency stop, Tauri updater plugin configured for GitHub Releases (windows-latest.json), NSIS installer target x64.
G. CI/CD in .github/workflows:
   - ci.yml: on PR/push: cargo fmt --check, clippy -D warnings, cargo test on ubuntu AND windows runners; Android lint + unit tests + debug build; no release, no secrets.
   - release.yml: on tag v*.*.*: validate tag == versions in Cargo.toml, tauri.conf.json, Android versionName; Android job builds and signs release APK using secrets ANDROID_KEYSTORE_BASE64, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS, ANDROID_KEY_PASSWORD (versionCode derived monotonically from the version); Windows job builds the NSIS installer + Tauri updater bundle/.sig using TAURI_SIGNING_PRIVATE_KEY(+_PASSWORD); release job generates windows-latest.json, android-update.json (versionName, versionCode, minSupportedVersionCode, apkUrl, sha256, packageName, releaseNotes, publishedAt, mandatory), SHA256SUMS.txt, CHANGELOG-vX.Y.Z.md, creates a draft release, uploads UniversalGamepad-Windows-x64-Setup.exe and UniversalGamepad-Android-universal.apk, verifies all assets, then publishes. Stable release must fail if either platform fails. Minimum permissions, secrets never printed, no secrets for fork PRs.
   - docs/release-process/ with step-by-step beginner instructions (in simple English) for creating the Android keystore, generating the Tauri signing key, adding the GitHub secrets, and cutting v0.1.0.
H. Documentation: README (what it is, install, 5-minute quick start for a beginner with no coding skills), docs/user-guide, docs/security (threat model), docs/architecture, CHANGELOG.md, VERSION, a LICENSE file (MIT unless PRD says otherwise), Known Limitations section (Android cannot silently install APKs; no anti-cheat bypass; gamepad driver status).

DEFINITION OF DONE (from the PRD, section 17): code implemented; tests pass; error handling and disconnect recovery tested; docs updated; no fake UI; known limitations documented; builds reproducible. Anything not fully done must be labelled Planned/Prototype/Experimental/Blocked in docs/STATUS.md instead of "Complete".

FINISH
- Make sure CI is green on your branch (run it, read the logs, fix failures). Do not stop at the first red build.
- Open a pull request "feat: complete Universal Gamepad" into main with a summary, a checklist against the PRD sections 10-20, test results, and a clear list of anything that still needs a human (e.g. generating real signing keys, testing on a physical phone and Windows 11 PC).
- Final message: a short report in simple language: what works, what was verified and how, what is missing, and the exact steps the (non-coder) owner must do next.

Work continuously. Do not ask me questions. Do not stop until the pull request is open and CI has been run.
```
