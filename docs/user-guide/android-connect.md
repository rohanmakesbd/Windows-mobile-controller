# Android app: Connect

Where you pair with, and connect to, a PC running Universal Gamepad.

**What's here:**
- A **scan QR code** view (uses your camera) for the code shown on the PC's [Home](windows-home.md) screen.
- An **enter manually** option, for when your camera can't read the code — type in the same details shown as text under the QR code on the PC.
- Connection status, and a **disconnect** option once connected.

**Things to know:**
- Your phone and the PC need to be on the same Wi-Fi network.
- The first time you connect to a given PC, this is a real pairing (a one-time token is used and a new per-device secret is issued); reconnecting later to a PC you've already paired with doesn't need you to scan the code again, unless the PC "forgets" your device (see [Devices](windows-devices.md)).
- Only one phone can be actively connected at a time — connecting a second phone while one is already active will replace it.

## USB cable

Pair once by QR code. Then plug the phone into the PC, switch on USB tethering and press "Connect by USB cable". Turn mobile data off if the PC should not use it for internet.
