package com.ak.vexi.client;

import com.ak.vexi.api.Page;
import com.ak.vexi.api.client.Filler;
import com.ak.vexi.book.Book;
import com.ak.vexi.book.Makeable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What the player can make now of what they carry: in the machine that is open if a mod said which recipes it makes, else on a crafting
 * table. The + of other mods' JEI pages is not asked, as that may take long and this is worked out each time the inventory changes.
 */
final class MakeNow {
    private MakeNow() {}

    /** The kinds the open machine makes: those its arrow shows, and those its slots are known for. */
    private static Set<ResourceLocation> machine(@Nullable Screen open, AbstractContainerMenu menu) {
        Set<ResourceLocation> kinds = new HashSet<>();
        if (menu instanceof RecipeBookMenu) return kinds;
        if (open instanceof RecipeScreen r) open = r.parent();
        if (open != null) kinds.addAll(ViewerClient.makes(open));
        for (Filler f : ViewerClient.FILLERS) if (f instanceof SlotFiller s && s.menu().isInstance(menu)) kinds.add(s.of());
        return kinds;
    }

    /** What is carried, and what lies in the open grid or machine. */
    private static List<ItemStack> there(Inventory carried, AbstractContainerMenu menu, boolean machine) {
        List<ItemStack> all = new ArrayList<>();
        for (int i = 0; i < carried.getContainerSize(); i++) if (!carried.getItem(i).isEmpty()) all.add(carried.getItem(i));
        if (machine || menu instanceof RecipeBookMenu)
            for (Slot s : menu.slots) if (s.container != carried && !s.isFake() && !(s.container instanceof ResultContainer) && s.hasItem()) all.add(s.getItem());
        return all;
    }

    /** A number that changes when the answer may. */
    static int state(@Nullable Screen open) {
        var player = Minecraft.getInstance().player;
        if (player == null) return 0;
        AbstractContainerMenu menu = player.containerMenu;
        Set<ResourceLocation> kinds = machine(open, menu);
        int h = 31 * System.identityHashCode(menu) + kinds.hashCode();
        for (ItemStack s : there(player.getInventory(), menu, !kinds.isEmpty())) h = 31 * (31 * h + System.identityHashCode(s.getItem())) + s.getCount();
        return h;
    }

    /** By their numbers on the shelf. */
    static BitSet of(@Nullable Screen open) {
        var player = Minecraft.getInstance().player;
        var recipes = ClientBook.recipes();
        if (player == null || recipes == null) return new BitSet();
        Book book = ClientBook.book();
        AbstractContainerMenu menu = player.containerMenu;
        Set<ResourceLocation> kinds = machine(open, menu);
        List<ItemStack> there = there(player.getInventory(), menu, !kinds.isEmpty());
        Set<Item> items = new HashSet<>();
        for (ItemStack s : there) items.add(s.getItem());
        if (!kinds.isEmpty()) return Makeable.of(book, items, r -> {
            if (!kinds.contains(book.kind(r).id())) return false;
            Page page = book.page(r);
            return page != null && Makeable.covers(page, there) && !ViewerClient.refused(menu, book.kind(r), book.key(r), page);   // too weak a machine, for one
        });
        StackedContents have = new StackedContents();
        player.getInventory().fillStackedContents(have);
        if (menu instanceof RecipeBookMenu grid) grid.fillCraftSlotsStackedContents(have);
        return Makeable.of(book, recipes, items, have, menu);
    }
}
