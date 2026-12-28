package com.ak.vexi.test;

import com.ak.vexi.loader.Loader;
import com.ak.vexi.net.FillGrid;
import com.ak.vexi.net.TakeItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.UUID;
import java.util.stream.Collectors;

import static com.ak.vexi.test.BookTests.check;
import static com.ak.vexi.test.BookTests.same;

/** The + button, on the server's side of it. */
final class FillTests {
    private static final BlockPos TABLE = new BlockPos(2, 2, 2);

    private FillTests() {}

    private static ResourceKey<Recipe<?>> recipe(String id) {
        return ResourceKey.create(Registries.RECIPE, Identifier.parse(id));
    }

    static ServerPlayer player(GameTestHelper h, ItemStack... items) {
        ServerPlayer p = Loader.nobody(h.getLevel(), new GameProfile(UUID.randomUUID(), "fill_test"));
        p.setGameMode(GameType.SURVIVAL);
        p.setPos(h.absoluteVec(net.minecraft.world.phys.Vec3.atCenterOf(TABLE)));
        for (ItemStack s : items) p.getInventory().add(s);
        return p;
    }

    private static CraftingMenu table(GameTestHelper h, ServerPlayer p) {
        h.setBlock(TABLE, Blocks.CRAFTING_TABLE);
        CraftingMenu menu = new CraftingMenu(7, p.getInventory(), ContainerLevelAccess.create(h.getLevel(), h.absolutePos(TABLE)));
        p.containerMenu = menu;
        return menu;
    }

    static void fills(GameTestHelper h) {
        ServerPlayer p = player(h, new ItemStack(Items.COBBLESTONE, 10), new ItemStack(Items.STICK, 5));
        CraftingMenu menu = table(h, p);
        check(h, new FillGrid(7, recipe("stone_pickaxe"), false).apply(p), "refused");
        check(h, menu.getSlot(0).getItem().is(Items.STONE_PICKAXE), "the table makes " + menu.getSlot(0).getItem());
        same(h, p.getInventory().countItem(Items.COBBLESTONE) + " " + p.getInventory().countItem(Items.STICK), "7 3", "what is left");
        // the small grid of the inventory
        p.containerMenu = p.inventoryMenu;
        check(h, new FillGrid(p.inventoryMenu.containerId, recipe("stick"), false).apply(p), "the inventory's grid refuses sticks");
        check(h, !new FillGrid(p.inventoryMenu.containerId, recipe("stone_pickaxe"), false).apply(p), "a pickaxe goes in a 2 by 2 grid");
    }

    /** FastWorkbench's result slot takes nothing from the game and waits for the grid to change: the result has to be found for it again. */
    static void fillsOther(GameTestHelper h) {
        ServerPlayer p = player(h, new ItemStack(Items.COBBLESTONE, 3), new ItemStack(Items.STICK, 2));
        h.setBlock(TABLE, Blocks.CRAFTING_TABLE);
        ItemStack[] told = {ItemStack.EMPTY};
        CraftingMenu menu = new CraftingMenu(7, p.getInventory(), ContainerLevelAccess.create(h.getLevel(), h.absolutePos(TABLE))) {
            @Override
            public void slotsChanged(net.minecraft.world.Container c) {
                super.slotsChanged(c);
                told[0] = getSlot(0).getItem().copy();
            }
        };
        net.minecraft.world.inventory.Slot old = menu.getSlot(0);
        net.minecraft.world.inventory.Slot own = new net.minecraft.world.inventory.Slot(old.container, 0, old.x, old.y, old.getSection());
        own.index = 0;
        menu.slots.set(0, own);
        p.containerMenu = menu;
        check(h, new FillGrid(7, recipe("stone_pickaxe"), false).apply(p), "refused");
        check(h, told[0].is(Items.STONE_PICKAXE), "the last change of the grid brought " + told[0]);
    }

