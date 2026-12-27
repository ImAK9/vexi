package com.ak.viewer.test;

import com.ak.viewer.net.FillGrid;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.util.UUID;

import static com.ak.viewer.test.BookTests.check;
import static com.ak.viewer.test.BookTests.same;

/** The + button, on the server's side of it. */
final class FillTests {
    private static final BlockPos TABLE = new BlockPos(2, 2, 2);

    private FillTests() {}

    private static ResourceKey<Recipe<?>> recipe(String id) {
        return ResourceKey.create(Registries.RECIPE, Identifier.parse(id));
    }

    private static FakePlayer player(GameTestHelper h, ItemStack... items) {
        FakePlayer p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "fill_test"));
        p.setGameMode(GameType.SURVIVAL);
        p.setPos(h.absoluteVec(TABLE.getCenter()));
        for (ItemStack s : items) p.getInventory().add(s);
        return p;
    }

    private static CraftingMenu table(GameTestHelper h, FakePlayer p) {
        h.setBlock(TABLE, Blocks.CRAFTING_TABLE);
        CraftingMenu menu = new CraftingMenu(7, p.getInventory(), ContainerLevelAccess.create(h.getLevel(), h.absolutePos(TABLE)));
        p.containerMenu = menu;
        return menu;
    }

    static void fills(GameTestHelper h) {
        FakePlayer p = player(h, new ItemStack(Items.COBBLESTONE, 10), new ItemStack(Items.STICK, 5));
        CraftingMenu menu = table(h, p);
        check(h, new FillGrid(7, recipe("stone_pickaxe"), false).apply(p), "refused");
        check(h, menu.getSlot(0).getItem().is(Items.STONE_PICKAXE), "the table makes " + menu.getSlot(0).getItem());
        same(h, p.getInventory().countItem(Items.COBBLESTONE) + " " + p.getInventory().countItem(Items.STICK), "7 3", "what is left");
        // the small grid of the inventory
        p.containerMenu = p.inventoryMenu;
        check(h, new FillGrid(p.inventoryMenu.containerId, recipe("stick"), false).apply(p), "the inventory's grid refuses sticks");
        check(h, !new FillGrid(p.inventoryMenu.containerId, recipe("stone_pickaxe"), false).apply(p), "a pickaxe goes in a 2 by 2 grid");
    }

    static void fillsAll(GameTestHelper h) {
        FakePlayer p = player(h, new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.STICK, 64));
        CraftingMenu menu = table(h, p);
        check(h, new FillGrid(7, recipe("lever"), true).apply(p), "refused");
        same(h, p.getInventory().countItem(Items.COBBLESTONE), 0, "cobblestone left");
        check(h, menu.getSlot(0).getItem().is(Items.LEVER), "no lever");
    }

    static void refuses(GameTestHelper h) {
        FakePlayer p = player(h, new ItemStack(Items.COBBLESTONE, 10), new ItemStack(Items.STICK, 5), new ItemStack(Items.RAW_IRON, 5));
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
        FakePlayer p = player(h, new ItemStack(Items.COBBLESTONE, 2), new ItemStack(Items.OAK_PLANKS, 9));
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
