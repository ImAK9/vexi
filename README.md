![VEXI](docs/curseforge/images/00_title.png)

**VEXI** is a clean recipe viewer for Minecraft: how to make it, where to find it and everything it takes.

For NeoForge and Fabric on Minecraft 26.4 and 26.4.1. Other versions have [their own branches](https://github.com/ImAK9/vexi/branches). Download it on [CurseForge](https://www.curseforge.com/minecraft/mc-mods/vexi).

## What it does

- **Look up anything.** <kbd>R</kbd> shows how to make an item, <kbd>U</kbd> what it is for.
- **Know where to find it.** Ores by height, what chests, mobs and blocks give, fishing and villager trades.
- **See what goes into it.** <kbd>T</kbd> opens an item's tree, with what to gather and every step in order.
- **Craft it all at once.** <kbd>Craft all</kbd> makes a tree's steps in a crafting table, from what you carry.
- **Follow it step by step.** <kbd>Guide me</kbd> shows the next step, which chest has your things and which machine to use.
- **Plan a factory.** How many machines you need for so many a minute.
- **Keep it in sight.** Pin a tree and see what is still missing while you play.

| | |
|---|---|
| ![The recipe window](docs/curseforge/images/01_look_up.png) | ![Where to find things](docs/curseforge/images/02_found.png) |
| ![An item's tree](docs/curseforge/images/03_tree.png) | ![The factory planner](docs/curseforge/images/06_factory.png) |

## Install

Put VEXI into the `mods` folder of the client and the server. On Fabric it needs [Fabric API](https://www.curseforge.com/minecraft/mc-mods/fabric-api). Without it on the server, crafting recipes, ores and loot are missing.

**VEXI JEI Bridge** is a mod of its own. It shows the recipes of mods made for JEI, and takes JEI's place.

## For mod makers

Add your recipes, items, screens and + buttons with one class.

- [Getting started](https://github.com/ImAK9/vexi/wiki/Getting-started): add your first recipe tab
- [The whole wiki](https://github.com/ImAK9/vexi/wiki)
- [An example mod](src/main/java/com/ak/vexi/test/example) that uses all of it

## Build it

With a Java 25 JDK:

```
gradlew build
```

VEXI lands in `build/libs`, for Fabric in `fabric/build/libs`, the bridge in `bridge/build/libs` and `bridge/fabric/build/libs`. `gradlew runGameTestServer` runs the tests, `gradlew :fabric:runGameTest :bridge:fabric:runGameTest` those on Fabric.

## Found a problem?

[Tell us](https://github.com/ImAK9/vexi/issues) which item you looked up, and add a screenshot.

## Licence

[MIT](LICENSE). The bridge contains parts of JEI, which is [MIT](standin/src/main/resources/META-INF/LICENSE-JEI.txt) too.
