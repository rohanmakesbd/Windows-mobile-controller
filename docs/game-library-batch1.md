# Game library — batch 1 (50 games)

> This page records batch 1 as first shipped. Later changes, open bugs and next games are in [game-library-progress.md](game-library-progress.md).

The Games screen now has a **Game library**: a searchable list of popular
Windows PC games that support keyboard + mouse. Picking a game builds its
layout from a **genre template** (what goes where on the screen) plus that
game's own **key overrides** (its published default keys). The layout is saved
per game, so buttons you move or re-key in the editor stay with that game.

Data lives in `apps/android/app/src/main/assets/games.json`. Each entry has:
`id`, `name`, search `aliases`, `template`, `overrides` (slot → action +
button label, or `hide` when the game has no such control), `source_name`,
`source_url`, and `verified`.

**Verified rule:** `verified: true` only when the source at `source_url` was
opened and confirms the bindings the entry ships. Otherwise the app shows an
**Unverified** badge. No key binding in this batch was guessed: where published
lists disagreed with each other, the entry is unverified and the disagreement
is noted below. Only keys this app can actually send to the PC are used
(`KEY_*` from the agent's key table, left/right mouse clicks, scroll clicks,
WASD/arrow/mouse sticks) — e.g. middle-click and numpad-Enter actions exist in
some games but cannot be sent, so those slots are hidden or repurposed and the
game's own key for that function is used instead where one exists.

## The 12 genre templates

| Template | Used for | Shape |
|---|---|---|
| `fps` | Counter-Strike 2, Valorant, Apex Legends, Overwatch 2, Call of Duty: Warzone, Doom Eternal | WASD stick + fire/aim/jump cluster (from the existing shooter layout) |
| `third_person_action` | Batman: Arkham Knight, Rise of the Tomb Raider, God of War (2018), Marvel's Spider-Man Remastered, Star Wars Jedi: Fallen Order | Move + look sticks, attack/aim buttons right |
| `open_world` | The Witcher 3, Cyberpunk 2077, Red Dead Redemption 2, Skyrim Special Edition, Fallout 4 | Move + look sticks, sprint/interact/map buttons |
| `action_rpg` | Elden Ring, Diablo IV, Hades, Genshin Impact, Baldur's Gate 3 | Move/cursor + look sticks, attack/dodge/ability buttons |
| `moba` | League of Legends, Dota 2, Smite | Cursor stick, QWER-style ability buttons |
| `strategy` | Age of Empires IV, StarCraft II, Civilization VI, Total War: Warhammer III, XCOM 2 | Cursor stick, select/command clicks, group buttons |
| `racing` | Forza Horizon 5, F1 24, Need for Speed Heat, Assetto Corsa Competizione | WASD stick + boost/handbrake/gear buttons |
| `football` | EA Sports FC 25, Rocket League | Move stick, shoot/pass/sprint buttons |
| `basketball` | NBA 2K25 | Move stick, pass/shoot (numpad) buttons |
| `fighting` | Street Fighter 6, Tekken 8, Mortal Kombat 1 | WASD stick, six attack buttons |
| `platformer` | Hollow Knight, Celeste, Ori and the Will of the Wisps, Cuphead, Dead Cells | Arrow/WASD stick, jump/attack/dash buttons |
| `survival_crafting` | Minecraft: Java Edition, Terraria, Rust, Valheim, Subnautica, ARK: Survival Ascended | Move + look/cursor sticks, use/sprint/inventory buttons |

## The 50 games and their sources

Full per-game overrides are in `games.json`; the source for every entry is
stored next to it as `source_name`/`source_url`. In short:

- **FPS:** Counter-Strike 2 (keyboardista guide), Valorant (setup.gg default
  keybinds), Apex Legends (EA official help), Overwatch 2 (HyperX controls
  guide), Call of Duty: Warzone (**unverified** — guides disagree on melee and
  lethal-equipment keys; shipped bindings avoid those), Doom Eternal
  (Shacknews PC keybindings).
- **Third-person action:** Batman: Arkham Knight (official Steam PC manual),
  Rise of the Tomb Raider (Feral official manual), God of War 2018
  (StrategyWiki Windows controls), Marvel's Spider-Man Remastered
  (Magic Game World default PC controls), Star Wars Jedi: Fallen Order (**unverified** —
  lists disagree on Force Attack/interact keys).
