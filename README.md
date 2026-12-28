![VEXI](docs/curseforge/images/00_title.png)

**VEXI** is a clean recipe viewer for Minecraft: how to make it, where to find it and everything it takes.

For NeoForge and Fabric on Minecraft 26.1.2. The code for 1.21.1 is on [its own branch](https://github.com/ImAK9/vexi/tree/1.21.1). Download it on [CurseForge](https://www.curseforge.com/minecraft/mc-mods/vexi).

## What it does

- **Look up anything.** <kbd>R</kbd> shows how to make an item, <kbd>U</kbd> what it is for.
- **Know where to find it.** Ores by height, and what chests, mobs and blocks give.
- **See what goes into it.** <kbd>T</kbd> opens an item's tree, with what to gather and every step in order.
- **Plan a factory.** How many machines you need for so many a minute.
- **Keep it in sight.** Pin a tree and see what is still missing while you play.

| | |
|---|---|
| ![The recipe window](docs/curseforge/images/01_look_up.png) | ![Where to find things](docs/curseforge/images/02_found.png) |
| ![An item's tree](docs/curseforge/images/03_tree.png) | ![The factory planner](docs/curseforge/images/06_factory.png) |

## Install

Put VEXI into the `mods` folder of the client and the server. On Fabric it needs [Fabric API](https://www.curseforge.com/minecraft/mc-mods/fabric-api). Without it on the server, crafting recipes, ores and loot are missing.

**VEXI JEI Bridge** is a mod of its own. It shows the recipes of mods made for JEI, and takes JEI's place. It is for NeoForge only.

## For mod makers

Add your recipes, items, screens and + buttons with one class.

- [Getting started](https://github.com/ImAK9/vexi/wiki/Getting-started): from an empty class to a recipe on screen
- [The whole wiki](https://github.com/ImAK9/vexi/wiki)
- [An example mod](src/main/java/com/ak/vexi/test/example) that uses all of it

## Build it

With a Java 25 JDK:

```
gradlew build
```

VEXI lands in `build/libs`, for Fabric in `fabric/build/libs`, the bridge in `bridge/build/libs`. `gradlew runGameTestServer` runs the tests, `gradlew :fabric:runGameTest` those on Fabric.

## Found a problem?

[Tell us](https://github.com/ImAK9/vexi/issues) which item you looked up, and add a screenshot.

## Licence

[MIT](LICENSE). The bridge contains parts of JEI, which is [MIT](standin/src/main/resources/META-INF/LICENSE-JEI.txt) too.
