# The + button

The + on a page puts a recipe into the window that is open behind it. Crafting tables and the game's own windows work already.

## For your machine

Name the slots that take what goes in:

<!-- code: plus -->
```java
screens.plus(PressMenu.class, PRESS, PressMenu.INPUT, PressMenu.MOLD);
```

That is all. You need no packet and no code on the server.

- The numbers are those of your menu's slots, in the order the page lists its `IN` and `KEPT` slots. Slots of the page with a liquid or stuff are passed over and need no number.
- What already lies in those slots goes back to the player first.
- Shift lays out as many as fit. A `KEPT` slot always gets one set.
- In Steps of a recipe tree, the + lays out as many as the step needs.
- What the player lacks is marked red, and the + is grey.

The server checks everything as if the player had moved it by hand: `mayPickup`, `mayPlace`, how much a slot holds, and that the player really has it. Nothing can be made out of thin air, and nothing is lost. VEXI must be on the server too; without it there is no +.

Slots of the player's inventory, result slots and slots that only show something (`isFake`) are refused.

## One that does something else

A + can do whatever you like: lock a machine to a recipe, set up a pattern, ask your network for the parts.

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

- Return `null` if it is none of your business. Then the next one is asked, and with none left there is no +.
- `Offer.no(why, wrong)` gives a grey + that says why. The slots `wrong` picks are marked red.
- `shift` tells whether Shift is held.
- Yours are asked before VEXI's own, so you can also change what the + does in your crafting table.
- With `Filler.Times` your + can lay out so many at once, which Steps uses.

You send your own packet here. Check it on your server: a client can send anything.
