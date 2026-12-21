# Windows dashboard: Config Scanner

Looks inside a game's own settings/config files for key bindings it already has, so you don't have to re-enter them by hand.

**How it works:**
1. Pick the game's installation or config folder.
2. The scanner reads common config file formats (`.ini`, `.cfg`, `.txt`, `.json`) inside that folder and produces a checklist of **suggested** bindings — it does not read every possible format (for example, XML or a game's own custom binary save format aren't supported).
3. You review the checklist and uncheck anything you don't want.
4. Only after you press **Confirm** do the checked suggestions become an actual saved profile.

**Things to know:**
- Everything the scanner finds is a *suggestion*, never applied automatically — review the checklist before confirming.
- If the scanner can't read a game's config format, it simply won't find anything there; use the [Key Capture Wizard](windows-wizard.md) instead for that game.
- The scanner only ever looks inside the one folder you pick — it doesn't search your whole PC.
