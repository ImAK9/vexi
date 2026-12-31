package com.ak.vexi.test;

import com.ak.vexi.api.AddRecipes;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.book.Book;
import com.ak.vexi.tree.Chain;
import com.ak.vexi.tree.Guide;
import com.ak.vexi.tree.Pin;
import com.ak.vexi.tree.Plan;
import com.ak.vexi.tree.Pool;
import com.ak.vexi.tree.Spread;
import com.ak.vexi.tree.Stores;
import com.ak.vexi.tree.Sum;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.tree.Trees;
import com.ak.vexi.tree.Way;
import com.ak.vexi.tree.Ways;
import com.google.common.collect.Iterables;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.function.Consumer;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.ak.vexi.test.BookTests.check;
import static com.ak.vexi.test.BookTests.same;

/** The recipe tree's numbers, on the game's real recipes. */
final class TreeTests {
    private TreeTests() {}

    private static Thing t(Item i) {
        return Thing.of(new ItemStack(i));
    }

    private static Ways ways(Book book) {
        return new Ways(book, (thing, to) -> java.util.Set.of());
    }

    private static Pool pool(Object... things) {
        Pool p = new Pool();
        for (int i = 0; i < things.length; i += 2) p.add(t((Item) things[i]), (int) things[i + 1]);
        return p;
    }

    private static Plan plan(Trees trees, Ways ways, Pool owned) {
        List<Trees.Tree> on = trees.active();
        return new Plan(on.stream().map(Trees.Tree::goal).toList(), trees.choices(on, ways), owned);
    }

    private static Trees trees(Object... goals) {
        Trees all = new Trees();
        for (int i = 0; i < goals.length; i += 2) {
            Trees.Tree tree = new Trees.Tree(t((Item) goals[i]));
            tree.count = (int) goals[i + 1];
            all.groups.get(0).trees.add(tree);
        }
        return all;
    }

    /** "paper 5/9": five of nine are still missing. */
    private static String costs(Plan p) {
        return p.costs.stream().map(c -> c.thing.id().getPath() + " " + c.left + "/" + c.need).sorted().collect(Collectors.joining(", "));
    }

    private static String makes(Plan p) {
        return p.makes.stream().map(m -> m.thing.id().getPath() + " " + m.left + "/" + m.count).collect(Collectors.joining(", "));
    }

    private static Kind<Integer> kind(String id, Item station, Page... pages) {
        return new Kind<>(new ResourceLocation(id), Component.literal(id), List.of(new ItemStack(station)), java.util.stream.IntStream.range(0, pages.length).boxed().toList(), i -> pages[i], i -> null);
    }

    private static Slot in(Item i, int n) {
        return Slot.item(Slot.Role.IN, new ItemStack(i, n));
    }

    private static Slot out(Item i, int n) {
        return Slot.item(Slot.Role.OUT, new ItemStack(i, n));
    }

    private static Consumer<AddRecipes> with(Kind<?>... kinds) {
        return e -> {
            for (Kind<?> k : kinds) e.add(k);
        };
    }

    static void costs(GameTestHelper h) {
        Ways ways = ways(BookTests.game(h));
        Plan p = plan(trees(Items.BOOKSHELF, 8), ways, new Pool());
        same(h, costs(p), "leather 24/24, oak_log 12/12, sugar_cane 72/72", "what 8 bookshelves cost");
        same(h, makes(p), "oak_planks 48/48, paper 72/72, book 24/24, bookshelf 8/8", "what is made for them, in order");
        // three sheets a time: 3 for one book is one time, and nothing is left; planks are four a log
        p = plan(trees(Items.BOOKSHELF, 1), ways, new Pool());
        same(h, costs(p), "leather 3/3, oak_log 2/2, sugar_cane 9/9", "what a bookshelf costs");
        same(h, p.over, Map.of(t(Items.OAK_PLANKS), 2L), "left over");
    }

    static void have(GameTestHelper h) {
        Ways ways = ways(BookTests.game(h));
        // the whole cost stays the same whatever the player has, in whatever shape
        Plan p = plan(trees(Items.BOOKSHELF, 8), ways, pool(Items.BOOK, 20, Items.OAK_LOG, 5, Items.PAPER, 1));
        same(h, costs(p), "leather 4/24, oak_log 7/12, sugar_cane 12/72", "what is missing with 20 books");
        same(h, makes(p), "oak_planks 48/48, paper 12/72, book 4/24, bookshelf 8/8", "what is still made with 20 books");
        check(h, p.ready() > 0.5F && p.ready() < 1, "ready " + p.ready());
        p = plan(trees(Items.BOOKSHELF, 8), ways, pool(Items.BOOKSHELF, 8));
        check(h, p.isDone() && p.ready() == 1, "8 bookshelves are not enough for 8");
        same(h, costs(p), "leather 0/24, oak_log 0/12, sugar_cane 0/72", "what is missing with all there");
        Plan.Node book = p.roots.get(0).kids.stream().filter(k -> k.thing.equals(t(Items.BOOK))).findFirst().orElseThrow();
        check(h, book.need == 24 && book.left == 0 && book.isCovered(), "a book for a shelf that is there is needed");
        // another wood does where any does
        same(h, costs(plan(trees(Items.CRAFTING_TABLE, 2), ways, pool(Items.BIRCH_PLANKS, 5))), "oak_log 1/2", "a table from birch");
        // worn is as good as new
        ItemStack worn = new ItemStack(Items.SHEARS);
        worn.setDamageValue(9);
        same(h, Thing.of(worn), t(Items.SHEARS), "worn shears");
    }

    /** What one click crafts: what an earlier step makes goes into the next. */
    static void chain(GameTestHelper h) {
        Ways ways = ways(BookTests.game(h));
        same(h, links(ways, m -> true, pool(Items.SUGAR_CANE, 80, Items.LEATHER, 24, Items.OAK_LOG, 12)), "oak_planks 12 48, paper 24 72, book 24 24, bookshelf 8 8", "with all there");
        same(h, links(ways, m -> true, pool(Items.SUGAR_CANE, 20, Items.LEATHER, 24, Items.OAK_LOG, 12)), "oak_planks 12 48, paper 6 18, book 6 6, bookshelf 2 2", "with little sugar cane");
        same(h, links(ways, m -> !m.thing.equals(t(Items.BOOK)), pool(Items.SUGAR_CANE, 80, Items.LEATHER, 24, Items.OAK_LOG, 12)), "oak_planks 12 48, paper 24 72", "where books can not be crafted");
        same(h, links(ways, m -> true, pool(Items.BOOKSHELF, 8, Items.OAK_LOG, 12)), "", "with nothing left to do");
        same(h, links(ways, m -> true, new Pool()), "", "with nothing");
    }

