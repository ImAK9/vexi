package com.ak.vexi.test;

import com.ak.vexi.api.AddItems;
import com.ak.vexi.api.AddRecipes;
import com.ak.vexi.api.Ask;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Known;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.Stuff;
import com.ak.vexi.api.Work;
import com.ak.vexi.api.Upgrade;
import com.ak.vexi.api.client.AddScreens;
import com.ak.vexi.api.client.Plugin;
import com.ak.vexi.api.client.Source;
import com.ak.vexi.book.Abouts;
import com.ak.vexi.book.Book;
import com.ak.vexi.book.Builds;
import com.ak.vexi.book.GameKinds;
import com.ak.vexi.client.Plugins;
import com.ak.vexi.client.ViewerClient;
import com.ak.vexi.loader.Loader;
import com.ak.vexi.net.FillSlots;
import com.ak.vexi.test.example.ExamplePlugin;
import com.ak.vexi.test.example.PressMenu;
import com.ak.vexi.test.example.PressRecipe;
import com.ak.vexi.test.example.PressScreen;
import com.ak.vexi.tree.Plan;
import com.ak.vexi.tree.Machines;
import com.ak.vexi.tree.Pool;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.tree.Trees;
import com.ak.vexi.tree.Way;
import com.ak.vexi.tree.Ways;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.ak.vexi.test.BookTests.check;
import static com.ak.vexi.test.BookTests.same;

/** What comes of all that a plugin can say, with the example the wiki's code is cut from. */
final class ApiTests {
    private static final ExamplePlugin EXAMPLE = new ExamplePlugin();
    private static @org.jspecify.annotations.Nullable Made made;

    private ApiTests() {}

    private record Made(AddItems items, AddRecipes recipes, Book book) {}

    private static RecipeManager recipes(net.minecraft.server.level.ServerLevel level, List<RecipeHolder<?>> all) {
        RecipeManager recipes = new RecipeManager(level.registryAccess());
        recipes.replaceRecipes(all);
        return recipes;
    }

    /** As ClientBook does it. */
    private static Made make(GameTestHelper h, List<Plugin> plugins) {
        var level = h.getLevel();
        AddItems told = new AddItems(level.registryAccess(), BookTests.items(h));
        Plugins.each(plugins, "items", p -> p.items(told));
        List<ItemStack> items = told.finish();
        List<RecipeHolder<?>> all = new ArrayList<>(level.getRecipeManager().getRecipes());
        all.add(new RecipeHolder<>(ResourceLocation.parse("example:disc"),
                new PressRecipe(Ingredient.of(Items.IRON_INGOT), 2, Ingredient.of(Items.BRICK, Items.NETHER_BRICK), new ItemStack(Items.HEAVY_WEIGHTED_PRESSURE_PLATE), 80)));
        AddRecipes recipes = new AddRecipes(level.registryAccess(), recipes(level, all));
        Plugins.each(plugins, "recipes", p -> p.recipes(recipes));
        List<Kind<?>> kinds = new ArrayList<>(GameKinds.addTo(recipes, level.potionBrewing(), GameKinds.fuels(), items));
        Builds.of(recipes.builds()).forEach(k -> kinds.add(recipes.finished(k)));
        kinds.addAll(Abouts.of(recipes.abouts()));
        return new Made(told, recipes, Book.make(items, told.words(), told.families(), recipes.sorted(kinds), id -> id));
    }

    private static Made example(GameTestHelper h) {
        if (made == null) made = make(h, List.of(EXAMPLE));
        return made;
    }

    private static ResourceLocation game(String id) {
        return ResourceLocation.withDefaultNamespace(id);
    }

    static void recipes(GameTestHelper h) {
        Book book = example(h).book;
        List<Known.Entry> press = book.all(ExamplePlugin.PRESS);
        same(h, press.size(), 1, "recipes of the press");
        Known.Entry disc = press.getFirst();
        same(h, String.valueOf(disc.key()), "example:disc", "the recipe's own name");
        same(h, disc.page().slots().getFirst().count(), 2L, "ingots");
        check(h, disc.page().slots().get(1).role() == Slot.Role.KEPT && disc.page().slots().get(1).items().size() == 2, "the mold is used up");
        same(h, disc.page().ticks(), 80, "ticks");
        same(h, disc.kind().title().getString() + " " + disc.kind().stations().size(), "Press 2", "the kind");
        check(h, book.making(Ask.of(Items.HEAVY_WEIGHTED_PRESSURE_PLATE)).stream().anyMatch(e -> e.kind().id().equals(ExamplePlugin.PRESS)), "what it makes is not found");
        check(h, book.using(Ask.of(Items.PISTON)).getFirst().kind().id().equals(ExamplePlugin.PRESS), "a station does not show what it makes first");
        List<Known.Entry> melts = book.all(ExamplePlugin.MELTER);
        same(h, melts.size(), 2, "melts");
        same(h, melts.getFirst().page().slots().getLast().mark().getString(), "10%", "the chance");
        same(h, book.kinds().getFirst().id(), ExamplePlugin.PRESS, "the first tab");
        same(h, book.kinds().get(1).id(), game("crafting"), "the second tab");
        same(h, book.all(ResourceLocation.parse("example:none")).size(), 0, "recipes of a kind that is not there");
    }

