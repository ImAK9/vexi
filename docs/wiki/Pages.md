# Pages

A `Page` is one recipe as it is drawn. It is only data, so you can make and test it without a screen.

## Which one

| Make it with | For |
|---|---|
| `Page.flow(in, out, ticks, lines)` | Nearly everything. What goes in on the left, the arrow with the time, what comes out on the right. It places all slots, and all pages of a kind get the same ones: as many as its recipes need, the unused ones empty. |
| `Page.row(in, out)` | Up to three things whose order matters, like in a smithing table. |
| `Page.grid(cells, columns, result, note)` | A crafting grid. |
| `Page.text(lines, unseen)` | Only text. |
| `Page.canvas(width, height)` | A page all your own. |

Use `flow` if you can. Players know it, and it looks like every other mod's page.

`ticks` is how long it takes, written under the arrow, which fills up in that time (one second at least, ten at most). 0 leaves it out. The [planner](Planner-and-trees) counts with it. `lines` stand below, small, and are broken where they are too long: "Needs a fire below".

## A page all your own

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

- Places are pixels from the page's upper left corner. A slot is 18 pixels wide with its frame, a large one 26, the arrow 23 by 15.
- Parts are drawn in the order you add them; the arrow and the slots go on top.
- The window is 190 pixels wide and grows for a page over 174, or over 153 if it has a +.
- The page still says what goes in and out, so lookups, trees and the planner work as for any other.

### The parts

| Part | What it is |
|---|---|
| `Words` | A line of text: colour, where it is aligned, small or not |
| `Box` | A filled rectangle |
| `Image` | A piece of a picture file, at its own size |
| `Filling` | A picture that fills up over so many ticks, again and again: a flame, a bar |
| `Cell` | An empty slot, one the machine has and this recipe leaves free |
| `Hover` | A place with a tooltip |

`.text`, `.image` and `.tip` are short for the usual ones. `.add` takes any part. `page.drawn(parts)` puts parts on a finished page, on a `flow` too.

## Changing a finished page

Every page can give you a changed copy of itself:

```java
page.plus(line)              // one more line below
page.taking(200)             // another time
page.arrowNoted(text)        // a tooltip on the arrow
page.alsoFoundBy(slot)       // found by looking this up, though it has no slot for it
page.drawn(part)             // something more drawn on it
```

## Drawing with code

For what no part can say, such as a turning mob or a bar that follows the mouse, there is `Painter`:

<!-- code: paint -->
```java
screens.paint(ALTAR, new Painter() {
    @Override
    public void over(GuiGraphics g, Painter.Shown page) {
        if (page.over(24, 24, 18, 18)) g.renderOutline(page.x() + 23, page.y() + 23, 20, 20, 0xFF7A3FD0);
    }
});
```

`behind` draws before everything else of the page, `over` after it. `click` hears clicks that hit no slot. You get the recipe, the page, its corner in the window and the mouse. It works on other mods' kinds and the game's too.

A painter that throws is switched off until the game starts again. The page stays.
