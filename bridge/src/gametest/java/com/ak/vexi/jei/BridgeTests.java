package com.ak.vexi.jei;

import com.ak.vexi.api.AddRecipes;
import com.ak.vexi.api.Ask;
import com.ak.vexi.api.client.Source;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.book.Book;
import com.ak.vexi.book.GameKinds;
import com.ak.vexi.client.Lookups;
import com.ak.vexi.tree.Plan;
import com.ak.vexi.tree.Pool;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.tree.Trees;
import com.ak.vexi.tree.Way;
import com.ak.vexi.tree.Ways;
import com.ak.vexi.Viewer;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.subtypes.UidContext;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.function.Consumer;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** What VEXI gets from JEI, asked of JEI's own core. Run by gradlew.bat runGameTestServer; not in the jar. */
public final class BridgeTests {
    private static final List<TestFunction> ALL = new ArrayList<>();

    static {
        add("other_mods_pages", BridgeTests::pages);
        add("machines_in_trees", BridgeTests::trees);
        add("gases_in_trees", BridgeTests::gases);
        add("liquids_of_create", BridgeTests::createLiquids);
        add("the_games_own_tabs", BridgeTests::joined);
        add("all_of_jeis_own_recipes", BridgeTests::everything);
        add("machines_hidden_in_jei", BridgeTests::machines);
        add("brewing_is_not_shown_twice", BridgeTests::brewing);
        add("texts_come_last", BridgeTests::texts);
        add("hidden_items", BridgeTests::items);
        add("more_stations", BridgeTests::stations);
        add("nothing_without_jei", BridgeTests::without);
        add("quick_in_a_big_pack", BridgeTests::quick);
        add("plus_in_a_mods_crafting_grid", PlusTests::grid);
        add("plus_on_a_mods_own_page", PlusTests::live);
        add("plus_of_a_terminal_that_takes_any_recipe", PlusTests::any);
        add("anvil_and_composter", BridgeTests::anvilAndComposter);
        add("anvil_when_asked", BridgeTests::anvilWhenAsked);
        add("one_list_of_the_two", ScreenTests::list);
        add("other_mods_arrows", ScreenTests::arrows);
        add("what_mods_ask_to_show", ScreenTests::topics);
        add("vexi_instead_of_jeis_screens", ScreenTests::instead);
        add("plus_that_fails", PlusTests::broken);
        add("plus_quick_in_a_big_pack", PlusTests::quick);
        add("dropping_on_a_mods_screen", ScreenTests::drops);
        add("a_drag_or_a_click", ScreenTests::drag);
        add("beside_a_mods_screen", ScreenTests::beside);
        add("vexi_finds_the_bridge", BridgeTests::found);
        add("jei_finds_the_bridge", BridgeTests::known);
        add("liquids_there_and_back", BridgeTests::liquids);
    }

    private static void add(String name, Consumer<GameTestHelper> test) {
        ALL.add(new TestFunction(Bridge.ID, name, "vexi:test/floor", 400, 0, true, h -> {
            try {
                test.accept(h);
            } finally {
                PackRun.noClient();
            }
            h.succeed();
        }));
    }

    @GameTestGenerator
    public static Collection<TestFunction> all() {
        return ALL;
    }

    static void check(GameTestHelper h, boolean ok, String what) {
        h.assertTrue(ok, what);
    }

    static List<ItemStack> all(GameTestHelper h) {
        CreativeModeTabs.tryRebuildTabContents(h.getLevel().enabledFeatures(), false, h.getLevel().registryAccess());
        return CreativeModeTabs.searchTab().getDisplayItems().stream().map(ItemStack::copy).toList();
    }

    static Book book(GameTestHelper h) {
        var level = h.getLevel();
        List<ItemStack> items = all(h);
        return Book.make(items, GameKinds.addTo(new AddRecipes(level.registryAccess(), level.getRecipeManager()), GameKinds.fuels(), items), id -> id);
    }

    static List<CraftingRecipe> crafting(GameTestHelper h) {
        List<CraftingRecipe> all = new ArrayList<>();
        for (Recipe<?> r : h.getLevel().getRecipeManager().getRecipes()) if (r instanceof CraftingRecipe c && !c.isSpecial()) all.add(c);
        return all;
    }

