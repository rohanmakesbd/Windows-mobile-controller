# Security: what this protects against, and what it doesn't

This is a plain-language explanation of Universal Gamepad's security design, for anyone deciding whether to trust it — including the project owner, who isn't a security expert. It isn't a formal audit.

## The short version

Universal Gamepad is designed to work entirely on **your own local network**, between your own phone and your own PC, with no cloud server, no account, and no internet connection required. Pairing requires physical access to both devices (you scan a QR code shown on the PC, with the phone). After pairing, the connection is encrypted and each message is checked so it can't be replayed or tampered with in transit.

## What it protects against

- **Someone else on your Wi-Fi pretending to be your phone.** Pairing uses a one-time token (shown only in the QR code / manual-entry text on the PC's own screen) plus a per-device secret issued after a successful pairing. Only the SHA-256 hash of that secret is stored on the PC — the PC never keeps the plaintext secret around to leak later. Wrong tokens or wrong secrets are met with an increasing delay (1s, 2s, 4s, ... capped at 30s) shared across attempts, so guessing is slow; a *correct* secret is never delayed by someone else's wrong guesses.
- **Someone else on your Wi-Fi pretending to be your PC.** The PC generates its own self-signed TLS certificate; its SHA-256 fingerprint is embedded in the pairing QR code, and the phone pins that exact fingerprint for the rest of the session. A different machine, even on the same network, can't present a certificate that passes the phone's check.
- **What a paired phone can do.** Besides the active profile's actions, a paired phone can press keyboard keys and move and click the mouse, so treat it like a keyboard plugged into your PC. It can also see the PC's main screen and click anywhere on it, including the Start menu and Run box, so pair only a phone you trust fully. It can also type text, and lock, sleep, restart or shut down the PC (restart and shutdown wait 30 seconds and can be cancelled). The Windows key is only reachable through a fixed list of shortcuts such as Show desktop, but combinations such as Alt+Tab or Alt+F4 are accepted. Revoke phones you no longer use.
- **Replayed or re-ordered network messages.** Every input message carries a strictly increasing sequence number; anything that's stale or out of order is dropped rather than acted on.
- **A message being read by someone else on the network.** The whole connection is a single TLS connection, so traffic between the phone and PC is encrypted in transit.
- **A hung or crashed phone app leaving keys stuck down.** The PC's session has an idle timeout (a few seconds with no traffic) that triggers an automatic release of every held key. The app itself also sends a release when it goes to the background or the phone's screen turns off.
- **A runaway or stuck binding on the PC.** Ctrl+Alt+Pause is a global emergency-stop hotkey that always works on the PC, independently of whether the dashboard window is open or focused, and releases every held key/button immediately.
- **Finding the PC's address.** A small LAN-discovery responder lets the phone find the PC's address by broadcast instead of typing an IP by hand — but it only ever replies with the host/port/name/certificate-fingerprint, **never** the pairing token or a device secret, so it's strictly a convenience, not a second way to pair.
- **A silently-installed update.** The Android app's updater verifies a downloaded release's SHA-256 checksum and confirms its package name and signing certificate match the already-installed app, but it always hands off to Android's own system installer for the user to confirm — it never installs anything by itself.

## What it does **not** protect against

Being honest about this matters more than the list above:

- **Someone who already has access to your PC or phone.** If someone can already use your unlocked phone or PC, pairing security doesn't matter — they can just use the app directly, or read the QR code themselves.
- **Malware already running on your PC or phone.** This project doesn't defend against a compromised operating system. If something else on your PC can already read keystrokes or your files, Universal Gamepad doesn't change that.
- **Anti-cheat systems.** This project deliberately does not try to bypass, evade, or interact with any game's anti-cheat system. It sends ordinary synthetic keyboard/mouse input (via Windows' own `SendInput` API) the same way any other input-remapping tool would; whether a particular game or its anti-cheat tolerates that is between you and that game, not something this project controls or guarantees.
- **Internet-based attacks.** There's no cloud component, no remote server, and no reason for this traffic to ever leave your local network. If it does (e.g. you've bridged networks or exposed the PC's port to the internet), none of the above analysis applies — don't do that.
- **A physically present attacker during the pairing window.** If someone else is standing there when you show or scan the QR code, they could pair first. Pair in private, the same way you'd protect any other one-time code.
- **Confirming a config-scanner suggestion you didn't actually read.** The scanner only ever produces *suggested* bindings requiring your explicit confirmation — but if you confirm without reviewing them, you've accepted whatever the scanner guessed. Review the checklist before confirming.

## Design choices that back this up

- No custom cryptography: TLS for the transport, SHA-256 for fingerprints/checksums/secret-hashing — all standard, widely-reviewed primitives, no project-specific crypto.
- No keylogging: the agent only ever sends synthetic input in response to the phone's button presses; it does not read or record anything you type on the PC's own physical keyboard.
- No telemetry, accounts, or cloud dependency of any kind.

If you find a real security issue, please report it privately to the project owner rather than opening a public issue, so it can be fixed before anyone else can exploit it.

## PC control of the phone

Input goes to the phone only over the paired TLS connection, only after the PC owner accepts the screen view, and is applied only while sharing is on and the phone user has enabled the accessibility service. Password fields are not typed into.