    private static String links(Ways ways, java.util.function.Predicate<Plan.Make> can, Pool carried) {
        Trees trees = trees(Items.BOOKSHELF, 8);
        return Chain.of(plan(trees, ways, carried).makes, can, trees::pick, carried, 256).links().stream().map(l -> l.make().thing.id().getPath() + " " + l.runs() + " " + l.count()).collect(Collectors.joining(", "));
    }

    /** What a grey + says, and where the + finds a step's recipe. */
    static void steps(GameTestHelper h) {
        Book book = BookTests.game(h);
        Object other = new Object();
        Kind<Integer> press = kind("testmod:press", Items.PISTON, Page.flow(List.of(in(Items.CLAY, 1)), List.of(out(Items.HEART_OF_THE_SEA, 1)), 20, List.of()));
        Ways ways = new Ways(book, (thing, to) -> {
            if (thing.equals(t(Items.HEART_OF_THE_SEA))) to.take(press.id(), press.title(), press.icon(), null, press.page().apply(0), null, other);
            return java.util.Set.of();
        });
        Pool there = pool(Items.PAPER, 20, Items.LEATHER, 3, Items.OAK_PLANKS, 1);
        Plan p = plan(trees(Items.BOOKSHELF, 8), ways, there);
        same(h, missing(make(p, Items.BOOK), there), "", "books can be made, if not all of them");
        same(h, missing(make(p, Items.BOOKSHELF), there), "book 24, oak_planks 47", "what 8 bookshelves lack");
        there = pool(Items.PAPER, 2, Items.LEATHER, 64);
        p = plan(trees(Items.BOOKSHELF, 8), ways, there);
        same(h, missing(make(p, Items.BOOK), there), "paper 70", "one book takes three sheets");
        same(h, there.count(List.of(t(Items.PAPER))), 2L, "asking takes nothing away");
        for (Plan.Make m : p.makes) {
            check(h, ways.from(m.way) instanceof Ways.Place at && at.book() == book && m.way.id().equals(book.kind(at.recipe()).id() + "|" + book.key(at.recipe())), "another recipe for " + m.way.id());
        }
        check(h, ways.from(ways.of(t(Items.HEART_OF_THE_SEA)).get(0)) == other, "what gave a way is not known any more");
        Kind<Integer> apart = kind("twilightforest:uncrafting", Items.PISTON, Page.flow(List.of(in(Items.TRIDENT, 1)), List.of(out(Items.HEART_OF_THE_SEA, 1)), 0, List.of()));
        Ways undone = new Ways(book, (thing, to) -> {
            if (thing.equals(t(Items.HEART_OF_THE_SEA))) to.take(apart.id(), apart.title(), apart.icon(), null, apart.page().apply(0), null, other);
            return java.util.Set.of();
        });
        check(h, undone.usual(t(Items.HEART_OF_THE_SEA)) == null && undone.of(t(Items.HEART_OF_THE_SEA)).size() == 1, "a finished thing is taken apart though nobody picked it");
    }

    private static Plan.Make make(Plan p, Item i) {
        return p.makes.stream().filter(m -> m.thing.equals(t(i))).findFirst().orElseThrow();
    }

    private static String missing(Plan.Make m, Pool carried) {
        return m.missing(carried).entrySet().stream().map(e -> e.getKey().any().stream().anyMatch(a -> a.equals(t(Items.OAK_PLANKS))) ? "oak_planks " + e.getValue() : e.getKey().any().get(0).id().getPath() + " " + e.getValue()).sorted().collect(Collectors.joining(", "));
    }

    static void shared(GameTestHelper h) {
        Ways ways = ways(BookTests.game(h));
        Trees trees = trees(Items.BOOKSHELF, 1, Items.LECTERN, 1, Items.BOOK, 2);
        Plan p = plan(trees, ways, pool(Items.BOOK, 4));
        Plan.Make book = p.makes.stream().filter(m -> m.thing.equals(t(Items.BOOK))).findFirst().orElseThrow();
        same(h, book.count + " " + book.left + " " + book.by, "8 4 {0=3, 1=3, 2=2}", "books for three trees, four of them there");
        long planks = p.makes.stream().filter(m -> m.thing.equals(t(Items.OAK_PLANKS))).findFirst().orElseThrow().count;
        long logs = p.costs.stream().filter(c -> c.thing.equals(t(Items.OAK_LOG))).findFirst().orElseThrow().need;
        same(h, logs * 4, planks, "logs for all planks together");
        trees.groups.get(0).trees.get(0).aside = true;
        same(h, trees.active().size(), 2, "trees that count");
        same(h, plan(trees, ways, new Pool()).makes.stream().filter(m -> m.thing.equals(t(Items.BOOK))).findFirst().orElseThrow().count, 5L, "books without the one set aside");
    }

    /** A controller's tree has the blocks of its multiblock too, needed even if the controller is there. */
    static void multiblock(GameTestHelper h) {
        Book book = BookTests.game(h);
        Ways ways = ways(book).building(Map.of(Items.FURNACE, List.of(new ItemStack(Items.CHEST, 3), new ItemStack(Items.GLASS, 5))));
        Trees trees = trees(Items.FURNACE, 2), apart = trees(Items.FURNACE, 2, Items.CHEST, 6, Items.GLASS, 10);
        Plan p = plan(trees, ways, new Pool());
        same(h, costs(p), costs(plan(apart, ways(book), new Pool())), "what two of it cost");
        Plan.Node group = Iterables.getLast(p.roots.get(0).kids);
        check(h, group.isBuild && group.left == 1, "its blocks have no branch");
        same(h, group.kids.stream().map(k -> k.thing.id().getPath() + " " + k.need).toList(), List.of("chest 6", "glass 10"), "its blocks");
        same(h, p.roots.get(0).kids.stream().filter(k -> k.isBuild).count(), 1L, "branches of blocks");
        p = plan(trees, ways, pool(Items.FURNACE, 2));
        check(h, p.roots.get(0).left == 0 && !p.isDone() && !group.kids.get(0).isCovered(), "done without its blocks");
        same(h, makes(p), makes(plan(apart, ways(book), pool(Items.FURNACE, 2))), "what is left to make");
        p = plan(trees, ways, pool(Items.FURNACE, 2, Items.CHEST, 6, Items.GLASS, 10));
        check(h, p.isDone() && p.ready() == 1 && Iterables.getLast(p.roots.get(0).kids).left == 0, "not done with all there");
        // furnaces inside another tree are only furnaces
        check(h, all(plan(trees(Items.SMOKER, 1), ways, new Pool()).roots.get(0)).stream().noneMatch(n -> n.isBuild), "a furnace in a smoker brings its blocks");
        trees.all().get(0).alone = true;
        same(h, costs(plan(trees, ways, new Pool())), costs(plan(trees(Items.FURNACE, 2), ways(book), new Pool())), "the controller alone");
        var registries = h.getLevel().registryAccess();
        check(h, Trees.read(JsonParser.parseString(trees.write(registries).toString()).getAsJsonObject(), registries).all().get(0).alone, "it forgets that the blocks are left out");
    }

