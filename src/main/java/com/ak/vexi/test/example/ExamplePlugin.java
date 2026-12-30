package com.ak.vexi.test.example;

import com.ak.vexi.api.AddItems;
import com.ak.vexi.api.AddRecipes;
import com.ak.vexi.api.Ask;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Known;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.Stuff;
import com.ak.vexi.api.Upgrade;
import com.ak.vexi.api.Work;
import com.ak.vexi.api.client.AddScreens;
import com.ak.vexi.api.client.Filler;
import com.ak.vexi.api.client.Painter;
import com.ak.vexi.api.client.Plugin;
import com.ak.vexi.api.client.Source;
import com.ak.vexi.api.client.Vexi;
import com.ak.vexi.api.client.VexiPlugin;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockItemTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.List;
import java.util.Set;

/**
 * Uses every part of the API. The wiki's code is cut out of here by tools/wiki/build.py, between the wiki marks, so it always compiles; ApiTests checks what
 * comes of it. Needs a mod that does not exist, so that it never loads by itself.
 */
@VexiPlugin(needs = "example_is_only_for_tests")
public final class ExamplePlugin implements Plugin {
    public static final Identifier PRESS = Identifier.parse("example:press"), MELTER = Identifier.parse("example:melter"), ALTAR = Identifier.parse("example:altar"), DRIP = Identifier.parse("example:drip");
    public boolean ready;

    // <wiki stuff>
    public static final Stuff MANA = Stuff.of(
            Identifier.parse("example:mana"),
            Component.literal("Mana"),
            new Stuff.Icon.Texture(Identifier.withDefaultNamespace("textures/item/heart_of_the_sea.png"), 0xFFFFFFFF),
            "");                                    // the unit behind amounts, "mB" for a gas
    // </wiki>

    @Override
    public void recipes(AddRecipes recipes) {
        press(recipes);
        melter(recipes);
        altar(recipes);
        others(recipes);
        planner(recipes);
    }

    private static void press(AddRecipes recipes) {
        // <wiki press>
        recipes.add(Kind.of(recipes.recipes(), PressRecipe.TYPE.get(), r -> Page.flow(
                        List.of(Slot.ingredient(Slot.Role.IN, r.ingredient(), r.count()),
                                Slot.ingredient(Slot.Role.KEPT, r.mold(), 1)),
                        List.of(Slot.item(Slot.Role.OUT, r.result())),
                        r.ticks(), List.of()))
                .stations(Items.PISTON, Items.STICKY_PISTON)
                .title(Component.literal("Press"))
                .build());
        // </wiki>
    }

    // <wiki melts>
    record Melt(ItemStack from, int lava, int ticks) {}

    private static final List<Melt> MELTS = List.of(
            new Melt(new ItemStack(Items.COBBLESTONE), 250, 200),
            new Melt(new ItemStack(Items.NETHERRACK), 500, 100));
    // </wiki>

    private static void melter(AddRecipes recipes) {
        // <wiki melter>
        recipes.add(Kind.of(MELTER, MELTS, m -> Page.flow(
                        List.of(Slot.item(Slot.Role.IN, m.from())),
                        List.of(Slot.fluid(Slot.Role.OUT, new FluidStack(Fluids.LAVA, m.lava())),
                                Slot.item(Slot.Role.OUT, Items.FLINT, 1).chance(0.1)),
                        m.ticks(),
                        List.of(Component.literal("Needs a fire below"))))
                .stations(Items.CAULDRON)
                .title(Component.literal("Melter"))
                .build());
        // </wiki>
    }

    private static void altar(AddRecipes recipes) {
        // <wiki altar>
        Identifier moon = Identifier.withDefaultNamespace("textures/mob_effect/night_vision.png");
        Identifier flame = Identifier.withDefaultNamespace("textures/gui/sprites/container/furnace/lit_progress.png");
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
        // </wiki>
    }