    static void fillsAll(GameTestHelper h) {
        ServerPlayer p = player(h, new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.STICK, 64));
        CraftingMenu menu = table(h, p);
        check(h, new FillGrid(7, recipe("lever"), true).apply(p), "refused");
        same(h, p.getInventory().countItem(Items.COBBLESTONE), 0, "cobblestone left");
        check(h, menu.getSlot(0).getItem().is(Items.LEVER), "no lever");
    }

    /** A stack from the list onto the mouse: only in creative mode or for who may cheat, and never in place of something else. */
    static void creative(GameTestHelper h) {
        ServerPlayer p = player(h);
        PermissionSet none = PermissionSet.NO_PERMISSIONS;
        TakeItem stone = new TakeItem(new ItemStack(Items.STONE, 64));
        check(h, !stone.apply(p, none) && p.containerMenu.getCarried().isEmpty(), "given in survival");
        p.setGameMode(GameType.ADVENTURE);
        check(h, !stone.apply(p, none), "given in adventure");
        p.setGameMode(GameType.SPECTATOR);
        check(h, !stone.apply(p, none), "given to a spectator");
        p.setGameMode(GameType.CREATIVE);
        check(h, !new TakeItem(new ItemStack(Items.STONE, 65)).apply(p, none) && !new TakeItem(new ItemStack(Items.DIAMOND_SWORD, 2)).apply(p, none) && !new TakeItem(ItemStack.EMPTY).apply(p, none), "more than a stack");
        check(h, new TakeItem(new ItemStack(Items.STONE)).apply(p, none) && p.containerMenu.getCarried().getCount() == 1, "not given");
        check(h, stone.apply(p, none) && p.containerMenu.getCarried().getCount() == 64, "no more of the same");
        check(h, !new TakeItem(new ItemStack(Items.DIRT)).apply(p, none) && p.containerMenu.getCarried().is(Items.STONE), "what was held is lost");
        p.containerMenu.setCarried(ItemStack.EMPTY);
        // cheating in survival: with what /give asks for, no less
        p.setGameMode(GameType.SURVIVAL);
        check(h, !stone.apply(p, LevelBasedPermissionSet.MODERATOR) && !stone.apply(p, p.permissions()), "given to who may not cheat");
        check(h, stone.apply(p, LevelBasedPermissionSet.GAMEMASTER) && p.containerMenu.getCarried().getCount() == 64, "not given to who may cheat");
        check(h, !new TakeItem(new ItemStack(Items.DIRT)).apply(p, LevelBasedPermissionSet.GAMEMASTER) && p.containerMenu.getCarried().is(Items.STONE), "what was held is lost by cheating");
        p.containerMenu.setCarried(ItemStack.EMPTY);
        p.setGameMode(GameType.SPECTATOR);
        check(h, !stone.apply(p, LevelBasedPermissionSet.GAMEMASTER), "given to a spectator who may cheat");
        p.setGameMode(GameType.SURVIVAL);
    }

    /** What a step of a tree needs: so many, or as many as there are. */
    static void fillsSome(GameTestHelper h) {
        ServerPlayer p = player(h, new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.STICK, 20));
        CraftingMenu menu = table(h, p);
        check(h, new FillGrid(7, recipe("lever"), 12).apply(p), "refused");
        same(h, laid(menu), "12 12", "for twelve levers");
        new FillGrid(7, recipe("lever"), 12).apply(p);
        same(h, laid(menu), "13 13", "a second click adds one, as the game does");
        new FillGrid(7, recipe("lever"), 50).apply(p);
        same(h, laid(menu), "20 20", "as many as the sticks are for");
        new FillGrid(7, recipe("stone_pickaxe"), 3).apply(p);
        same(h, laid(menu), "3 3 3 3 3", "another recipe takes its place");
        same(h, count(p, menu, Items.COBBLESTONE) + " " + count(p, menu, Items.STICK), "64 20", "nothing is lost");
        // what does not lie in stacks
        p = player(h, new ItemStack(Items.IRON_INGOT, 9), new ItemStack(Items.FLINT, 9), new ItemStack(Items.MINECART), new ItemStack(Items.MINECART), new ItemStack(Items.CHEST, 9));
        menu = table(h, p);
        new FillGrid(7, recipe("chest_minecart"), 2).apply(p);
        same(h, laid(menu), "1 1", "minecarts");
        same(h, most(h, p, "chest_minecart") + " " + most(h, p, "flint_and_steel") + " " + most(h, p, "lever"), "1 9 0", "how often at once");
        p.containerMenu = new FurnaceMenu(9, p.getInventory());
        p.getInventory().add(new ItemStack(Items.RAW_IRON, 30));
        new FillGrid(9, recipe("iron_ingot_from_smelting_raw_iron"), 24).apply(p);
        same(h, p.containerMenu.getSlot(0).getItem().getCount(), 24, "raw iron in the furnace");
    }

    private static int most(GameTestHelper h, ServerPlayer p, String id) {
        StackedItemContents have = new StackedItemContents();
        p.getInventory().fillStackedContents(have);
        p.containerMenu.slots.stream().filter(s -> s.container != p.getInventory() && s.index > 0).forEach(s -> have.accountStack(s.getItem()));
        return FillGrid.most(h.getLevel().recipeAccess().byKey(recipe(id)).orElseThrow().value(), have);
    }

    private static String laid(CraftingMenu menu) {
        return menu.getInputGridSlots().stream().filter(Slot::hasItem).map(s -> String.valueOf(s.getItem().getCount())).collect(Collectors.joining(" "));
    }

    private static int count(ServerPlayer p, CraftingMenu menu, Item item) {
        return p.getInventory().countItem(item) + menu.getInputGridSlots().stream().map(Slot::getItem).filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    static void refuses(GameTestHelper h) {
        ServerPlayer p = player(h, new ItemStack(Items.COBBLESTONE, 10), new ItemStack(Items.STICK, 5), new ItemStack(Items.RAW_IRON, 5));
        table(h, p);
        check(h, !new FillGrid(8, recipe("stone_pickaxe"), false).apply(p), "another menu's number is taken");
        check(h, !new FillGrid(7, recipe("other:none"), false).apply(p), "no such recipe");
        check(h, !new FillGrid(7, recipe("iron_ingot_from_smelting_raw_iron"), false).apply(p), "smelting goes in a crafting table");
        check(h, !new FillGrid(7, recipe("firework_rocket"), false).apply(p), "a recipe with no fixed parts is laid out");
        p.containerMenu = new FurnaceMenu(9, p.getInventory());
        check(h, !new FillGrid(9, recipe("stone_pickaxe"), false).apply(p), "crafting goes in a furnace");
        check(h, !new FillGrid(9, recipe("iron_ingot_from_blasting_raw_iron"), false).apply(p), "blasting goes in a furnace");
        check(h, new FillGrid(9, recipe("iron_ingot_from_smelting_raw_iron"), false).apply(p), "a furnace refuses smelting");
        table(h, p);
        p.setGameMode(GameType.SPECTATOR);
        check(h, !new FillGrid(7, recipe("stone_pickaxe"), false).apply(p), "a spectator fills a grid");
        p.setGameMode(GameType.SURVIVAL);
        p.setPos(p.getX() + 100, p.getY(), p.getZ());
        check(h, !new FillGrid(7, recipe("stone_pickaxe"), false).apply(p), "a table far away is filled");
    }

    static void losesNothing(GameTestHelper h) {
        ServerPlayer p = player(h, new ItemStack(Items.COBBLESTONE, 2), new ItemStack(Items.OAK_PLANKS, 9));
        CraftingMenu menu = table(h, p);
        menu.getSlot(1).set(new ItemStack(Items.DIAMOND, 3));   // something in the grid already
        new FillGrid(7, recipe("stone_pickaxe"), true).apply(p);   // too little for it
        new FillGrid(7, recipe("stick"), true).apply(p);
        int planks = p.getInventory().countItem(Items.OAK_PLANKS), stone = p.getInventory().countItem(Items.COBBLESTONE), diamonds = p.getInventory().countItem(Items.DIAMOND);
        for (int i = 1; i < 10; i++) {
            ItemStack s = menu.getSlot(i).getItem();
            if (s.is(Items.OAK_PLANKS)) planks += s.getCount();
            if (s.is(Items.COBBLESTONE)) stone += s.getCount();
            if (s.is(Items.DIAMOND)) diamonds += s.getCount();
        }
        same(h, planks + " " + stone + " " + diamonds, "9 2 3", "planks, cobblestone and diamonds");
    }
}
