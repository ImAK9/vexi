<p align="center"><img src="https://raw.githubusercontent.com/ImAK9/vexi/main/docs/curseforge/images/title.png" alt="VEXI" width="340"></p>

<p align="center">Look up any item, then follow the steps to make it.</p>

<p align="center"><b><a href="https://www.curseforge.com/minecraft/mc-mods/vexi">Download</a></b> · <b><a href="https://www.curseforge.com/minecraft/mc-mods/vexi-jei-bridge">VEXI JEI Bridge</a></b> · <b><a href="https://github.com/ImAK9/vexi/wiki">Wiki</a></b> · <b><a href="https://github.com/ImAK9/vexi/issues">Report a problem</a></b></p>

## Look up anything

<kbd>R</kbd> shows how to make it, <kbd>U</kbd> what it is for.

<p align="center"><img src="https://raw.githubusercontent.com/ImAK9/vexi/main/docs/curseforge/images/look_up.png" alt="What iron ingots are used for, and what can be composted" width="700"></p>

## Know where to get it

Trades, chests, ores by height, mobs and fishing.

<p align="center"><img src="https://raw.githubusercontent.com/ImAK9/vexi/main/docs/curseforge/images/get.png" alt="What a librarian sells and buys, and what lies in buried treasure" width="700"></p>

## See what goes into it

<kbd>T</kbd> opens an item's tree. Click a part to go deeper.

<p align="center"><img src="https://raw.githubusercontent.com/ImAK9/vexi/main/docs/curseforge/images/tree.png" alt="The tree of four motors" width="560"></p>

## Craft it all at once

Open a crafting table and click **Craft all**.

<p align="center"><img src="https://raw.githubusercontent.com/ImAK9/vexi/main/docs/curseforge/images/craft_all.gif" alt="A click on Craft all makes four hopper minecarts out of logs and iron" width="560"></p>

## Follow it step by step

Click **Guide me**. It shows the next step, which chest has your things and which machine to use.

<p align="center"><img src="https://raw.githubusercontent.com/ImAK9/vexi/main/docs/curseforge/images/guide.png" alt="The next step on the screen with the right chest outlined" width="700"></p>

## Plan a factory

Type how many you want each minute. See the machines, the power and everything that goes in.

<p align="center"><img src="https://raw.githubusercontent.com/ImAK9/vexi/main/docs/curseforge/images/factory.png" alt="A factory for 64 motors each minute" width="700"></p>

Pick better machines and add upgrades. It knows Mekanism, Create, Modern Industrialization, Applied Energistics 2 and [more](https://www.curseforge.com/minecraft/mc-mods/vexi), and [one file](https://github.com/ImAK9/vexi/wiki/Planner-and-trees) adds another mod.

<p align="center"><img src="https://raw.githubusercontent.com/ImAK9/vexi/main/docs/curseforge/images/machines.png" alt="Machines of Mekanism and Modern Industrialization with upgrades" width="700"></p>

## Versions

| Minecraft | For | Code |
|---|---|---|
| 26.4, 26.4.1 | NeoForge, Fabric | [26.4](https://github.com/ImAK9/vexi/tree/26.4) |
| 26.3 | NeoForge, Fabric | [26.3](https://github.com/ImAK9/vexi/tree/26.3) |
| 26.2 | NeoForge, Fabric | [26.2](https://github.com/ImAK9/vexi/tree/26.2) |
| 26.1.2 | NeoForge, Fabric | [main](https://github.com/ImAK9/vexi/tree/main) |
| 1.21.1 | NeoForge, Fabric | [1.21.1](https://github.com/ImAK9/vexi/tree/1.21.1) |
| 1.20.1 | Forge | [1.20.1](https://github.com/ImAK9/vexi/tree/1.20.1) |

## Install

Put VEXI into the `mods` folder of the client and the server. On Fabric it needs [Fabric API](https://www.curseforge.com/minecraft/mc-mods/fabric-api). If the server doesn't have VEXI, crafting recipes, ores and loot are missing.

Recipes and machines of mods made for JEI need [VEXI JEI Bridge](https://www.curseforge.com/minecraft/mc-mods/vexi-jei-bridge). It takes JEI's place, so take JEI out.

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

## Licence

[MIT](LICENSE). The bridge contains parts of JEI, which is [MIT](standin/src/main/resources/META-INF/LICENSE-JEI.txt) too.
