# Items

The item list starts out the same as creative search. You can change it in `items(AddItems)`.

## Adding and hiding

<!-- code: list -->
```java
items.hide(Items.BARRIER, Items.LIGHT);
items.hide(stack -> stack.is(ItemTags.BANNERS));
ItemStack named = new ItemStack(Items.DIAMOND_SWORD);
named.set(DataComponents.CUSTOM_NAME, Component.literal("The Example"));
items.addAfter(Items.DIAMOND_SWORD, named);
```

- `add` puts items at the end, `addAfter` puts them behind another item. Useful for things that aren't in your creative tab, like a fully upgraded tool.
- `hide` removes items from the list, but not their recipes. To hide those too, see [Changing other pages](Changing-pages#hiding).

## Extra search words

<!-- code: words -->
```java
items.addWords(Items.CRAFTING_TABLE, "workbench");
```

You don't need this for initials ("ebf" already finds the Electric Blast Furnace). Players can also search with `@mod`, `#tag` and `-word`.

## Groups

VEXI folds similar items into one group, like wool colors, planks or pickaxes. Click a group to open it, click its first item to close it again.

You can add your own:

<!-- code: family -->
```java
items.addFamily(ResourceLocation.parse("example:music"), stack -> stack.has(DataComponents.JUKEBOX_PLAYABLE));
items.alone(stack -> stack.is(ItemTags.PICKAXES));
```

- `addFamily` groups everything that matches, or everything in a tag.
- `alone` keeps items out of groups.
- If an item matches more than one group, the first one gets it. Groups from mods go before VEXI's own.
- If your mod adds a lot of variants of a block, like Chisel does, make a tag with the block's name, for example `yourmod:oak_planks`. With at least four of your items in it, it becomes a group on its own.

### Groups for modpacks

You don't need a mod for this. Put a file in any resource pack at `assets/<anything>/vexi_groups/<anything>.json`. With KubeJS that's `kubejs/assets/...`.

```json
{
  "groups": [
    {"name": "Metal", "items": ["#c:ingots", "#c:nuggets"]},
    {"items": ["create:*_casing", "minecraft:stone", "@chisel"]}
  ]
}
```

- `items` can be item ids, tags with `#`, whole mods with `@`, and `*` matches any text.
- `name` is optional and can be a translation key. Without it the group is named after its first item.
- Pack groups go before the ones from mods and VEXI. If two groups want the same item, the first one gets it.

### Changing VEXI's groups

The built-in groups are only a preset, so packs can change them or turn them off:

```json
{
  "groups": [
    {"preset": "#minecraft:wooden_stairs", "items": ["minecraft:stone_stairs"], "without": ["minecraft:oak_stairs"]}
  ],
  "off": ["#minecraft:planks"]
}
```

`preset` is the group you're changing, `items` adds to it and `without` removes from it. Everything else stays in the group, including items from mods you add later. `off` turns whole groups off.

The easy way is to do it in game: go to Settings, List, Edit groups.

| Click | On a group | On an item |
| --- | --- | --- |
| Left | edit it | add or remove it |
| Right | turn it on or off, or reset it if you changed it | |
| Shift + left | open or close it | add or remove everything like it |
| Shift + right | | add or remove its whole mod |

It's saved to `config/vexi_groups.json` in the same format, so you can copy that file into your pack.

Players can still change things on top of what the pack does. If they turn "Preset groups" off, VEXI's and other mods' groups are gone but the pack's and their own stay.

## Variants

Sometimes two stacks of the same item aren't really the same thing, like a canister of oxygen and a canister of hydrogen. Return whatever makes them different:

<!-- code: variants -->
```java
items.variants(Items.DIAMOND_SWORD, stack -> stack.get(DataComponents.CUSTOM_NAME));
```

Looking up one now only shows its own recipes. Leave out anything that doesn't matter, like how full it is. Return `null` for an empty one, that matches all of them.

Potions and enchanted books already work.

## Tooltip lines

<!-- code: tip -->
```java
items.addTip(thing -> thing.stack().is(Items.PISTON)
        ? List.of(Component.literal("Tier 1").withStyle(ChatFormatting.GOLD))
        : List.of());
```

These go right below the name, but only in VEXI's tooltips. It runs every frame while the player hovers the item, so don't do anything slow in it.