    static ResourceLocation key(String id) {
        return new ResourceLocation(id);
    }

    /** The same recipe under another name. */
    static CraftingRecipe named(ResourceLocation id, CraftingRecipe of) {
        ItemStack out = of.getResultItem(net.minecraft.core.RegistryAccess.EMPTY);
        return of instanceof ShapedRecipe s ? new ShapedRecipe(id, s.getGroup(), s.category(), s.getWidth(), s.getHeight(), s.getIngredients(), out) : new ShapelessRecipe(id, of.getGroup(), of.category(), out, of.getIngredients());
    }

    static CraftingRecipe recipe(GameTestHelper h, String id) {
        return crafting(h).stream().filter(r -> r.getId().equals(key(id))).findFirst().orElseThrow();
    }

    static Ask ask(net.minecraft.world.level.ItemLike item) {
        return Ask.of(new ItemStack(item));
    }

    private static List<String> tabs(List<Source.Found> found) {
        return found.stream().filter(f -> f.count() > 0).map(f -> f.id().toString()).toList();
    }

    static Source.Found tab(GameTestHelper h, List<Source.Found> found, String id) {
        return found.stream().filter(f -> f.id().toString().equals(id)).findFirst().orElseThrow(() -> new GameTestAssertException("no tab " + id + " in " + tabs(found)));
    }

    /** VEXI finds a plugin by its mark alone, and leaves those that need a mod that is not there. */
    /** JEI's way of finding plugins finds ours. */
    private static void known(GameTestHelper h) {
        List<String> all = Here.plugins().stream().map(p -> p.getPluginUid().toString()).sorted().toList();
        check(h, all.contains("vexi_jei:bridge") && all.contains("jei:minecraft"), "the plugins found are " + all);
    }

    /** Fabric's JEI counts otherwise than VEXI. */
    private static void liquids(GameTestHelper h) {
        for (int amount : new int[]{1, 250, 1000, 144000}) {
            FluidStack back = Liquids.ours(Liquids.theirs(new FluidStack(Fluids.LAVA, amount)));
            check(h, back.getFluid() == Fluids.LAVA && back.getAmount() == amount, amount + " came back as " + back.getAmount());
        }
        check(h, Liquids.ours(Liquids.theirs(FluidStack.EMPTY)).isEmpty(), "nothing became something");
    }

    private static void found(GameTestHelper h) {
        com.ak.vexi.client.Plugins.load();
        List<String> all = com.ak.vexi.client.Plugins.all().stream().map(p -> p.getClass().getSimpleName()).toList();
        check(h, all.equals(List.of("Ours")), "the plugins found are " + all);
    }

    /** Found by what they make, what they take, a liquid too, and the machine; as large as their mod says. */
    private static void pages(GameTestHelper h) {
        Core jei = new Core(h, all(h));
        Book book = book(h);
        jei.recipes.addRecipes(Core.PRESS, List.of(new Core.Press(new ItemStack(Items.IRON_INGOT), new FluidStack(Fluids.LAVA, 250), new ItemStack(Items.HEART_OF_THE_SEA)),
                new Core.Press(new ItemStack(Items.GOLD_INGOT), new FluidStack(Fluids.WATER, 250), new ItemStack(Items.CLOCK))));
        var made = tab(h, jei.source.find(ask(Items.HEART_OF_THE_SEA), false, book), "testmod:press");
        check(h, made.count() == 1 && made.stations().size() == 1 && made.stations().get(0).is(Items.PISTON), "one way to make it, in the piston");
        var page = made.recipe().apply(0);
        check(h, page.live() != null && page.page().width() == 150 && page.page().height() == 40 && page.page().slots().isEmpty(), "it draws itself, 150 by 40");
        page.live().place(100, 50);
        check(h, page.live().under(100 + 21 + 4, 50 + 5).fluid().isSame(Fluids.LAVA) && page.live().under(100 + 105, 50 + 5).stack().is(Items.HEART_OF_THE_SEA) && page.live().under(100 + 60, 50 + 5) == null, "what the mouse is on can be looked up");
        for (int button = 0; button < 2; button++) {
            var mouse = com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(button);
            check(h, !page.live().press(100 + 105, 50 + 5, mouse, 0, true) && !page.live().press(100 + 21 + 4, 50 + 5, mouse, 0, true), "a click on it is left to VEXI, button " + button);
        }
        page.live().tick();
        check(h, tab(h, jei.source.find(ask(Items.GOLD_INGOT), true, book), "testmod:press").count() == 1, "gold goes into one");
        check(h, tab(h, jei.source.find(Ask.of(new FluidStack(Fluids.LAVA, 1)), true, book), "testmod:press").count() == 1, "lava goes into one");
        check(h, tab(h, jei.source.find(ask(Items.LAVA_BUCKET), true, book), "testmod:press").count() == 1, "a bucket stands for what is in it");
        check(h, tab(h, jei.source.find(ask(Items.PISTON), true, book), "testmod:press").count() == 2, "the machine shows both");
        check(h, tabs(jei.source.find(ask(Items.HEART_OF_THE_SEA), true, book)).isEmpty(), "nothing takes it");
    }