    static void chances(GameTestHelper h) {
        Slot s = Slot.item(Slot.Role.OUT, Items.STONE, 1);
        same(h, List.of(0.25, 1.0, 0.125, 0.05, 0.005, 0.0001).stream().map(c -> s.chance(c).mark().getString()).toList(), List.of("25%", "100%", "13%", "5%", "0.5%", "0.01%"), "chances as they are written");
    }

    static void changed(GameTestHelper h) {
        Book book = example(h).book, plain = BookTests.game(h);
        List<Known.Entry> smelting = book.all(game("smelting"));
        same(h, smelting.size(), plain.all(game("smelting")).size(), "smelting recipes");
        check(h, smelting.stream().allMatch(e -> e.page().lines().getLast().getString().equals("Also works on a magma block")), "a smelting page without the line");
        check(h, smelting.getFirst().kind().stations().stream().anyMatch(s -> s.is(Items.MAGMA_BLOCK)), "the magma block is no furnace");
        same(h, book.making(Ask.of(Items.BREAD)).size(), 0, "ways to make bread");
        check(h, !plain.making(Ask.of(Items.BREAD)).isEmpty(), "bread can not be made at all");
        same(h, book.all(game("fuel")).size(), 0, "fuels");
        check(h, book.all(game("stonecutting")).stream().noneMatch(e -> e.page().slots().getLast().items().getFirst().is(net.minecraft.tags.ItemTags.STAIRS)), "stairs are still cut");
        check(h, !book.all(game("stonecutting")).isEmpty(), "nothing is cut");
        same(h, book.making(Ask.of(Items.BEACON)).stream().filter(e -> e.kind().id().equals(Builds.ID)).count(), 1L, "the beacon's blocks");
    }

    static void abouts(GameTestHelper h) {
        Book book = example(h).book;
        for (List<Known.Entry> found : List.of(book.making(Ask.of(Items.SPONGE)), book.using(Ask.of(Items.SPONGE)))) {
            Known.Entry about = found.stream().filter(e -> e.kind().id().equals(Abouts.ID)).findFirst().orElseThrow();
            same(h, about.page().lines().size(), 2, "lines about a sponge");
        }
        check(h, book.making(Ask.of(ExamplePlugin.MANA)).stream().anyMatch(e -> e.kind().id().equals(Abouts.ID)), "nothing about mana");
        check(h, new Ways(book, (t, to) -> java.util.Set.of()).of(Thing.of(new ItemStack(Items.SPONGE))).stream().noneMatch(w -> w.kind().equals(Abouts.ID)), "a text is a way to make a sponge");
    }

    static void items(GameTestHelper h) {
        Made m = example(h);
        var shelf = m.book.shelf;
        List<ItemStack> all = java.util.stream.IntStream.range(0, shelf.size()).mapToObj(shelf::item).toList();
        check(h, all.stream().noneMatch(s -> s.is(Items.BARRIER) || s.is(net.minecraft.tags.ItemTags.BANNERS)), "what is hidden is there");
        int sword = -1;
        for (int i = 0; i < all.size(); i++) if (all.get(i).is(Items.DIAMOND_SWORD)) sword = sword < 0 ? i : sword;
        check(h, sword >= 0 && all.get(sword + 1).has(DataComponents.CUSTOM_NAME), "the named sword is not behind the plain one");
        check(h, java.util.Arrays.stream(shelf.find("workbench")).anyMatch(i -> shelf.item(i).is(Items.CRAFTING_TABLE)), "workbench finds no crafting table");
        var cells = shelf.cells(shelf.find(""), true);
        check(h, cells.stream().anyMatch(c -> shelf.item(c.first()).has(DataComponents.JUKEBOX_PLAYABLE) && c.members().length > 10), "the discs have a cell each");
        check(h, cells.stream().filter(c -> shelf.item(c.first()).is(net.minecraft.tags.ItemTags.PICKAXES)).allMatch(c -> c.part() == com.ak.vexi.book.Shelf.Part.ONE), "pickaxes share a cell");
        check(h, cells.stream().anyMatch(c -> shelf.item(c.first()).is(net.minecraft.tags.ItemTags.AXES) && c.part() == com.ak.vexi.book.Shelf.Part.CLOSED), "the viewer's own families are gone");
        same(h, m.items.tips().getFirst().of(Ask.of(Items.PISTON)).size(), 1, "lines about a piston");
    }

