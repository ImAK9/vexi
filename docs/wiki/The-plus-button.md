# The + button

The + puts a recipe into the crafting table or machine you have open. It already works for vanilla screens.

## For your machine

Tell VEXI which slots the inputs go in:

<!-- code: plus -->
```java
screens.plus(PressMenu.class, PRESS, PressMenu.INPUT, PressMenu.MOLD);
```

That's it, no packets needed.

The numbers are your menu's slot numbers, in the same order as the `IN` and `KEPT` slots on the page. Skip fluids and `Stuff`, they don't get a number.

What the player will see:

- If something is missing the + is grey, and the missing items are marked red.
- Items already in those slots go back to the player first.
- Shift fills in as many as possible, except for `KEPT` slots, which always get one set.
- In a recipe tree's steps it fills in as many as that step needs.

**Craft all** in the steps only does crafting table recipes, so your machine's steps are left to the player.

VEXI has to be on the server too, or there's no + at all. The server checks `mayPickup`, `mayPlace`, stack limits and that the player really has the items, so it can't be used to dupe or cheat items in. It won't touch result slots, fake slots (`isFake`) or the player's own inventory slots.

## Doing something else

The + can do anything, like locking a machine to a recipe or requesting the items from your storage network:

<!-- code: filler -->
```java
screens.plus((menu, kind, recipe, page) -> {
    if (!(menu instanceof PressMenu press) || !kind.id().equals(MELTER)) return null;   // nothing to do with us: no +
    if (press.getSlot(PressMenu.INPUT).hasItem()) return Filler.Offer.no(Component.literal("Empty it first"), slot -> false);
    return new Filler.Offer(true, Component.literal("Remember this recipe"), shift -> {
        // send your own packet to the server here
    });
});
```

- Return `null` if it's not your screen or recipe. VEXI then tries the next one, and if nobody wants it there's no +.
- `Offer.no(why, wrong)` shows a grey + with a reason, and marks the slots you pick red.
- `shift` is true if the player is holding Shift.
- Yours run before VEXI's, so you can also replace what the + does in your own crafting table.
- Add a `Filler.Times` if yours can do several at once. The steps in recipe trees use it.

Here you do have to send your own packet. Check everything on the server, clients can send whatever they want.
