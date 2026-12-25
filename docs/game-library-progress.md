# Game library — progress

Update this file at the end of every library session.

## Rules

- Never invent a key binding. Open a source and store its URL (`source_url`, `more_sources`, `tilt.source_url`).
- `verified: true` only when the sources confirm every binding **and** no core action is missing.
- Mobile games played on a PC emulator set `emulator` (e.g. `BlueStacks`).
- Keyboard-steered racers set `tilt`; a game without it gets no tilt button.
- Two keys pressed together use `keys` in the override, e.g. `["KEY_LSHIFT", "KEY_I"]`.

## Last session (2026-12-25)

No games added and no game bugs fixed: the session could not open any source page (web search was off).
The real connection error now shows on the Connect screen. Turn on web access before the next library session.

## Games done: 51

**Verified (37):** DOOM Eternal, Batman: Arkham Knight, Rise of the Tomb Raider, God of War (2018), Marvel's Spider-Man Remastered, Cyberpunk 2077, Skyrim Special Edition, Fallout 4, Diablo IV, Hades, Genshin Impact, Baldur's Gate 3, League of Legends, Dota 2, Smite, Age of Empires IV, StarCraft II, Civilization VI, Total War: Warhammer III, XCOM 2, Forza Horizon 5, F1 24, Need for Speed Heat, Assetto Corsa Competizione, NBA 2K25, Street Fighter 6, Mortal Kombat 1, Hollow Knight, Celeste, Ori and the Will of the Wisps, Cuphead, Dead Cells, Minecraft: Java Edition, Terraria, Rust, Valheim, Subnautica.

**Unverified (14):** Counter-Strike 2, Valorant, Apex Legends, Overwatch 2, The Witcher 3 (missing actions, below); Call of Duty: Warzone, Star Wars Jedi: Fallen Order, Red Dead Redemption 2, Elden Ring, EA Sports FC 25, Rocket League, Tekken 8, ARK: Survival Ascended (sources disagree); Free Fire (see below).

"Verified" here is about sources only. No layout has been confirmed on a real phone and PC.

## Known bugs

| Game | Problem |
|---|---|
| Overwatch 2 | No E (Ability 2) |
| Valorant | No Q, E, C, X (abilities and ultimate) |
| Apex Legends | No Q (tactical) and Z (ultimate) |
| Counter-Strike 2 | No B (buy menu) |
| The Witcher 3 | No Left Alt (dodge) |
| Free Fire | BlueStacks shows several key names only as pictures, read here from their file names and the Japanese page. Check them in BlueStacks' Controls editor, then set verified |
| All batch 1 games | Not re-audited for missing core actions. F1 24, Assetto Corsa Competizione and Smite were marked verified while missing some, so others may be too |
| Smite | The official wiki page could not be opened directly (read through a search excerpt). It does not show WASD, Space or mouse look; those come from `more_sources`. Qnnit lists old relic keys and is used for mouse look only |

Layouts saved by a build older than the catalog stamp are never replaced, because they may hold edits. Use **Edit → Reset** on such a game to get the new defaults.

## Next 10 games (bindings not researched yet)

1. PUBG: Battlegrounds
2. Fortnite
3. Grand Theft Auto V (needs a source with the keys as text)
4. Rainbow Six Siege
5. Marvel Rivals
6. Roblox
7. Stardew Valley
8. PUBG Mobile (emulator)
9. Call of Duty: Mobile (emulator)
10. Mobile Legends: Bang Bang (emulator)

Fix the open bugs above before adding these.
