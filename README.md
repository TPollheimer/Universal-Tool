# Universal Tool

<p align="center">
  <a href="https://commons.wikimedia.org/wiki/File:Observable_universe_pbudassi.png"><img src="https://upload.wikimedia.org/wikipedia/commons/thumb/d/d2/Observable_universe_pbudassi.png/500px-Observable_universe_pbudassi.png" width="360" alt="The observable universe in one circle, with the Sun in the middle"></a><br>
  <sub>Picture: <a href="https://commons.wikimedia.org/wiki/File:Observable_universe_pbudassi.png">Observable universe</a> by Pablo Carlos Budassi, <a href="https://creativecommons.org/licenses/by-sa/3.0/">CC BY-SA 3.0</a></sub>
</p>

Client tools for Minecraft 26.2 and 26.3 (Fabric) that aren't tied to one game mode: every mod's settings in one search and saved for your next modpack, your gaming mouse's settings in game, an account switcher, an etherwarp zoom for Hypixel SkyBlock, menus that open with the cursor in the middle, server packs that stay loaded, and a gemstone meme.

Split off from [Greenhouse Tool](https://github.com/TPollheimer/Greenhouse-Tool) (its 1.20.0). The first start takes your saved accounts, mouse backups, themes and these settings over from it.

**Looking for the greenhouse features?** They're in our other mod: [Greenhouse Tool](https://github.com/TPollheimer/Greenhouse-Tool) with flows, a harvest tracker, plant timers and a gear check ([download](https://github.com/TPollheimer/Greenhouse-Tool/releases/latest)).

## Requirements

| | 26.2 | 26.3 |
|---|---|---|
| Jar | `universal-tool-<ver>+26.2.jar` | `universal-tool-<ver>+26.3.jar` |
| Fabric Loader | 0.19.3+ | 0.20.1+ |

Plus Fabric API and Java 25. No other mods needed. If you also use Greenhouse Tool, it has to be 1.20.0 or newer (older versions still contain these features themselves).

## Using it

| Command | What it does |
|---|---|
| `/ut` | Settings (also bindable to a key under Controls) |
| `/ut mods [search]` | Search and change every mod's settings (also bindable) |
| `/ut keep` | Your saved settings |
| `/ut health [percent]` | Low health warning on or off, or below how many percent |
| `/ut mouse` | Your mouse's settings |
| `/ut accounts` | Switch Minecraft accounts |
| `/ut meme cat` / `glossy` / `dye` / `phoenix` / `dragon` / `daedalus` / `reload` | Try the meme, or reload your meme files |
| `/ut theme [id]` | List or pick a theme |

`/universaltool` works the same as `/ut`.

### Every mod's settings in one search

`/ut mods` lists the settings of your installed mods. Type to search all of them at once, or pick a mod on the left. Each hit shows which mod it's from and where it is in that mod's own menu, and you can change it right there: switches, choices (right-click: the one before), numbers (click one to type, `1.5m` works too) and text. **Undo** takes back your changes one by one.

You don't have to know the name. Say what it should do, like `stop me from dropping important items`: filler words are skipped, similar words count too (health, hp, heart), typos are forgiven, and some German works. It compares words with the mods' own descriptions, on your computer. A setting without a description can only be found by its name.

- Read setting by setting: SkyHanni, Skyblocker, Odin, SkyOcean, SBO, Butcher, NoFrills (its features on and off), NoammAddons (only the "legit" build), blade-addons, Enhanced Storage and other mods that use YACL, ResourcefulConfig or MidnightLib.
- **Open** and **Menu** open the mod's own menu, for colours, keys, lists, buttons and HUD positions. Settings that SBO shows a warning for can only be changed there, so you don't miss the warning.
- Mods it can't read are listed with a button that opens their menu. For those and for most YACL mods you need [Mod Menu](https://modrinth.com/mod/modmenu). Sodium, Waypointer and Catharsis are listed with where to find their settings.
- It reads other mods from the inside, so an update of one of them can break it for that mod. The mod is then marked and the others keep working.

### Settings saver: keep your settings in a new modpack

When you close the game, a copy of every mod's settings and your keybinds is saved **outside** the modpack: `~/.local/share/universal-tool/settings` on Linux, `%APPDATA%\universal-tool\settings` on Windows, `~/Library/Application Support/universal-tool/settings` on macOS. The last 8 copies of each instance are kept.

1. Install the new modpack and put Universal Tool into it.
2. Start the game. It notices that the pack is new and asks if you want your settings back. You can leave out single mods.
3. Close the game and start it again. That's when they come back, because running mods would write their own settings over them.

- It also asks after an update of the same instance, when the settings of two or more mods were changed while the game was closed.
- Until you answer, nothing is changed and nothing is saved.
- What was there before is saved first: `/ut keep` → **Undo**.
- Newer mod versions get your older files and have to read them, as with any update. If a mod can't, leave it out.
- Account logins (this mod's and other account switchers'), downloaded data and files over 4 MB are never copied. Settings can contain API keys, so **don't share that folder**. Nothing is sent anywhere.
- Tested on Linux. The file code is also tested on Windows and macOS, but nobody has tried it in the game there yet.

### Mouse settings

`/ut mouse` changes the **ROCCAT Kone Aimo Remastered / 16K** (USB `1e7d:2e2c`) like ROCCAT Swarm does, but in game: the 5 on-mouse profiles and which one is in use, 5 DPI stages and the start stage, polling rate, lighting (effect, speed, brightness, colours for wheel, sides and underglow) and all 12 buttons plus their Easy-Shift layer (clicks, scrolling, DPI and profile switching, media keys, one keyboard key with Ctrl/Shift/Alt). Everything is saved on the mouse, so it keeps working in every app without the mod. More brands are being added.

- **Choosing a mouse:** with one supported mouse it connects by itself. **Disconnect** (top right) shows every mouse that's plugged in, to pick another. Mice you plug in or out are noticed while the screen is open.
- **Buttons:** click a button to choose what it does. The choices are in groups (keyboard, mouse, scroll, DPI, profile, media, other). **My setups** are your own keys with a name, like "Pets" = Ctrl + P, to use on any button; they're saved in `config/universal-tool/key-setups.json`. Macros made in ROCCAT Swarm are shown and kept, but can't be made here.

- **Systems:** made for Linux, Windows and macOS. **Windows and macOS haven't been tried with a real mouse yet**, and the screen says so. If something doesn't work there, click that note to report it.

- **Setup on Linux, once:** Linux only lets programs open the mouse with a udev rule. The screen shows the command and copies it for you; run it in a terminal (it asks for your password: that's `sudo`), then replug the mouse:

  ```
  echo 'KERNEL=="hidraw*", SUBSYSTEM=="hidraw", ATTRS{idVendor}=="1e7d", ATTRS{idProduct}=="2e2c", TAG+="uaccess"' | sudo tee /etc/udev/rules.d/70-roccat-kone-aimo.rules && sudo udevadm control --reload && sudo udevadm trigger
  ```

- **Safety:** before the first write ever, all 5 profiles are backed up to `config/universal-tool/mouse-backups/` ("Back up now" makes more, "Restore last backup" writes the newest back). Only the settings and button reports are written, never firmware; each write is read back and compared. The scroll wheel's slots can't be disabled, and saving a profile without any left click asks twice.
- **Other mice:** any other USB or Bluetooth mouse is named with a warning that it isn't supported yet. **Report on GitHub** opens a new issue in your browser with its read-only details already filled in, and you decide whether to send it. The mod sends nothing by itself and writes nothing to the mouse.
- No macros: one action per button, so nothing plays itself.
- Java may print a one-line "restricted method" warning in the log the first time the mod opens the mouse. That's expected.

### Switching accounts without restarting

Click **Accounts: <name>** in the top-left of the title screen or the server list (or run `/ut accounts`).

- **Import from Prism** copies the Microsoft accounts you're already signed in to in Prism Launcher (read from Prism's `accounts.json`; nothing in Prism changes).
- **Add account** signs in with Microsoft: open microsoft.com/link, enter the code shown, sign in. The game never sees your password.
- Select an account and press **Switch** (or double-click it). Switching works from the menus; leave a server first.
- The account the launcher started the game with is listed too, so you can switch back during the session.

Saved accounts live in `config/universal-tool/accounts.dat`, encrypted with a key tied to this computer and OS user (`accounts.key`). That keeps a copied file from working elsewhere, but programs running as you can still read it, like Prism's own `accounts.json`. **Never share your config folder.**

Sign-in uses Prism Launcher's Microsoft app id, since Mojang only lets approved apps sign in to Minecraft. If you get your own app approved, set `msaClientId` in `config/universal-tool/config.json`.

### Low health warning

A big red "LOW HEALTH" with your percentage shows above the crosshair when your health is below 30 %, with one note and red edges at the top and bottom of the screen. It goes away 5 % above the limit, so it doesn't flicker. Settings → Low health: on/off, the percentage, edges, sound, and "Try it". It works on any server and reads the hearts, so extra (golden) hearts don't count. It only shows text and never heals for you. While the drop montage hides other HUDs, it's hidden too.

### Etherwarp zoom (Hypixel SkyBlock)

Sneak with an Aspect of the End/Void that has the Etherwarp Merger and the view zooms in smoothly; let go and it zooms back out. It only zooms when you aim at a block you could warp to: at least 24 blocks away (adjustable) and at most 61 (etherwarp's reach with Tuned Transmission). Settings → Etherwarp zoom: on/off, distances, how far (default 60 %), how smooth (default 0.10 s) and how fast the mouse turns while zoomed (default 50 %). Only the field of view changes. It stacks with Zoomify and other zoom mods, and stays out of the way while their zoom key is held.

### Route recorder

`/ut record` (or a key you bind, or Settings → Route recorder) starts a recording, the same again stops it. It writes down where you stand and look, your keys and clicks, warps, logs that disappear near you, mana, how many logs each hit cut, tree gifts with their rewards and, if you use [Waypointer](https://github.com/ethanrjs/waypointer), the route it's showing. When it stops, chat shows how many etherwarps worked and how long they took. The file (`config/universal-tool/recordings/*.csv`) is plain text for looking at what costs you time.

It only watches: it changes nothing you do and sends nothing anywhere. Names, chat text and the server's address aren't in the file; the only text it keeps from a message is the list of rewards of a tree gift. A recording stops by itself after 10 minutes or when you change worlds.

### Cutting line

`/ut line` (or a key, or Settings → Route recorder → Cutting line) shows where to aim when you stand at a spot it knows: numbered points joined by a thin line, 1 is green. So far it knows 19 figs and the two giant mangroves on Galatea, cut the way one player does it. It's off until you turn it on.

The points are fixed and come from a text file. To use your own, put a `cutting-lines.txt` into `config/universal-tool` (the [one in the mod](src/main/resources/assets/universal-tool/cutting-lines.txt) shows the format) and type `/ut line reload`.

It only draws: it doesn't move your view, doesn't click and doesn't react to what you cut. Hypixel's rules don't mention lines in the world, so nobody can promise that they're allowed. Use it at your own risk.

### Tree helper (mangroves and figs)

`/ut tree` (or a key, or Settings → Route recorder → Tree helper) watches the mangrove or fig you're cutting on Galatea:

- **Next tree:** the stem and branches you hit should be enough. It counts every hit and how far it spreads, and it only shows when it's sure: at about every fourth tree, about a second before it falls.
- **Top or trunk not finished:** part of it still stands and has stopped falling, so your next hits count half (mangroves: top, trunk, roots; figs: trunk, then branches).
- **Go back:** a tree you left stopped falling too early. With [Waypointer](https://github.com/ethanrjs/waypointer) it names the waypoint. It weighs the size of the tree against how far away it is, and when it isn't worth it, a small grey note says so instead.
- **Percentage** (off by default): how far the tree is, the same number Hypixel shows above it. The tree falls at 100 %.

Each part has its own switch. It needs the "Sweep" lines in chat. It's off until you turn it on, only shows things and never clicks or aims. Hypixel's rules don't mention it, so nobody can promise that it's allowed. Use it at your own risk.

### Menus open with the cursor in the middle

When a menu opens while you're still moving the mouse, movement that's still on its way in could drag the cursor off. For the next frame after a menu opens from playing (at most 50 ms), that movement is dropped and the cursor stays in the middle. On Linux (26.2) the cursor is hidden for that moment, because under Wayland the desktop only lets a game move a hidden one. Moving between menus keeps the cursor where it was. Settings → General → Menus.

### Server textures stay loaded

Server resource packs (like Hypixel's SkyBlock textures) stay loaded when you leave or switch servers, instead of being unloaded and loaded again each time. Settings → General → Server textures.

### Meme: gemstone cat & drop montage

Break a gemstone and a cat mines it in the top-right corner for 3 seconds (the next gemstone swaps in and restarts the timer; it can zoom into the camera at the end, off by default). A Glossy Gemstone, any SkyBlock dye, a Phoenix or Ender Dragon pet or a Daedalus Stick you drop sets off 10 seconds of MLG chaos, then an optional ending clip. While it plays, all other HUDs (hotbar, chat, scoreboard, other mods) are hidden. Settings → Memes: on/off, each kind of drop on/off, hide HUDs on/off, speed, ending on/off and its own speed, sounds. Try it with `/ut meme cat`, `/ut meme glossy` and `/ut meme dye`.

Your own animations go in `config/universal-tool/meme/`, each a PNG strip (frames side by side) with a `.json` (`{"frames":120,"fps":12,"width":56,"height":96,"sound":"greenhouse_tool:meme.x"}`): `cat.png` (the cat), `overlay/*.png` (full-screen overlays during the chaos: `"loop":true` ones run the whole time, the others take turns in name order), `chaos/*.png` (small clips flying around the edges) and `ending.png` (after the chaos; `"fullscreen":true` fills the screen). Sounds come from a resource pack with `assets/greenhouse_tool/sounds.json` (still Greenhouse Tool's name, so packs made for it keep working). `/ut meme reload` picks up changes. None of these files are part of the mod.

This moved here from Greenhouse Tool in 1.1.0. The first start copies your settings and everything in `config/greenhouse-tool/meme/` over, without overwriting anything. While your Greenhouse Tool still has the memes itself, it keeps playing them and Universal Tool stays quiet, so nothing plays twice.

## Staying within Hypixel's rules

Universal Tool never plays for you: no clicks, movement or macros. The settings search only changes what you could change in each mod's own menu; whether a mod or a setting is allowed is up to that mod. Mouse buttons get one action each. The etherwarp zoom only changes your field of view, the route recorder only writes down what happens, the cutting line only draws, the tree helper only counts logs and shows text, the low health warning only shows text and plays a sound, and the memes only draw on your screen and play sounds. With "keep server packs loaded", the mod sends the same three replies Minecraft itself sends once per pack.

## Building and testing

```sh
./gradlew build                          # both versions, with unit tests
./gradlew :26.2:runClientGameTest        # start the game, open every screen, save screenshots
```

Jars end up in `versions/<mc>/build/libs/`. GitHub Actions builds both on every push, runs the in-game tests (with the real Zoomify loaded for the zoom test) and pushes screenshots to the `screenshots-<mc>` branches. Pushing a tag like `v1.0.0` publishes a release with both jars.

Shared code lives in `src/`; everything that depends on the Minecraft version is in `versions/<mc>/` (`compat/Gfx.java`, `compat/BaseScreen.java`, `compat/Platform.java`, `compat/Sessions.java` and `mixin/MinecraftAccessor.java`).

## Credits

- Reading other mods' settings: [One For All](https://github.com/OFASkyblock/one-for-all) by OFASkyblock (MIT, [license](src/main/resources/licenses/one-for-all-MIT.txt)). Its readers for SkyHanni, Skyblocker/YACL, Odin, SkyOcean, SBO and Butcher are in this mod, slightly changed. If you want more (one switch per feature, conflicts between mods, sharing setups), use One For All itself.
- ROCCAT Kone Aimo protocol: [roccat-kone-aimo-linux](https://github.com/phiph-s/roccat-kone-aimo-linux) (GPL-3.0, phiph-s), which credits libratbag PR #1883 and OpenRGB. Names of the actions only Swarm can set: [libratbag](https://github.com/libratbag/libratbag) (MIT).
- How to reach mice on Windows and macOS: read in [hidapi](https://github.com/libusb/hidapi) (GPL-3.0 / BSD, among others). The mod has its own code and doesn't include hidapi.
- Account sign-in: Prism Launcher's Microsoft app id and device-code flow.

## License

GPL-3.0 (see `LICENSE`).