    /** What each thing to gather goes into adds up to all of it. */
    static void into(GameTestHelper h) {
        Ways ways = ways(BookTests.game(h));
        Plan p = plan(trees(Items.BOOKSHELF, 8, Items.CAKE, 2, Items.CHEST, 3), ways, new Pool());
        for (Plan.Cost c : p.costs) if (!c.kept) same(h, c.into.values().stream().mapToLong(n -> n).sum(), c.need, "what " + c.thing.id() + " goes into");
        Plan.Cost log = p.costs.stream().filter(c -> c.thing.id().getPath().equals("oak_log")).findFirst().orElseThrow();
        same(h, log.into.keySet().stream().map(t -> t.id().getPath()).toList(), List.of("oak_planks"), "what logs go into");
    }

    /** Looked up, a controller shows the blocks of its multiblock, and a block what it builds; the tree does not take that for a recipe. */
    static void builds(GameTestHelper h) {
        Map<Item, List<ItemStack>> builds = Map.of(Items.FURNACE, List.of(new ItemStack(Items.CHEST, 30), new ItemStack(Items.GLASS, 80)));
        same(h, com.ak.vexi.book.Builds.of(Map.of()).size(), 0, "tabs without a multiblock");
        Book book = Book.make(BookTests.items(h), com.ak.vexi.book.Builds.of(builds), id -> id);
        for (var tabs : List.of(book.recipes(t(Items.FURNACE).ask()), book.uses(t(Items.GLASS).ask()))) {
            same(h, tabs.stream().map(t -> t.kind().id().getPath()).toList(), List.of("multiblock"), "tabs");
            Page page = book.page(tabs.get(0).recipes()[0]);
            same(h, page.slots().stream().map(s -> s.items().get(0).getItem() + " " + s.items().get(0).getCount()).toList(), List.of("furnace 1", "chest 30", "glass 80"), "its page");
        }
        same(h, book.uses(t(Items.FURNACE).ask()).size(), 0, "uses of the controller");
        same(h, ways(book).of(t(Items.FURNACE)).size(), 0, "ways the tree sees in it");
    }

    static void usual(GameTestHelper h) {
        Ways ways = ways(BookTests.game(h));
        for (Item i : List.of(Items.IRON_INGOT, Items.DIAMOND, Items.OAK_LOG, Items.COAL, Items.WHITE_WOOL, Items.SLIME_BALL, Items.REDSTONE, Items.BONE, Items.LEATHER, Items.WHEAT))
            check(h, ways.usual(t(i)) == null, i + " is broken down");
        Map<Item, Item> from = Map.of(Items.IRON_NUGGET, Items.IRON_INGOT, Items.IRON_BLOCK, Items.IRON_INGOT, Items.GLASS, Items.SAND, Items.BONE_MEAL, Items.BONE, Items.DRIED_KELP, Items.KELP, Items.OAK_PLANKS, Items.OAK_LOG);
        from.forEach((made, of) -> {
            Way w = ways.usual(t(made));
            check(h, w != null && w.in().size() == 1 && w.in().get(0).any().contains(t(of)), made + " is made by " + w);
        });
        check(h, ways.usual(t(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE)) == null, "a template is made from itself");
        // where a thing is found is no way to make it, and a machine that takes nothing neither
        Page found = Page.flow(List.of(in(Items.STONE, 1)), List.of(out(Items.BEDROCK, 1)), 0, List.of()).with(new Page.From(Component.empty(), Component.empty()), List.of(), List.of());
        Ways odd = ways(BookTests.make(h, with(kind("other:found", Items.DIRT, found), kind("other:pump", Items.DIRT, Page.flow(List.of(), List.of(out(Items.BEDROCK, 1)), 0, List.of())))));
        same(h, odd.of(t(Items.BEDROCK)).size(), 0, "ways to make bedrock");
    }

    /** The recipe window shows the usual way before others, and finds each of its recipes in a tree again. */
    static void usualFirst(GameTestHelper h) {
        Page packed = Page.flow(List.of(in(Items.OAK_WOOD, 1)), List.of(out(Items.OAK_PLANKS, 64)), 0, List.of());
        Book book = BookTests.make(h, with(kind("other:packed", Items.DIRT, packed)));
        Ways ways = ways(book);
        for (Item i : List.of(Items.OAK_PLANKS, Items.IRON_INGOT, Items.STICK, Items.STONE_BRICKS, Items.BONE_MEAL)) for (Book.Tab t : book.recipes(com.ak.vexi.api.Ask.of(i))) {
            Way way = ways.usual(t(i));
            int usual = way != null && ways.from(way) instanceof Ways.Place p ? p.recipe() : -1;
            int[] sorted = book.usualFirst(t.recipes(), usual);
            same(h, java.util.stream.IntStream.of(sorted).sorted().boxed().toList(), java.util.stream.IntStream.of(t.recipes()).sorted().boxed().toList(), "recipes of " + i);
            boolean game = usual >= 0 && book.key(usual) != null && book.key(usual).getNamespace().equals("minecraft");
            if (game && java.util.stream.IntStream.of(sorted).anyMatch(r -> r == usual)) same(h, sorted[0], usual, "the first recipe of " + i);
            for (int n = 1; n < sorted.length; n++) check(h, book.key(sorted[n]) == null || !book.key(sorted[n]).getNamespace().equals("minecraft") || book.key(sorted[n - 1]) != null, "another mod's recipe before the game's for " + i);
            if (sorted.length > 1) same(h, book.usualFirst(sorted, sorted[1])[0], book.key(sorted[1]) == null && book.key(sorted[0]) != null ? sorted[0] : sorted[1], "of the game's own the usual one first");
        }
        same(h, ways.usual(t(Items.STICK)).id(), "minecraft:crafting|minecraft:stick", "the usual way for a stick");
    }

