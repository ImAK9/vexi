# Planner and trees

Your recipes are in recipe trees as soon as VEXI shows them. The factory planner counts them too: it takes the page's time and the first station. With a little more it knows all your machines.

## How fast your machines are

<!-- code: work -->
```java
recipes.addWork(PRESS, (recipe, page) -> List.of(
        // machine, name, tier, ticks, energy each time, its unit, a liquid it runs on, what it is built from
        new Work(new ItemStack(Items.PISTON), null, 1, page.ticks(), 20 * page.ticks(), "FE", FluidStack.EMPTY, List.of()),
        new Work(new ItemStack(Items.STICKY_PISTON), null, 2, page.ticks() / 4.0, 20 * page.ticks(), "FE", FluidStack.EMPTY, List.of())));
```

One `Work` for each machine that does the recipe:

| Part | What it is |
|---|---|
| `machine`, `name` | The item, and another name for it or `null` |
| `tier` | The same number for what a player has at the same time, higher for better. 0 needs nothing. The planner takes one tier for the whole factory until the player picks another. |
| `ticks` | How long one recipe takes, running warm and without a pause. Half of it for a machine that does two at once. |
| `energy`, `unit` | What one recipe takes, and what it is called. Below 0 for a machine that makes energy. |
| `fluid` | A liquid it runs on that the page does not show, such as steam |
| `build` | What a multiblock is built from; empty for a single block |

`Work.timed(machine, ticks)` is for one whose power nobody knows, `Work.free(machine, tier, ticks)` for one that runs on nothing. Return `null` for a recipe done by hand or by strikes, so that nobody guesses.

The recipe window shows it too. If all machines run on the same power, it stands under the time, for the time the page says. Over the arrow a tooltip lists what each machine gets to.

You can say it about other mods' kinds and the game's too. The last one counts.

## Ways without a page

Some things are made without a recipe: a tree tap, a turbine, a cobblestone generator. The planner can know them though no page shows them:

<!-- code: planned -->
```java
recipes.addPlanned(Kind.of(DRIP, List.of(1000), mb -> Page.flow(
        List.of(), List.of(Slot.fluid(Slot.Role.OUT, new FluidStack(Fluids.LAVA, mb))), 24000, List.of()))
        .stations(Items.POINTED_DRIPSTONE).build());
recipes.addWork(DRIP, (recipe, page) -> List.of(Work.free(new ItemStack(Items.POINTED_DRIPSTONE), 0, page.ticks())));
```

They need an `addWork` too. The first way for a thing is the usual one.

## Multiblocks

Say what a multiblock takes besides its controller:

<!-- code: build -->
```java
recipes.addBuild(Items.BEACON, List.of(new ItemStack(Items.IRON_BLOCK, 164)));
```

The controller gets a tab "Blocks to build it", and its recipe tree a branch with all of them.

## What helps the tree

- Mark what is not used up as `KEPT`. It is needed once, however many are made.
- Use `.chance(...)` for what does not always come. The average counts.
- Use `.orThis()` for "this or that". Otherwise both are counted.
