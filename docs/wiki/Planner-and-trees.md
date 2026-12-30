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

If your machine does recipes of vanilla or another mod, like a powered furnace, use `addMachines` instead. It adds your machine and keeps the ones that are already there:

<!-- code: machines -->
```java
recipes.addMachines(ResourceLocation.withDefaultNamespace("smelting"), (recipe, page) -> List.of(
        new Work(new ItemStack(Items.MAGMA_BLOCK), null, 1, page.ticks() / 2.0, 1000, "FE", FluidStack.EMPTY, List.of())));
```

## Upgrades

If your machines take upgrades, tell VEXI which ones fit. Players then get + and - buttons where they pick the machine, and the planner counts the speed, the power and what the upgrades cost.

<!-- code: upgrades -->
```java
recipes.addUpgrades(Items.PISTON,
        Upgrade.of(Items.SUGAR, 8, 10, 100),            // 8 fit in: 10 times as fast, for 100 times the power
        Upgrade.even(Items.SLIME_BALL, 4, 1, 0.5));     // 4 fit in: half the power, a bit less with each
```

The numbers are for all of them together. With `of`, every upgrade helps by the same factor. With `even`, every one adds the same amount.

If your upgrades work differently, use your own formula. `work.with(speed, power)` takes how many times as fast it is and how many times the power it uses each tick:

<!-- code: formula -->
```java
recipes.addUpgrades(Items.STICKY_PISTON, 4,             // 4 slots for all upgrades together
        Upgrade.of(Items.SUGAR, 4, (work, count) -> work.with(1 + count, 1 + count * count)));
```

You only need this once for each machine, it counts in all its tabs. Upgrades that give more items aren't supported yet.

## Without code

All of this works with a file too, in a mod or a resource pack: `assets/<your mod>/vexi_machines/<any name>.json`

```json
{
  "upgrades": {
    "example:speed_upgrade": {"most": 8, "speed": 10, "power": 100},
    "example:energy_upgrade": {"most": 8, "power": 0.1}
  },
  "machines": [
    {
      "item": "example:crusher",
      "tabs": ["example:crushing"],
      "tier": 1,
      "ticks": 200,
      "power": 50,
      "unit": "FE",
      "upgrades": ["example:speed_upgrade", "example:energy_upgrade"]
    }
  ]
}
```

For a machine:

| Value | What it is |
|---|---|
| `item` | The machine |
| `tabs` | The ids of the tabs it works in |
| `ticks` | Time for one recipe. Leave it out to use the time on the page. |
| `speed` | How many times as fast it is, 1 if you leave it out |
| `at_once` | How many recipes it does at the same time |
| `whole` | `true` if the time is rounded up to whole ticks, upgrades included |
| `power`, `unit` | What the whole machine uses each tick. Use 0 if it needs none, and leave it out if you don't know. |
| `energy` | What one recipe uses in total, instead of `power` |
| `fluid`, `amount` | A fluid it runs on, and how much each tick in mB |
| `tier` | Same as in `Work` |
| `name` | A different name for the machine |
| `keeps` | Items it doesn't use up, like molds, if your JEI page doesn't say so |
| `upgrades`, `slots` | What fits in, and how many in total if they share the slots |

For an upgrade:

| Value | What it is |
|---|---|
| `most` | How many fit into one machine |
| `speed`, `power` | How many times as fast it is, and how many times the power it uses each tick, with all of them in |
| `at_once` | How many times as many recipes it does at the same time, for the same power |
| `even` | `true` if every one adds the same amount |
| `place` | Any name. Only one kind of upgrade with the same name fits into a machine. |

If your upgrades don't follow a formula, write a list with one number for each: `"speed": [1.5, 2.5, 5, 10]`.

If the time or power is different for each recipe, write the name of the field or method in your recipe class instead of a number. Dots go deeper:

```json
{"item": "example:crusher", "tabs": ["example:crushing"], "ticks": "duration", "energy": "cost.energy"}
```

This works for recipes the game loads and for JEI pages.

Items of mods that aren't installed are skipped, so one file can cover several mods.

## What VEXI already knows

VEXI knows these machines, with the upgrades that fit into them:

- **Mekanism**: machines and factories up to the crystallizer
- **Modern Industrialization**: all machines, and the efficiency settings of MI Tweaks
- **Extended Industrialization**: all machines with recipes, the large furnaces and macerators and the processing array too
- **Applied Energistics**: inscriber
- **ExtendedAE**: circuit cutter, crystal assembler, extended inscriber
- **Advanced AE**: reaction chamber
- **Powah**: energizing rods
- **Industrial Foregoing**: latex processing unit, dissolution chamber, washing factory
- **Farmer's Delight**: cooking pot
- **Create**: millstone, crushing wheels, press, mixer, saw, deployer and spout. You pick the speed, 16 to 256 RPM, and see how much stress it takes. Crushing wheels are counted for one item at a time.

If a mod changes and VEXI can't find a number any more, that machine is shown without a count.

If you support VEXI yourself, your numbers are used instead of ours. A resource pack beats both, so packs that change a mod's config can fix the numbers. For each machine the order is:

1. a resource pack's file
2. a mod's file
3. a mod's plugin
4. what VEXI knows itself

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