    /** Every thing of the game as a tree: none runs in a circle, all end, and what goes in is made before. */
    static void every(GameTestHelper h) {
        Book book = BookTests.game(h);
        Ways ways = ways(book);
        long from = System.nanoTime();
        int broken = 0;
        for (ItemStack s : BookTests.items(h)) {
            Trees one = new Trees();
            one.groups.get(0).trees.add(new Trees.Tree(Thing.of(s)));
            Plan p = plan(one, ways, new Pool());
            if (p.roots.get(0).way != null) broken++;
            check(h, !p.costs.isEmpty(), s + " costs nothing");
            for (Plan.Cost c : p.costs) check(h, c.left == c.need && c.need > 0, s + " has a strange cost: " + c.thing);
            List<Thing> before = new ArrayList<>();
            for (Plan.Make m : p.makes) {
                for (Plan.Make other : p.makes) if (other != m && !before.contains(other.thing)) for (Way.Part part : m.way.in()) check(h, !part.any().get(0).equals(other.thing), other.thing + " is made after " + m.thing + " for " + s);
                before.add(m.thing);
            }
        }
        check(h, broken > 700, "only " + broken + " things are broken down");
        long ms = (System.nanoTime() - from) / 1_000_000;
        com.ak.vexi.Viewer.LOG.info("{} trees in {} ms", BookTests.items(h).size(), ms);
        check(h, ms < 20_000, "all trees took " + ms + " ms");
    }

    static void chosen(GameTestHelper h) {
        Ways ways = ways(BookTests.game(h));
        Trees trees = trees(Items.BOOKSHELF, 1, Items.BOOKSHELF, 1);
        Trees.Tree one = trees.all().get(0), two = trees.all().get(1);
        Thing planks = t(Items.OAK_PLANKS);
        trees.choose(null, planks, Trees.NONE);
        same(h, costs(plan(trees, ways, new Pool())), "leather 6/6, oak_planks 12/12, sugar_cane 18/18", "planks not broken down");
        trees.choose(two, planks, ways.usual(planks).id());
        check(h, trees.way(one, planks, ways) == null && trees.way(two, planks, ways) != null, "a choice for one tree is one for all");
        same(h, costs(plan(trees, ways, new Pool())), "leather 6/6, oak_log 2/2, oak_planks 6/6, sugar_cane 18/18", "planks broken down in one");
        trees.choose(null, planks, Trees.NONE);
        check(h, trees.way(two, planks, ways) == null, "a choice for all leaves one out");
        trees.choose(null, planks, "minecraft:crafting|gone:recipe");
        check(h, trees.way(one, planks, ways) == ways.usual(planks), "a recipe that is gone is not the usual one");
        trees.pick(t(Items.CHERRY_PLANKS));
        check(h, costs(plan(trees, ways, new Pool())).contains("cherry_log"), "the wood that was picked is not taken");
        // the player may go in circles: it ends where it closes
        Thing ingot = t(Items.IRON_INGOT), block = t(Items.IRON_BLOCK);
        trees = trees(Items.IRON_INGOT, 9);
        Way unpack = ways.of(ingot).stream().filter(w -> w.in().get(0).any().contains(block)).findFirst().orElseThrow();
        trees.choose(null, ingot, unpack.id());
        same(h, costs(plan(trees, ways, new Pool())), "iron_ingot 9/9", "ingots from blocks from ingots");
    }

    static void machines(GameTestHelper h) {
        Slot hammer = Slot.item(Slot.Role.KEPT, new ItemStack(Items.TRIDENT)), lava = Slot.fluid(Slot.Role.IN, new FluidStack(Fluids.LAVA, 250));
        Kind<Integer> press = kind("other:press", Items.PISTON,
                Page.flow(List.of(in(Items.IRON_INGOT, 2), hammer, lava, Slot.fluid(Slot.Role.IN, new FluidStack(Fluids.WATER, 100)).orThis()), List.of(out(Items.ANVIL, 1), out(Items.FLINT, 3)), 1, List.of()),
                Page.flow(List.of(in(Items.FLINT, 2), in(Items.ANVIL, 1)), List.of(out(Items.BELL, 1)), 1, List.of()),
                Page.flow(List.of(in(Items.STICK, 1)), List.of(out(Items.COBWEB, 1).marked(Component.literal("25%"), null)), 1, List.of()),
                Page.flow(List.of(in(Items.HEART_OF_THE_SEA, 1), in(Items.WATER_BUCKET, 1)), List.of(out(Items.SPONGE, 1)), 1, List.of()));
        Ways ways = ways(BookTests.make(h, with(press)));
        Trees trees = trees(Items.BELL, 4);
        trees.choose(null, t(Items.ANVIL), ways.of(t(Items.ANVIL)).stream().filter(w -> w.kind().getNamespace().equals("other")).findFirst().orElseThrow().id());
        trees.choose(null, t(Items.FLINT), Trees.NONE);
        // the flint falls off the anvils only after it was asked for, as it stands first in the recipe
        Plan p = plan(trees, ways, new Pool());
        same(h, costs(p), "flint 8/8, iron_ingot 8/8, lava 1000/1000, trident 1/1", "what four bells cost");
        same(h, p.over, Map.of(t(Items.FLINT), 12L), "flint left over");
        same(h, costs(plan(trees, ways, pool(Items.TRIDENT, 1, Items.IRON_INGOT, 3))), "flint 8/8, iron_ingot 5/8, lava 1000/1000, trident 0/1", "with a hammer that stays");
        trees.groups.get(0).trees.add(new Trees.Tree(t(Items.FLINT)));
        same(h, costs(plan(trees, ways, new Pool())), "flint 8/8, iron_ingot 8/8, lava 1000/1000, trident 1/1", "flint that is left over goes into the next tree");
        // what comes by chance is never taken by itself, and counted by its average
        check(h, ways.usual(t(Items.COBWEB)) == null, "a chance is taken");
        trees = trees(Items.COBWEB, 3);
        trees.choose(null, t(Items.COBWEB), ways.of(t(Items.COBWEB)).get(0).id());
        same(h, Iterables.getLast(plan(trees, ways, new Pool()).makes).runsLeft, 12L, "times to get 3 at 25%");
        // a recipe without a name is found again, a bucket comes back in the grid only
        same(h, ways.byId(t(Items.COBWEB), ways.of(t(Items.COBWEB)).get(0).id()), ways.of(t(Items.COBWEB)).get(0), "a recipe by its id");
        same(h, plan(trees(Items.CAKE, 2), ways, new Pool()).over.get(t(Items.BUCKET)), 6L, "buckets that come back from two cakes");
    }

