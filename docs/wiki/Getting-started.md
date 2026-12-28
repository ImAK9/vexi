# Getting started

## 1. Add VEXI to your build

VEXI is in no public Maven repository yet. Download [its code](https://github.com/ImAK9/vexi), run `gradlew build` there, and put these jars from `build/libs` into a folder `libs` of your project:

- `vexi-26.2-0.2.2-api.jar`: what you compile against. Only the API is in it, so you can not use anything else by mistake.
- `vexi-26.2-0.2.2.jar`: the mod, to run the game with it.
- `vexi-26.2-0.2.2-api-sources.jar`: attach it in your editor to read the notes on every method.

```groovy
dependencies {
    compileOnly files('libs/vexi-26.2-0.2.2-api.jar')
    runtimeOnly files('libs/vexi-26.2-0.2.2.jar')
}
```

On Fabric take the jars from `fabric/build/libs` instead: `vexi-fabric-26.2-0.2.2.jar` is both, there is no jar with only the API.

Your mod does not have to need VEXI. On NeoForge say in `neoforge.mods.toml` that it is optional:

```toml
[[dependencies.mymod]]
    modId="vexi"
    type="optional"
    versionRange="[0.1.0,)"
    ordering="NONE"
    side="CLIENT"
```

## 2. Write a plugin

One class with `@VexiPlugin` on it and a constructor without parameters. On NeoForge VEXI finds it by itself. On Fabric name it in `fabric.mod.json` as well:

```json
"entrypoints": {
    "vexi": ["com.example.mymod.vexi.HelloPlugin"]
}
```

<!-- code: hello -->
```java
package com.example.mymod.vexi;

import com.ak.vexi.api.AddRecipes;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.client.Plugin;
import com.ak.vexi.api.client.VexiPlugin;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Map;

@VexiPlugin(needs = "mymod")
public class HelloPlugin implements Plugin {
    private static final Map<Item, Item> DRYING = Map.of(Items.WET_SPONGE, Items.SPONGE, Items.KELP, Items.DRIED_KELP);

    @Override
    public void recipes(AddRecipes recipes) {
        recipes.add(Kind.of(Identifier.parse("mymod:drying"), DRYING.entrySet(), e -> Page.flow(
                        List.of(Slot.item(Slot.Role.IN, e.getKey(), 1)),
                        List.of(Slot.item(Slot.Role.OUT, e.getValue(), 1)),
                        600, List.of()))
                .stations(Items.CAMPFIRE)
                .build());
    }
}
```

Look up a sponge in the game: there is a tab "Campfire" with your recipe. The tree and the planner know it too.

`needs` names mods that must be there, or the class is not loaded. Use it for a plugin about another mod's things. Your own mod is there anyway, so you can leave it out.

## 3. The four methods

Override what you need. All are called on the game's thread.

| Method | When | What for |
|---|---|---|
| `screens(AddScreens)` | once, when the game has loaded | [your screens](Screens), [the +](The-plus-button) |
| `items(AddItems)` | each time the list is read | [the item list](Items) |
| `recipes(AddRecipes)` | right after `items` | [recipes](Recipes), [texts](Recipes#a-text-about-an-item), [the planner](Planner-and-trees) |
| `ready(Known)` | when all of it has been read | [asking what is there](Asking-VEXI) |

The list and the recipes are read when a player joins a world, and again when the server's tags or recipes, the language or the resources change. So keep nothing from the last time.

## Send your recipes

Since Minecraft 1.21.2 a client does not know the server's recipes. VEXI asks for the game's own types. For yours, say so once:

<!-- code: send -->
```java
// in your mod's constructor, on both sides
NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent e) -> e.sendRecipes(PressRecipe.TYPE.get()));
```

On Fabric name the recipe's serializer instead:

<!-- code: send_fabric -->
```java
// in your mod's onInitialize, on both sides
RecipeSynchronization.synchronizeRecipeSerializer(PressRecipe.SERIALIZER);
```

Neither needs VEXI. If you forget it, `recipes.recipes()` holds none of yours and your tab stays away.

## Without VEXI

Nobody but VEXI loads your plugin class, so a mod with a plugin runs without VEXI and on a server. Two rules keep it so:

- Nothing else in your mod names the plugin class or a class of VEXI.
- If you want to [call VEXI](Asking-VEXI) from a button, put the call into a class of its own and ask `ModList.get().isLoaded("vexi")` first, on Fabric `FabricLoader.getInstance().isModLoaded("vexi")`.

## The same plugin on both

A plugin's code is the same on NeoForge and Fabric, but for one class: `FluidStack` is NeoForge's own there, and `com.ak.vexi.api.FluidStack` on Fabric. Both count in mB, 1000 to a bucket.