    /** Which one it is matters, the rest does not. */
    static void variants(GameTestHelper h) {
        example(h);
        make(h, List.of(EXAMPLE));   // the last one read counts
        ItemStack one = new ItemStack(Items.DIAMOND_SWORD), worn, other = one.copy();
        one.set(DataComponents.CUSTOM_NAME, Component.literal("A"));
        other.set(DataComponents.CUSTOM_NAME, Component.literal("B"));
        worn = one.copy();
        worn.setDamageValue(5);
        Ask ask = Ask.of(one);
        check(h, ask.strict() && ask.is(worn) && !ask.is(other) && ask.is(new ItemStack(Items.DIAMOND_SWORD)), "variants are not told apart");
        new AddItems(h.getLevel().registryAccess(), List.of()).finish();
        check(h, !Ask.of(one).strict(), "variants of a plugin that is gone");
    }

    /** Stuff: found, counted in trees and the planner, and read again from a file. */
    static void stuff(GameTestHelper h) {
        Book book = example(h).book;
        Ask mana = Ask.of(ExamplePlugin.MANA);
        same(h, book.using(mana).stream().filter(e -> e.kind().id().equals(ExamplePlugin.ALTAR)).count(), 1L, "uses of mana");
        same(h, book.using(Ask.of(Stuff.of(ResourceLocation.parse("example:mana"), Component.empty(), new Stuff.Icon.OfItem(ItemStack.EMPTY), ""))).size(), book.using(mana).size(), "uses of another object with mana's id");
        same(h, book.using(Ask.of(Stuff.of(ResourceLocation.parse("example:other"), Component.empty(), new Stuff.Icon.OfItem(ItemStack.EMPTY), ""))).size(), 0, "uses of other stuff");
        check(h, !mana.isEmpty() && !mana.same(Ask.of(Items.STONE)) && mana.same(Ask.of(ExamplePlugin.MANA)), "mana is not itself");
        Ways ways = new Ways(book, (t, to) -> java.util.Set.of()).building(example(h).recipes.builds()).working(example(h).recipes.works(), example(h).recipes.planned());
        Thing diamond = Thing.of(new ItemStack(Items.DIAMOND));
        Way way = ways.of(diamond).stream().filter(w -> w.kind().equals(ExamplePlugin.ALTAR)).findFirst().orElseThrow();
        Trees trees = new Trees();
        Trees.Tree tree = new Trees.Tree(diamond);
        tree.count = 3;
        trees.groups.getFirst().trees.add(tree);
        trees.choose(tree, diamond, way.id());
        Plan plan = new Plan(List.of(tree.goal()), trees.choices(List.of(tree), ways), new Pool());
        same(h, plan.costs.stream().filter(c -> c.thing.stuff != null).map(c -> c.thing.id() + " " + c.need).toList(), List.of("example:mana 1500"), "mana for three diamonds");
        Trees again = Trees.read(trees.write(h.getLevel().registryAccess()), h.getLevel().registryAccess());
        Trees.Tree of = new Trees.Tree(Thing.of(ExamplePlugin.MANA));
        again.groups.getFirst().trees.add(of);
        Thing back = Trees.read(again.write(h.getLevel().registryAccess()), h.getLevel().registryAccess()).all().getLast().thing;
        check(h, back.equals(Thing.of(ExamplePlugin.MANA)) && back.name().getString().equals("Mana"), "mana from a file is " + back.name().getString());
    }