    static void saved(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        Trees trees = trees(Items.BOOKSHELF, 8, Items.CAKE, 1);
        Trees.Group later = new Trees.Group("Later");
        later.aside = later.folded = true;
        trees.groups.add(later);
        Trees.Tree cake = trees.all().get(1), lava = new Trees.Tree(Thing.of(Fluids.LAVA));
        cake.name = "Party";
        cake.ways.put(t(Items.SUGAR), Trees.NONE);
        trees.move(cake, later, null);
        trees.move(lava, later, cake);
        trees.choose(null, t(Items.BOOK), "a|b");
        trees.pick(t(Items.CHERRY_PLANKS));
        String text = trees.write(registries).toString();
        Trees again = Trees.read(JsonParser.parseString(text).getAsJsonObject(), registries);
        same(h, again.write(registries).toString(), text, "trees after a round");
        same(h, again.groups.get(1).trees.stream().map(Trees.Tree::title).toList(), List.of("Lava", "Party"), "what is set aside");
        check(h, again.active().size() == 1 && again.active().get(0).count == 8, "what is not");
        // what a missing mod had stays in the file
        String gone = text.replace("minecraft:cake", "gone:cake").replace("minecraft:cherry_planks", "gone:planks").replace("minecraft:sugar", "gone:sugar");
        Trees less = Trees.read(JsonParser.parseString(gone).getAsJsonObject(), registries);
        same(h, less.all().size(), 2, "trees without a mod");
        JsonObject kept = less.write(registries);
        check(h, kept.toString().contains("gone:cake") && kept.toString().contains("gone:planks") && kept.toString().contains("Party"), "what can not be read is lost: " + kept);
        less.ungroup(less.groups.get(1));
        check(h, less.groups.size() == 1 && less.all().size() == 2 && less.active().size() == 1 && less.write(registries).toString().contains("gone:cake"), "a group that goes takes its trees along");
    }

    /** "book 4, leather 2 | paper 9": what is missing, then what can be made now. */
    private static String pin(Trees trees, Ways ways, Pool owned) {
        Pin pin = Pin.of(plan(trees, ways, owned), owned);
        String missing = pin.missing().stream().map(c -> c.thing.id().getPath() + " " + c.left).sorted().collect(Collectors.joining(", "));
        return missing + (pin.next() == null ? " |" : " | " + pin.next().make().thing.id().getPath() + " " + pin.next().count()) + (pin.done() ? " done" : "");
    }

    static void pin(GameTestHelper h) {
        Ways ways = ways(BookTests.game(h));
        Trees shelves = trees(Items.BOOKSHELF, 8);   // 24 leather, 12 logs, 72 cane
        same(h, pin(shelves, ways, new Pool()), "leather 24, oak_log 12, sugar_cane 72 |", "with nothing");
        same(h, pin(shelves, ways, pool(Items.OAK_LOG, 12, Items.LEATHER, 5)), "leather 19, sugar_cane 72 | oak_planks 48", "with all the logs");
        same(h, pin(shelves, ways, pool(Items.OAK_LOG, 3, Items.SUGAR_CANE, 47)), "leather 24, oak_log 9, sugar_cane 25 |", "15 times is not worth saying");
        same(h, pin(shelves, ways, pool(Items.SUGAR_CANE, 64)), "leather 24, oak_log 12, sugar_cane 8 | paper 63", "a good part");
        same(h, pin(shelves, ways, pool(Items.SUGAR_CANE, 64, Items.OAK_LOG, 12)), "leather 24, sugar_cane 8 | oak_planks 48", "a whole step before a part of one");
        same(h, pin(shelves, ways, pool(Items.OAK_PLANKS, 48, Items.PAPER, 72, Items.LEATHER, 24)), " | book 24", "all gathered");
        same(h, pin(shelves, ways, pool(Items.OAK_PLANKS, 48, Items.BOOK, 24)), " | bookshelf 8", "the last step");
        same(h, pin(shelves, ways, pool(Items.BOOKSHELF, 8)), " | done", "all there");
        // one pile is not counted for two parts of a recipe
        Trees odd = trees(Items.BELL, 1);
        Ways twice = ways(BookTests.make(h, with(kind("t:two", Items.PISTON, Page.flow(List.of(in(Items.FLINT, 2), Slot.items(Slot.Role.IN, List.of(new ItemStack(Items.FLINT), new ItemStack(Items.BONE)))), List.of(out(Items.BELL, 1)), 1, List.of())))));
        same(h, pin(odd, twice, pool(Items.FLINT, 2)), "flint 1 |", "two flint for three");
        same(h, pin(odd, twice, pool(Items.FLINT, 2, Items.BONE, 1)), " | bell 1", "a bone for the third");
    }

    static void pinLiquids(GameTestHelper h) {
        Slot hammer = Slot.item(Slot.Role.KEPT, new ItemStack(Items.TRIDENT));
        Ways ways = ways(BookTests.make(h, with(kind("t:press", Items.PISTON,
                Page.flow(List.of(in(Items.HEART_OF_THE_SEA, 1)), List.of(Slot.fluid(Slot.Role.OUT, new FluidStack(Fluids.LAVA, 1000))), 1, List.of()),
                Page.flow(List.of(Slot.fluid(Slot.Role.IN, new FluidStack(Fluids.WATER, 100))), List.of(out(Items.SPONGE, 1)), 1, List.of()),
                Page.flow(List.of(in(Items.FLINT, 1), Slot.fluid(Slot.Role.IN, new FluidStack(Fluids.LAVA, 250))), List.of(out(Items.ELYTRA, 1)), 1, List.of()),
                Page.flow(List.of(in(Items.ELYTRA, 1), hammer, Slot.fluid(Slot.Role.IN, new FluidStack(Fluids.WATER, 100))), List.of(out(Items.BELL, 1)), 1, List.of())))));
        Trees trees = trees(Items.BELL, 4);
        trees.choose(null, Thing.of(Fluids.LAVA), ways.of(Thing.of(Fluids.LAVA)).stream().filter(w -> w.kind().getPath().equals("press")).findFirst().orElseThrow().id());
        same(h, pin(trees, ways, pool(Items.FLINT, 4)), "heart_of_the_sea 1, trident 1, water 400 |", "lava must be made first");
        same(h, pin(trees, ways, pool(Items.FLINT, 4, Items.HEART_OF_THE_SEA, 1)), "trident 1, water 400 | lava 1000", "and can be");
        Pool lava = pool(Items.FLINT, 4);
        lava.add(Thing.of(Fluids.LAVA), 1000);
        same(h, pin(trees, ways, lava), "trident 1, water 400 | elytra 4", "lava in a bucket");
        same(h, pin(trees, ways, pool(Items.ELYTRA, 4)), "trident 1, water 400 |", "a tool is missing");
        same(h, pin(trees, ways, pool(Items.ELYTRA, 4, Items.TRIDENT, 1)), "water 400 | bell 4", "water is only fetched");
        same(h, pin(trees(Items.SPONGE, 2), ways, pool(Items.FLINT, 4)), "water 200 |", "of water alone");
    }

