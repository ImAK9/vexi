# Gas, mana and other stuff

Use `Stuff` for anything that isn't an item or a fluid: mana, souls, energy, your own gas system and so on.

If your gas is registered as a normal fluid you don't need this, just use `Slot.fluid`.

<!-- code: stuff -->
```java
public static final Stuff MANA = Stuff.of(
        ResourceLocation.parse("example:mana"),
        Component.literal("Mana"),
        new Stuff.Icon.Texture(ResourceLocation.withDefaultNamespace("textures/item/heart_of_the_sea.png"), 0xFFFFFFFF),
        "");                                    // the unit behind amounts, "mB" for a gas
```

Then use it in a slot:

```java
Slot.stuff(Slot.Role.IN, MANA, 500)
```

![Looking up mana](images/mana.png)

Players can click it to see its recipes and uses, and it's counted in trees, materials and the planner like everything else.

- The `id` decides if two are the same, not the object.
- The icon is a 16x16 texture. Use `Stuff.Icon.OfItem` if you want it to look like an item, or `Stuff.Icon.OfBlock` for a block without one, like a crop.
- The unit goes after the amount, so `"mB"` shows "250 mB". Leave it empty for just the number.
- Want to draw the icon with code? Implement `DrawnStuff` from the client package.
- Want more tooltip lines? Implement `Stuff` yourself and override `tip()`.
- To make it clickable in your own screen, see [tanks and other things that aren't slots](Screens#tanks-and-other-things-that-arent-slots).

Stuff doesn't show up in the item list, so players can't search for it there.
