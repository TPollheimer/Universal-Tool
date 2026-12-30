# Universal Tool: notes for Claude

Client-side Fabric mod for Minecraft **26.2 and 26.3** by TPollheimer. GPL-3.0. Mod id `universal-tool`, package `at.tpollheimer.universaltool`, commands `/ut` and `/universaltool`.

It was split off from [Greenhouse Tool](https://github.com/TPollheimer/Greenhouse-Tool) on 2026-12-24. Greenhouse Tool keeps everything about the greenhouse and is worked on in a different chat: **don't change that repo from here.** Each mod has its own copy of the look (themes, `Painter`, `Hits`, `compat`), on purpose.

README.md describes the features for players. This file is what you need to work on the code.

## Rules from the owner

- **Stay inside Hypixel's rules.** The mod never plays for the user: no clicks, movement, macros or automation, and no extra packets. A mouse button gets one action, never a sequence.
- **Test before releasing.** Write a test that shows the bug or the feature, get CI green on both versions, and look at the screenshots.
- **Linux, Windows and macOS.** Everything in the mod should work on all three where possible. The owner tests on Linux only: mark what nobody has tried on the others as untested, and let players report problems.
- **Only two mice can be tested:** the owner has the ROCCAT Kone Aimo Remastered and the Turtle Beach Kone II Air. A driver for any other mouse is experimental: say so on the screen and in the README, and offer the report button there.
- **Keep it small.** Support many mice "without taking up too much space, storage or memory".
- **Mice:** only write to a mouse whose protocol is known. For any other mouse, show its name and read-only details and send it nothing. Never write firmware.
- Don't run downloaded third-party code. Read its source and write your own byte tests. Credit protocol sources in the README and check that their license fits GPL-3.0.
- No brand logos in the mod.
- Pictures: the icon (`assets/universal-tool/icon.png`) was drawn for the mod. The README's universe picture is Pablo Carlos Budassi's free Wikimedia Commons version (CC BY-SA 3.0): keep the credit, and don't use his other versions, which may not be free.
- Never ask for or type passwords. Microsoft sign-in is the device-code flow only. Never commit or print `accounts.dat`, `accounts.key` or tokens.
- The owner's setup: Linux, Prism Launcher, Zoomify (key C), Skyblocker. Explain things in plain words and keep answers short.

## State

**1.4.0 was released on 2026-12-29** (search over all mods' settings, settings saver, low health warning). 1.4.1 is next (more readers). Since 2026-12-25 everything is on `main` (the owner agreed), and **releases are made from `main`**: GitHub picks it by default. Work on another branch has to be merged into `main` before a release. A release only gets jars when its tag is new: delete the old tag too before making it again.

| Feature | Checked how |
|---|---|
| Settings of all mods (`/ut mods`), new in 1.4.0 | In-game test with the real Zoomify (YACL) and stand-ins for SkyHanni, Odin, SBO, NoFrills and SkyOcean's library, written from their source. On the owner's 26.2 pack all of these read their real mods (2026-12-29: 6379 settings of 26 mods, Skyblocker and Butcher too). **Changing and saving in the real mods isn't confirmed.** The 1.4.1 readers (MidnightLib, blade-addons, NoammAddons) only know stand-ins so far. |
| Settings saver (`/ut keep`), new in 1.4.0 | Unit tests (Linux, Windows, macOS) and an in-game test of its screens. **Not tried with a real modpack change.** |
| Low health warning (`/ut health`), new in 1.4.0 | Unit tests and an in-game test. It takes the hearts' share of the maximum; **not confirmed on Hypixel**. |
| Mouse settings, ROCCAT Kone Aimo Remastered (`1e7d:2e2c`), Linux | Byte tests and a fake device. On the owner's real mouse: reading and the backup work. **Writing to a real mouse has not been confirmed.** |
| Mouse settings on Windows and macOS | **Untested with a mouse**, and the screen says so. CI runs the system calls there (listing devices, opening one that's gone). |
| Etherwarp zoom, works together with Zoomify | In-game test with the real Zoomify. Not confirmed on Hypixel. |
| Route recorder (`/ut record`), new in 1.2.0 | Unit tests, an in-game test, and the owner's first recording on Hypixel (26.2, with the real Waypointer route). Hits and tree gifts work on Hypixel since 1.2.1; mana still doesn't show up. |
| Cutting line (`/ut line`), new in 1.3.0 | Unit tests and an in-game test (what you look at is under the crosshair). The owner likes how it looks on Hypixel; the first fig got his own way in 1.3.1. |
| Tree helper (`/ut tree`), new in 1.3.0, mangroves and figs | Unit tests, an in-game test, and five of his recordings played through `TreeWatch`: 8 "go back" on mangroves (5 never gave a gift, 3 he finished later), 19 on figs (16 visits: 14 never gave a gift, 2 he finished later). "Go back" confirmed by the owner on Hypixel. |
| Cursor in the middle when a menu opens | In-game test, with and without the fix. **The owner reported it broken on 2026-12-26** (in the middle until he moved, then where it was before); fixed in 1.3.1 for 26.2 on Linux, not confirmed yet. |
| Account switcher, server packs stay loaded | Moved over unchanged from Greenhouse Tool |
| Gemstone cat and drop montage (`/ut meme`) | Moved over from Greenhouse Tool 1.21.1. Unit tests and an in-game test with made-up clips. Not confirmed by the owner. |
| Taking settings over from Greenhouse Tool | Unit tests |

## Next task: many mice

The owner decided:

- Brands: Logitech, Razer, SteelSeries, more ROCCAT / Turtle Beach, and as many other big ones as fit.
- Systems: Linux, Windows and macOS.
- USB access: **no library**. Call what each system already has (hidraw, `hid.dll`, IOKit) through Java's FFM.
- A mouse without a driver: name it with a warning, show read-only details, and offer "Report on GitHub" (opens a prefilled issue, the player submits it).
- The same screen for every mouse. Changes to the screen itself come later.

Suggested order:

1. **A general driver interface: done.** See "Mouse drivers" below.
2. **USB access on Linux, Windows and macOS: done**, without a library.
3. **Find every mouse: done** (USB and Bluetooth).
4. **Drivers, one brand at a time.** Places to read (check the license of each first): libratbag and Solaar (Logitech HID++), OpenRazer (Razer), rivalcfg (SteelSeries), libratbag for others. Start with DPI and polling rate, then lighting, then buttons.
5. **Permissions.** On Linux each vendor needs a udev rule; the screen already shows and copies one. On Windows, check whether the vendor's own app holds the device.

Known about the Turtle Beach **Kone II Air** (model MWBB0009), dongle `10f5:5007`, from issue #1:

- Interface 0 is a boot keyboard, 1 the mouse. Interface 1 also has a 63-byte feature report `03` (page FF00), input `01` with 5 extra vendor bytes and input `06` (7 bytes, FF02). Interface 2 (FF02, no report id) has 8-byte input, output and feature reports.
- The settings most likely travel through feature `03` on interface 1 or through interface 2. What the bytes mean isn't known, so nothing is sent.
- It isn't any of the related protocols: Vulcan II (features `04` to `13`, page FF01), Kone Pro Air (64-byte output reports without an id, page FF00), Kone Aimo (features `04` to `0E`). OpenMouse-Project/mouse-protocol (AGPL-3.0) doesn't have it either.
- **To do, put off by the owner on 2026-12-25:** first look at the mouse's details when it's plugged in by cable (it may have another USB id). Then a USB capture of Swarm II (Windows, or a Windows VM with the dongle passed through and usbmon/Wireshark on Linux), one setting changed at a time.

## Code map

`src/` is shared. `versions/<mc>/` holds what differs per Minecraft version: `compat/Gfx`, `BaseScreen`, `Platform`, `Sessions`, and `mixin/MinecraftAccessor`.

| Where | What |
|---|---|
| `UniversalTool` | Start, commands, key, tick |
| `config/ModConfig`, `util/Migration` | Settings, and taking them over from Greenhouse Tool once |
| `mods/`, `ui/ModsScreen` | The search over all mods: `ModList` (finds and searches), `Setting`, `ModEntry`, one `*Adapter` per kind of mod, `Reflect` |
| `keep/`, `ui/KeepScreen` | The settings saver: `EarlyStart` (pre-launch), `Keeper` (decides), `SettingsStore` (zips), `KeepState` (`keep.json`). No Minecraft classes |
| `mouse/` | `MouseService` (one worker thread, states), `MouseDriver` / `MouseCaps` / `MouseProfile` (the general interface), `MouseDrivers` (the list of drivers), `AimoDriver` (the Kone Aimo behind it), `KoneAimo` (its reports), `AimoSettings` / `AimoButtons` (reports to and from bytes), `HidSystem` / `HidDevice` with `LinuxHid`, `WindowsHid`, `MacHid`, `Os`, `MouseFinder` (all mice), `MouseReport` (issue links), `FakeAimo` (tests) |
| `zoom/` | `EtherwarpZoom`, and `ZoomMath` (no Minecraft classes, so unit tests can load it) |
| `record/` | `Recorder` (watches the game), `RecordLog` (writes the file, counts warps; no Minecraft classes), `Waypointer` (reads its route through its public API by name, no dependency) |
| `health/` | The low health warning: `HealthWatch` (when, no Minecraft classes), `LowHealth` (shows it) |
| `line/` | The cutting line: `LineFile` (reads the file, no Minecraft classes), `CuttingLine` (draws) |
| `tree/` | The tree helper: `TreeWatch` (counts, no Minecraft classes), `TreeHelper` (reads the game, shows text) |
| `util/CursorCenter` | Holds mouse movement off for 2 frames, at most 50 ms |
| `meme/`, `mixin/HudMixin` | `GemstoneMeme` (triggers, drawing), `DropText` (reads drop messages), `FrameClip` (your own clips); `HudMixin` hides the HUD during the montage |
| `packs/`, `accounts/`, `theme/`, `ui/` | Server packs, accounts, themes, screens |

### Settings of all mods

- The owner asked for it on 2026-12-29 after seeing One For All (MIT). Its readers are copied almost unchanged (commit in the first line of each file), so its fixes can be taken over. Its big menu, tracker and sharing are left out on purpose: keep it small.
- Everything goes through reflection, never a compile-time link. A reader that throws only costs that one mod.
- Odin's `saveConfigurations` is gone in its current source, so we save each of `ModuleManager.configs`. One For All (559a939) didn't have that yet.
- **SBO warns about bans before it turns some settings on (`warning`, `risk`).** Those stay "Open" here. Check for the same in every mod you add.
- Buttons of other mods aren't pressed from here: they can reset or delete things.
- **NoammAddons:** its "cheat" build plays for you. The reader checks `NoammAddons.isCheat` and gives that build only an "Open" button: keep it that way. The owner uses the "legit" build since 2026-12-29. (`AutoSessionIdStealer` in its source is a joke: it only shows a picture.)
- Enhanced Storage's `layoutDensity` changes other settings through its own menu, so it stays "Open". blade-addons is read from its menu's widgets, built but never shown.
- `ModList.ELSEWHERE`: mods without a menu to open, with where their settings are.
- **Search by meaning** (`WordSearch`, no Minecraft classes; asked for on 2026-12-30): exact hits come first, then "Similar". Similar words are in `search-words.txt`, one group a line. Checked with 44 player-like questions against 5595 names and descriptions taken from the mods' sources: 40 have the right setting in the first 5 (22 of 24 for those not used while tuning), the exact search finds 1. His example "new chat line, jumps back down" has no such setting in any mod it can read.
- NoFrills' menu widgets don't say which setting they change, so only its features can be switched.
- The stand-ins in `src/gametest/java` (`at/hannibal2`, `com/odtheking`, `net/sbo`, `nofrills`, `com/teamresourceful`) have the real names, because the readers look classes up by name.

### Settings saver

- Mods keep settings in memory and write them when the game closes, so a copy can only be put back in `preLaunch`. Mods that read their file in a mixin plugin (Sodium's mixin options) are even earlier: those take one more start.
- While the question is open nothing is saved, or the new pack's settings would push his out.
- "Changed" means two or more mods' files differ from the last clean end, not counting files written within a minute of it. After a crash it doesn't ask.
- Never copied: names with account, token, session, credential, password; `keep.json`; repos and caches; `fabric_loader_dependencies.json` (would break a newer pack).

### Memes

- The sound names stay `greenhouse_tool:meme.x`: the owner's resource pack and his clips' `.json` files use them.
- `GemstoneMeme.elsewhere()`: while an installed Greenhouse Tool still has its own `GemstoneMeme` class, this mod leaves gemstones and drops to it. Without that, both would play.
- The files in `meme/` are copied once (`importedMemeFiles`), so a clip deleted here doesn't come back.
- **Never put the owner's meme files (clips, sounds) in the repo.** Tests make their own.

### Route recorder

- **Why:** the owner wants to know what costs him time when foraging fig trees on Galatea (warping with etherwarp between Waypointer waypoints). He sends a recording, you analyse it, then he decides what gets built. A better route drawn as a line is an idea for after that.
- The file starts with a legend of its lines. The recorder only watches; keep names, chat text and server addresses out of it. The one exception is a tree gift's hover text (the player's own rewards).
- Tree gifts are a good part of the profit, so the owner wants them analysed: gifts per lap, his share of the cut, number of rewards. The message reads "Fig Tree Gift", "You helped cut 100.0% and gained 4 rewards!".
- Messages are read in `ALLOW_GAME`, in a phase before all other mods. If any mod returns false there, `MODIFY_GAME` and `GAME` never run, and Skyblocker or a chat mod may do that.
- First recording (2026-12-26, 3 minutes, another player in the lobby; the file isn't in the repo). Fig logs are `stripped_spruce_wood`. What it showed:
  - A tree falls completely once about 85 % of its logs are cut. Logs fall at about 40 a second whether he holds the mouse or not, and go on falling after he warps away. Too few hits and it stalls.
  - A cut tree starts growing back after about 85 s and is whole after about 93 s. His lap took 92 s: 43 s holding, 39 s between trees, 10 s going up the same tree.
  - Etherwarp clicks to warp: about 0.2 s. (The idea that moving causes the misses was wrong, see the second recording.)
  - Waypoint 17: over 2 s of falling and walking from the landing spot to the trunk, both laps.
- Second recording (2026-12-26, 8 minutes, 4 full laps of 17 to 19 trees, stopped because his soulflow ran out):
  - Laps took 99 to 117 s, 106 on average: 57 s holding, 39 s between trees, 10 s going up the same tree.
  - **Misses are aim after all:** on a block he lands on regularly (or the exact waypoint), 71 of 72 etherwarps worked. One block beside it, 16 of 28 failed. 28 misses, about 0.75 s each. Many are at 4 to 15 blocks, where the zoom doesn't start by default.
  - Trees of about 300 logs, cut from two places, were held for about 3.2 s in all. Trees of about 190 logs, cut from one place, for about 3.6 s, those of 104 logs for about 2.7 s. So the one-place trees are probably held too long; he hasn't tried shorter holds yet.
- From a guide on the foraging Discord (sent by the owner on 2026-12-26): farm the 11 big figs first; add medium ones only once the big ones are always grown back, small ones last. With 400 Sweep one hit clears a whole branch. Keep the branch you stand on until the end, and finish facing the next tree.
  - The guide is older than the Torrhus Canyon update (0.27, 2026-08-04): **3 of the 11 big figs are under a Tree Protection Order and can't be cut, so 8 are left**, and he cuts all 8 (checked: Hypixel forum, wiki, and his recordings). The protected ones, from his third recording, are near (-604, 114, 10), (-733, 123, 39) and (-662, 117, -81). Leave them out of any route.
  - A hit cuts **20 fig logs at most**, reached at about 300 Sweep. He has 721 (about 800 to 900 on a tree), so more Sweep doesn't help on figs, Fortune does. Hitting branches while the trunk still stands halves it. The chat says so per hit: "Sweep: 806.42, 20.0 logs (-50%) -> 10.0 logs"; the recorder writes `S` lines from 1.2.1 on.
  - So a tree of 300 logs needs about 13 hits, 190 about 9, 104 about 5 (for 85 %). On trunks he does about 4 hits in 0.64 s.
  - His stats (2026-12-26): Foraging Fortune 1303, Fig Fortune 261, Timber 1.32 %. His "Early Bird" perk gives +100 Fortune for the first 250 trees a day.
  - His lap is 8 big trees, about 8 of 190 logs and 2 of 104. That fits the time the trees need to grow back. Whether the 2 small ones are worth it depends on the tree gifts: needs a recording with 1.2.1.
  - The recorder doesn't see stats menus; he tends to assume it does. Ask for a screenshot.
- **The zoom makes his aim worse at short range:** he tried a minimum distance of 4 blocks and went back to 20 (2026-12-26). Don't suggest zooming for close warps again. A marker that shows whether you can land on the block you aim at was offered, not decided.
- Third long recording (2026-12-26, 1.2.1, 9 minutes, 4.8 laps, 80 trees, **no line: the one to compare with**):
  - Laps 101 to 112 s, 107 on average. Rewards follow the size of the tree: per gift about 1000 / 600 / 300 Foraging Experience for about 300 / 190 / 104 logs. All rewards dropped by about a third at 5:18: his first 250 trees of the day were used up (he confirmed it). The bonus counts trees, not logs, so small trees waste it. Compare rewards only between recordings on the same side of the 250.
  - About 11 `S` lines per tree whatever its size: Hypixel stops showing them, so they can't be used to count hits. 11 % of them were halved, so the wrong order isn't a big problem.
  - Mana is still missing (no `M` lines). Hypixel sends "You helped cut" twice per gift.
  - First tree, waypoints 1 and 2: held 0.55, 0.70, 1.05, 0.81 s at the trunk and 2.34, 2.20, 2.30, 2.45 s on the branch; from first hit to gift 5.7, 5.1, 5.2, 4.9 s.
- Fourth long fig recording (2026-12-26, 20:06, mod 1.3.0 with line and tree helper, 10 minutes, 88 gifts):
  - 5 of 88 trees stayed standing (17 of 98 at noon). But 8.8 gifts a minute against 9.0, laps of 119, 122 and 138 s against 110: going back to a tree 40 to 80 blocks away cost 8 to 11 s, and he was trying things out.
  - He cares about **profit, not speed**. Gift rewards an hour, both after his first 250 trees: Foraging Experience 288k (noon 293k), Tender Wood 2934 (3013), gifts 528 (546): a tie. First half 307k with 1 "go back", second half 269k with 6. Fig Logs with Fortune and coins aren't in the recording; his HUD shows a Fig Log number, ask for it before and after.
- He doesn't want a goal counter (2026-12-26). He asked for SkyOcean's craft helper: about 4000 lines of Kotlin with several libraries, MIT code; suggested to use SkyOcean next to this mod.
- **The cutting line** (`line/`, new in 1.3.0, picked by the owner on 2026-12-26): standing at a spot, he wants to see **where to aim** and in which order. `LineFile` reads `cutting-lines.txt` (spots with aim points), `CuttingLine` draws them on the HUD through the camera's matrix. His own file in `config/universal-tool` replaces the mod's, so new trees can be sent to him as a file.
  - So far: all 19 figs of his route (one spot for the trunk, one for the branches) and the two giant mangroves (top, trunk, roots). Next: compare with a recording made with the lines, then his other 10 mangroves, which need his own way too.
  - How the figs were made (2026-12-26): hits recognised from both long recordings, only laps where the tree fell; branch logs he hits in at least 60 % of them, in the order of the lap that has most; then more points until a simulation (20 logs a hit) takes as much as his own hits. His order is the same in 74 to 100 % of the pairs. At waypoint 8 the tree stood in 5 of 10 laps, so it has more points than he hits.
  - He likes seeing one part at a time. The points have to be **his way of cutting**, or the tree doesn't fall: take the logs he hits in every lap (a log that goes while he aimed at it 100 to 300 ms before, with the left button down), not the ones with an `S` line only.
  - The line itself is fixed, the same every lap: no moving the mouse, no clicking, no distance numbers. Off by default. Live signals are the tree helper's job (he decided that on 2026-12-26). He knows Hypixel hasn't approved lines in the world.
  - Lines between waypoints aren't needed: Waypointer has them (route lines, off by default).
- **The tree helper** (`tree/`, asked for by the owner on 2026-12-26: "leave now", "you forgot the top", "go back"). He sees it as the chat's numbers made visible. It only shows text, and it's off by default.
  - The rest of a tree falls at once at 85 % of its logs. Hypixel shows that as 100 % above the tree ("FIG TREE 79%" was 67 %), and so does the mod. Its own percentage is off by default for that reason, and because it covered Waypointer's arrow.
  - **"You can leave" was in 1.3.0 and is gone in 1.3.1:** he found it too late or wrong. Checked on 186 fig visits: early enough to help (about 1 s), it was also shown at 19 of the 20 trees that stayed standing. He knows by himself after how many branches to go. Don't bring that way back.
  - **"Next tree"** (1.3.1, his idea of 2026-12-26: check off the stem and the branches he hits). Every hit, also those the chat no longer shows, takes 20 logs that spread from the log he hit; it shows once that makes 88 % of the tree. Just counting branches doesn't tell fallen and standing trees apart. In his six recordings: shown at 76 of 314 trees, about 1 s before the gift, and at none of the 34 left standing. At 86 % it's shown more often but wrong at 5. Knowing all hits (afterwards) would allow about 40 %: the live recognition of hits is the weak spot.
  - He says "go back" fits very well (2026-12-26). Since 1.3.1 it weighs size against distance (his idea):
    - Cost, measured at 10 trees he went back to: about 5 s plus 0.08 s a block (6 s at 20 blocks, 9 at 45, 11 at 75).
    - Worth: a gift grows with the size (fig: 2.35 Foraging Experience a log after the first 250 trees), and a second of a normal lap brings 32.5 logs of tree (fig) or 20 (mangrove). So figs of 300 logs are worth it up to about 50 blocks, 190 hardly ever, 104 never; mangroves of 170 up to about 40, giants always.
    - It counts the gift only. The logs he already cut are his either way, so for logs alone (his mangrove goal) going back is worth less than this.
  - Figs are the mirror of mangroves: the trunk first, and a branch counts half while any of the trunk stands. They have no roots. Hypixel stops showing hits after 11 per fig.
  - A tree gift with no tree seen falling is for the tree he left (it fell out of sight).
  - In his fig recording 80 gifts came from about 98 trees he had cut more than 60 % of. Many stood at 84 %, one or two logs short: worth telling him, it's more than aim or order cost.
  - Don't mark the leftover logs in the world: it would show blocks through others.
- **Mangroves** (he switched to them on 2026-12-26 after fig). From a Discord guide he sent, checked against the wiki:
  - Order: branches from the top, then the trunk, then the roots; the wrong order halves the logs. Toughness 25 for branches, 50 for trunk and roots. Logs break in one hit from about 455 Sweep (branches) and 909 (trunk and roots). Up to 20 logs a hit only at about 1055 Sweep, so here more Sweep does help.
  - A gift is 20 Heart of the Forest XP, fig 10. The guide's "fig is better in every metric" is older than the Torrhus Canyon prices; compare with his own recordings.
  - What he's after (2026-12-26): 1,638,400 Mangrove Logs for 4 Wolfhound Leggings, he had 169,233. So logs per hour count here, not tree gifts. His ping was 151 ms.
  - His chat: 845 Sweep, 17 logs a hit on trunk and roots, 18 on branches; the first hit of a tree 939 Sweep, 18 to 19 logs. So he is about 64 Sweep short of breaking trunk and roots in one hit.
  - First mangrove recording (2026-12-26, 1.2.1, 4:22, 2.3 laps, his first tries on that route). Logs are `mangrove_wood`.
    - Laps of 115 s, about 11 gifts each; 170 s holding, 92 s moving. 11 of 53 etherwarps failed, again beside the waypoint block.
    - 27 % of the hits were halved (113 of 412, about 57 full hits lost; on fig it was 11 %). Mostly the first hits at E1 and E5, and the lower half of the trees at E2 and E3, while branches were left. E7 and E13: almost none.
    - A normal gift is about 2000 Foraging Experience. The two giant trees at E7 and E13 gave 4000 or 8000, for about twice the time.
  - Second mangrove recording (2026-12-26, 1.2.1, 7:39, **his own route**, 10 waypoints, 7 laps of 55 to 78 s, 55 gifts, others in the lobby):
    - 795k Foraging Experience an hour against 929k on the guide's route, or 763k against 815k without the gifts that came doubled by chance. Mangrove logs gone about the same (66k and 70k blocks an hour). Close to a tie; he prefers his own.
    - A giant gives 4000 (8000 is a doubled gift), a normal tree 2000, small ones at his waypoints 1 and 3 about 1000 to 1500.
    - Mangroves start growing back after about 40 s (at least 30), so a lap of a minute isn't too short.
    - 25 % of the hits halved, in every lap the 2nd or 3rd hit at waypoint 1 and one or two of the 3rd to 5th at 3. 26 of 98 etherwarps failed; at waypoint 6 he aims at z 32 instead of 31.
    - Suggested: add the giant at E13 (-616, 109, -53) between his waypoints 8 and 9 (44 blocks from 8). Not tried yet.
  - All mangroves he found (third mangrove recording, 2026-12-26, 3:46, every tree cut once, 20 trees; centre of the logs, number of logs, usual seconds from first log to gift):
    - Giants: (-714, 102, -52) 340, 8.6 s; (-615, 102, -57) 330, 11 s. No other giants.
    - Normal: (-671, 94, 30) 187, 5.1; (-641, 101, -66) 187, 5.5; (-704, 100, -26) 176, 5.7; (-672, 94, -10) 174, 5.0; (-642, 94, -20) 173, 7.4; (-651, 101, 53) 168, 4.7; (-732, 101, 55) 168, 7.7; (-630, 101, 76) 164, 4.5; (-591, 100, 66) 161, 4.6; (-655, 101, 90) 160, 4.8; (-728, 101, -29) 147, 5.5; (-672, 93, -33) 130, 4.7.
    - Small: (-688, 99, -48) 105; (-613, 99, 65) 104; (-715, 98, 71) 103; (-649, 99, -85) 97; (-692, 99, 52) 95; (-633, 99, 96) 87. About 3 s each.
    - The wiki has one protected mangrove, (-609, 81, 31); some protected trees there have no type.
  - **Route suggested to him** ("Mangrove Giants", 14 waypoints, 12 trees, both giants): his 10, 2, 4, 5, 6, 7, then (-704, 105, -27), (-712, 109, -53) giant, (-688, 98, -46), (-642, 103, -66), (-616, 109, -53) giant, (-657, 102, -43) pass, his 8, his 9 pass. Without his small trees 1 and 3. By a rough calculation about 5 % more logs an hour than his own, laps of about 105 to 125 s. The warps 7 to -704, -704 to the giant, the giant to -688 and -688 to -642 were never tried. Sent as JSON for Waypointer's import. He changed it, see the next recording.
  - Fourth mangrove recording (2026-12-26, 1.2.1, 7:14, **his third route**, 17 waypoints, 12 trees, both giants: the suggested trees, but after waypoint 6 giant, -688, -703, pass at (-678, 102, -26), then -642). Nobody else cut along (all gifts 100 %):
    - Laps of 114, 105 and 115 s, 2325 logs each: 73k, 80k, 73k logs an hour (blocks, without Fortune). Own route by the same count 74k, guide's 73k. So the best so far by a little; 869k Foraging Experience an hour (own 795k).
    - 27 % of the hits halved. The third lap lost its lead at the giant (-615, 102, -57): 22 of 28 halved, 16 s instead of 6 to 9. At the other giant 4 to 13 a lap.
    - 18 of 83 etherwarps failed: 7 at E9 (-703, 105, -26) from the ground at (-688, 94, -48), aiming at (-700, 103, -31) or (-702, 105, -25); 4 at E7 from the skip point, aiming at (-714, 109, -51).
    - His best time at each tree and between them adds up to about 92 s a lap (91k an hour).
  - **When a mangrove hit is halved** (fits 169 of 194 hits at the giants): the part before has to be down completely, falling included. Top: y 110 and up. Trunk: y 102 to 109. Roots: below. The top is down about 3 to 4 s after the first hit, whatever he does. In the slow visits something was left over: one log at (-616, 102, -60) halved every hit at E13 in lap 3 (16 s), and part of the top stood for 8 s at E7 in lap 1. So the forgotten piece costs time, not the early halved hits while the top is still falling.
  - The guide's route has 21 waypoints (E = etherwarp, L = land on a lily pad), y 87 to 109, about x -730 to -590, z -66 to 90.
- Aim help (slowing or moving the mouse near a waypoint, locking it) is against Hypixel's rules: not in this mod. Offered instead, not decided: keep the etherwarp zoom for half a second when the aim slips off a block, a precision key, a small crosshair while zoomed.

### Mouse drivers

- `MouseCaps` says what a mouse has; `MouseScreen` draws only that. `MouseProfile` holds the settings being changed, `MouseDriver` talks to the mouse. To add a mouse: write a driver and add its line to `MouseDrivers.ALL`.
- Every driver backs up before the first write, writes only what changed, and reads it back. Keep each model's backups in a folder of its own; the files directly in `mouse-backups/` are the Kone Aimo's.
- `MouseService.Session` and `MouseService.Profile` are the Kone Aimo's own saving and backup code. They stay there so `KoneAimoTest` runs unchanged.
- `AimoDriverTest` checks that the driver makes the same calls with the same bytes as that code. `SmallMouse` (in-game test) checks that the screen leaves out what a mouse doesn't have.
- Still written for the Kone Aimo only: the udev command, and the list of supported mice in the "not found" text. Change them with the next driver.
- Windows: mice open with no access rights (0), feature buffers are as long as the longest feature report, and one interface is split into parts (`&col01`).
- `MouseService.watch()` looks for mice every 1.5 s while the screen is open: a missing mouse counts as unplugged after two looks, the one from before connects again when it comes back, and after "Disconnect" nothing connects until the player picks one. `foundForTest` replaces the real list.
- The picker's groups come from `MouseCaps.Buttons.groups`. `KeySetups` are named single keys; the mouse only stores the key.
- When a system was tried with a real mouse, set `tested` in `Os`; the note on the screen goes away.

### Kone Aimo protocol

- HID feature reports on USB interface 0: `04` select and status, `05` active profile, `06` settings (126 bytes), `07` buttons (75 bytes, 24 slots of action, modifier, key), `0E` activate.
- Button code `48` is a Swarm macro (the owner uses it on his side buttons), `195` is unknown. The mod shows and keeps them. The macro report (`08`, 261 bytes here) isn't documented for this mouse, and older ROCCAT mice use a different size (2082), so don't write it.
- Select value `80` is settings, `90` is buttons. Status 3 means busy: wait and ask again.
- The checksum is a 16-bit little-endian sum of the bytes.
- Source: [roccat-kone-aimo-linux](https://github.com/phiph-s/roccat-kone-aimo-linux) (GPL-3.0).
- Keep the safety steps: back up all 5 profiles before the first write ever, then read back and compare after each write.

## Building and testing

Java 25, Loom 1.19. Minecraft 26.x is not obfuscated, so real class names work.

```sh
./gradlew build                      # both versions, with unit tests
./gradlew :26.3:runClientGameTest    # starts the game, screenshots
```

If the sandbox can't download Minecraft or Java 25, push and let GitHub Actions build:

```sh
gh run list -L 1
gh run watch <id> --exit-status
git fetch origin '+refs/heads/screenshots-*:refs/remotes/origin/screenshots-*'
```

The screenshots of each run are on the branches `screenshots-26.2` and `screenshots-26.3`.

Things that cost time before:

- 26.3 uses SDL3 instead of GLFW. `Platform.warpCursor` does nothing there, and shared code must not touch GLFW classes.
- The cursor under XWayland (26.2 on most Linux desktops): warping a **visible** cursor changes only what the game reads, not the real cursor. `glfwGetCursorPos` lies too, and Xvfb in CI doesn't show it. Hide, warp, wait, show: then the desktop holds the pointer. Reproduced with a small GLFW program in headless sway (`WLR_BACKENDS=headless`, `seat * pointer_constraint enable`, a virtual pointer from a client that stays connected, moving while the "menu" opens): old way 10 of 10 wrong, new way 0 of 10. Not tried on KDE or GNOME.
- `MouseHandler.onMove` has a different signature per version, so `CursorMixin` has two hooks with `require = 0`. A wrong hook there fails silently; `CursorTest` catches it.
- Open screens with `Platform.setScreen`, not `mc.setScreen`.
- `CameraMixin` must stay `@ModifyReturnValue`. Replacing the value outright broke Zoomify.
- A class that touches Minecraft can fail to load in unit tests. Keep the maths in classes of its own.
- The mixin check in `.github/workflows/build.yml` lists the Minecraft methods the mod hooks into. Update it when you add a mixin.

## Releasing

Raise `mod_version` in `gradle.properties` first. Write `RELEASE_NOTES.md` for that version (its title must be `# Universal Tool X.Y.Z`): the release job uses it as the release's text, unless the owner typed his own on GitHub. A tag `vX.Y.Z` on that commit makes CI publish the GitHub release with both jars. The commit a release is made from must not say `[skip ci]`, or GitHub skips the build and there are no jars. Pushing tags from a Claude session was refused (403), so the owner creates the release on GitHub. The tag has to match `mod_version`; `.github/check-tag.sh` stops the build if it doesn't (v1.1.0 and v1.2.0 both came out with 1.0.0 jars at first, because `main` was still the old code then).
