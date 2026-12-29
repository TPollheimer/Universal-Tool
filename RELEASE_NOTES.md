# Universal Tool 1.4.0

## New

**Search every mod's settings: `/ut mods`**
- Search the settings of your installed mods at once, see where each one is in its mod's own menu, and change it right there
- Reads SkyHanni, Skyblocker, Odin, SkyOcean, SBO, Butcher, NoFrills (features on/off) and other mods that use YACL or ResourcefulConfig
- Undo takes back your changes one by one
- Other mods get a button that opens their menu (needs Mod Menu)

**Settings saver: `/ut keep`**
- Saves every mod's settings and your keybinds outside the modpack each time you close the game
- A new modpack with Universal Tool in it asks if you want them back. Say yes and restart once
- You can leave out single mods, or undo it
- Account logins are never saved. Settings can contain API keys, so don't share that folder

**Low health warning: `/ut health`**
- A big warning when your health drops below 30 %
- `/ut health 40` changes the limit. Edges and sound can be turned off

## Good to know

- The settings search is new and has not been tried with every mod yet. If a mod is missing or a change doesn't stay, please report it on GitHub with your latest.log
- The settings saver has not been tried in the game on Windows and macOS yet

Thanks to [One For All](https://github.com/OFASkyblock/one-for-all) by OFASkyblock (MIT): most of the code that reads the other mods comes from there.

## Install

Download the jar that matches your Minecraft version (26.2 or 26.3) and put it in your mods folder instead of the old one. Needs Fabric Loader and Fabric API. Open it in game with `/ut`.
