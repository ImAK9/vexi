# Sources

A `Source` looks recipes up only when somebody asks. You will rarely need one. VEXI holds 120,000 recipes without trouble, so [`AddRecipes`](Recipes) is almost always better: faster to look up, and counted by the planner.

Use one if your recipes can not be listed: too many combinations, or another program that has to be asked.

<!-- code: source -->
```java
screens.source((ask, uses, known) -> {
    if (uses || !ask.stack().is(Items.ENCHANTED_BOOK)) return List.of();
    Page page = Page.flow(List.of(Slot.item(Slot.Role.IN, Items.BOOK, 1)), List.of(Slot.item(Slot.Role.OUT, ask.stack())), 0, List.of());
    return List.of(new Source.Found(ResourceLocation.parse("example:scribe"), Component.literal("Scribe"), null,
            List.of(new ItemStack(Items.LECTERN)), 1, n -> Source.Made.of(page), Set.of()));
});
```

- `find` is asked on the game's thread each time something is looked up. Be quick, or keep your answers.
- A `Found` is a tab. If its id is that of a kind VEXI has, its recipes join that tab.
- `count` says how many there are. `recipe` makes one of them, and only when it comes on screen.
- `hidden` takes recipes of VEXI's own out of the way, if you show them better.
- `known` is what VEXI holds, so that nothing shows twice.
- `Vexi.refresh()` tells VEXI that you know more now.

A recipe is a `Page` like any other, or `Live`: one that draws itself and listens to the mouse. Give a `Live` one `.holding(page)`, a page that says what it takes and makes, or recipe trees do not know it.

The VEXI JEI Bridge is a source, and the largest example there is. The rest of the interface is on the [Reference](Reference) page.
