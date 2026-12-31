package com.ak.vexi.test;

import com.ak.vexi.book.Book;
import com.ak.vexi.tree.Pin;
import com.ak.vexi.tree.Plan;
import com.ak.vexi.tree.Pool;
import com.ak.vexi.tree.Stores;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.tree.Trees;
import com.ak.vexi.tree.Ways;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.material.Fluids;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static com.ak.vexi.test.BookTests.check;
import static com.ak.vexi.test.BookTests.same;

/** What lies in chests: which windows are one, how it is kept, and that it counts after what is carried. */
final class StoreTests {
    private StoreTests() {}

    private static Thing t(Item i) {
        return Thing.of(new ItemStack(i));
    }

    private static Pool pool(Object... things) {
        Pool p = new Pool();
        for (int i = 0; i < things.length; i += 2) p.add(t((Item) things[i]), (int) things[i + 1]);
        return p;
    }

    private static String words(Map<Thing, Long> things) {
        Map<String, Long> all = new TreeMap<>();
        things.forEach((t, n) -> all.merge(t.id().getPath(), n, Long::sum));
        return all.toString();
    }

    static void look(GameTestHelper h) {
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().add(new ItemStack(Items.DIAMOND, 3));
        SimpleContainer in = new SimpleContainer(27);
        ChestMenu chest = ChestMenu.threeRows(1, player.getInventory(), in);
        same(h, Stores.look(chest, player), Map.of(), "an empty chest");
        in.setItem(0, new ItemStack(Items.COPPER_INGOT, 40));
        in.setItem(5, new ItemStack(Items.COPPER_INGOT, 2));
        in.setItem(26, new ItemStack(Items.WATER_BUCKET));
        same(h, words(Stores.look(chest, player)), "{copper_ingot=42, water=1000, water_bucket=1}", "a chest");
        SimpleContainer nine = new SimpleContainer(9);
        nine.setItem(3, new ItemStack(Items.FLINT));
        same(h, words(Stores.look(new DispenserMenu(1, player.getInventory(), nine), player)), "{flint=1}", "a dispenser");
        check(h, Stores.look(new FurnaceMenu(1, player.getInventory()), player) == null, "a furnace is a chest");
        check(h, Stores.look(new CraftingMenu(1, player.getInventory()), player) == null, "a crafting table is a chest");
        check(h, Stores.look(new HopperMenu(1, player.getInventory()), player) == null, "a hopper is a chest");
        check(h, Stores.look(player.inventoryMenu, player) == null, "the inventory is a chest");
    }

