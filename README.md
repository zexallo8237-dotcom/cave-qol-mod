# Cave QoL
A free, optional client mod for the **CAVE 8237** Minecraft server (Fabric, Minecraft 26.2).

- Movable panels: pinned recipe, commissions, guild quests, collections, timers, session, drop goals
- Compass to the places you discovered, item lock (L)
- Mob health bars and damage numbers in several styles
- Animated models, moves and spawns for the cave mobs
- Heart of the Cave, Enchant Library and Guild Tree on a single screen
- With [JEI](https://modrinth.com/mod/jei) installed: every server recipe, drop, collection and enchant in JEI, with a button to pin recipes
- Rare drop alert, menu search, and more in the settings (`O` key)

The features only work on the CAVE 8237 server.

## AI disclosure
Like the server, this mod was made with the help of AI, textures included.

## Install
1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for Minecraft 26.2
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) and the Cave QoL jar from [Releases](../../releases/latest) in your `mods` folder

After that the mod tells you in chat when there is an update, and can install it for you. JEI and Mod Menu are supported but not required.

If you still have the old SkriptJEI mod, delete it: its recipes are now part of Cave QoL.

Help and bug reports: [Discord](https://discord.gg/CQbQ994y8d)

## Build
Put the JEI (`jei-*.jar`) and Mod Menu (`modmenu-20.0.5.jar`) jars for 26.2 in `libs`, then run `gradlew build`. The jar is in `build/libs`.

## License
All rights reserved, see [LICENSE](LICENSE).
