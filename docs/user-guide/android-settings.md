# Android app: Settings

General app settings and update management.

**What's here:**
- **Check for updates** — checks this project's GitHub releases for a newer version, and if one exists, downloads it.
- Connection/app preferences.

**Things to know:**
- Before prompting you to install an update, the app verifies the downloaded file's checksum and confirms its package name and signing certificate match what's already installed — so a corrupted or tampered-with download is rejected automatically.
- Even after that check passes, the app never installs anything by itself — it hands off to Android's own system installer, and you always have to confirm the install yourself on that screen. This can't be changed, by design.
- Since this app isn't on the Play Store, your phone will ask you to allow installing from this source the first time — that's expected.
