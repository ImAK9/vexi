# Getting started

## 1. Add VEXI to your build

VEXI isn't on a Maven yet, so for now you have to build it yourself. Download [the source](https://github.com/ImAK9/vexi), run `gradlew build` and copy these from `build/libs` into a `libs` folder in your project:

- `vexi-26.2-0.5.0-api.jar` to compile against
- `vexi-26.2-0.5.0.jar` to run the game with
- `vexi-26.2-0.5.0-api-sources.jar` if you want the docs in your IDE

```groovy
dependencies {
    compileOnly files('libs/vexi-26.2-0.5.0-api.jar')
    runtimeOnly files('libs/vexi-26.2-0.5.0.jar')
}
```

On Fabric the jar is in `fabric/build/libs` instead. There's no separate API jar there, so use `vexi-fabric-26.2-0.5.0.jar` for both.

You don't have to make VEXI a required dependency. On NeoForge, mark it as optional in `neoforge.mods.toml`:

```toml
[[dependencies.mymod]]
    modId="vexi"
    type="optional"
    versionRange="[0.1.0,)"
    ordering="NONE"
    side="CLIENT"
```

## 2. Write a plugin

Make a public class that implements `Plugin`, put `@VexiPlugin` on it and give it a public constructor with no parameters. On NeoForge VEXI finds it on its own. On Fabric you also need to list it in `fabric.mod.json`:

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

Start the game and look up a sponge. You should see a "Campfire" tab with your recipe, and it works in recipe trees and the planner too.

If your plugin is about another mod, put that mod's id in `needs`. The plugin is skipped when the mod isn't installed. You don't need to list your own mod.

## 3. The four methods

You only override the ones you need. They all run on the main thread.

| Method | When it runs | Used for |
|---|---|---|
| `screens(AddScreens)` | once, after the game has loaded | [your screens](Screens), [the + button](The-plus-button) |
| `items(AddItems)` | every time the item list is built | [the item list](Items) |
| `recipes(AddRecipes)` | right after `items` | [recipes](Recipes), [info pages](Recipes#info-pages), [the planner](Planner-and-trees) |
| `ready(Known)` | when everything is loaded | [looking up recipes](Asking-VEXI) |

`items` and `recipes` run when you join a world, and again when tags, recipes, the language or resource packs change. Don't hold on to anything from an earlier run.

## Send your recipes

Since Minecraft 1.21.2 the client doesn't get the server's recipes anymore. VEXI asks for the vanilla types, but you have to send your own:

<!-- code: send -->
```java
// in your mod's constructor, on both sides
NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent e) -> e.sendRecipes(PressRecipe.TYPE.get()));
```

On Fabric it's the recipe's serializer:

<!-- code: send_fabric -->
```java
// in your mod's onInitialize, on both sides
RecipeSynchronization.synchronizeRecipeSerializer(PressRecipe.SERIALIZER);
```

This doesn't use any VEXI code, so it's fine if VEXI isn't installed. If you forget it, `recipes.recipes()` won't have your recipes and your tab won't show up.

## Without VEXI

Your mod still works without VEXI, and on servers, because only VEXI ever loads the plugin class. Just don't:

- use the plugin class, or any VEXI class, anywhere else in your mod
- [call VEXI](Asking-VEXI) without checking for it. Put those calls in their own class and check `ModList.get().isLoaded("vexi")` first, or `FabricLoader.getInstance().isModLoaded("vexi")` on Fabric

## Supporting both loaders

The same plugin code works on NeoForge and Fabric. The one difference is `FluidStack`: NeoForge has its own, on Fabric you use `com.ak.vexi.api.FluidStack`. Both count in mB, so 1000 is a bucket.