    static void pinned(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        Trees trees = trees(Items.BOOKSHELF, 8, Items.CAKE, 1);
        Trees.Tree shelf = trees.all().get(0), cake = Iterables.getLast(trees.all());
        check(h, trees.pinned().isEmpty() && !trees.isPinned(null) && !trees.isPinned(cake), "something is pinned by itself");
        trees.pin(shelf, true);
        trees.pin(cake, true);
        trees.pinRight = true;
        check(h, !cake.copy().equals(cake) && !trees.isPinned(cake.copy()), "a copy is pinned too");
        Trees read = Trees.read(JsonParser.parseString(trees.write(registries).toString()).getAsJsonObject(), registries);
        same(h, read.pinned().stream().map(Trees.Tree::title).toList() + " " + read.pinRight, "[Cake] true", "one is pinned at a time, and read again");
        read.pin(null, true);
        read.all().get(0).aside = true;
        read = Trees.read(JsonParser.parseString(read.write(registries).toString()).getAsJsonObject(), registries);
        same(h, read.pinned().stream().map(Trees.Tree::title).toList() + " " + read.isPinned(null) + read.isPinned(Iterables.getLast(read.all())), "[Cake] truefalse", "all that are not set aside");
        read.pin(null, false);
        check(h, read.pinned().isEmpty(), "still pinned");
    }

    /** "take cobblestone 8 of Chest 5", "find raw_iron 3", "make furnace 1". */
    private static String guide(Trees trees, Ways ways, Pool owned, Stores stores, boolean room) {
        Guide g = Guide.of(trees.active(), trees, ways, new Guide.Asked(owned, stores.all(), stores.machines(), s -> s.where().pos().getX(), null, room, 10_000));
        if (g.step == null) return g.plan.isDone() ? "done" : "nothing";
        if (g.step instanceof Guide.Take t) return "take " + t.things().entrySet().stream().map(e -> e.getKey().id().getPath() + " " + e.getValue()).sorted().collect(Collectors.joining(", ")) + " of " + t.from().name() + (t.ready() ? "" : " later");
        if (g.step instanceof Guide.Find f) return "find " + f.thing().id().getPath() + " " + f.count() + f.others().stream().map(c -> ", " + c.thing.id().getPath() + " " + c.left).collect(Collectors.joining());
        Guide.Make m = (Guide.Make) g.step;
        return "make " + m.make().thing.id().getPath() + " " + m.count();
    }

