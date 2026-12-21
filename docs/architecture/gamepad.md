# Virtual gamepad architecture

## Current state: Blocked / Experimental

There is still no production backend that makes Windows (and the games
running on it) see an emulated Xbox-style controller. What changed this
pass is that the backend-agnostic *shape* of such an integration now
exists and is unit-tested (`crates/input-gamepad`): an XInput-shaped
[`GamepadReport`]/[`GamepadButtons`] state, a [`GamepadBackend`] trait,
and [`NullBackend`], the only backend that ships — it always reports
itself `Unavailable` and does nothing else. No driver, kernel component,
admin-elevation step, or third-party binary is installed by this crate.
Native gamepad mode continues to be absent from the shipped product;
Keyboard/Mouse mode remains the one fully working input path.

## Research: why there's still no safe driver to depend on (this pass)

Every way Windows lets a process make itself look like a real Xbox/HID
game controller to *other* processes (games, launchers, anti-cheat)
needs a kernel-mode driver with a bus device — there is no supported
pure user-mode way to do this. That means "pick a library" is really
"pick (and ship) a signed kernel driver," which is a materially bigger
commitment than any of this project's other dependencies. Checked this
pass, by actual web search rather than assumption:

- **ViGEmBus** (the library this project explicitly must not depend on):
  confirmed archived/retired by its author in November 2023. Community
  forks still build and some people report it loading on Windows 10/11,
  but it receives no security review, no official signing, and the
  project's own end-of-life notice says plainly it won't be updated.
  Not an option regardless of whether it technically still loads.
- **VirtualPad**, Nefarius's own stated successor to ViGEmBus: as of this
  research, community discussion (a DS4Windows maintainer's own write-up)
  describes it as proprietary going forward, with a license that
  explicitly disallows redistributing its installer without permission.
  That alone rules it out for a project that wants to bundle or
  auto-install a driver from its own installer — this would need a
  separate licensing conversation with Nefarius that only the repo owner
  could have, not something to pursue from inside this session.
- **vJoy**: open-source and still has active forks, but it emulates a
  *generic* HID joystick, not an XInput/Xbox-shaped device (many games
  that expect "a 360 controller" specifically don't recognize a generic
  joystick the same way). Its Windows 11 story is also inconsistent
  across forks: multiple forks exist because the original maintainer
  stepped back, Windows 11 driver-loading failures are a recurring
  community complaint, and "which fork, which exact version, is it
  signed for *your* Windows 11 build" is not something this project could
  answer reliably enough to bundle into an installer for a non-coder
  owner to hand to end users.
- **Windows' own `GameInput` / `Windows.Gaming.Input.Custom` APIs**: these
  are the *opposite* direction from what's needed — they let a game read
  a custom/manufacturer device, not let an ordinary app create a virtual
  one for games to read. They don't solve this problem.

None of these clears the bar this project already set for itself:
*maintained*, *safely shippable*, and *not ViGEmBus*.

## The real next step, if this is ever picked up

The technically sound path is a small UMDF (User-Mode Driver Framework)
HID minidriver that presents an XInput-shaped virtual device, signed via
Microsoft's free **attestation signing** program in the Windows Hardware
Dev Center (this is how most of the surviving vJoy forks get a driver
that Windows 11 will load at all, without needing a paid EV code-signing
certificate or a full WHQL submission). Concretely, that work is:

1. Enroll the project owner's own Microsoft Partner Center / Hardware Dev
   Center account (this has to be the repo owner's own account and
   identity — not something an AI agent can register on anyone's behalf).
2. Write and test a minimal UMDF HID minidriver in C/C++ against the WDK,
   exposing one virtual XInput-shaped gamepad.
3. Run it through the Hardware Lab Kit (HLK) tests attestation signing
   requires, and submit for signing through the Dev Center.
4. Wire `ug-input-gamepad`'s existing `GamepadBackend` trait to that
   driver's user-mode client API, replacing `NullBackend`, behind a
   cargo feature so a build without the driver still compiles cleanly.
5. Update `docs/STATUS.md`'s Known Limitations and this file once there
   is a real, owner-signed driver to test against actual Windows 11
   hardware — this still cannot be verified by CI or by an AI agent
   alone, since it needs a human with a real signed driver and a real
   machine.

This is realistically its own multi-week project requiring Windows
driver-development experience (C/C++, WDK/HLK, a Partner Center
identity) that this session doesn't have the tools or authority to do —
hence staying **Blocked** rather than attempting a shortcut.

## What this pass actually built

- `GamepadReport`: buttons plus two sticks and two triggers, in the exact
  integer ranges XInput itself uses (`i16` sticks, `u8` triggers), plus
  `from_normalized()` to build one from the `-1.0..=1.0` / `0.0..=1.0`
  floats a touchscreen control naturally produces, clamping any overshoot
  rather than panicking or silently wrapping.
- `GamepadButtons`: a small bitflag set named after the Xbox button
  layout, since that's the shape any eventual backend has to emulate.
- `GamepadBackend` trait + `NullBackend`: lets the rest of the codebase
  (profile/binding plumbing, a future dashboard "Gamepad mode" toggle) be
  written against a stable interface today, with `NullBackend` making it
  obvious — both in its `status()` string and to anyone reading the code —
  that nothing is actually emulated yet.
- 5 unit tests (`cargo test -p ug-input-gamepad`): neutral-report
  defaults, axis/trigger clamping at and past the extremes, button-flag
  combination, and `NullBackend`'s always-unavailable behavior.

No driver install, administrator-level action, signing step, or
anti-cheat workaround is performed by this project.
