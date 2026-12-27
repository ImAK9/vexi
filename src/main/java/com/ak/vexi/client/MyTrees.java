package com.ak.vexi.client;

import com.ak.vexi.Viewer;
import com.ak.vexi.tree.Plan;
import com.ak.vexi.tree.Pool;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.tree.Trees;
import com.ak.vexi.tree.Ways;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;

/** The player's trees, in config/vexi_trees.json, and what they are worked out with. */
final class MyTrees {
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve(Viewer.ID + "_trees.json");

    static Trees trees = new Trees();
    /** The tree that shows; null for the materials of all. */
    static Trees.@Nullable Tree shown;
    private static @Nullable Ways ways;
    private static HolderLookup.@Nullable Provider registries;

    private MyTrees() {}

    static void open(HolderLookup.Provider registries) {
        MyTrees.registries = registries;
        ways = null;
        shown = null;
        Trees[] read = {new Trees()};
        Saved.read(FILE, j -> read[0] = Trees.read(j, registries));
        trees = read[0];
        List<Trees.Tree> all = trees.all();
        if (!all.isEmpty()) shown = all.getFirst();
    }

    static void save() {
        if (registries != null) Saved.write(FILE, trees.write(registries));
    }

    static void bookChanged() {
        ways = null;
        Pinned.stale();
    }

    static Ways ways() {
        if (ways == null) ways = new Ways(ClientBook.book(), (thing, to) -> Source.give(ViewerClient.find(thing.ask(), false), thing, ClientBook.book(), to)).building(ClientBook.builds()).working(ClientBook.works(), ClientBook.planned());
        return ways;
    }

    static Plan plan(List<Trees.Tree> on, Pool owned) {
        return new Plan(on.stream().map(Trees.Tree::goal).toList(), trees.choices(on, ways()), owned);
    }

    /** What the player carries, and what lies in the chest that is open behind. */
    static Pool owned(@Nullable Screen behind) {
        Pool all = new Pool();
        var player = Minecraft.getInstance().player;
        if (player == null) return all;
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) add(all, inventory.getItem(i));
        if (!(behind instanceof AbstractContainerScreen<?> c) || behind instanceof CreativeModeInventoryScreen) return all;
        add(all, c.getMenu().getCarried());
        for (Slot s : c.getMenu().slots)   // no filter slots, and no result that is not made yet
            if (s.container != inventory && !s.isFake() && !(s.container instanceof ResultContainer) && s.hasItem() && s.mayPickup(player)) add(all, s.getItem());
        return all;
    }

    private static void add(Pool to, ItemStack stack) {
        if (stack.isEmpty()) return;
        to.add(Thing.of(stack), stack.getCount());
        try {
            FluidStack held = FluidUtil.getFirstStackContained(stack.copyWithCount(1));
            if (!held.isEmpty()) to.add(Thing.of(held.getFluid()), (long) held.getAmount() * stack.getCount());
        } catch (RuntimeException e) {
            // another mod's container that can not say
        }
    }
}
