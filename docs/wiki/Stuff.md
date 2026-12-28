# Gas, mana and the like

`Stuff` is anything that is neither an item nor a liquid: mana, souls, energy, a gas of your own kind.

If your gas is a fluid in the game's registry, you do not need this. Use `Slot.fluid`.

<!-- code: stuff -->
```java
public static final Stuff MANA = Stuff.of(
        ResourceLocation.parse("example:mana"),
        Component.literal("Mana"),
        new Stuff.Icon.Texture(ResourceLocation.withDefaultNamespace("textures/item/heart_of_the_sea.png"), 0xFFFFFFFF),
        "");                                    // the unit behind amounts, "mB" for a gas
```

Then put it into slots:

```java
Slot.stuff(Slot.Role.IN, MANA, 500)
```

![Looking up mana](images/mana.png)

It is a thing like any other: players click it to see what makes it and what it goes into, and it counts in trees, Materials and the factory planner.

- Two are the same if their `id` is the same. The object does not matter.
- The icon is a picture of 16 by 16 pixels, or `Stuff.Icon.OfItem` to look like an item.
- The unit stands behind amounts: `"mB"` gives "250 mB". An empty one gives only the number.
- For more lines in its tooltip let a class of yours implement `Stuff` and override `tip()`.
- To make it work in your own screen, such as in a tank, see [what is under the mouse](Screens#what-is-under-the-mouse).

Stuff is not in the item list, and players can not type its name into the search box.
