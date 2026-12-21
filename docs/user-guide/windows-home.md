# Windows dashboard: Home

The first screen you see when you open Universal Gamepad on your PC.

**What's here:**
- A **Start/Stop** button for the agent (the part of the app that actually listens for your phone). Starting it is what makes the QR code and pairing possible.
- A **QR code**, generated fresh each time you start the agent, that your phone scans to connect. Underneath it, the same information is shown as plain text, in case your phone's camera can't read the code.
- **Connection status**: whether a phone is currently connected, and if so, which game and profile is currently active.

**Things to know:**
- Starting the agent doesn't require a phone to already be nearby — it's safe to start it ahead of time and connect later.
- Stopping the agent immediately disconnects any connected phone and releases every held key, the same as the emergency-stop hotkey would.
- The QR code changes every time you start the agent (it contains a fresh one-time pairing token), so an old screenshot of it won't work for a new session.
