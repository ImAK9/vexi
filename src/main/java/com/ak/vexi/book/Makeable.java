package com.ak.vexi.book;

import com.ak.vexi.api.Ask;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.net.FillGrid;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeMap;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;

/** Which things of the list can be made of what is there. */
public final class Makeable {
    private Makeable() {}

    /** What a crafting table makes of it, even if none is near; in an open furnace what it smelts. */
    public static BitSet of(Book book, RecipeMap recipes, Set<Item> there, StackedItemContents have, @Nullable AbstractContainerMenu open) {
        return of(book, there, r -> {
            var key = book.key(r);
            var holder = key == null ? null : recipes.byKey(key);
            if (holder == null) return false;
            var recipe = holder.value();
            boolean fits = open instanceof AbstractFurnaceMenu ? FillGrid.fits(open, recipe) : FillGrid.fits(3, 3, recipe) || open instanceof AbstractCraftingMenu && FillGrid.fits(open, recipe);
            return fits && have.canCraft(recipe, null);
        });
    }

    /** Whether all items the page takes are there. Liquids are not asked for, as a machine gets those by pipe. */
    public static boolean covers(Page page, List<ItemStack> there) {
        List<Slot> in = new ArrayList<>();
        for (Slot s : page.slots()) if ((s.role() == Slot.Role.IN || s.role() == Slot.Role.KEPT) && !s.items().isEmpty() && !s.instead()) in.add(s);
        in.sort(Comparator.comparingInt(s -> s.items().size()));   // what only one thing does for comes first
        int[] left = new int[there.size()];
        for (int i = 0; i < left.length; i++) left[i] = there.get(i).getCount();
        for (Slot s : in) {
            boolean found = false;
            for (int k = 0; k < s.items().size() && !found; k++) {
                ItemStack wanted = s.items().get(k);
                Ask ask = Ask.of(wanted);
                int n = 0;
                for (int i = 0; i < left.length && n < wanted.getCount(); i++) if (ask.is(there.get(i))) n += left[i];
                if (n < wanted.getCount()) continue;
                found = true;
                n = wanted.getCount();
                for (int i = 0; i < left.length && n > 0; i++) if (ask.is(there.get(i))) {
                    int taken = Math.min(n, left[i]);
                    left[i] -= taken;
                    n -= taken;
                }
            }
            if (!found) return false;
        }
        return true;
    }

    /**
     * The numbers of these things on the shelf. Only recipes that take something of what is there are asked, each once.
     *
     * @param there all items there are
     * @param can   whether the recipe of this number can be made now
     */
    public static BitSet of(Book book, Set<Item> there, IntPredicate can) {
        BitSet asked = new BitSet(), made = new BitSet();
        for (Item item : there) for (int r : book.usedIn(item)) {
            if (asked.get(r)) continue;
            asked.set(r);
            if (!can.test(r)) continue;
            Page page = book.page(r);
            if (page == null) continue;
            for (Slot s : page.slots()) if (s.role() == Slot.Role.OUT && !s.items().isEmpty()) {
                int at = book.shelf.at(s.items().getFirst());
                if (at >= 0) made.set(at);
            }
        }
        return made;
    }
}
