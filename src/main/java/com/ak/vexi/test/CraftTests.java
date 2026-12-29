package com.ak.vexi.test;

import com.ak.vexi.net.CraftSteps;
import com.ak.vexi.net.FillGrid;
import com.ak.vexi.net.Grid;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;

import java.util.Arrays;
import java.util.List;

import static com.ak.vexi.test.BookTests.check;
import static com.ak.vexi.test.BookTests.same;

/** Crafting one step after another, on the server's side of it. */
final class CraftTests {
    static final ResourceLocation HAMMER = new ResourceLocation("example:hammer");

    private CraftTests() {}

    private static CraftSteps.Step step(String recipe, int times, Item... likes) {
        return new CraftSteps.Step(FillTests.recipe(recipe), times, Arrays.stream(likes).map(i -> new ItemStack(i).getItemHolder()).toList());
    }

    /** Until it is over; whether something had no room. */
    private static boolean run(GameTestHelper h, ServerPlayer p, CraftSteps.Step... steps) {
        CraftSteps.Job job = new CraftSteps(p.containerMenu.containerId, List.of(steps)).job(p);
        check(h, job != null, "refused");
        int n = 0;
        while (job.go()) check(h, ++n < 1000, "it never ends");
        job.end();
        check(h, h.getLevel().getEntities(EntityType.ITEM, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(8), e -> true).isEmpty(), "something was dropped");
        return job.full;
    }

    /** How many of each the player carries, "3 oak_log, 1 stick". */
    private static String carried(ServerPlayer p, Item... items) {
        return String.join(", ", Arrays.stream(items).map(i -> p.getInventory().countItem(i) + " " + BuiltInRegistries.ITEM.getKey(i).getPath()).toList());
    }

    private static boolean isEmpty(CraftingMenu menu) {
        return FillGrid.inputs(menu).stream().noneMatch(Slot::hasItem) && !menu.getSlot(0).hasItem();
    }

