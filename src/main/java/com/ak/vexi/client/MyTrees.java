package com.ak.vexi.client;

import com.ak.vexi.api.client.Source;
import com.ak.vexi.Viewer;
import com.ak.vexi.tree.Plan;
import com.ak.vexi.tree.Pool;
import com.ak.vexi.tree.Share;
import com.ak.vexi.tree.Trees;
import com.ak.vexi.tree.Ways;
import com.ak.vexi.loader.Loader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;

/** The player's trees, in config/vexi_trees.json, and what they are worked out with. */
final class MyTrees {
    private static final Path FILE = Loader.config().resolve(Viewer.ID + "_trees.json");

    private static final Pool NOTHING = new Pool();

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

    static String share(List<Trees.Tree> which) {
        return registries == null ? "" : Share.write(trees, which, ways(), registries);
    }

    static Share.@Nullable Sent shared(String text) {
        return registries == null ? null : Share.read(text, registries);
    }

    static void bookChanged() {
        ways = null;
        Pinned.stale();
    }

    static Ways ways() {
        if (ways == null) ways = new Ways(ClientBook.book(), (thing, to) -> Lookups.give(ViewerClient.find(thing.ask(), false), thing, ClientBook.book(), to)).building(ClientBook.builds()).working(ClientBook.works(), ClientBook.planned()).upgrading(ClientBook.upgrades()).keeping(ClientBook.keeps());
        return ways;
    }

    static Plan plan(List<Trees.Tree> on, Pool owned) {
        return new Plan(on.stream().map(Trees.Tree::goal).toList(), trees.choices(on, ways()), owned, stored());
    }

    /** What lies in chests, if it counts: the same object until something changes. */
    static Pool stored() {
        return trees.chests ? Chests.pool() : NOTHING;
    }

    /** What the player carries, and what lies in the machine or grid that is open behind; also in the chest, if chests do not count by themselves. */
    static Pool owned(@Nullable Screen behind) {
        Pool all = new Pool();
        var player = Minecraft.getInstance().player;
        if (player == null) return all;
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) all.add(inventory.getItem(i));
        if (!(behind instanceof AbstractContainerScreen<?> c) || behind instanceof CreativeModeInventoryScreen) return all;
        all.add(c.getMenu().getCarried());
        if (trees.chests && Chests.holds(c.getMenu())) return all;
        for (Slot s : c.getMenu().slots)   // no filter slots, and no result that is not made yet
            if (s.container != inventory && !s.isFake() && !(s.container instanceof ResultContainer) && s.hasItem() && s.mayPickup(player)) all.add(s.getItem());
        return all;
    }
}