    static void guided(GameTestHelper h) {
        Ways ways = ways(BookTests.game(h));
        Trees trees = trees(Items.BLAST_FURNACE, 1);   // 5 iron, a furnace, 3 smooth stone
        Stores none = new Stores(), stores = new Stores();
        same(h, guide(trees, ways, new Pool(), none, true), "find cobblestone 11, raw_iron 5", "with nothing: ingots and stone come from the furnace");
        stores.put(StoreTests.store(7, 0, Items.COBBLESTONE, 64, Items.SMOOTH_STONE, 17, Items.IRON_INGOT, 2, Items.BREAD, 3));
        stores.put(StoreTests.store(9, 0, Items.IRON_INGOT, 1));
        same(h, guide(trees, ways, new Pool(), stores, true), "take cobblestone 8, iron_ingot 2, smooth_stone 3 of Chest 7", "all of the nearest chest at once");
        Pool got = pool(Items.COBBLESTONE, 8, Items.SMOOTH_STONE, 3, Items.IRON_INGOT, 2);
        stores.put(StoreTests.store(7, 0, Items.COBBLESTONE, 56, Items.SMOOTH_STONE, 14));
        same(h, guide(trees, ways, got, stores, true), "make furnace 1", "what can be made comes first");
        got = pool(Items.FURNACE, 1, Items.SMOOTH_STONE, 3, Items.IRON_INGOT, 2);
        same(h, guide(trees, ways, got, stores, true), "take iron_ingot 1 of Chest 9", "the next chest");
        got = pool(Items.FURNACE, 1, Items.SMOOTH_STONE, 3, Items.IRON_INGOT, 3);
        stores.forget(new Stores.Where("minecraft:overworld", new net.minecraft.core.BlockPos(9, 64, 0)));
        same(h, guide(trees, ways, got, stores, true), "find raw_iron 2", "no chest has it");
        got.add(t(Items.RAW_IRON), 2);
        same(h, guide(trees, ways, got, stores, true), "make iron_ingot 2", "smelt it");
        // it lies in the furnace: 2 times 200 ticks are 20 s
        got = pool(Items.FURNACE, 1, Items.SMOOTH_STONE, 3, Items.IRON_INGOT, 3);
        stores.putMachine(StoreTests.store(3, 5_000, Items.RAW_IRON, 2));
        same(h, guide(trees, ways, got, stores, true), "take iron_ingot 2 of Chest 3 later", "still at it");
        stores.putMachine(StoreTests.store(3, -15_000, Items.RAW_IRON, 1, Items.IRON_INGOT, 1));
        same(h, guide(trees, ways, got, stores, true), "take iron_ingot 2 of Chest 3", "done by now");
        stores.putMachine(StoreTests.store(3, 0));
        got.add(t(Items.IRON_INGOT), 2);
        same(h, guide(trees, ways, got, stores, true), "make blast_furnace 1", "the last step");
        same(h, guide(trees, ways, pool(Items.BLAST_FURNACE, 1), stores, true), "done", "the player has it");
        same(h, guide(trees(Items.POLISHED_ANDESITE, 4), ways, new Pool(), none, true), "find andesite 4", "stone that lies around is dug up");
        // a full inventory
        Trees many = trees(Items.OAK_PLANKS, 4000);
        same(h, guide(many, ways, pool(Items.OAK_LOG, 500), none, true), "find oak_log 500", "all of it at once");
        same(h, guide(many, ways, pool(Items.OAK_LOG, 500), none, false), "make oak_planks 2000", "or a part, if no more can be carried");
        // chosen not to be made, a tool that must be made, liquids
        trees.choose(null, t(Items.IRON_INGOT), Trees.NONE);
        same(h, guide(trees, ways, pool(Items.FURNACE, 1, Items.SMOOTH_STONE, 3), none, true), "find iron_ingot 5", "the player buys them");
        Ways press = ways(BookTests.make(h, with(kind("t:press", Items.PISTON,
                Page.flow(List.of(in(Items.ELYTRA, 1), Slot.item(Slot.Role.KEPT, new ItemStack(Items.SPYGLASS)), Slot.fluid(Slot.Role.IN, new FluidStack(Fluids.LAVA, 100))), List.of(out(Items.BELL, 1)), 1, List.of())))));
        Trees bells = trees(Items.BELL, 2);
        same(h, guide(bells, press, pool(Items.ELYTRA, 2), none, true), "find raw_copper 2, amethyst_shard 1", "what the tool is made of");
        same(h, guide(bells, press, pool(Items.ELYTRA, 2, Items.COPPER_INGOT, 2, Items.AMETHYST_SHARD, 1), none, true), "make spyglass 1", "the tool");
        same(h, guide(bells, press, pool(Items.ELYTRA, 2, Items.SPYGLASS, 1), none, true), "make bell 2", "a liquid is only told");
        // three ways that lead back to each other, and a bowl that only the last step gives back
        Ways planks = ways(BookTests.make(h, with(kind("t:saw", Items.PISTON,
                Page.flow(List.of(in(Items.BELL, 1)), List.of(out(Items.ELYTRA, 1)), 1, List.of()),
                Page.flow(List.of(in(Items.TOTEM_OF_UNDYING, 1)), List.of(out(Items.BELL, 1)), 1, List.of()),
                Page.flow(List.of(in(Items.ELYTRA, 1)), List.of(out(Items.TOTEM_OF_UNDYING, 1)), 1, List.of()),
                Page.flow(List.of(in(Items.FLINT, 1), in(Items.CLAY, 1)), List.of(out(Items.ELYTRA, 1)), 1, List.of())))));
        same(h, guide(trees(Items.TOTEM_OF_UNDYING, 1), planks, new Pool(), none, true), "find clay_ball 4, flint 1", "not round in a circle");
        Ways pot = ways(BookTests.make(h, with(kind("t:pot", Items.PISTON,
                Page.flow(List.of(in(Items.CLAY, 1), Slot.item(Slot.Role.KEPT, new ItemStack(Items.BOWL))), List.of(out(Items.ELYTRA, 1)), 1, List.of()),
                Page.flow(List.of(in(Items.ELYTRA, 1)), List.of(out(Items.BELL, 1), out(Items.BOWL, 1)), 1, List.of())))));
        same(h, guide(trees(Items.BELL, 1), pot, pool(Items.CLAY, 1), none, true), "find oak_log 1", "the bowl is needed first");
        // a block of dust: the dust comes from an ore
        Ways ore = ways(BookTests.make(h, with(kind("t:mill", Items.PISTON,
                Page.flow(List.of(in(Items.ELYTRA, 9)), List.of(out(Items.BELL, 1)), 1, List.of()),
                Page.flow(List.of(in(Items.BELL, 1)), List.of(out(Items.ELYTRA, 9)), 1, List.of()),
                Page.flow(List.of(in(Items.GOLD_ORE, 1)), List.of(out(Items.ELYTRA, 2)), 1, List.of())))));
        same(h, guide(trees(Items.BELL, 1), ore, new Pool(), none, true), "find gold_ore 5", "ore, dust, block");
        // a stone and its dust, each made of the other
        Ways dust = ways(BookTests.make(h, with(kind("t:dust", Items.PISTON,
                Page.flow(List.of(in(Items.TUFF, 1)), List.of(out(Items.ELYTRA, 1)), 1, List.of()),
                Page.flow(List.of(in(Items.ELYTRA, 1)), List.of(out(Items.TUFF, 1)), 1, List.of()),
                Page.flow(List.of(in(Items.GOLD_ORE, 1), in(Items.STRING, 1)), List.of(out(Items.ELYTRA, 1)), 1, List.of()),
                Page.flow(List.of(in(Items.ELYTRA, 1), in(Items.TUFF, 1)), List.of(out(Items.BELL, 1)), 1, List.of())))));
        same(h, guide(trees(Items.BELL, 1), dust, new Pool(), none, true), "find gold_ore 2, string 2", "the dust is not made of the stone");
        // a dye that is only copied, and what is poured
        Ways vat = ways(BookTests.make(h, with(kind("t:vat", Items.PISTON,
                Page.flow(List.of(Slot.fluid(Slot.Role.IN, new FluidStack(Fluids.LAVA, 100)), Slot.item(Slot.Role.KEPT, new ItemStack(Items.ELYTRA))), List.of(out(Items.ELYTRA, 1)), 1, List.of()),
                Page.flow(List.of(in(Items.FLINT, 1), in(Items.CLAY_BALL, 1), in(Items.STRING, 1)), List.of(out(Items.ELYTRA, 1)), 1, List.of()),
                Page.flow(List.of(Slot.fluid(Slot.Role.IN, new FluidStack(Fluids.LAVA, 100))), List.of(out(Items.BELL, 1)), 1, List.of()),
                Page.flow(List.of(in(Items.ELYTRA, 1), in(Items.BELL, 1)), List.of(out(Items.TOTEM_OF_UNDYING, 1)), 1, List.of())))));
        same(h, guide(trees(Items.TOTEM_OF_UNDYING, 1), vat, new Pool(), none, true), "find flint 1, clay_ball 1, string 1", "not copied from itself");
        same(h, guide(trees(Items.TOTEM_OF_UNDYING, 1), vat, pool(Items.ELYTRA, 1), none, true), "make bell 1", "what is poured comes last");
        // kept
        trees.guide(trees.all().get(0), true);
        var registries = h.getLevel().registryAccess();
        check(h, Trees.read(JsonParser.parseString(trees.write(registries).toString()).getAsJsonObject(), registries).isGuiding(), "the guide is forgotten");
        trees.pin(null, true);
        check(h, !trees.isGuiding(), "a pin still guides");
    }

