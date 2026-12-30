# Pages

A `Page` is what one recipe looks like. It's only data, so you can create and test pages without opening a screen.

## Ready-made layouts

- `Page.flow(in, out, ticks, lines)`: inputs on the left, an arrow, outputs on the right. Use this one if you can, it fits almost every machine and players already know it.
- `Page.row(in, out)`: up to three inputs in a fixed order, like a smithing table.
- `Page.grid(cells, columns, result, note)`: a crafting grid.
- `Page.text(lines, unseen)`: only text.
- `Page.canvas(width, height)`: [your own layout](#your-own-layout).

`ticks` is how long the recipe takes. It's shown under the arrow, the arrow fills up in that time (between 1 and 10 seconds), and the [planner](Planner-and-trees) uses it. Use 0 if there's no time to show.

`lines` is small text below the recipe, for things like "Needs a fire below". Long lines wrap.

With `flow`, every recipe in the tab gets the same number of slots, so nothing jumps around when you change pages.

## Your own layout

<!-- code: altar -->
```java
ResourceLocation moon = ResourceLocation.withDefaultNamespace("textures/mob_effect/night_vision.png");
ResourceLocation flame = ResourceLocation.withDefaultNamespace("textures/gui/sprites/container/furnace/lit_progress.png");
recipes.add(Kind.of(ALTAR, List.of(Items.DIAMOND), gem -> Page.canvas(120, 58)
                .image(moon, 0, 0, 18, 18)
                .text(Component.literal("At night"), 22, 5)
                .tip(0, 0, 66, 18, Component.literal("From dusk to dawn"))
                .slot(Slot.item(Slot.Role.IN, Items.COAL, 8), 0, 24)
                .slot(Slot.stuff(Slot.Role.IN, MANA, 500), 24, 24)
                .add(new Page.Part.Filling(new Page.Part.Image(26, 44, 14, 14, flame, 0, 0, 14, 14), 400, Page.Part.Way.UP))
                .arrow(56, 25, 400)
                .big(Slot.item(Slot.Role.OUT, gem, 1), 90, 20)
                .build())
        .stations(Items.ENCHANTING_TABLE)
        .title(Component.literal("Altar"))
        .build());
```

![The altar's page](images/altar.png)

Positions are in pixels from the top left corner of the page. A normal slot is 18 wide, a big one 26, and the arrow is 23x15. Parts are drawn in the order you add them, then the arrow and slots on top.

The window is 190 wide. It grows if your page is wider than 174, or 153 if the page has a + button.

Slots still say what goes in and out, so lookups, trees and the planner work like on any other page.

### Parts

| Part | What it is |
|---|---|
| `Words` | Text, with color, alignment and an optional small size |
| `Box` | A filled rectangle |
| `Image` | Part of a texture |
| `Filling` | A texture that keeps filling up, like a flame or progress bar |
| `Cell` | An empty slot |
| `Item` | An item without a slot, in any size. Just a picture, so nobody can click it |
| `Hover` | An area with a tooltip |

`.text`, `.image` and `.tip` are shortcuts for the common ones, `.add` takes any part. You can also add parts to a finished page with `page.drawn(parts)`, even one made with `flow`.

## Editing a finished page

These return a changed copy:

```java
page.plus(line)              // add a line of text below
page.taking(200)             // change the time
page.arrowNoted(text)        // tooltip on the arrow
page.alsoFoundBy(slot)       // also show up when looking this up
page.drawn(part)             // draw something extra
```

## Drawing with code

If the parts aren't enough, say you want a spinning mob, use a `Painter`:

<!-- code: paint -->
```java
screens.paint(ALTAR, new Painter() {
    @Override
    public void over(GuiGraphics g, Painter.Shown page) {
        if (page.over(24, 24, 18, 18)) g.renderOutline(page.x() + 23, page.y() + 23, 20, 20, 0xFF7A3FD0);
    }
});
```

`behind` draws under the page and `over` on top of it. `click` runs when the player clicks somewhere that isn't a slot. You get the recipe, the page, its position and the mouse position. Painters also work on tabs from vanilla and other mods.

If your painter throws an error it's turned off until the game restarts. The page itself keeps working.
