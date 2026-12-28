# Your screens

All of this goes into `screens(AddScreens)`. What you say about a class goes for the classes made from it too, so one line can do for all your machines.

**Places are the whole window's pixels.** Add `leftPos` and `topPos` to what you draw.

## Keep the list off your side panels

<!-- code: clear -->
```java
screens.keepClear(PressScreen.class, screen -> List.of(screen.panel()));
```

Asked every tick, so it may open and close. The list and the favourites make room.

## A click on your arrow opens recipes

<!-- code: arrow -->
```java
screens.arrow(PressScreen.class, screen -> new AddScreens.Arrow(screen.getGuiLeft() + 84, screen.getGuiTop() + 35, 24, 17, PRESS));
```

Name several kinds and the first that has recipes opens. Return `null` while there is no arrow.

## What is under the mouse

Item slots work by themselves. For anything else, such as a tank, say what is there. Then the keys for recipes, uses and the tree work on it:

<!-- code: under -->
```java
screens.under(PressScreen.class, (screen, mx, my) ->
        screen.tank().has(mx, my) ? Ask.of(new FluidStack(screen.inTank(), 1)) : null);
```

## Dragging into a filter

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

- `drops` is asked when the player picks a thing up from the list. The places you return light up while it is dragged. Return an empty list for nowhere.
- `send` is Shift and a click on a thing in the list: put it into your first free slot and return `true`.

A bucket from the list also stands for its liquid: `thing.fluid()`. Nothing is moved on the server for you. Send your own packet, as you do for a click.

## Where the list shows

| Call | What for |
|---|---|
| `listBeside(MyScreen.class, screen -> area)` | Shows the list beside a screen without slots. The area is where your window is; `null` for no list now. |
| `noList(MyScreen.class)` | Never shows it beside this screen. |

## Everything else

- [The + button](The-plus-button)
- [Drawing on pages with code](Pages#drawing-with-code)
