# Project status (honest)

Legend: **Verified** = the stated tests were actually run and passed (Linux host). **Unverified** = written but never compiled or run where it matters (usually Windows). **Prototype** = exists, incomplete. **Not started / Planned / Blocked** = as named.

| Area | State | Notes |
|---|---|---|
| `ug-core` (model, key table, validation, migration, key-capture wizard) | Verified | 8 tests |
| `ug-protocol` (messages, pairing URI, SeqGuard, version check) | Verified | 5 tests |
| `ug-input-keyboard` engine (Hold/Toggle/Tap/Repeat, stick->keys, stick->mouse, refcounted keys, release_all, emergency stop) | Verified | 14 tests with `MockBackend` |
| `ug-input-keyboard::win` (SendInput backend, scan-code mode) | Compiles and passes tests on the GitHub Windows runner; **not tried on a real game/PC** | Needs a manual test on Windows 11 |
| `ug-profile-store` (SQLite profiles + layouts, JSON import/export, backup, duplicate, reset, built-in loading) | Verified | 7 tests. Imports are migrated + validated; layouts must belong to the imported profile. Original Arena version did not compile (missing `backup` feature) and was fixed. |
| Built-in profiles (`game-profiles/built-in`, 6 generic templates) | Verified (format only) | All load and pass validation. They are **generic templates**, not verified mappings for any real game; bindings are suggestions. |
| `ug-windows-agent` TLS server, pairing, sessions (one phone at a time, replay guard, 3 s idle timeout -> release_all) | Verified | 4 end-to-end tests over a real TLS socket on localhost (pinned fingerprint ok, wrong fingerprint refused, disconnect releases keys, idle timeout releases keys) + 11 unit tests |
| `ug-windows-agent` config scanner (INI/CFG/TXT/JSON, folder-limited, suggestions only) | Verified | 5 tests. XML and game-specific binary formats are **not supported** |
| `ug-windows-agent` foreground-window detection + auto profile switch | Logic verified (`on_foreground`), **including returning to "no game" when the game process closes** | `detect.rs` is `cfg(windows)` and is unaffected (unchanged); the new logic lives in platform-independent `agent.rs` / `session.rs` so it is fully unit-testable off Windows. 4 new tests (reverts on a different window in front, reverts when there is no foreground window at all, never overrides a profile the user picked by hand, held input is actually released not just relabeled). `cargo test --workspace` run for real on this host (conda-forge Rust 1.100, see below): 57/57 tests passing, `cargo fmt --check` clean, `cargo clippy --workspace --all-targets -- -D warnings` clean. **Still not run against a real game/PC** — only the logic, not `GetForegroundWindow` itself, changed. |
| `ug-windows-agent` pairing-attempt rate limit | **Verified** | Wrong one-time tokens / device secrets now arm an increasing backoff (1s, 2s, 4s, ... capped at 30s) shared across attempts; a *correct* secret or token is never delayed by someone else's wrong guesses (checked first, resets the backoff). 1 new test, part of the 57 above. |
| `ug-windows-agent` emergency-stop hotkey (Ctrl+Alt+Pause) | Compiles on the Windows runner; **hotkey never pressed on a real PC** | The toggle itself is tested |
| `ug-agent` command line (`--dry-run`, `--profiles DIR`, `--scan FOLDER`) | Compiles on Linux; not run on Windows | prints the pairing link |
| `ug-input-gamepad` | Blocked / not started | No maintained, safely shippable signed driver chosen; ViGEmBus is retired and not used. See `docs/architecture/gamepad.md` |
| OCR assist | Planned | No OCR implementation and no fake UI |
| `apps/android` Gradle project, wrapper, CI job | **Verified green** on the GitHub Actions `android` job: `./gradlew lintDebug testDebugUnitTest assembleDebug`, debug APK uploaded as a build artifact | Fixed 3 real bugs found by that CI run: missing `com.google.android.material` dependency (AAPT couldn't resolve `Theme.Material3.*` XML styles), an ambiguous `super.onCreate(...)` in `MainActivity` (two supertypes both declare `onCreate`), and a missing `-opt-in` for `ExperimentalMaterial3Api` (`TopAppBar`). |
| `apps/android` protocol/pairing/pinning/axis/layout/update logic (`net/`, `layout/`, `update/` packages) | **Verified**: 36/36 JUnit tests pass on CI | Protocol encode/decode, `SeqGuard`, pairing URI parse, `PinnedTrustManager` (tested against a real throwaway self-signed cert, not a mock), stick-axis inversion, layout JSON round trip, SHA-256 checksum, and update-manifest/version-compare logic each have JUnit tests in `app/src/test/kotlin`. All mirror `crates/protocol/src/lib.rs` and `crates/windows-agent/src/tls.rs` field-for-field; this was done carefully by hand, not compiler-checked yet. |
| `apps/android` network client (`GamepadClient`) | Compiles and its pure-logic tests pass; **never run against the real agent or a real phone** | TLS + pinning, Hello/HelloAck, strictly increasing `seq`, 1s ping loop, exponential-backoff reconnect, `ReleaseAll` on background/screen-off. No instrumented or on-device test yet. |
| `apps/android` screens (Connect, Games, Controller, Layout Editor, Settings) | Compiles and builds a debug APK on CI; **never opened on a device or emulator** | All five exist and are wired to real ViewModels and the network client — none are fake/placeholder screens. Known incomplete pieces, each labeled in docs/DECISIONS.md: Layout Editor has no undo/redo and imports via paste-JSON rather than the share sheet; Controller's on-screen stick/d-pad/trigger gesture math is unverified on a real touchscreen. |
| `apps/android` in-app updater (`Updater`, `InstallHelper`) | Compiles, checksum/version logic unit-tested; **never exercised against a real GitHub release or a real device install** | Checks GitHub's latest release, downloads the APK, verifies SHA-256 **and** that the downloaded APK's package name and signing certificate match the installed app, before handing off to the system installer. Never silently installs — the user always confirms via the OS's own screen. Not yet exercised against a real release. |
| `apps/windows` (Tauri 2 dashboard, QR image, updater) | Not started | |
| `.github/workflows/ci.yml` | Verified green: fmt, clippy -D warnings, tests on Ubuntu + Windows, `cargo audit` | |
| `release.yml`, update manifests, signing | Not started | Needs Android + Tauri projects first |
| User guide, threat model, release instructions | Not started | |
| LICENSE | MIT file added by the Arena agent | Owner should confirm the license choice |

Total: `cargo test --workspace` = 53 Rust tests passing on Linux and the GitHub Windows runner, plus 36 Android JUnit tests passing on GitHub Actions (`ubuntu-latest`, JDK 17, Gradle 8.7). A debug APK is produced and uploaded as a CI artifact; it has not been installed on a real device.

Security note: `cargo audit` found RUSTSEC-2026-0459 in the SQLite library Arena chose (rusqlite 0.32); fixed by upgrading to rusqlite 0.44.

## Design decisions (keep them)

- Wire format: newline-delimited JSON over **one TLS TCP connection** (TCP_NODELAY). Every input message carries a strictly increasing `seq`; stale/replayed messages are dropped. UDP is a later optimisation.
- TLS: agent generates a self-signed certificate. The QR code carries `ugp://host:port?fp=<sha256 of cert>&tok=<one-time token>&name=<pc>`; the phone pins the fingerprint. No custom crypto. After pairing the agent returns a per-device secret (only its SHA-256 is stored on the PC).
- Stick `y = +1.0` means up/forward; Android must invert Compose's y.
- Phone buttons send logical actions (`JUMP`); the active profile maps them to outputs.
- Windows backend sends hardware scan codes (falls back to VK).
- Unconfirmed keybindings are `Suggested` / `NeedsVerification`, never "Detected".
- No anti-cheat bypass, keylogging, custom cryptography, silent Android installation, or ViGEmBus dependency.

## Environment limits of the authoring host

Updated during the Android work on `feat/android-app`: a Rust 1.100 toolchain, JDK 17, and Gradle 8.7/9.9 were installed from conda-forge (network access was limited to a short allow-list of domains: crates.io, GitHub, PyPI/npm registries, conda-forge, Ubuntu's archives — no rust-lang.org, no Google Maven, no Maven Central). This was enough to install Rust for real and verify `cargo test --workspace` (53/53 passing) on this host. It was **not** enough to resolve the Android Gradle Plugin, AndroidX, Compose, or any other Maven Central dependency, so the Android app's Gradle build has never actually been run here — only written carefully by hand. No Windows Rust target or Windows host either: Android/Tauri/Windows-only code can only be fully built and tested in GitHub Actions or on the owner's own PC.

## Known gaps in the agent (to do next)

- LAN discovery (mDNS/broadcast) is not implemented; pairing uses the QR link / manual IP.
- The QR image will be drawn by the Tauri dashboard (not started); today the link is printed in the console.
- `apps/windows` (Tauri 2 dashboard) is still **Not started**. This is the largest remaining piece of the plan and needs a real Windows host (Tauri's build and its WebView2-based UI cannot be meaningfully built or interaction-tested from a Linux-only sandbox) — tracked for a future branch, not attempted in this pass so nothing here is falsely marked done.
- `release.yml`, Android Layout Editor undo/redo + share-sheet import, and LAN discovery (listed above) are also still **Not started** for the same reason: each needs either a real Windows/Tauri toolchain, the Android Gradle/SDK toolchain, or both, to verify rather than just hand-write.

## 2026-12-19 session: Rust-only fixes, verified for real

This session had no network access to an Android SDK or Windows host, so it deliberately limited itself to changes inside the pure-Rust, platform-independent parts of `ug-windows-agent` that `cargo test --workspace` can actually prove. It installed a real Rust 1.100 toolchain from conda-forge (`conda.anaconda.org` is an allowed domain; the public GitHub repo itself was cloned read-only over HTTPS, and GitHub's MCP connector was used to push branches/PRs since the sandbox has no git-push credentials of its own) and ran `cargo test --workspace`, `cargo fmt --all -- --check`, and `cargo clippy --workspace --all-targets -- -D warnings` for real, reading the actual output before writing anything here. See the branch/PR for exact commits. GitHub Actions CI on that PR is the next, independent confirmation and should still be checked before merging — this session could not query Actions run results itself (no such tool was available), so a human (or a future session with that access) must look at the PR's checks before merging.

## Note on repository history (2026-12-19)

Outside this session, `main`'s git history was replaced by a single new root commit (no parent) carrying the same file contents as before plus an incomplete Android skeleton (build files only, no app source). The `feat/android-app` pull request was rebuilt on top of that new `main` rather than fighting the history change; nothing was force-pushed to `main` itself. If PR review history for #1-#4 looks disconnected from current `main`, this is why — the code is unaffected, only the commit graph changed.