    /** Who does what the guide says, from empty hands on, gets every thing of the game. */
    static void guideEnds(GameTestHelper h) {
        Ways ways = ways(BookTests.game(h));
        long from = System.nanoTime(), steps = 0;
        for (ItemStack s : BookTests.items(h)) {
            Trees trees = new Trees();
            trees.groups.get(0).trees.add(new Trees.Tree(Thing.of(s)));
            Pool owned = new Pool();
            StringBuilder said = new StringBuilder();
            Thing last = null;
            for (int i = 0; ; i++, steps++) {
                Guide g = Guide.of(trees.active(), trees, ways, new Guide.Asked(owned, List.of(), List.of(), store -> 0, last, true, 0));
                if (g.plan.isDone()) break;
                check(h, i < 100 && g.step != null, "the guide for " + s + " does not end:" + said);
                last = g.step instanceof Guide.Find f ? f.thing() : null;
                if (g.step instanceof Guide.Find f) {
                    owned.add(f.thing(), f.count());
                    said.append(" find ").append(f.thing().id());
                } else {
                    Plan.Make m = ((Guide.Make) g.step).make();
                    for (Way.Part p : m.way.in()) if (!p.kept() && !p.any().get(0).isFluid()) owned.take(p.any(), p.times(m.runsLeft));
                    owned.add(m.thing, (long) (m.runsLeft * m.way.makes(m.thing) + 1e-6));
                    said.append(" make ").append(m.thing.id());
                }
            }
        }
        com.ak.vexi.Viewer.LOG.info("{} steps of guides in {} ms", steps, (System.nanoTime() - from) / 1_000_000);
    }

    static void sums(GameTestHelper h) {
        Map.of("64", 64L, "32*4*2", 256L, "3x64 + 16", 208L, "(2+3)*4", 20L, "10/4", 3L, "", -1L, "2*", -1L, "-5", -1L, "1/0", 1_000_000L).forEach((text, n) -> same(h, Sum.of(text), n, "'" + text + "'"));
        same(h, Sum.of("99999999"), 1_000_000L, "far too many");
        same(h, Sum.of("(1"), -1L, "an open bracket");
    }

    private static List<Plan.Node> all(Plan.Node top) {
        List<Plan.Node> all = new java.util.ArrayList<>(List.of(top));
        for (int i = 0; i < all.size(); i++) all.addAll(all.get(i).kids);
        return all;
    }

    /** What goes into a thing is made before it, no two boxes touch, each stands over its own. */
    static void spread(GameTestHelper h) {
        Ways ways = ways(BookTests.game(h));
        for (Item i : List.of(Items.STICK, Items.BOOKSHELF, Items.CAKE, Items.PISTON, Items.BEACON, Items.DROPPER, Items.BEDROCK, Items.CHISELED_BOOKSHELF, Items.HOPPER_MINECART)) {
            Plan p = plan(trees(i, 1), ways, new Pool());
            List<String> steps = p.makes.stream().map(m -> m.thing + "|" + m.way.id()).toList();
            for (Plan.Node n : all(p.roots.get(0))) for (Plan.Node k : n.kids)
                if (n.way != null && k.way != null) check(h, steps.contains(k.thing + "|" + k.way.id()) && steps.indexOf(k.thing + "|" + k.way.id()) < steps.indexOf(n.thing + "|" + n.way.id()), k.thing + " is made after " + n.thing + " for " + i);
            for (int high : new int[]{1, 2, 3, 99}) {
            Spread<Plan.Node> s = new Spread<>(p.roots.get(0), high, n -> n.kids, n -> 60 + n.thing.id().getPath().length() * 2, n -> n.kids.isEmpty() ? 20 : 33);
            same(h, s.boxes.get(0).x, 0, "the top box");
            for (int[] at : new int[][] {{0, 0}, {s.left - 900, 0}, {s.right + 900, s.bottom + 900}, {s.left, s.bottom + 300}, {s.right - 100, -700}, {s.right - 90, s.bottom - 30}}) {   // wherever one looks, some of a box comes into sight
                double[] by = Spread.intoSight(s.boxes, b -> b.left(), b -> b.y, b -> b.width, b -> b.height, at[0], at[1], at[0] + 100, at[1] + 60, 20);
                check(h, s.boxes.stream().anyMatch(b -> b.left() + by[0] <= at[0] + 80.01 && b.right() + by[0] >= at[0] + 19.99 && b.y + by[1] <= at[1] + 40.01 && b.y + b.height + by[1] >= at[1] + 19.99), "no box is in sight for " + i);
                boolean seen = s.boxes.stream().anyMatch(b -> b.left() <= at[0] + 80 && b.right() >= at[0] + 20 && b.y <= at[1] + 40 && b.y + b.height >= at[1] + 20);
                same(h, by[0] == 0 && by[1] == 0, seen, "whether the tree moves for " + i);
            }
            for (var a : s.boxes) {
                check(h, a.left() >= s.left && a.right() <= s.right && a.y + a.height <= s.bottom, "a box is outside for " + i);
                check(h, a.kids.isEmpty() || a.pile >= 0 || a.kids.stream().anyMatch(k -> k.left() <= a.x) && a.kids.stream().anyMatch(k -> k.right() >= a.x), "a box is not over its own for " + i);
                check(h, a.pile < 0 || a.pile < high && high > 1 && a.kids.isEmpty(), "something hangs on a pile for " + i);
                if (a.up != null) check(h, a.y >= a.up.y + a.up.height + Spread.DOWN, "a box is too close under another for " + i);
                for (var b : s.boxes) if (a != b) check(h, a.right() + Spread.GAP <= b.left() || b.right() + Spread.GAP <= a.left() || a.y + a.height + Spread.PILE <= b.y || b.y + b.height + Spread.PILE <= a.y, "two boxes touch for " + i);
                if (a.pile < 0) continue;
                int top = a.up.kids.stream().filter(k -> k.pile == 0).findFirst().orElseThrow().y, x = a.line();
                for (var b : s.boxes) check(h, b.y + b.height <= top || b.y >= a.y + a.height / 2 || x < b.left() || x > b.right() + 1, "a line runs along a box for " + i);
            }
            }
        }
    }
}
