# Your screens

Everything here goes in `screens(AddScreens)`. If you register something for a class it also works for its subclasses, so one line can cover all your machines.

**All positions are for the whole window**, so remember to add `leftPos` and `topPos`.

## Side panels

<!-- code: clear -->
```java
screens.keepClear(PressScreen.class, screen -> List.of(screen.panel()));
```

The item list and favourites move out of the way. It's checked every tick, so panels can open and close.

## Clickable arrows

<!-- code: arrow -->
```java
screens.arrow(PressScreen.class, screen -> new AddScreens.Arrow(screen.getGuiLeft() + 84, screen.getGuiTop() + 35, 24, 17, PRESS));
```

If you pass more than one tab, it opens the first one that has recipes. Return `null` if there's no arrow right now.

## Tanks and other things that aren't slots

Item slots already work with the recipe, uses and tree keys. For tanks and the like you have to say what's under the mouse:

<!-- code: under -->
```java
screens.under(PressScreen.class, (screen, mx, my) ->
        screen.tank().has(mx, my) ? Ask.of(new FluidStack(screen.inTank(), 1)) : null);
```

## Dragging into filters

<!-- code: drops -->
```java
screens.drops(PressScreen.class, (screen, thing) -> thing.stack().isEmpty() ? List.of()
        : List.of(Source.Drop.of(screen.filterSlot(), () -> screen.setFilter(thing.stack()))));
screens.send(PressScreen.class, (screen, thing) -> {
    if (thing.stack().isEmpty() || !screen.filter.isEmpty()) return false;
    screen.setFilter(thing.stack());
    return true;
});
```

- `drops` runs when the player picks something up from the list. Return the places it can go, they light up while dragging. Return an empty list if there are none.
- `send` is for Shift + click in the list. Put the item in your first free slot and return `true`.

If they drag a bucket, `thing.fluid()` gives you what's inside. VEXI doesn't touch the server here, so send your own packet like you would for a normal click.

## Showing or hiding the list

Your screen has no slots but you want the list next to it? Use `listBeside(MyScreen.class, screen -> area)`, where the area is your window. Return `null` to hide the list for now.

To never show it on a screen, use `noList(MyScreen.class)`.
