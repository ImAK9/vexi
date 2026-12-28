# Sources

You probably don't need this. VEXI has no problem with 120,000 recipes, and normal [recipes](Recipes) are faster to look up and work in the planner.

A `Source` is for recipes you can't list up front, because there are too many combinations or you have to get them from somewhere else. It's only asked when a player looks something up.

<!-- code: source -->
```java
screens.source((ask, uses, known) -> {
    if (uses || !ask.stack().is(Items.ENCHANTED_BOOK)) return List.of();
    Page page = Page.flow(List.of(Slot.item(Slot.Role.IN, Items.BOOK, 1)), List.of(Slot.item(Slot.Role.OUT, ask.stack())), 0, List.of());
    return List.of(new Source.Found(ResourceLocation.parse("example:scribe"), Component.literal("Scribe"), null,
            List.of(new ItemStack(Items.LECTERN)), 1, n -> Source.Made.of(page), Set.of()));
});
```

- `find` runs on the main thread for every lookup. Keep it fast or cache the results.
- Every `Found` is a tab. If the id matches an existing tab, the recipes are added to that one.
- `count` is how many recipes there are, and `recipe` creates one when it's about to be shown.
- `hidden` hides VEXI's own version of a recipe if yours is better.
- `known` is everything VEXI already has, so you can skip duplicates.
- Call `Vexi.refresh()` when your answers change.

A recipe can be a normal `Page`, or a `Live` that draws itself and handles the mouse. If you use `Live`, also give it a page with `.holding(page)`, or recipe trees won't know what's in it.

For a big example, look at the VEXI JEI Bridge, it's one large source. The full interface is in the [Reference](Reference#source).
