# Changing other pages

You can also change recipes from vanilla and other mods. Handy for addons and modpacks.

## Editing pages

<!-- code: change -->
```java
recipes.change(Identifier.withDefaultNamespace("smelting"), (page, recipe, key) ->
        page.plus(Component.literal("Also works on a magma block")));
```

You get every page in that tab and return the one to show, usually with one of the [edit methods](Pages#editing-a-finished-page). If more than one plugin edits a tab, they run one after the other.

`recipe` is whatever object that tab was made with. For vanilla tabs use `key` instead, that's the recipe's id.

This doesn't run on the main thread, and it runs again whenever a page is opened. Only read data in there and keep it fast.

## Hiding

<!-- code: hide -->
```java
recipes.hide(ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace("bread")));
recipes.hideKind(Identifier.withDefaultNamespace("fuel"));
recipes.change(Identifier.withDefaultNamespace("stonecutting"), (page, recipe, key) ->
        page.slots().getLast().items().getFirst().is(BlockItemTags.STAIRS.item()) ? null : page);
```

- `hide` hides one recipe everywhere.
- `hideKind` hides a whole tab.
- Returning `null` in `change` hides that recipe.

Hidden recipes are also left out of trees and the planner. Players can still craft them, this only changes what VEXI shows.

## Ids

| Tab | Id |
|---|---|
| Crafting, furnaces etc. | `minecraft:crafting`, `minecraft:smelting`, `minecraft:blasting`, `minecraft:smoking`, `minecraft:campfire_cooking`, `minecraft:stonecutting`, `minecraft:smithing` |
| Brewing | `minecraft:brewing` |
| Fuel | `minecraft:fuel` |
| Composter | `minecraft:compostable` |
| Stripping, tilling, paths | `vexi:stripping`, `vexi:tilling`, `vexi:paths` |
| Waxing and ageing copper | `vexi:copper` |
| Feeding animals | `vexi:feeding` |
| Info pages | `vexi:about` |
| Ores | `vexi:ores` |
| Block and mob drops | `vexi:blocks`, `vexi:mobs` |
| What mobs give | `vexi:gifts` |
| Fishing, bartering, brushing | `vexi:fishing`, `vexi:barter`, `vexi:brushing` |
| Trades | `vexi:trades` |
| Chest loot | `vexi:chests` |
| Multiblock parts | `vexi:multiblock` |
| Other mods | the recipe type's id, or whatever their plugin uses |

Not sure? Print `known.kinds()` in [`ready`](Asking-VEXI) to see all of them.

You can't change tabs that come from a JEI plugin through the bridge.
