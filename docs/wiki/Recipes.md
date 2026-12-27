# Recipes

One way of making things is a `Kind`: a tab with an icon, the machines that do it, and its recipes.

## From your recipe files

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

`Kind.of(map, type, page)` takes every recipe of the type. The kind has the type's id, and each recipe keeps its own name, so the + and a player's choices in trees work by themselves. Do not forget to [send the recipes](Getting-started#send-your-recipes).

## From anything else

Recipes need not be recipe files. Any list will do:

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

## The parts of a kind

| Call | What it does |
|---|---|
| `.stations(...)` | Every block or tool that does it, the usual one first. They stand in a row under the title, and looking up what one is used for shows its recipes first. |
| `.title(...)` | "Made in ...". Without it, the first station's name. |
| `.icon(...)` | The picture on the tab. Without it, the first station. |
| `.key(...)` | Each recipe's name on the server. `Kind.of(map, type, page)` sets it for you. |

If your kind has the id of one that is there already, yours takes its place, the game's too.

## Slots

A slot says what the recipe does with a thing:

| Role | Meaning |
|---|---|
| `IN` | used up |
| `KEPT` | needed, but not used up: a mold, a catalyst, a tool |
| `OUT` | made |
| `SHOWN` | only a picture: no lookup finds the recipe by it |

```java
Slot.item(Slot.Role.IN, Items.COAL, 8)                 // one item, so many of it
Slot.items(Slot.Role.IN, stacks)                       // any of these; they take turns
Slot.ingredient(Slot.Role.IN, recipe.input(), 2)       // an Ingredient, two of it
Slot.fluid(Slot.Role.OUT, new FluidStack(fluid, 250))  // a liquid, in mB
Slot.stuff(Slot.Role.IN, MANA, 500)                    // neither item nor liquid
```

And what more there is to say about it:

| Call | What it does |
|---|---|
| `.chance(0.25)` | It comes in a quarter of the cases: "25%" in the corner. Trees and the planner count the average. |
| `.noted(text)` | A line in its tooltip. |
| `.marked(mark, note)` | Your own short text in the corner. |
| `.orThis()` | This **or** the slot before it, not both: water or lubricant. Without it the tree would count both. |
| `.bared()` | No frame, for a page with a picture that has one. |

## More machines for a kind that is there

<!-- code: stations -->
```java
recipes.addStations(Identifier.withDefaultNamespace("smelting"), Items.MAGMA_BLOCK);
```

Works for the game's kinds and for other mods'. The ids are under [Changing other pages](Changing-pages#the-ids).

## A text about an item

For what no recipe can say. It gets a tab of its own, "About":

<!-- code: about -->
```java
recipes.addAbout(Items.SPONGE, Component.literal("Elder guardians drop one."),
        Component.literal("Dry a wet one in a furnace, or carry it to the Nether."));
recipes.addAbout(Ask.of(MANA), Component.literal("Gathers around flowers."));
```

![A text about the sponge](images/about.png)

Use `Component.translatable`. Each call makes one page, each `Component` a line, and long lines are broken.

## The order of the tabs

Tabs stand in the order they were added, the game's first. To put yours before another:

<!-- code: before -->
```java
recipes.putBefore(PRESS, Identifier.withDefaultNamespace("crafting"));
```

## Good to know

- The function that makes a page is called away from the game's main thread, and again each time the page is looked at. So it may only read.
- One recipe that throws is left out. The others are shown.
- Return `null` for a recipe you do not want to show.
- Once your mod adds a kind under its own id, the tabs of its JEI plugin are left out, so nothing shows twice.
