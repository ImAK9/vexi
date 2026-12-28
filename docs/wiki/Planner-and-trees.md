# Planner and trees

Your recipes already work in recipe trees. The factory planner uses the page's time and your first station, so for a simple machine you don't have to do anything here. If you have several tiers, or want power to be counted, read on.

## Machine speeds

<!-- code: work -->
```java
recipes.addWork(PRESS, (recipe, page) -> List.of(
        // machine, name, tier, ticks, energy each time, its unit, a liquid it runs on, what it is built from
        new Work(new ItemStack(Items.PISTON), null, 1, page.ticks(), 20 * page.ticks(), "FE", FluidStack.EMPTY, List.of()),
        new Work(new ItemStack(Items.STICKY_PISTON), null, 2, page.ticks() / 4.0, 20 * page.ticks(), "FE", FluidStack.EMPTY, List.of())));
```

Return one `Work` for every machine that can do the recipe:

| Value | What it is |
|---|---|
| `machine`, `name` | The item, and a different name if you want one, otherwise `null` |
| `tier` | Machines players get around the same time share a number, higher is better. 0 is for things that need nothing. The planner uses one tier for the whole factory until the player picks another machine. |
| `ticks` | Time for one recipe at full speed. If it does two at once, use half. |
| `energy`, `unit` | Energy for one recipe and what it's called. Negative if the machine makes energy. |
| `fluid` | A fluid it runs on that isn't on the page, like steam |
| `build` | The blocks it's built from if it's a multiblock, otherwise empty |

Two shortcuts: `Work.timed(machine, ticks)` if you don't know the power, and `Work.free(machine, tier, ticks)` if it doesn't use any. Return `null` for things done by hand, the planner won't guess a number then.

Players see this in the recipe window too. The power goes under the time if every machine uses the same, and hovering the arrow shows how fast each machine is.

You can also set this for vanilla tabs and other mods. If two plugins do it, the last one wins.

## Things without a recipe

Tree taps, turbines, cobblestone generators and so on don't have a recipe, but the planner can still use them:

<!-- code: planned -->
```java
recipes.addPlanned(Kind.of(DRIP, List.of(1000), mb -> Page.flow(
        List.of(), List.of(Slot.fluid(Slot.Role.OUT, new FluidStack(Fluids.LAVA, mb))), 24000, List.of()))
        .stations(Items.POINTED_DRIPSTONE).build());
recipes.addWork(DRIP, (recipe, page) -> List.of(Work.free(new ItemStack(Items.POINTED_DRIPSTONE), 0, page.ticks())));
```

These need `addWork` as well. If there's more than one way to make something, the first is the default.

## Multiblocks

List the blocks a multiblock needs, without the controller:

<!-- code: build -->
```java
recipes.addBuild(Items.BEACON, List.of(new ItemStack(Items.IRON_BLOCK, 164)));
```

The controller gets a "Blocks to build it" tab, and the blocks are added to its recipe tree.

## Getting the numbers right

- Use `KEPT` for things that aren't used up, so they're only counted once.
- Use `.chance(...)` for random outputs. The average is used.
- Use `.orThis()` if it's one or the other, or both get counted.
