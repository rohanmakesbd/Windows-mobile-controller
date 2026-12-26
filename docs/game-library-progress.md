# Game library — progress

Update this file at the end of every library session.

## Rules

- Never invent a key binding. Open a source and store its URL (`source_url`, `more_sources`, `tilt.source_url`).
- `verified: true` only when the sources confirm every binding **and** no core action is missing.
- Mobile games played on a PC emulator set `emulator` (e.g. `BlueStacks`).
- Keyboard-steered racers set `tilt`; a game without it gets no tilt button.
- Two keys pressed together use `keys` in the override, e.g. `["KEY_LSHIFT", "KEY_I"]`.
- The `fps` and `open_world` templates have keyless slots (`thumb1`-`thumb5`, `left1`-`left10`, `top1`-`top8`) for a game's extra actions.

The Connect screen shows the real connection error (PR #41).

## Games done: 81

**Verified (47):** Counter-Strike 2, Overwatch 2, DOOM Eternal, Batman: Arkham Knight, Rise of the Tomb Raider, God of War (2018), Marvel's Spider-Man Remastered, Cyberpunk 2077, Skyrim Special Edition, Fallout 4, Diablo IV, Hades, Genshin Impact, Baldur's Gate 3, League of Legends, Dota 2, Smite, Age of Empires IV, StarCraft II, Civilization VI, Total War: Warhammer III, XCOM 2, Forza Horizon 5, F1 24, Need for Speed Heat, Assetto Corsa Competizione, NBA 2K25, Street Fighter 6, Mortal Kombat 1, Hollow Knight, Celeste, Ori and the Will of the Wisps, Cuphead, Dead Cells, Minecraft: Java Edition, Terraria, Rust, Valheim, Subnautica, Grand Theft Auto V, Marvel Rivals, Stardew Valley, Hogwarts Legacy, Battlefield 6, Final Fantasy XIV, Euro Truck Simulator 2, Black Desert.

**Unverified (34):** Black Myth: Wukong, Monster Hunter Wilds, ARC Raiders, Escape from Tarkov, World of Warcraft, Sekiro (reasons below); Valorant, Apex Legends, The Witcher 3, PUBG: Battlegrounds, Fortnite, Rainbow Six Siege, Roblox, PUBG Mobile, Call of Duty: Mobile, Mobile Legends (reasons below); Call of Duty: Warzone, Star Wars Jedi: Fallen Order, Red Dead Redemption 2, Elden Ring, EA Sports FC 25, Rocket League, Tekken 8, ARK: Survival Ascended (sources disagree); Free Fire; Warframe, Destiny 2, Helldivers 2, Palworld, Path of Exile 2, The Finals, Delta Force, Honor of Kings, Blood Strike (reasons below).

"Verified" here is about sources only. No layout has been confirmed on a real phone and PC.

## Open bugs

| Where | Problem |
|---|---|
| Valorant | Buy menu (B) added. Map and ping keys are still not confirmed |
| Apex Legends | No ping: EA's page gives no keyboard key for it |
| The Witcher 3 | No crossbow / quick item: it is the middle mouse button, which the app cannot send |
| Rainbow Six Siege | No primary gadget (middle mouse) and no vault (the source does not list it) |
| PUBG: Battlegrounds | No healing keys: sources disagree. Heal from the inventory |
| Fortnite | Only one page lists these defaults; other guides differ |
| Roblox | Each experience sets its own keys |
| Warframe | No heavy attack / secondary fire (middle mouse) |
| Destiny 2 | Guides disagree on melee (C or E) and interact (E or G) |
| Helldivers 2 | Guides disagree on some keys (grenade G or 4). Stratagem entry with hold button + move stick is untested |
| Palworld | No inventory, build or map key; guides disagree on picking up a Pal (F or V) |
| Path of Exile 2 | No bound skill 2 (middle mouse); skill set 2 (Ctrl+letter) is not on the pad |
| The Finals | No ping (middle mouse) |
| Delta Force | No mark (middle mouse) and no heal key (the source table shows S, which is walk backward) |
| Honor of Kings | BlueStacks shows keys only as pictures; basic attack (Space) is a third-party suggestion |
| Blood Strike | Jump and some other keys are pictures on BlueStacks; no ping (mouse wheel button) |
| Free Fire | BlueStacks shows several key names only as pictures. Its page also lists X (hold cursor) and Y (akimbo), which are not on the pad |
| PUBG Mobile, Call of Duty: Mobile, Mobile Legends | BlueStacks shows key names only as pictures. Mobile Legends has no "add skill point" key, and its basic attack key (Space) is a third-party suggestion |
| Black Myth: Wukong, Sekiro | No lock-on (middle mouse). Wukong also has no on-hand switch (mouse side buttons) |
| Monster Hunter Wilds | No slinger ammo button (middle mouse) |
| ARC Raiders | No ping (middle mouse) |
| Escape from Tarkov | No examine (middle mouse) and no quick move (Ctrl+click) |
| World of Warcraft | No mount button (no default key). F interact must be turned on in the game options |
| Black Desert, Final Fantasy XIV | The official pages could not be read, so the keys come from third-party lists |
| All batch 1 games | Not re-audited for missing core actions |
| Smite | The official wiki page could not be opened directly (read through a search excerpt). It does not show WASD, Space or mouse look; those come from `more_sources` |
| App: reconnect | Tapping Connect while a retry is pending does not cancel that pending retry, which can restart a new connection (found by reading the code, not reproduced) |
| App: mouse | The middle mouse button cannot be sent (affects the rows above) |

Layouts saved by a build older than the catalog stamp are never replaced, because they may hold edits. Use **Edit → Reset** on such a game to get the new defaults.

## Next 10 games (bindings not researched yet)

1. Dark Souls III
2. Assassin's Creed Shadows
3. Borderlands 4
4. Resident Evil 4 (2023)
5. Starfield
6. Lost Ark
7. Last Epoch
8. Brawl Stars (BlueStacks)
9. Farlight 84
10. Standoff 2 (BlueStacks)

## Session notes

### Batch 5 (2026-12-26)
- `racing_keys` gained five optional top-row slots (`top1`-`top5`) for Euro Truck Simulator 2.
- Black Desert's official wiki blocks automated reading. The FFXIV manual page redirect loops.
- The Android SDK cannot be downloaded in the session, so the Android tests run only in CI.
- Common buttons get an icon from `LibraryIcons.kt` by their exact label. New games need nothing extra; use the plain label (for example `Reload`) to get the icon. Do not copy a game's own icon art.