    /** A tree goes through a page that draws itself; what the machine takes besides items counts too. */
    private static void trees(GameTestHelper h) {
        Core jei = new Core(h, all(h));
        Book book = book(h);
        jei.recipes.addRecipes(Core.PRESS, List.of(new Core.Press(new ItemStack(Items.CRAFTING_TABLE, 2), new FluidStack(Fluids.LAVA, 250), new ItemStack(Items.HEART_OF_THE_SEA))));
        Ways ways = new Ways(book, (thing, to) -> Lookups.give(jei.source.find(thing.ask(), false, book), thing, book, to));
        Thing core = Thing.of(new ItemStack(Items.HEART_OF_THE_SEA));
        Way way = ways.usual(core);
        check(h, way != null && way.kind().toString().equals("testmod:press") && way.station().is(Items.PISTON) && way.in().size() == 2 && way.makes(core) == 1, "the press is the way to make it: " + way);
        check(h, ways.byId(core, way.id()) == way && way.id().startsWith("testmod:press|minecraft:crafting_table*2"), "it is found again by " + way.id());
        check(h, ways.from(way) instanceof Lookups.Again again && again.found().id().equals(way.kind()) && again.found().recipe().apply(again.n()).plus() != null, "the + of its step comes from the page itself");
        Trees trees = new Trees();
        Trees.Tree tree = new Trees.Tree(core);
        tree.count = 4;
        trees.groups.get(0).trees.add(tree);
        Plan plan = new Plan(List.of(tree.goal()), trees.choices(List.of(tree), ways), new Pool());
        String costs = plan.costs.stream().map(c -> c.thing.id().getPath() + " " + c.need).sorted().toList().toString();
        check(h, costs.equals("[lava 1000, oak_log 8]"), "four cost " + costs);
        // more ways to make a piston than VEXI has, and none twice
        jei.recipes.addRecipes(RecipeTypes.CRAFTING, crafting(h));
        Thing piston = Thing.of(new ItemStack(Items.PISTON));
        check(h, new Ways(book, (thing, to) -> Lookups.give(jei.source.find(thing.ask(), false, book), thing, book, to)).of(piston).size() == 1, "a piston is made in one way");
        jei.recipes.hideRecipes(RecipeTypes.CRAFTING, List.of(recipe(h, "minecraft:piston")));
        check(h, new Ways(book, (thing, to) -> Lookups.give(jei.source.find(thing.ask(), false, book), thing, book, to)).of(piston).isEmpty(), "what JEI hides is no way");
        // what a slot says about its chance, not what the item says about itself
        Component own = Component.literal("+20% Speed");
        check(h, "12.5%".equals(JeiSource.chance(List.of(Component.literal("Thing"), own, Component.literal("Chance: 12.5%")), List.of(own))) && JeiSource.chance(List.of(own), List.of(own)) == null
                && JeiSource.chance(List.of(Component.literal("Runs at 400%")), List.of()) == null, "a chance is read");
        check(h, "0%".equals(JeiSource.chance(List.of(Component.literal("Thing"), Component.translatable("text.modern_industrialization.NotConsumed")), List.of())) && "0%".equals(JeiSource.chance(List.of(Component.translatable("create.recipe.deploying.not_consumed")), List.of())), "what is not used up");
    }

