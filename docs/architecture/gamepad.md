# Virtual gamepad architecture

## Current state: Blocked / Experimental

`ug-input-gamepad` currently defines no production virtual-device backend. The Windows Virtual HID Framework (VHF) is a kernel-driver framework; it does not provide an ordinary desktop process with a user-mode API for creating an XInput controller. Shipping it would require a compatible kernel driver, code signing, installation consent, Windows-version testing, and a driver security review. None is included here. ViGEmBus is retired and is deliberately not a dependency.

The planned boundary is a backend trait in the Rust agent with a report representing the XInput-shaped state (buttons, triggers, and signed stick axes), plus a capability/error report. The transport and controller UI must not claim native gamepad support until a maintained backend and signed driver are available and tested on Windows 11. The working keyboard/mouse engine remains separate and is the current feasible user-mode path.

No driver install, administrator-level action, or anti-cheat workaround is performed by this project.
