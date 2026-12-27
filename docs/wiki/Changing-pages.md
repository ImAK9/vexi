# Changing other pages

A plugin can change what VEXI and other mods' plugins show: for a mod that adds to another, or for a pack.

## Adding to pages

<!-- code: change -->
```java
recipes.change(Identifier.withDefaultNamespace("smelting"), (page, recipe, key) ->
        page.plus(Component.literal("Also works on a magma block")));
```

You get each page of the kind and return the one to show. Use the ways to [change a finished page](Pages#changing-a-finished-page). Several plugins can change the same kind, one after another.

`recipe` is what the kind's own plugin gave: its recipe object. For the game's kinds use `key`, the recipe's name on the server.

This runs away from the game's main thread and again each time a page is looked at, so it may only read, and must be quick.

## Hiding

<!-- code: hide -->
```java
recipes.hide(ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace("bread")));
recipes.hideKind(Identifier.withDefaultNamespace("fuel"));
recipes.change(Identifier.withDefaultNamespace("stonecutting"), (page, recipe, key) ->
        page.slots().getLast().items().getFirst().is(ItemTags.STAIRS) ? null : page);
```

- `hide` leaves out one recipe, wherever it is shown.
- `hideKind` leaves out a whole tab.
- A `change` that returns `null` leaves out that recipe.

What is hidden is not in recipe trees or the planner either. It can still be made in the game: VEXI only shows.

## The ids

| Kind | Id |
|---|---|
| Crafting, furnaces and the like | the recipe type's: `minecraft:crafting`, `minecraft:smelting`, `minecraft:blasting`, `minecraft:smoking`, `minecraft:campfire_cooking`, `minecraft:stonecutting`, `minecraft:smithing` |
| Brewing | `minecraft:brewing` |
| What burns | `minecraft:fuel` |
| Another mod's recipes | its recipe type's, or what its plugin says |
| Texts | `vexi:about` |
| Where ores lie, what blocks and mobs drop, what lies in chests | `vexi:ores`, `vexi:blocks`, `vexi:mobs`, `vexi:chests` |
| What a multiblock is built from | `vexi:multiblock` |

To see all that are there, print `known.kinds()` in [`ready`](Asking-VEXI).

None of this reaches the tabs that come from JEI plugins through the bridge.