    /** As Create's recipes look: with their liquids, and in steps. */
    public static class Mixing {
        public List<String> getFluidIngredients() {
            return List.of("tea", "milk");
        }
    }

    public static class Steps {
        public List<String> getSequence() {
            return List.of("spout");
        }
    }

    private static void createLiquids(GameTestHelper h) {
        String mine = "com.ak.vexi.jei.";
        check(h, CreateLiquids.in(new Mixing(), mine) == 2 && CreateLiquids.in(new Mixing() {}, mine) == 2 && CreateLiquids.in(new Steps(), mine) > 9, "liquids that go in");
        check(h, CreateLiquids.in(new Mixing(), CreateLiquids.CREATE) == 0 && CreateLiquids.in("text", mine) == 0 && CreateLiquids.in(new BridgeTests(), mine) == 0, "none for other mods");
        h.succeed();
    }

    /** What is neither item nor liquid counts too: how much, what it is made of, and after a restart. */
    private static void gases(GameTestHelper h) {
        Core jei = new Core(h, all(h));
        Book book = book(h);
        jei.recipes.addRecipes(Core.INFUSE, List.of(new Core.Infuse(new ItemStack(Items.GLASS), new Core.Gas("redness", 40), new ItemStack(Items.HEART_OF_THE_SEA), null),
                new Core.Infuse(new ItemStack(Items.REDSTONE), null, null, new Core.Gas("redness", 10)), new Core.Infuse(null, new Core.Gas("blueness", 5), new ItemStack(Items.TRIDENT), null)));
        Ways ways = new Ways(book, (thing, to) -> Lookups.give(jei.source.find(thing.ask(), false, book), thing, book, to));
        Thing core = Thing.of(new ItemStack(Items.HEART_OF_THE_SEA));
        Way way = ways.usual(core);
        check(h, way != null && way.in().size() == 2 && way.in().get(1).count() == 40, "glass and 40 of the gas, not what the gas can be made of: " + way);
        Thing gas = way.in().get(1).any().get(0);
        check(h, gas.id().toString().equals("testmod:gas/redness") && gas.name().getString().equals("redness") && gas.unit().equals("mB"), "the gas is " + gas.id() + " " + gas.name().getString() + " " + gas.unit());
        Way from = ways.of(gas).isEmpty() ? null : ways.of(gas).get(0);
        check(h, from != null && from.makes(gas) == 10 && from.in().get(0).any().get(0).stack.is(Items.REDSTONE), "the gas is made of redstone: " + from);
        Trees trees = new Trees();
        Trees.Tree tree = new Trees.Tree(core);
        trees.groups.get(0).trees.add(tree);
        trees.ways.put(gas, from.id());
        Plan plan = new Plan(List.of(tree.goal()), trees.choices(List.of(tree), ways), new Pool());
        String costs = plan.costs.stream().map(c -> c.thing.id().getPath() + " " + c.need).sorted().toList().toString();
        check(h, costs.equals("[glass 1, redstone 4]") || costs.equals("[redstone 4, sand 1]"), "one costs " + costs);
        // a tree from a file only knows the id
        Thing read = Thing.of(com.ak.vexi.book.Stuffs.of(gas.id()));
        check(h, read.equals(gas) && jei.source.find(read.ask(), false, book).size() == 1 && jei.source.find(read.ask(), true, book).get(0).count() == 1, "it is found again by its id");
        check(h, JeiStuff.kind("mekanism.api.chemical.ChemicalStack").equals("chemical") && JeiStuff.kind("some:aspect").equals("aspect") && JeiStuff.kind("Stack").equals("stack") && JeiStuff.amount("none") == -1, "its kind and amount");
    }