    static void planner(GameTestHelper h) {
        Made m = example(h);
        Ways ways = new Ways(m.book, (t, to) -> java.util.Set.of()).working(m.recipes.works(), m.recipes.planned());
        Way disc = ways.of(Thing.of(new ItemStack(Items.HEAVY_WEIGHTED_PRESSURE_PLATE))).stream().filter(w -> w.kind().equals(ExamplePlugin.PRESS)).findFirst().orElseThrow();
        same(h, disc.works().stream().map(w -> w.tier() + " " + w.ticks()).toList(), List.of("1 80.0", "2 20.0"), "how fast the press is");
        same(h, ways.planned(Thing.of(Fluids.LAVA)).size(), 1, "ways only the planner knows");
        same(h, m.book.all(ExamplePlugin.DRIP).size(), 0, "pages of what only the planner knows");
        // machines beside a furnace, and what goes into the press
        ResourceLocation smelting = ResourceLocation.withDefaultNamespace("smelting");
        ways.working(Machines.workers(m.recipes.works(), m.recipes.machines(), new Machines.Files(), new Machines.Files(), Map.of(smelting, new ItemStack(Items.FURNACE))), m.recipes.planned())
                .upgrading(Machines.upgrades(m.recipes.upgrades(), new Machines.Files(), new Machines.Files()));
        Way glass = ways.of(Thing.of(new ItemStack(Items.GLASS))).stream().filter(w -> w.kind().equals(smelting)).findFirst().orElseThrow();
        same(h, glass.works().stream().map(w -> w.machine().getItem() + " " + w.ticks()).toList(), List.of("minecraft:furnace 200.0", "minecraft:magma_block 100.0"), "a machine beside the furnace");
        Upgrade.Slots piston = ways.upgrades(disc.works().getFirst()), sticky = ways.upgrades(disc.works().get(1));
        Work first = disc.works().getFirst(), fast = piston.upgrades().getFirst().effect().with(first, 8), less = piston.upgrades().get(1).effect().with(first, 2);
        same(h, piston.slots() + " " + Math.round(fast.ticks()) + " " + Math.round(fast.energy()) + " " + less.ticks() + " " + less.energy(), "0 8 16000 80.0 1200.0", "upgrades that multiply");
        Work own = sticky.upgrades().getFirst().effect().with(disc.works().get(1), 3);
        same(h, sticky.slots() + " " + own.ticks() + " " + own.energy(), "4 5.0 4000.0", "an upgrade with a formula");
    }

    /** What one plugin does wrong stops neither the viewer nor the others. */
    static void failing(GameTestHelper h) {
        Plugin bad = new Plugin() {
            @Override
            public void items(AddItems items) {
                items.hide(s -> {
                    throw new IllegalStateException("on purpose, for the test");
                });
                items.addFamily(ResourceLocation.parse("example:bad"), s -> {
                    throw new IllegalStateException("on purpose, for the test");
                });
                throw new IllegalStateException("on purpose, for the test");
            }

            @Override
            public void recipes(AddRecipes recipes) {
                recipes.change(game("smelting"), (page, recipe, key) -> {
                    throw new IllegalStateException("on purpose, for the test");
                });
                throw new NoClassDefFoundError("on purpose, for the test");
            }
        };
        Book book = make(h, List.of(bad, EXAMPLE)).book;
        same(h, book.all(ExamplePlugin.PRESS).size(), 1, "the other plugin's recipes");
        same(h, book.all(game("smelting")).size(), BookTests.game(h).all(game("smelting")).size(), "smelting recipes");
        check(h, book.shelf.size() > 1000, "the list is empty");
        ExamplePlugin asked = new ExamplePlugin();
        Plugins.each(List.of(bad, asked), "ready", p -> p.ready(book));
        check(h, asked.ready, "the other plugin was not told");
    }

    /** What the example says about its screen reaches the viewer, and one that fails stops no other. No window is needed for that. */
    static void screens(GameTestHelper h) {
        AddScreens add = new AddScreens();
        PressScreen screen = made(PressScreen.class);
        add.keepClear(PressScreen.class, s -> {
            throw new IllegalStateException("on purpose, for the test");
        });
        add.under(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class, (s, mx, my) -> null);   // knows nothing: the next is asked
        EXAMPLE.screens(add);
        same(h, viewer("taken", new Class<?>[]{Screen.class}, screen), List.of(screen.panel()), "what the list keeps clear of");
        Ask water = (Ask) viewer("at", new Class<?>[]{Screen.class, double.class, double.class}, screen, 10.0, 20.0);
        check(h, water != null && water.fluid() == Fluids.WATER, "the tank is not found under the mouse");
        check(h, viewer("at", new Class<?>[]{Screen.class, double.class, double.class}, screen, 100.0, 20.0) == null, "something is found beside the tank");
        screen.filter = ItemStack.EMPTY;
        Ask clock = Ask.of(Items.CLOCK);
        Source.Drops drops = (Source.Drops) viewer("drops", new Class<?>[]{Screen.class, Ask.class}, screen, clock);
        check(h, drops != null && drops.places().size() == 1 && drops.places().getFirst().marked() && drops.places().getFirst().area().equals(screen.filterSlot()), "the filter's slot is no place to drop");
        drops.places().getFirst().take();
        check(h, screen.filter.is(Items.CLOCK), "nothing was dropped");
        same(h, viewer("send", new Class<?>[]{Screen.class, Ask.class}, screen, Ask.of(Items.STICK)), false, "a click with shift when the filter is full");
        check(h, viewer("window", new Class<?>[]{Screen.class}, screen) == null, "a window nobody spoke of");
        same(h, ((List<?>) viewer("painters", new Class<?>[]{ResourceLocation.class}, ExamplePlugin.ALTAR)).size(), 1, "painters of the altar");
    }

