# Windows dashboard: Profiles

Where you manage the saved sets of key bindings — one profile per game, typically.

**What's here:**
- A list of your profiles, with the one currently active marked.
- **Activate** — makes a profile the one your phone's button presses are translated through right now.
- **Import / Export** — share a profile as a `.json` file, or bring in one someone else made.
- **Duplicate** — copy a profile under a new name, useful as a starting point for a similar game.
- **Delete** — permanently remove a profile.
- Each binding inside a profile shows a confidence label: **Verified** (you confirmed it works), **Suggested** (the config scanner guessed it), or **Needs verification** (captured by the wizard but not yet confirmed). Nothing is ever labeled "Detected" — a binding is never treated as certain until you've actually confirmed it.

**Things to know:**
- A handful of generic built-in profiles are included as starting templates — they are **not** verified for any specific real game, just reasonable common-sense defaults you can edit.
- The PC can automatically switch to a different profile when a different game's window comes to the foreground, and switches back to "no game" when that window closes — but it will never override a profile you picked by hand.
- To actually create or change bindings, use the [Key Capture Wizard](windows-wizard.md) or the [Config Scanner](windows-scanner.md) — this screen manages whole profiles, not individual bindings.