    /** What VEXI has is not shown again; what a mod adds is, in VEXI's look; what is hidden in JEI is named. */
    private static void joined(GameTestHelper h) {
        Core jei = new Core(h, all(h));
        Book book = book(h);
        List<CraftingRecipe> game = crafting(h);
        jei.recipes.addRecipes(RecipeTypes.CRAFTING, game);
        check(h, book.has(key("minecraft:piston")) && !book.has(key("testmod:piston")), "the book knows its recipes");
        var f = tab(h, jei.source.find(ask(Items.PISTON), false, book), "minecraft:crafting");
        check(h, f.count() == 0 && f.hidden().isEmpty(), "nothing new about pistons");

        jei.recipes.addRecipes(RecipeTypes.CRAFTING, List.of(named(key("testmod:piston"), recipe(h, "minecraft:piston"))));
        f = tab(h, jei.source.find(ask(Items.PISTON), false, book), "minecraft:crafting");
        check(h, f.count() == 1, "one more way to make a piston");
        var made = f.recipe().apply(0);
        Page p = made.page();
        check(h, made.live() == null && p.slots().size() == 10 && p.slots().get(4).items().get(0).is(Items.IRON_INGOT) && p.slots().get(9).role() == Slot.Role.OUT && p.slots().get(9).items().get(0).is(Items.PISTON), "drawn like VEXI's own");
        jei.recipes.addRecipes(RecipeTypes.CRAFTING, List.of(named(key("testmod:eye"), recipe(h, "minecraft:ender_eye"))));
        made = tab(h, jei.source.find(ask(Items.ENDER_EYE), false, book), "minecraft:crafting").recipe().apply(0);
        check(h, made.live() == null && made.page().slots().stream().filter(s -> !s.isEmpty()).count() == 3, "one without a shape too");

        jei.recipes.hideRecipes(RecipeTypes.CRAFTING, List.of(recipe(h, "minecraft:piston")));
        f = tab(h, jei.source.find(ask(Items.PISTON), false, book), "minecraft:crafting");
        check(h, f.hidden().equals(java.util.Set.of(key("minecraft:piston"))) && f.count() == 1, "the game's is hidden, the other stays");
        jei.recipes.hideRecipeCategory(RecipeTypes.CRAFTING);
        f = tab(h, jei.source.find(ask(Items.PISTON), false, book), "minecraft:crafting");
        check(h, f.hidden().contains(key("minecraft:piston")) && f.count() == 0, "with its tab hidden nothing is left");
    }

    /** Every item looked up with all that JEI has for the game: what still comes beside VEXI's own is only what VEXI lacks. */
    private static void everything(GameTestHelper h) {
        List<ItemStack> items = all(h);
        Core jei = new Core(h, items);
        jei.fill(h);
        Book book = book(h);
        for (boolean uses : new boolean[]{false, true}) {
            Map<String, Integer> more = new TreeMap<>();
            for (ItemStack s : items) for (Source.Found f : jei.source.find(Ask.of(s), uses, book)) if (f.count() > 0) more.merge(f.id().getPath() + " " + s.getItem(), f.count(), Math::max);
            Viewer.LOG.info("JEI adds, {}: {}", uses ? "uses" : "recipes", more);
            check(h, more.keySet().stream().noneMatch(k -> k.startsWith("brewing")), "all brewing is VEXI's");
            if (!uses) check(h, more.keySet().equals(java.util.Set.of("crafting firework_rocket", "crafting firework_star", "crafting shield")), "only what the game itself does not say how to make: " + more.keySet());
        }
    }