    static void chain(GameTestHelper h) {
        ServerPlayer p = FillTests.player(h, new ItemStack(Items.OAK_LOG, 40), new ItemStack(Items.IRON_INGOT, 9));
        CraftingMenu menu = FillTests.table(h, p);
        check(h, !run(h, p, step("oak_planks", 40), step("stick", 3), step("iron_pickaxe", 3), step("chest", 5)), "full");
        same(h, carried(p, Items.OAK_LOG, Items.OAK_PLANKS, Items.STICK, Items.IRON_INGOT, Items.IRON_PICKAXE, Items.CHEST), "0 oak_log, 114 oak_planks, 6 stick, 0 iron_ingot, 3 iron_pickaxe, 5 chest", "from logs to pickaxes");
        check(h, isEmpty(menu), "something is left in the grid");
        // one that can not be made stops nobody else, and one too often is made as often as there is enough for
        p = FillTests.player(h, new ItemStack(Items.OAK_PLANKS, 20));
        FillTests.table(h, p);
        run(h, p, step("iron_pickaxe", 1), step("other:none", 1), step("iron_ingot_from_smelting_raw_iron", 1), step("firework_rocket", 1), step("chest", 50), step("stick", 1), step("ladder", 0));
        same(h, carried(p, Items.OAK_PLANKS, Items.CHEST, Items.STICK), "2 oak_planks, 2 chest, 4 stick", "with what there is");
        // more than one stack
        p = FillTests.player(h, new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.STICK, 64), new ItemStack(Items.STICK, 64), new ItemStack(Items.STICK, 64));
        FillTests.table(h, p);
        run(h, p, step("lever", 150));
        same(h, carried(p, Items.COBBLESTONE, Items.STICK, Items.LEVER), "42 cobblestone, 42 stick, 150 lever", "150 levers");
    }

    static void givesBack(GameTestHelper h) {
        ServerPlayer p = FillTests.player(h, new ItemStack(Items.SUGAR, 4), new ItemStack(Items.EGG, 2), new ItemStack(Items.WHEAT, 6), new ItemStack(Items.HONEY_BOTTLE, 16));
        for (int i = 0; i < 6; i++) p.getInventory().add(new ItemStack(Items.MILK_BUCKET));
        CraftingMenu menu = FillTests.table(h, p);
        menu.getSlot(1).set(new ItemStack(Items.DIAMOND, 3));   // something in the grid already
        run(h, p, step("cake", 2), step("honey_block", 4));
        same(h, carried(p, Items.DIAMOND, Items.CAKE, Items.BUCKET, Items.MILK_BUCKET, Items.HONEY_BLOCK, Items.GLASS_BOTTLE, Items.HONEY_BOTTLE), "3 diamond, 2 cake, 6 bucket, 0 milk_bucket, 4 honey_block, 16 glass_bottle, 0 honey_bottle", "buckets and bottles come back");
        check(h, isEmpty(menu), "something is left in the grid");
    }

    static void room(GameTestHelper h) {
        ServerPlayer p = FillTests.player(h);
        for (int i = 0; i < 35; i++) p.getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        p.getInventory().setItem(35, new ItemStack(Items.OAK_LOG, 64));
        FillTests.table(h, p);
        check(h, run(h, p, step("oak_planks", 64)), "not told that there is no room");
        same(h, carried(p, Items.COBBLESTONE, Items.OAK_LOG, Items.OAK_PLANKS), "2240 cobblestone, 64 oak_log, 0 oak_planks", "without room");
        p.getInventory().setItem(35, new ItemStack(Items.OAK_LOG, 16));   // it makes its own room
        check(h, !run(h, p, step("oak_planks", 16)), "full");
        same(h, carried(p, Items.COBBLESTONE, Items.OAK_LOG, Items.OAK_PLANKS), "2240 cobblestone, 0 oak_log, 64 oak_planks", "with just enough room");
        p.getInventory().setItem(34, new ItemStack(Items.BIRCH_LOG, 64));
        p.getInventory().setItem(35, ItemStack.EMPTY);
        check(h, run(h, p, step("birch_planks", 64)), "not told that there is no room for all");
        same(h, carried(p, Items.BIRCH_LOG, Items.BIRCH_PLANKS), "48 birch_log, 64 birch_planks", "as many as there is room for");
    }

    static void refuses(GameTestHelper h) {
        ServerPlayer p = FillTests.player(h, new ItemStack(Items.OAK_LOG, 64), new ItemStack(Items.COBBLESTONE, 20), new ItemStack(Items.STICK, 20));
        FillTests.table(h, p);
        CraftSteps planks = new CraftSteps(7, List.of(step("oak_planks", 64)));
        check(h, new CraftSteps(8, planks.steps()).job(p) == null, "another menu's number is taken");
        check(h, new CraftSteps(7, List.of()).job(p) == null, "nothing to do is something");
        p.setGameMode(GameType.SPECTATOR);
        check(h, planks.job(p) == null, "a spectator crafts");
        p.setGameMode(GameType.SURVIVAL);
        double x = p.getX();
        p.setPos(x + 100, p.getY(), p.getZ());
        check(h, planks.job(p) == null, "at a table far away");
        p.setPos(x, p.getY(), p.getZ());
        // the table is closed, or left, in the middle of it
        CraftSteps two = new CraftSteps(7, List.of(step("oak_planks", 10), step("stick", 5)));
        CraftSteps.Job job = two.job(p);
        check(h, job.go(), "nothing done");
        p.setPos(x + 100, p.getY(), p.getZ());
        check(h, !job.go(), "goes on far away");
        p.setPos(x, p.getY(), p.getZ());
        job = two.job(p);
        check(h, job.go(), "nothing done");
        p.containerMenu = p.inventoryMenu;
        check(h, !job.go(), "goes on in a closed table");
        same(h, carried(p, Items.OAK_LOG, Items.OAK_PLANKS, Items.STICK), "44 oak_log, 80 oak_planks, 20 stick", "after stopping");
        // the inventory's own grid only takes what is small enough
        run(h, p, step("stone_pickaxe", 1), step("lever", 2));
        same(h, carried(p, Items.STONE_PICKAXE, Items.LEVER), "0 stone_pickaxe, 2 lever", "in the inventory");
    }

    static void chooses(GameTestHelper h) {
        ServerPlayer p = FillTests.player(h, new ItemStack(Items.OAK_PLANKS, 30), new ItemStack(Items.BIRCH_PLANKS, 9));
        FillTests.table(h, p);
        run(h, p, step("chest", 1, Items.BIRCH_PLANKS));
        same(h, carried(p, Items.OAK_PLANKS, Items.BIRCH_PLANKS), "30 oak_planks, 1 birch_planks", "what the tree picked goes first");
        p = FillTests.player(h, new ItemStack(Items.OAK_PLANKS, 3), new ItemStack(Items.BIRCH_PLANKS, 3), new ItemStack(Items.SPRUCE_PLANKS, 3));
        FillTests.table(h, p);
        run(h, p, step("chest", 1));
        same(h, carried(p, Items.CHEST), "1 chest", "from three woods");
        // what somebody named is no material
        ItemStack named = new ItemStack(Items.STICK, 5);
        named.setHoverName(Component.literal("Mine"));
        p = FillTests.player(h, named, new ItemStack(Items.COBBLESTONE, 5));
        FillTests.table(h, p);
        run(h, p, step("lever", 1));
        same(h, carried(p, Items.STICK, Items.LEVER), "5 stick, 0 lever", "with a named stick");
    }

    /** Only where there is such a tool: it wears each time, and the next one takes over once it breaks. */
    static void hammer(GameTestHelper h) {
        Item hammer = BuiltInRegistries.ITEM.get(HAMMER);
        ItemStack worn = new ItemStack(hammer);
        worn.setDamageValue(15);   // good for 5 more
        ServerPlayer p = FillTests.player(h, worn, new ItemStack(hammer), new ItemStack(Items.DEAD_BUSH, 64));
        CraftingMenu menu = FillTests.table(h, p);
        check(h, !run(h, p, step("example:hammered_fragment", 12)), "full");
        same(h, carried(p, Items.DISC_FRAGMENT_5, Items.DEAD_BUSH, hammer), "36 disc_fragment_5, 40 dead_bush, 1 hammer", "twelve times");
        same(h, p.getInventory().items.stream().filter(s -> s.is(hammer)).findFirst().orElseThrow().getDamageValue(), 7, "wear");
        check(h, isEmpty(menu), "the hammer stays in the grid");
        // the + takes it too, one for a whole stack
        new FillGrid(7, FillTests.recipe("example:hammered_fragment"), 5).apply(p);
        same(h, laid(menu), "1 5 5", "for five times");
        new FillGrid(7, FillTests.recipe("example:hammered_fragment"), false).apply(p);
        same(h, laid(menu), "1 6 6", "one more");
        new FillGrid(7, FillTests.recipe("example:hammered_fragment"), true).apply(p);
        same(h, laid(menu), "1 20 20", "as many as there are");
        check(h, menu.getSlot(0).getItem().is(Items.DISC_FRAGMENT_5), "nothing comes out");
        same(h, new Grid(menu, p).most((CraftingRecipe) h.getLevel().getRecipeManager().byKey(FillTests.recipe("example:hammered_fragment")).orElseThrow()), 20, "what the client counts");
    }

    private static String laid(CraftingMenu menu) {
        return FillGrid.inputs(menu).stream().filter(Slot::hasItem).map(s -> String.valueOf(s.getItem().getCount())).collect(java.util.stream.Collectors.joining(" "));
    }
}