    private static void others(AddRecipes recipes) {
        // <wiki stations>
        recipes.addStations(Identifier.withDefaultNamespace("smelting"), Items.MAGMA_BLOCK);
        // </wiki>
        // <wiki about>
        recipes.addAbout(Items.SPONGE, Component.literal("Elder guardians drop one."),
                Component.literal("Dry a wet one in a furnace, or carry it to the Nether."));
        recipes.addAbout(Ask.of(MANA), Component.literal("Gathers around flowers."));
        // </wiki>
        // <wiki build>
        recipes.addBuild(Items.BEACON, List.of(new ItemStack(Items.IRON_BLOCK, 164)));
        // </wiki>
        // <wiki change>
        recipes.change(Identifier.withDefaultNamespace("smelting"), (page, recipe, key) ->
                page.plus(Component.literal("Also works on a magma block")));
        // </wiki>
        // <wiki hide>
        recipes.hide(ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace("bread")));
        recipes.hideKind(Identifier.withDefaultNamespace("fuel"));
        recipes.change(Identifier.withDefaultNamespace("stonecutting"), (page, recipe, key) ->
                page.slots().getLast().items().getFirst().is(BlockItemTags.STAIRS.item()) ? null : page);
        // </wiki>
        // <wiki before>
        recipes.putBefore(PRESS, Identifier.withDefaultNamespace("crafting"));
        // </wiki>
    }

    private static void planner(AddRecipes recipes) {
        // <wiki work>
        recipes.addWork(PRESS, (recipe, page) -> List.of(
                // machine, name, tier, ticks, energy each time, its unit, a liquid it runs on, what it is built from
                new Work(new ItemStack(Items.PISTON), null, 1, page.ticks(), 20 * page.ticks(), "FE", FluidStack.EMPTY, List.of()),
                new Work(new ItemStack(Items.STICKY_PISTON), null, 2, page.ticks() / 4.0, 20 * page.ticks(), "FE", FluidStack.EMPTY, List.of())));
        // </wiki>
        // <wiki upgrades>
        recipes.addUpgrades(Items.PISTON,
                Upgrade.of(Items.SUGAR, 8, 10, 100),            // 8 fit in: 10 times as fast, for 100 times the power
                Upgrade.even(Items.SLIME_BALL, 4, 1, 0.5));     // 4 fit in: half the power, a bit less with each
        // </wiki>
        // <wiki formula>
        recipes.addUpgrades(Items.STICKY_PISTON, 4,             // 4 slots for all upgrades together
                Upgrade.of(Items.SUGAR, 4, (work, count) -> work.with(1 + count, 1 + count * count)));
        // </wiki>
        // <wiki machines>
        recipes.addMachines(Identifier.withDefaultNamespace("smelting"), (recipe, page) -> List.of(
                new Work(new ItemStack(Items.MAGMA_BLOCK), null, 1, page.ticks() / 2.0, 1000, "FE", FluidStack.EMPTY, List.of())));
        // </wiki>
        // <wiki planned>
        recipes.addPlanned(Kind.of(DRIP, List.of(1000), mb -> Page.flow(
                List.of(), List.of(Slot.fluid(Slot.Role.OUT, new FluidStack(Fluids.LAVA, mb))), 24000, List.of()))
                .stations(Items.POINTED_DRIPSTONE).build());
        recipes.addWork(DRIP, (recipe, page) -> List.of(Work.free(new ItemStack(Items.POINTED_DRIPSTONE), 0, page.ticks())));
        // </wiki>
    }

    @Override
    public void items(AddItems items) {
        // <wiki list>
        items.hide(Items.BARRIER, Items.LIGHT);
        items.hide(stack -> stack.is(ItemTags.BANNERS));
        ItemStack named = new ItemStack(Items.DIAMOND_SWORD);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("The Example"));
        items.addAfter(Items.DIAMOND_SWORD, named);
        // </wiki>
        // <wiki words>
        items.addWords(Items.CRAFTING_TABLE, "workbench");
        // </wiki>
        // <wiki family>
        items.addFamily(Identifier.parse("example:music"), stack -> stack.has(DataComponents.JUKEBOX_PLAYABLE));
        items.alone(stack -> stack.is(ItemTags.PICKAXES));
        // </wiki>
        // <wiki variants>
        items.variants(Items.DIAMOND_SWORD, stack -> stack.get(DataComponents.CUSTOM_NAME));
        // </wiki>
        // <wiki tip>
        items.addTip(thing -> thing.stack().is(Items.PISTON)
                ? List.of(Component.literal("Tier 1").withStyle(ChatFormatting.GOLD))
                : List.of());
        // </wiki>
    }

    @Override
    public void screens(AddScreens screens) {
        // <wiki clear>
        screens.keepClear(PressScreen.class, screen -> List.of(screen.panel()));
        // </wiki>
        // <wiki arrow>
        screens.arrow(PressScreen.class, screen -> new AddScreens.Arrow(screen.getLeftPos() + 84, screen.getTopPos() + 35, 24, 17, PRESS));
        // </wiki>
        // <wiki under>
        screens.under(PressScreen.class, (screen, mx, my) ->
                screen.tank().has(mx, my) ? Ask.of(new FluidStack(screen.inTank(), 1)) : null);
        // </wiki>
        // <wiki drops>
        screens.drops(PressScreen.class, (screen, thing) -> thing.stack().isEmpty() ? List.of()
                : List.of(Source.Drop.of(screen.filterSlot(), () -> screen.setFilter(thing.stack()))));
        screens.send(PressScreen.class, (screen, thing) -> {
            if (thing.stack().isEmpty() || !screen.filter.isEmpty()) return false;
            screen.setFilter(thing.stack());
            return true;
        });
        // </wiki>
        // <wiki plus>
        screens.plus(PressMenu.class, PRESS, PressMenu.INPUT, PressMenu.MOLD);
        // </wiki>
        // <wiki filler>
        screens.plus((menu, kind, recipe, page) -> {
            if (!(menu instanceof PressMenu press) || !kind.id().equals(MELTER)) return null;   // nothing to do with us: no +
            if (press.getSlot(PressMenu.INPUT).hasItem()) return Filler.Offer.no(Component.literal("Empty it first"), slot -> false);
            return new Filler.Offer(true, Component.literal("Remember this recipe"), shift -> {
                // send your own packet to the server here
            });
        });
        // </wiki>
        // <wiki paint>
        screens.paint(ALTAR, new Painter() {
            @Override
            public void over(GuiGraphicsExtractor g, Painter.Shown page) {
                if (page.over(24, 24, 18, 18)) g.outline(page.x() + 23, page.y() + 23, 20, 20, 0xFF7A3FD0);
            }
        });
        // </wiki>
        // <wiki source>
        screens.source((ask, uses, known) -> {
            if (uses || !ask.stack().is(Items.ENCHANTED_BOOK)) return List.of();
            Page page = Page.flow(List.of(Slot.item(Slot.Role.IN, Items.BOOK, 1)), List.of(Slot.item(Slot.Role.OUT, ask.stack())), 0, List.of());
            return List.of(new Source.Found(Identifier.parse("example:scribe"), Component.literal("Scribe"), null,
                    List.of(new ItemStack(Items.LECTERN)), 1, n -> Source.Made.of(page), Set.of()));
        });
        // </wiki>
    }

    @Override
    public void ready(Known known) {
        // <wiki known>
        for (Known.Entry e : known.making(Ask.of(Items.IRON_INGOT)))
            System.out.println(e.kind().title().getString() + ": " + e.key());
        // </wiki>
        ready = true;
    }

    /** Never called: only shows how. */
    static void ask() {
        // <wiki open>
        Vexi.showRecipes(Ask.of(Items.IRON_INGOT));
        Vexi.showUses(Ask.of(new FluidStack(Fluids.LAVA, 1)));
        Vexi.showKind(PRESS);
        Vexi.showTree(Ask.of(Items.PISTON));
        // </wiki>
        // <wiki search>
        if (Vexi.isListed()) Vexi.search("@example");
        // </wiki>
    }
}
