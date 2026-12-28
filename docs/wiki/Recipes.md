# Recipes

A `Kind` is one tab in the recipe window. It has an icon, the machines that can do it, and a list of recipes.

## From recipe files

<!-- code: press -->
```java
recipes.add(Kind.of(recipes.recipes(), PressRecipe.TYPE.get(), r -> Page.flow(
                List.of(Slot.ingredient(Slot.Role.IN, r.ingredient(), r.count()),
                        Slot.ingredient(Slot.Role.KEPT, r.mold(), 1)),
                List.of(Slot.item(Slot.Role.OUT, r.result())),
                r.ticks(), List.of()))
        .stations(Items.PISTON, Items.STICKY_PISTON)
        .title(Component.literal("Press"))
        .build());
```

This adds every recipe of that type. The tab uses the recipe type's id and each recipe keeps its own id, so the + button and saved choices in recipe trees work without extra code.

Remember to [send your recipes](Getting-started#send-your-recipes), or the list will be empty.

## From anything else

They don't have to be recipe files. Any list works:

<!-- code: melts -->
```java
record Melt(ItemStack from, int lava, int ticks) {}

private static final List<Melt> MELTS = List.of(
        new Melt(new ItemStack(Items.COBBLESTONE), 250, 200),
        new Melt(new ItemStack(Items.NETHERRACK), 500, 100));
```

<!-- code: melter -->
```java
recipes.add(Kind.of(MELTER, MELTS, m -> Page.flow(
                List.of(Slot.item(Slot.Role.IN, m.from())),
                List.of(Slot.fluid(Slot.Role.OUT, new FluidStack(Fluids.LAVA, m.lava())),
                        Slot.item(Slot.Role.OUT, Items.FLINT, 1).chance(0.1)),
                m.ticks(),
                List.of(Component.literal("Needs a fire below"))))
        .stations(Items.CAULDRON)
        .title(Component.literal("Melter"))
        .build());
```

![The melter's page](images/melter.png)

## Options

| Method | What it does |
|---|---|
| `.stations(...)` | The blocks or tools that can do this, most common one first. They're shown next to the recipes, and pressing U on one opens this tab. |
| `.title(...)` | The name in "Made in ...". Defaults to the first station. |
| `.icon(...)` | The tab's icon. Defaults to the first station. |
| `.key(...)` | Returns a recipe's id. Already done for you if you use recipe files. |

If you use the id of a tab that already exists, yours replaces it. That includes the vanilla ones.

## Slots

```java
Slot.item(Slot.Role.IN, Items.COAL, 8)                 // one item, so many of it
Slot.items(Slot.Role.IN, stacks)                       // any of these; they take turns
Slot.ingredient(Slot.Role.IN, recipe.input(), 2)       // an Ingredient, two of it
Slot.fluid(Slot.Role.OUT, new FluidStack(fluid, 250))  // a liquid, in mB
Slot.stuff(Slot.Role.IN, MANA, 500)                    // neither item nor liquid
```

The role says what happens to the item:

- `IN`: used up
- `KEPT`: needed but not used up, like a mold or a tool
- `OUT`: the result
- `SHOWN`: just for show, looking up the item won't find this recipe

You can add more to a slot:

| Method | What it does |
|---|---|
| `.chance(0.25)` | Shows "25%" in the corner. Trees and the planner use the average. |
| `.noted(text)` | Adds a line to the tooltip. |
| `.marked(mark, note)` | Your own short text in the corner. |
| `.orThis()` | Use this **or** the slot before it, like water or lubricant. Otherwise the tree counts both. |
| `.bared()` | No frame, if your background already has one. |

## Add a machine to an existing tab

<!-- code: stations -->
```java
recipes.addStations(Identifier.withDefaultNamespace("smelting"), Items.MAGMA_BLOCK);
```

Works for vanilla tabs and other mods. [Here's a list of ids](Changing-pages#ids).

## Info pages

For things a recipe can't explain. They get their own "About" tab:

<!-- code: about -->
```java
recipes.addAbout(Items.SPONGE, Component.literal("Elder guardians drop one."),
        Component.literal("Dry a wet one in a furnace, or carry it to the Nether."));
recipes.addAbout(Ask.of(MANA), Component.literal("Gathers around flowers."));
```

![Info page for the sponge](images/about.png)

Use `Component.translatable` so it can be translated. Every call adds a page, every `Component` starts a new line, and long lines wrap.

## Tab order

Vanilla tabs come first, then the rest in the order they were added. To move yours in front of another one:

<!-- code: before -->
```java
recipes.putBefore(PRESS, Identifier.withDefaultNamespace("crafting"));
```

## Good to know

- Your page function doesn't run on the main thread, and it runs again whenever the page is opened. Only read data in there, don't change anything.
- If a recipe throws an error it's skipped, the rest still show.
- Return `null` to skip a recipe yourself.
- When you add a tab under your mod's id, the bridge hides your mod's JEI tabs so nothing shows up twice.
