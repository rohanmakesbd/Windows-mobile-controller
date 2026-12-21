# Android app: Layout Editor

Where you customize the on-screen controller's layout — what controls exist, and where they sit on your screen.

**What's here:**
- **+Button / +Stick / +D-pad / +Trigger** — add a new control of that type.
- Drag a control to move it; use its handles to resize it.
- **Undo / Redo** — step backward or forward through your recent edits. Every add, delete, duplicate, move, resize, rename, and import can be undone.
- **Import** — paste a layout as JSON text, or share a layout `.json` file into the app from a file manager or chat app (it'll show up in Android's own "Share" menu) — both end up importing the same layout.
- **Export** — share your current layout out as a `.json` file, so you (or someone else) can import it elsewhere.

**Things to know:**
- Changes here are about the *layout* (positions, sizes, labels) — what each button actually does in-game is set up on the PC side, via the [Key Capture Wizard](windows-wizard.md) or [Config Scanner](windows-scanner.md), not here.
- Importing a layout replaces your current one immediately (no separate confirmation step) — if you want to keep what you had, export it first, or just use Undo afterward.