    /** Asks the viewer what it keeps to itself. */
    private static Object viewer(String method, Class<?>[] types, Object... with) {
        try {
            var m = ViewerClient.class.getDeclaredMethod(method, types);
            m.setAccessible(true);
            return m.invoke(null, with);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A screen without the game's window, all its numbers 0. */
    private static <T> T made(Class<T> type) {
        try {
            var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return type.cast(((sun.misc.Unsafe) field.get(null)).allocateInstance(type));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static void pages(GameTestHelper h) {
        com.ak.vexi.test.example.ExampleMod.check(h.getLevel(), EXAMPLE);
        AddRecipes hello = new AddRecipes(h.getLevel().registryAccess(), recipes(h.getLevel(), List.of()));
        new com.ak.vexi.test.example.HelloPlugin().recipes(hello);
        same(h, hello.finish().getFirst().title().getString() + " " + hello.finish().getFirst().recipes().size(), "Campfire 2", "the wiki's first plugin");
        Page p = example(h).book.all(ExamplePlugin.ALTAR).getFirst().page();
        same(h, p.extra().parts().size(), 4, "parts of the altar's page");
        check(h, !p.slots().getFirst().bare() && p.slots().getFirst().bared().bare() && p.slots().get(1).x() == 24 && p.slots().get(1).count() == 500 && p.slots().getLast().big(), "the altar's slots");
        Page more = p.plus(Component.literal("x")).taking(7).alsoFoundBy(Slot.item(Slot.Role.IN, Items.STICK, 1)).arrowNoted(Component.literal("y"));
        check(h, more.extra().parts().size() == 4 && more.lines().size() == 1 && more.ticks() == 7 && more.extra().unseen().size() == 1 && more.arrowNote() != null, "a changed page lost something");
        check(h, more.with(new Page.From(Component.empty(), Component.empty()), List.of(), List.of()).extra().parts().size() == 4, "a page with its origin lost its picture");
    }

    // ---- the + in another mod's machine ----

    private static ServerPlayer player(GameTestHelper h, ItemStack... items) {
        ServerPlayer p = Loader.nobody(h.getLevel(), new GameProfile(UUID.randomUUID(), "slots_test"));
        p.setGameMode(GameType.SURVIVAL);
        for (ItemStack s : items) p.getInventory().add(s);
        return p;
    }

    private static final int[] SLOTS = {PressMenu.INPUT, PressMenu.MOLD};

    private static int all(ServerPlayer p, SimpleContainer machine, Item item) {
        return p.getInventory().countItem(item) + machine.countItem(item);
    }

    static void fillsMachine(GameTestHelper h) {
        Page page = example(h).book.all(ExamplePlugin.PRESS).getFirst().page();
        ServerPlayer p = player(h, new ItemStack(Items.IRON_INGOT, 64), new ItemStack(Items.IRON_INGOT, 11), new ItemStack(Items.NETHER_BRICK, 3));
        SimpleContainer machine = new SimpleContainer(3);
        machine.setItem(0, new ItemStack(Items.GOLD_INGOT, 5));
        PressMenu menu = new PressMenu(9, p.getInventory(), machine);
        p.containerMenu = menu;
        same(h, FillSlots.most(menu, p, SLOTS, page), 32, "times at once");   // a stack of ingots, two each
        FillSlots fill = new FillSlots(9, FillSlots.plan(menu, p, SLOTS, page, 3));
        RegistryFriendlyByteBuf buf = RegistryFriendlyByteBuf.decorator(h.getLevel().registryAccess()).apply(Unpooled.buffer());
        FillSlots.STREAM_CODEC.encode(buf, fill);
        check(h, FillSlots.STREAM_CODEC.decode(buf).apply(p), "refused");
        same(h, machine.getItem(0) + ", " + machine.getItem(1), "6 minecraft:iron_ingot, 1 minecraft:nether_brick", "in the machine");
        same(h, p.getInventory().countItem(Items.GOLD_INGOT), 5, "gold that lay in it");
        same(h, all(p, machine, Items.IRON_INGOT) + " " + all(p, machine, Items.NETHER_BRICK), "75 3", "all there was");
        check(h, new FillSlots(9, FillSlots.plan(menu, p, SLOTS, page, 32)).apply(p), "refused what lies there already");
        same(h, machine.getItem(0).getCount() + " " + all(p, machine, Items.IRON_INGOT), "64 75", "as many as fit");
        check(h, FillSlots.plan(menu, p, SLOTS, page, 33) == null, "more than a slot holds");
    }

    /** A client may ask for anything. */
    static void machineRefuses(GameTestHelper h) {
        Page page = example(h).book.all(ExamplePlugin.PRESS).getFirst().page();
        ServerPlayer p = player(h, new ItemStack(Items.IRON_INGOT, 4), new ItemStack(Items.DIRT, 4));
        SimpleContainer machine = new SimpleContainer(3);
        PressMenu menu = new PressMenu(9, p.getInventory(), machine);
        p.containerMenu = menu;
        same(h, FillSlots.most(menu, p, SLOTS, page), 0, "times without a mold");
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        List<List<FillSlots.Put>> wrong = List.of(
                List.of(new FillSlots.Put(0, iron, 5)),   // more than there is
                List.of(new FillSlots.Put(0, new ItemStack(Items.DIAMOND), 1)),   // not there at all
                List.of(new FillSlots.Put(2, iron, 1)),   // the result's slot
                List.of(new FillSlots.Put(1, new ItemStack(Items.DIRT), 1)),   // what the slot does not take
                List.of(new FillSlots.Put(1, iron, 2)),   // more than it holds
                List.of(new FillSlots.Put(0, iron, 2), new FillSlots.Put(0, iron, 2)),   // twice the same
                List.of(new FillSlots.Put(0, iron, 3), new FillSlots.Put(1, iron, 1), new FillSlots.Put(2, iron, 1)),
                List.of(new FillSlots.Put(5, iron, 1)),   // the player's own slot
                List.of(new FillSlots.Put(-1, iron, 1)), List.of(new FillSlots.Put(400, iron, 1)),
                List.of(new FillSlots.Put(0, iron, -1)), List.of(new FillSlots.Put(0, ItemStack.EMPTY, 1)));
        for (List<FillSlots.Put> w : wrong) check(h, !new FillSlots(9, w).apply(p), "the server did " + w);
        check(h, !new FillSlots(8, List.of(new FillSlots.Put(0, iron, 1))).apply(p), "in another window");
        same(h, all(p, machine, Items.IRON_INGOT) + " " + all(p, machine, Items.DIRT) + " " + machine.isEmpty(), "4 4 true", "what is there after all that");
    }

    /** With no room to put back what lay in the machine it is dropped, not lost. */
    static void machineLosesNothing(GameTestHelper h) {
        Page page = example(h).book.all(ExamplePlugin.PRESS).getFirst().page();
        ServerPlayer p = player(h);
        for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.IRON_INGOT, 64));
        p.getInventory().setItem(7, new ItemStack(Items.BRICK, 2));
        p.setPos(h.absoluteVec(new net.minecraft.world.phys.Vec3(2, 2, 2)));
        SimpleContainer machine = new SimpleContainer(3);
        machine.setItem(0, new ItemStack(Items.GOLD_INGOT, 9));
        PressMenu menu = new PressMenu(9, p.getInventory(), machine);
        p.containerMenu = menu;
        check(h, new FillSlots(9, FillSlots.plan(menu, p, SLOTS, page, 1)).apply(p), "refused");
        int lying = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(4)).stream().map(e -> e.getItem()).filter(s -> s.is(Items.GOLD_INGOT)).mapToInt(ItemStack::getCount).sum();
        same(h, all(p, machine, Items.GOLD_INGOT) + lying, 9, "gold");
        same(h, all(p, machine, Items.IRON_INGOT) + " " + all(p, machine, Items.BRICK), 35 * 64 + " 2", "the rest");
    }
}
