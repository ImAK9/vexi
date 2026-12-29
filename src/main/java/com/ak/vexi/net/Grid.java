package com.ak.vexi.net;

import net.minecraft.core.Holder;
import net.minecraft.recipebook.PlaceRecipeHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** What to lay in the open crafting grid for a recipe, of what the player carries and what lies there. Unlike the game's recipe book it takes a worn hammer, one for a whole stack. */
public final class Grid {
    /** cells: one of what lies in each slot, or empty. */
    record Laid(ItemStack[] cells, int times) {}

    private final AbstractCraftingMenu menu;
    private final Player player;
    final List<Slot> slots;

    public Grid(AbstractCraftingMenu menu, Player player) {
        this.menu = menu;
        this.player = player;
        slots = menu.getInputGridSlots();
    }

    /** Whether something in it stays in the grid whatever is used for it: a hammer, a mold. */
    public static boolean hasTool(CraftingRecipe recipe) {
        return recipe.placementInfo().ingredients().stream().anyMatch(i -> i.items().allMatch(item -> stays(new ItemStack(item))));
    }

    /** How often it can be made with what one stack in each slot holds. */
    public int most(CraftingRecipe recipe) {
        Laid laid = lay(recipe, List.of(), 64, false);
        return laid == null ? 0 : laid.times;
    }

    /** As often as there is enough for, up to most; null if not even once. alone: one at a time if something leaves something else behind, as an empty bucket takes the full one's place. */
    @Nullable Laid lay(CraftingRecipe recipe, List<Holder<Item>> likes, int most, boolean alone) {
        List<Ingredient> want = recipe.placementInfo().ingredients();
        ItemStack[] with = choose(want, likes, most);
        int times = with == null ? 0 : most;
        for (int not = most; not - times > 1; ) {
            int half = (times + not) / 2;
            ItemStack[] found = choose(want, likes, half);
            if (found == null) not = half;
            else {
                times = half;
                with = found;
            }
        }
        if (with == null || Arrays.stream(with).allMatch(Grid::stays)) return null;
        if (alone && times > 1 && Arrays.stream(with).anyMatch(s -> !stays(s) && s.getCraftingRemainder() != null)) {
            times = 1;
            with = choose(want, likes, 1);
            if (with == null) return null;
        }
        ItemStack[] cells = new ItemStack[slots.size()], used = with;
        Arrays.fill(cells, ItemStack.EMPTY);
        PlaceRecipeHelper.placeRecipe(menu.getGridWidth(), menu.getGridHeight(), recipe, recipe.placementInfo().slotsToIngredientIndex(), (i, cell, x, y) -> {
            if (i >= 0) cells[cell] = used[i];
        });
        return new Laid(cells, times);
    }

    /** One of what to lay down for each part to make it so many times, or null if it is not all there. */
    private ItemStack @Nullable [] choose(List<Ingredient> want, List<Holder<Item>> likes, int times) {
        List<FillSlots.Pile> piles = FillSlots.piles(menu, player, slots.stream().map(s -> s.index).toList());
        ItemStack[] with = new ItemStack[want.size()];
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < with.length; i++) order.add(i);
        order.sort(Comparator.comparingLong(i -> want.get(i).items().count()));   // what only one thing does for comes first
        for (int i : order) {
            FillSlots.Pile best = null;
            for (FillSlots.Pile p : piles) {
                if (!want.get(i).test(p.stack)) continue;
                boolean stays = stays(p.stack);
                // a tool may be worn; what is used up must be plain, as the recipe book has it, so nobody loses their best sword
                if (p.count < (stays ? 1 : times) || !stays && (times > p.stack.getMaxStackSize() || !Inventory.isUsableForCrafting(p.stack))) continue;
                if (best == null || better(p, best, likes)) best = p;
            }
            if (best == null) return null;
            best.count -= stays(best.stack) ? 1 : times;
            with[i] = best.stack;
        }
        return with;
    }

    private static boolean better(FillSlots.Pile a, FillSlots.Pile b, List<Holder<Item>> likes) {
        boolean first = likes.stream().anyMatch(a.stack::is), second = likes.stream().anyMatch(b.stack::is);
        if (first != second) return first;
        int wear = Integer.compare(a.stack.getDamageValue(), b.stack.getDamageValue());   // the most worn tool is finished first
        return wear != 0 ? wear > 0 : a.count > b.count;
    }

    List<FillSlots.Put> puts(ItemStack[] cells, int times) {
        List<FillSlots.Put> puts = new ArrayList<>();
        for (int i = 0; i < cells.length; i++) puts.add(new FillSlots.Put(slots.get(i).index, cells[i], cells[i].isEmpty() ? 0 : stays(cells[i]) ? 1 : times));
        return puts;
    }

    /** Whether it stays in the grid, at most more worn. */
    static boolean stays(ItemStack stack) {
        ItemStack one = stack.copyWithCount(1);
        if (one.isDamaged()) one.setDamageValue(0);   // one that is about to break leaves nothing
        var left = one.getCraftingRemainder();
        return left != null && left.create().is(stack.getItem());
    }

    /** Whether the inventory has room for what lies in the grid now and for so many results, once this is laid out. */
    boolean fits(List<FillSlots.Put> puts, ItemStack result, int times) {
        List<ItemStack> carried = new ArrayList<>(), loose = new ArrayList<>();
        for (ItemStack s : player.getInventory().getNonEquipmentItems()) carried.add(s.copy());
        for (Slot s : slots) loose.add(s.getItem().copy());
        for (FillSlots.Put p : puts) {
            int need = p.count();
            for (List<ItemStack> from : List.of(loose, carried))
                for (ItemStack s : from) if (need > 0 && ItemStack.isSameItemSameComponents(s, p.what())) {
                    int n = Math.min(need, s.getCount());
                    s.shrink(n);
                    need -= n;
                }
        }
        for (ItemStack s : loose) if (!insert(carried, s, s.getCount())) return false;
        return insert(carried, result, result.getCount() * times);
    }

    private static boolean insert(List<ItemStack> to, ItemStack what, int count) {
        for (int i = 0; i < to.size() && count > 0; i++) {
            ItemStack s = to.get(i);
            if (s.isEmpty() || !ItemStack.isSameItemSameComponents(s, what)) continue;
            int n = Math.min(count, s.getMaxStackSize() - s.getCount());
            if (n <= 0) continue;
            s.grow(n);
            count -= n;
        }
        for (int i = 0; i < to.size() && count > 0; i++) if (to.get(i).isEmpty()) {
            int n = Math.min(count, what.getMaxStackSize());
            to.set(i, what.copyWithCount(n));
            count -= n;
        }
        return count <= 0;
    }
}