    static void where(GameTestHelper h) {
        var level = h.getLevel();
        for (var facing : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockPos left = h.absolutePos(new BlockPos(1, 2, 1)), right = left.relative(facing.getClockWise());
            var chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing);
            level.setBlock(left, chest.setValue(ChestBlock.TYPE, ChestType.LEFT), 18);
            level.setBlock(right, chest.setValue(ChestBlock.TYPE, ChestType.RIGHT), 18);
            same(h, Stores.half(left, level.getBlockState(left)), right, "the other half");
            same(h, Stores.half(right, level.getBlockState(right)), left, "and back");
            check(h, Stores.where(level, left) != null && Stores.where(level, left).equals(Stores.where(level, right)), "a double chest is two, facing " + facing);
            level.setBlock(left, chest, 18);
            level.setBlock(right, chest, 18);
            check(h, !Stores.where(level, left).equals(Stores.where(level, right)), "two chests are one, facing " + facing);
            level.setBlock(right, Blocks.STONE.defaultBlockState(), 18);
            check(h, Stores.where(level, right) == null, "stone is a chest");
            level.setBlock(left, Blocks.ENDER_CHEST.defaultBlockState(), 18);
            check(h, Stores.where(level, left) == Stores.Where.ENDER, "ender chests are not all one");
            level.setBlock(left, Blocks.AIR.defaultBlockState(), 18);
            level.setBlock(right, Blocks.AIR.defaultBlockState(), 18);
        }
    }

    static Stores.Store store(int x, long seen, Object... things) {
        return new Stores.Store(new Stores.Where("minecraft:overworld", new BlockPos(x, 64, 0)), "Chest " + x, seen, pool(things).rest());
    }

    static void kept(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        Stores all = new Stores();
        check(h, all.isEmpty() && all.pool().isEmpty(), "something is there by itself");
        all.put(store(1, 10, Items.FLINT, 3));
        all.put(store(2, 20, Items.FLINT, 4, Items.BONE, 1));
        Pool pool = all.pool();
        same(h, words(pool.rest()), "{bone=1, flint=7}", "two chests");
        all.put(store(2, 30, Items.FLINT, 4, Items.BONE, 1));
        check(h, pool == all.pool(), "the same again is counted anew");
        same(h, all.of(t(Items.FLINT)).stream().map(l -> l.store().name() + ":" + l.count()).sorted().toList(), List.of("Chest 1:3", "Chest 2:4"), "where the flint is");
        all.put(store(2, 40, Items.BONE, 5));
        same(h, words(all.pool().rest()), "{bone=5, flint=3}", "looked into again");
        Pool liquid = new Pool();
        liquid.add(Thing.of(Fluids.LAVA), 5_000_000_000L);
        all.put(new Stores.Store(Stores.Where.TERMINAL, "ME Terminal", 50, liquid.rest()));
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.setDamageValue(7);
        Pool worn = new Pool();
        worn.add(sword);
        all.put(new Stores.Store(Stores.Where.ENDER, "Ender Chest", 60, worn.rest()));
        String text = Stores.write(all.all(), registries).toString();
        Stores again = Stores.read(JsonParser.parseString(text).getAsJsonObject(), registries);
        same(h, java.util.Set.copyOf(again.all()), java.util.Set.copyOf(all.all()), "chests after a round");
        same(h, words(Stores.read(JsonParser.parseString(text.replace("minecraft:flint", "gone:flint")).getAsJsonObject(), registries).pool().rest()), "{bone=5, iron_sword=1, lava=5000000000}", "without a mod");
        all.put(store(2, 70));
        all.forget(store(1, 0).where());
        same(h, all.all().size(), 2, "chests after one is empty and one is gone");
        // furnaces and tables
        var furnace = net.minecraft.resources.ResourceLocation.withDefaultNamespace("furnace");
        all.putMachine(store(5, 80, Items.RAW_IRON, 2));
        all.use(furnace, store(5, 0).where());
        all.use(furnace, store(6, 0).where());
        all.use(furnace, store(5, 0).where());
        again = Stores.read(JsonParser.parseString(all.write(registries).toString()).getAsJsonObject(), registries);
        same(h, again.used(furnace).stream().map(w -> w.pos().getX()).toList() + " " + again.machines().size() + again.all().size(), "[6, 5] 12", "used furnaces after a round, the last one last");
        again.lose(furnace, store(5, 0).where());
        same(h, again.used(furnace).size() + " " + again.machines().size(), "1 0", "one is gone");
    }

    private static Trees trees(Object... goals) {
        Trees all = new Trees();
        for (int i = 0; i < goals.length; i += 2) {
            Trees.Tree tree = new Trees.Tree(t((Item) goals[i]));
            tree.count = (int) goals[i + 1];
            all.groups.getFirst().trees.add(tree);
        }
        return all;
    }

    /** "leather 4/24*": 4 of 24 missing, less thanks to the chests; what to take out; what to make now. */
    private static String count(Trees trees, Ways ways, Pool owned, Pool stored) {
        Plan p = new Plan(trees.active().stream().map(Trees.Tree::goal).toList(), trees.choices(trees.active(), ways), owned, stored);
        Pin pin = Pin.of(p, owned);
        return p.costs.stream().map(c -> c.thing.id().getPath() + " " + c.left + "/" + c.need + (c.isFetched() ? "*" : "")).collect(Collectors.joining(", "))
                + " | " + pin.fetch().stream().map(e -> e.getKey().id().getPath() + " " + e.getValue()).collect(Collectors.joining(", "))
                + " | " + (pin.next() == null ? "" : pin.next().make().thing.id().getPath() + " " + pin.next().count()) + (pin.done() ? "done" : "");
    }

    static void count(GameTestHelper h) {
        Book book = BookTests.game(h);
        Ways ways = new Ways(book, (thing, to) -> java.util.Set.of());
        Trees shelves = trees(Items.BOOKSHELF, 8);   // 24 leather, 12 logs, 72 cane
        same(h, count(shelves, ways, new Pool(), new Pool()), "sugar_cane 72/72, leather 24/24, oak_log 12/12 |  | ", "nothing anywhere");
        same(h, count(shelves, ways, pool(Items.LEATHER, 4), pool(Items.LEATHER, 100)), "sugar_cane 72/72, oak_log 12/12, leather 0/24* | leather 20 | ", "what is carried goes first");
        same(h, count(shelves, ways, pool(Items.OAK_LOG, 12), pool(Items.LEATHER, 100)), "sugar_cane 72/72, leather 0/24*, oak_log 0/12 | leather 24 | oak_planks 48", "chests before what is carried whole");
        same(h, count(shelves, ways, new Pool(), pool(Items.OAK_LOG, 64, Items.LEATHER, 3)), "sugar_cane 72/72, leather 21/24*, oak_log 0/12* | oak_log 12, leather 3 | ", "logs in a chest are not made into planks");
        same(h, count(shelves, ways, new Pool(), pool(Items.BOOK, 24)), "oak_log 12/12, sugar_cane 0/72*, leather 0/24* | book 24 | ", "what is made already");
        same(h, count(shelves, ways, new Pool(), pool(Items.BOOKSHELF, 9)), "sugar_cane 0/72*, leather 0/24*, oak_log 0/12* | bookshelf 8 | ", "not done before it is fetched");
        same(h, count(shelves, ways, pool(Items.BOOKSHELF, 8), pool(Items.BOOKSHELF, 9, Items.LEATHER, 9)), "sugar_cane 0/72, leather 0/24, oak_log 0/12 |  | done", "nothing to fetch any more");
        // thousands of chests
        Stores many = new Stores();
        List<Item> items = net.minecraft.core.registries.BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR && i != Items.SUGAR_CANE).toList();
        for (int i = 0; i < 1000; i++) {
            Object[] in = new Object[54];
            for (int k = 0; k < 27; k++) {
                in[k * 2] = items.get((i * 27 + k) % items.size());
                in[k * 2 + 1] = 64;
            }
            many.put(store(i, i, in));
        }
        for (int i = 0; i < 20; i++) count(shelves, ways, new Pool(), many.pool());
        long from = System.nanoTime();
        for (int i = 0; i < 20; i++) count(shelves, ways, new Pool(), many.pool());
        double ms = (System.nanoTime() - from) / 20e6;
        com.ak.vexi.Viewer.LOG.info("A plan with 1000 chests took {} ms", ms);
        check(h, ms < 20, "a plan with 1000 chests took " + ms + " ms");
        many.put(store(5000, 5000, Items.FLINT, 1));
        same(h, many.all().size(), 1000, "chests that are kept");
        check(h, many.all().stream().noneMatch(s -> s.seen() == 0), "the one seen longest ago is kept");
    }
}