- **Open world:** The Witcher 3 (CD Projekt Red official PC manual),
  Cyberpunk 2077 (Magic Game World hotkeys, corroborated by KeyBindr),
  Red Dead Redemption 2 (**unverified** — secondary lists vary; only widely
  agreeing core bindings are shipped), Skyrim Special Edition (UESP Wiki),
  Fallout 4 (GameFAQs PC guide).
- **Action RPG:** Elden Ring (**unverified** — the game changed some PC
  defaults in a later update, so launch bindings are flagged), Diablo IV
  (Diablo IV wiki controls), Hades (Neoseeker preset controls), Genshin Impact
  (Game8 controls list), Baldur's Gate 3 (BG3 wiki controls).
- **MOBA:** League of Legends (League Wiki, Click-to-Move defaults), Dota 2
  (KeyBindr default hotkeys from the game), Smite (Official SMITE Wiki).
- **Strategy:** Age of Empires IV (Xbox Wire official hotkeys), StarCraft II
  (Blizzard official controls guide), Civilization VI (ShortcutPosters default
  keybinds), Total War: Warhammer III (keys read from the game's files by
  twdatabase), XCOM 2 (Feral official manual).
- **Racing:** Forza Horizon 5 (Magic Game World PC controls), F1 24 (DefKey
  default PC controls), Need for Speed Heat (EA official text manual),
  Assetto Corsa Competizione (ShortcutPosters default controls). F1 24 and
  ACC do not use WASD on keyboard, so their stick is hidden and the real
  accelerate/brake/steer keys become buttons.
- **Football:** EA Sports FC 25 (**unverified** — keyboard presets are
  described inconsistently; the mouse-movement preset is shipped),
  Rocket League (**unverified** — Liquipedia's keyboard defaults conflict with
  other published lists).
- **Basketball:** NBA 2K25 (official 2K PC manual). Sprint is Numpad Enter in
  this game, which the PC agent cannot send, so there is no sprint button.
- **Fighting:** Street Fighter 6 (ShortcutPosters, sourced from Capcom's
  manual), Tekken 8 (**unverified** — published PC keyboard lists are thin),
  Mortal Kombat 1 (SteelSeries PC controls overview).
- **Platformer:** Hollow Knight (Hollow Knight Wiki), Celeste (Magic Game
  World default binds), Ori and the Will of the Wisps (Frondtech PC keybinds
  list), Cuphead (Cuphead Controls wiki), Dead Cells (official Dead Cells
  Wiki).
- **Survival/crafting:** Minecraft: Java Edition (Minecraft Wiki), Terraria
  (Official Terraria Wiki), Rust (KeyBindr/Keymap default controls), Valheim
  (Valheim Wiki), Subnautica (Subnautica Wiki key bindings), ARK: Survival
  Ascended (**unverified** — lists disagree on crouch/inventory keys).

42 games are verified, 8 are unverified (badge in the app):
Call of Duty: Warzone, Star Wars Jedi: Fallen Order, Red Dead Redemption 2,
Elden Ring, EA Sports FC 25, Rocket League, Tekken 8, ARK: Survival Ascended.

## Skipped in batch 1

These were considered and deliberately left out because their default PC
controls could not be confirmed from a source that was opened:

- **eFootball** — no reliable published list of the native Windows keyboard
  defaults was found (the lists found describe emulator/mouse-mapping presets
  or console controls, not the game's own PC defaults).
- **Grand Theft Auto V / GTA V Enhanced** — the PCGamingWiki page shows the
  keyboard layout only as an image, with no text bindings to confirm against.
- **Gran Turismo 7** — no native Windows PC version.
- **Fortnite** — default building/edit binds are extensive and scene-specific;
  deferred to a later batch that can verify them properly.

## Notes and limits

- A template has a fixed number of buttons, so an entry ships the game's most
  important bindings; less-used keys (emotes, photo mode, radio commands …)
  are omitted rather than invented. The editor can add/re-key any button, and
  the phone's built-in keyboard mode is still there for menus and chat.
- Combination inputs (e.g. Valheim's block + Space dodge roll, Tekken's
  two-button Heat Burst, Street Fighter's simultaneous-press Drive moves in
  Classic mode) cannot be sent by a single button; the single-key defaults
  are shipped instead, or the slot is hidden.
- To grow the library toward 1000 games: add one JSON entry per game (new
  template only if a genuinely new shape is needed), with overrides taken
  from the game's official manual/support page first, PCGamingWiki or another
  wiki second, and `verified: true` only after opening that source.
