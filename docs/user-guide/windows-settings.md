# Windows dashboard: tray, emergency stop & diagnostics

A few small but important pieces that aren't tied to one specific screen.

**System tray:** Closing the dashboard window doesn't quit the app — it keeps running in your system tray (the icons near your clock) so a connected phone stays connected. Right-click the tray icon for **Start agent**, **Stop agent**, **Open dashboard**, and **Quit** (which actually exits the app).

**Emergency stop:** There are two ways to immediately release every held key/button:
- The **Emergency Stop** button in the dashboard.
- The **Ctrl+Alt+Pause** keyboard shortcut, which works at any time on your PC — whether or not the dashboard window is open or focused. Use this if something seems stuck.

**Diagnostics export:** If you need to report a problem, this collects relevant logs/state into a file you can share. You're always shown a preview of exactly what will be saved before it's written to disk, so you can check nothing sensitive (like a device secret) is in there before sending it to anyone.
