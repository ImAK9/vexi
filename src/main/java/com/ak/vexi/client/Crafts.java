package com.ak.vexi.client;

import com.ak.vexi.loader.ClientLoader;
import com.ak.vexi.net.CraftSteps;
import com.ak.vexi.net.FillGrid;
import com.ak.vexi.tree.Chain;
import com.ak.vexi.tree.Plan;
import com.ak.vexi.tree.Pool;
import com.ak.vexi.tree.Ways;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Recipe;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Crafting all steps of a tree: what the button in Steps does. The server does the crafting. */
final class Crafts {
    /** The menu in which the server is at it, or null. */
    private static @Nullable AbstractContainerMenu at;
    /** When it last ended without room for all of it, or 0. */
    private static long fullAt;

    private Crafts() {}

    static void register() {
        CraftSteps.Crafted.listener = c -> {
            at = null;
            fullAt = c.full() ? Util.getMillis() : 0;
        };
        ClientLoader.left(() -> {
            at = null;
            fullAt = 0;
        });
    }

    /** Once that menu is closed the server has stopped, whether it said so or not. */
    static boolean isBusy() {
        var player = Minecraft.getInstance().player;
        return at != null && player != null && player.containerMenu == at;
    }

    static boolean isFull() {
        return fullAt != 0 && Util.getMillis() - fullAt < 5000;
    }

    /** Whether the server can do it. */
    static boolean isThere() {
        return ClientLoader.hears(CraftSteps.TYPE);
    }

    /** The recipe's name if it is one for a crafting grid of this size, else null. */
    private static @Nullable ResourceKey<Recipe<?>> key(Plan.Make m, int wide, int high) {
        var recipes = ClientBook.recipes();
        if (recipes == null || !(MyTrees.ways().from(m.way) instanceof Ways.Place p)) return null;
        ResourceKey<Recipe<?>> key = p.book().key(p.recipe());
        var holder = key == null ? null : recipes.byKey(key);
        return holder != null && FillGrid.fits(wide, high, holder.value()) ? key : null;
    }

    /** Whether it can be crafted in a grid of this size. */
    static boolean fits(Plan.Make m, int wide, int high) {
        return key(m, wide, high) != null;
    }

    /** What can be crafted now, in the menu that is open. */
    static Chain chain(@Nullable AbstractContainerMenu open, List<Plan.Make> makes, Pool carried) {
        return open instanceof AbstractCraftingMenu grid ? Chain.of(makes, m -> fits(m, grid.getGridWidth(), grid.getGridHeight()), (p, made) -> MyTrees.trees.pick(p, made), carried, CraftSteps.MOST) : Chain.NONE;
    }

    static void start(AbstractCraftingMenu open, Chain chain) {
        List<CraftSteps.Step> steps = new ArrayList<>();
        for (Chain.Link l : chain.links()) {
            var key = key(l.make(), open.getGridWidth(), open.getGridHeight());
            if (key == null) continue;
            List<Holder<Item>> likes = l.make().way.in().stream().map(p -> MyTrees.trees.pick(p, l.make().thing)).filter(t -> !t.isFluid()).map(t -> t.stack.typeHolder()).distinct().limit(16).toList();
            steps.add(new CraftSteps.Step(key, l.runs(), likes));
        }
        if (steps.isEmpty()) return;
        at = open;
        fullAt = 0;
        ClientLoader.send(new CraftSteps(open.containerId, steps));
    }

    static void stop(int menu) {
        ClientLoader.send(new CraftSteps(menu, List.of()));
    }
}
