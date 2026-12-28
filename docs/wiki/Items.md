# Items

The list begins with what the creative search shows, in its order. In `items(AddItems)` you change it.

## Adding and hiding

<!-- code: list -->
```java
items.hide(Items.BARRIER, Items.LIGHT);
items.hide(stack -> stack.is(ItemTags.BANNERS));
ItemStack named = new ItemStack(Items.DIAMOND_SWORD);
named.set(DataComponents.CUSTOM_NAME, Component.literal("The Example"));
items.addAfter(Items.DIAMOND_SWORD, named);
```

- `add` puts stacks at the end, `addAfter` behind an item. Use them for what your creative tab lacks, such as a tool with its best upgrades.
- `hide` takes stacks out, whoever added them. Their recipes stay. To hide those too see [Changing other pages](Changing-pages#hiding).

## More words to find it by

<!-- code: words -->
```java
items.addWords(Items.CRAFTING_TABLE, "workbench");
```

The first letters of a name work already ("ebf" finds an Electric Blast Furnace), and so do `@mod`, `#tag` and `-word`.

## One cell for many

VEXI puts things that belong together into one cell with a small +: colours, kinds of planks, pickaxes. You can say what belongs together yourself:

<!-- code: family -->
```java
items.addFamily(ResourceLocation.parse("example:music"), stack -> stack.has(DataComponents.JUKEBOX_PLAYABLE));
items.alone(stack -> stack.is(ItemTags.PICKAXES));
```

- `addFamily` makes one cell of all that fit. `addFamily(tag)` takes a tag.
- `alone` gives each a cell of its own, though VEXI would put them together.
- The first one that has an item takes it, and all of them come before VEXI's own.
- The many looks a chisel mod gives a block get a group each by themselves, if there is a tag of your mod named like the block: `yourmod:oak_planks` with at least four of your items.

A click on a group opens it in the list, another click on its first cell closes it.

### Groups of a pack

A pack needs no plugin. Any resource pack can have files with groups, as `assets/<any name>/vexi_groups/<any name>.json` (with KubeJS under `kubejs/assets`):

```json
{
  "groups": [
    {"name": "Metal", "items": ["#c:ingots", "#c:nuggets"]},
    {"items": ["create:*_casing", "minecraft:stone", "@chisel"]}
  ]
}
```

- `items` takes ids, `#` with a tag, `@` with a mod, and ids with `*` for any text.
- `name` stands in the tooltip. It may be the key of a translation. Without it the first item's name does.
- Of two groups with the same item the first takes it. They come before those of mods and of VEXI.

Players make their own under Settings, List, Own groups. Those are kept in `config/vexi_groups.json` in the same form, so you can make groups in the game and copy that file into your pack. A player's own groups come before the pack's.

## Variants

Two stacks of one item can be two different things: a canister of oxygen and one of hydrogen. Say what tells them apart:

<!-- code: variants -->
```java
items.variants(Items.DIAMOND_SWORD, stack -> stack.get(DataComponents.CUSTOM_NAME));
```

Now looking up one finds only its recipes. What you do not return does not matter, so a half empty canister of oxygen is still one of oxygen. Return `null` for a plain one, which then stands for all.

Potions and enchanted books are told apart already.

## Lines in the tooltip

<!-- code: tip -->
```java
items.addTip(thing -> thing.stack().is(Items.PISTON)
        ? List.of(Component.literal("Tier 1").withStyle(ChatFormatting.GOLD))
        : List.of());
```

They stand right under the name, wherever VEXI shows a tooltip, and nowhere else in the game. This is asked on every frame while the mouse is on a thing, so look things up beforehand.