    /** The pages JEI has for the game and VEXI has not, as on the bridge's CurseForge page. */
    private static void anvilAndComposter(GameTestHelper h) {
        List<ItemStack> items = List.of(new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.IRON_INGOT), new ItemStack(Items.BREAD));
        Core jei = new Core(h, items);
        jei.anvilAndCompost(h.makeMockSurvivalPlayer());
        Book book = book(h);
        Source.Found anvil = jei.source.find(Ask.of(items.get(0)), false, book).stream().filter(f -> f.id().getPath().equals("anvil")).findFirst().orElse(null);
        check(h, anvil != null && anvil.count() > 0 && anvil.stations().get(0).is(Items.ANVIL), "an iron pickaxe is mended in an anvil: " + anvil);
        Source.Found compost = jei.source.find(Ask.of(items.get(2)), true, book).stream().filter(f -> f.id().getPath().equals("compostable") || f.id().getPath().equals("composting")).findFirst().orElse(null);
        check(h, compost == null, "JEI's composter beside VEXI's own: " + compost);
        check(h, book.uses(Ask.of(items.get(2))).stream().anyMatch(t -> t.kind().id().getPath().equals("compostable")), "bread goes into no composter");
    }

    /** The stand-in does not work out the anvil's recipes before someone looks one up; every item of the game must still give what it gave. */
    private static void anvilWhenAsked(GameTestHelper h) {
        String wrong = new Core(h, all(h)).anvilWhenAsked(h.makeMockSurvivalPlayer());
        check(h, wrong.isEmpty(), wrong);
    }

    /** A mod's machine whose recipes come from files: only JEI has a page of it, and none when the pack hides it. */
    private static void machines(GameTestHelper h) {
        var recipe = new Core.Squash(new ItemStack(Items.COAL), new ItemStack(Items.DIAMOND));
        var level = h.getLevel();
        List<ItemStack> items = all(h);
        for (int round = 0; round < 3; round++) {
            Core jei = new Core(h, items);
            jei.recipes.addRecipes(Core.SQUASH, List.of(recipe));
            if (round == 1) jei.recipes.hideRecipeCategory(Core.SQUASH);
            if (round == 2) jei.recipes.hideRecipes(Core.SQUASH, List.of(recipe));
            RecipeManager one = new RecipeManager();
            one.replaceRecipes(List.of(recipe));
            AddRecipes event = new AddRecipes(level.registryAccess(), one);
            jei.source.claim(event);
            check(h, event.isClaimed(Here.SQUASHING.get()) && !kinds(h, event, items).contains("testmod:squash"), "with it there is none, round " + round);
            check(h, tabs(jei.source.find(ask(Items.DIAMOND), false, Book.EMPTY)).contains("testmod:squash") == (round == 0), "JEI's is there unless it is hidden, round " + round);
        }
    }

    private static List<String> kinds(GameTestHelper h, AddRecipes event, List<ItemStack> items) {
        var level = h.getLevel();
        return GameKinds.addTo(event, GameKinds.fuels(), items).stream().map(k -> k.id().toString()).toList();
    }

    private static void brewing(GameTestHelper h) {
        Core jei = new Core(h, all(h));
        Book book = book(h);
        ItemStack water = PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.WATER), awkward = PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.AWKWARD);
        jei.recipes.addRecipes(RecipeTypes.BREWING, List.of(Core.brew(water, new ItemStack(Items.NETHER_WART), awkward), Core.brew(water, new ItemStack(Items.DIRT), awkward)));
        var f = tab(h, jei.source.find(Ask.of(awkward), false, book), "minecraft:brewing");
        check(h, f.count() == 1, "only the one with dirt is new, not " + f.count());
    }

    private static void texts(GameTestHelper h) {
        Core jei = new Core(h, all(h));
        jei.recipes.addRecipes(Core.TEXT, List.of("Iron is found below the ground."));
        jei.recipes.addRecipes(Core.PRESS, List.of(new Core.Press(new ItemStack(Items.IRON_INGOT), new FluidStack(Fluids.LAVA, 250), new ItemStack(Items.HEART_OF_THE_SEA))));
        check(h, tabs(jei.source.find(ask(Items.IRON_INGOT), true, book(h))).equals(List.of("testmod:press", "jei:information")), "the text is behind the recipes");
        check(h, tabs(jei.source.find(ask(Items.IRON_INGOT), false, book(h))).equals(List.of("jei:information")), "and with the recipes too");
    }

    /** Taken out while the game runs, hidden, and added. */
    private static void items(GameTestHelper h) {
        List<ItemStack> all = all(h);
        ItemStack named = new ItemStack(Items.BEDROCK);
        Core jei = new Core(h, all.stream().filter(s -> !s.is(Items.BEDROCK)).toList());
        check(h, jei.source.items(all.stream().filter(s -> !s.is(Items.BEDROCK)).toList()).size() == all.size() - 1, "all of them at first");
        jei.ingredients.removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, List.of(new ItemStack(Items.DIRT)));
        jei.visible.hideIngredients(VanillaTypes.ITEM_STACK, List.of(new ItemStack(Items.STONE)), List.of(UidContext.Ingredient));
        jei.ingredients.addIngredientsAtRuntime(VanillaTypes.ITEM_STACK, List.of(named));
        List<ItemStack> list = jei.source.items(all.stream().filter(s -> !s.is(Items.BEDROCK)).toList());
        check(h, list.stream().noneMatch(s -> s.is(Items.DIRT)), "dirt was taken out");
        check(h, list.stream().noneMatch(s -> s.is(Items.STONE)), "stone was hidden");
        check(h, list.get(list.size() - 1).is(Items.BEDROCK), "bedrock was added at the end");
        check(h, list.size() == all.size() - 2, "nothing else changed");
        long potions = all.stream().filter(s -> s.is(Items.POTION)).count();
        check(h, list.stream().filter(s -> s.is(Items.POTION)).count() == potions, "every potion is there");
    }

    private static void stations(GameTestHelper h) {
        Core jei = new Core(h, all(h));
        jei.recipes.addRecipes(RecipeTypes.CRAFTING, crafting(h));
        var level = h.getLevel();
        AddRecipes event = new AddRecipes(level.registryAccess(), level.getRecipeManager());
        jei.source.claim(event);
        check(h, !event.isClaimed(RecipeType.CRAFTING), "the game's own stay VEXI's");
        List<ItemStack> items = all(h);
        Kind<?> crafting = GameKinds.addTo(event, GameKinds.fuels(), items).stream().filter(k -> k.id().getPath().equals("crafting")).findFirst().orElseThrow();
        check(h, crafting.stations().stream().filter(s -> s.is(Items.CRAFTING_TABLE)).count() == 1 && crafting.stations().stream().anyMatch(s -> s.is(Items.CARTOGRAPHY_TABLE)), "a mod's table is a station too, and none is there twice");
    }

    private static void without(GameTestHelper h) {
        JeiSource source = new JeiSource(() -> null);
        List<ItemStack> items = all(h);
        check(h, source.find(ask(Items.PISTON), false, book(h)).isEmpty() && source.items(items) == items, "nothing before JEI is ready");
    }

    /** The item list of a very big pack, compared on the game's thread. */
    private static void big(GameTestHelper h) {
        List<ItemStack> many = new ArrayList<>(all(h));
        for (int i = 0; many.size() < 60_000; i++) many.add(many.get(i % 1000).copyWithCount(1));
        Core jei = new Core(h, all(h));
        long a = System.nanoTime();
        jei.source.items(many);
        long b = System.nanoTime();
        Viewer.LOG.info("20,000 recipes: a list of 60,000 items in {} ms", (b - a) / 1e6);
        check(h, b - a < 500_000_000L, "the list must not stop the game");
    }

    /** How long a click takes with as many recipes as a large pack has. */
    private static void quick(GameTestHelper h) {
        Core jei = new Core(h, all(h));
        Book book = book(h);
        List<CraftingRecipe> game = crafting(h).stream().filter(r -> r instanceof ShapedRecipe).toList(), many = new ArrayList<>(game);
        for (int i = 0; many.size() < 20_000; i++) many.add(named(key("testmod:r" + i), game.get(i % game.size())));
        jei.recipes.addRecipes(RecipeTypes.CRAFTING, many);
        jei.sorted();
        for (int round = 0; round < 3; round++) {
            long a = System.nanoTime();
            var one = tab(h, jei.source.find(ask(Items.PISTON), false, book), "minecraft:crafting");
            long b = System.nanoTime();
            var all = tab(h, jei.source.find(ask(Items.CRAFTING_TABLE), true, book), "minecraft:crafting");
            long c = System.nanoTime();
            jei.source.items(all(h));
            long d = System.nanoTime();
            Viewer.LOG.info("20,000 recipes: a piston's {} in {} ms, all {} of the table's in {} ms, the item list in {} ms", one.count(), (b - a) / 1e6, all.count(), (c - b) / 1e6, (d - c) / 1e6);
            if (round == 2) big(h);
            if (round == 2) check(h, b - a < 100_000_000L && c - b < 1_500_000_000L, "a click must not be felt: see the log");
        }
    }
}
