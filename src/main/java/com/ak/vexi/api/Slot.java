package com.ak.vexi.api;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * One slot of a recipe. It holds items, or a liquid, or {@link Stuff}, never two of them. Make one with {@link #item}, {@link #items}, {@link #fluid} or
 * {@link #stuff}; {@link Page#flow} and the others place it.
 *
 * @param items   what may lie in it, shown one after another. The first one's count is what the recipe takes
 * @param fluid   a liquid and how much of it
 * @param stuff   something else, or null
 * @param amount  how much of the stuff
 * @param big     the 26 pixel slot of a single result
 * @param mark    a very short text in the slot's corner ("25%"), the upper one if a count or an amount has the lower
 * @param note    a line in its tooltip; a KEPT slot's note stands in place of "Not used up"
 * @param instead does in place of the slot before it, not with it, so the recipe tree counts only the first of them
 * @param bare    without a frame, for a page that draws its own
 */
public record Slot(int x, int y, Role role, List<ItemStack> items, FluidStack fluid, @Nullable Stuff stuff, long amount, boolean big, @Nullable Component mark, @Nullable Component note, boolean instead, boolean bare) {
    /** What the recipe does with it. */
    public enum Role {
        /** Used up. */
        IN,
        /** Needed but not used up: a mold, a catalyst, a tool. */
        KEPT,
        /** Made. */
        OUT,
        /** Only shown: looking up a recipe never finds this one by it. */
        SHOWN
    }

    public boolean isEmpty() {
        return items.isEmpty() && fluid.isEmpty() && stuff == null;
    }

    /** Its size with the frame. */
    public int size() {
        return big ? 26 : 18;
    }

    /** How many or how much the recipe takes or makes: the first item's count, mB of a liquid, or the amount of stuff. */
    public long count() {
        return stuff != null ? amount : !fluid.isEmpty() ? fluid.getAmount() : items.isEmpty() ? 0 : items.getFirst().getCount();
    }

    /** The same at this place on its page. */
    public Slot at(int x, int y) {
        return at(x, y, big);
    }

    /** The same at this place, large or not. */
    public Slot at(int x, int y, boolean big) {
        return new Slot(x, y, role, items, fluid, stuff, amount, big, mark, note, instead, bare);
    }

    /** With a very short text in its corner and a line in its tooltip; either may be null. */
    public Slot marked(@Nullable Component mark, @Nullable Component note) {
        return new Slot(x, y, role, items, fluid, stuff, amount, big, mark, note, instead, bare);
    }

    /** With a line in its tooltip. */
    public Slot noted(Component note) {
        return marked(mark, note);
    }

    /** It only comes now and then: 0.25 writes "25%" in the corner. Trees and the planner count the average. */
    public Slot chance(double chance) {
        String s = String.format(java.util.Locale.ROOT, chance < 0.01 ? "%.2f" : chance < 0.1 ? "%.1f" : "%.0f", chance * 100);
        return marked(Component.literal((s.contains(".") ? s.replaceAll("\\.?0+$", "") : s) + "%"), note);
    }

    /** This or the one before it, not both. */
    public Slot orThis() {
        return new Slot(x, y, role, items, fluid, stuff, amount, big, mark, note, true, bare);
    }

    /** Without a frame, for a page with a picture that has one. */
    public Slot bared() {
        return new Slot(x, y, role, items, fluid, stuff, amount, big, mark, note, instead, true);
    }

    /** Any of these items; an empty list is an empty slot. */
    public static Slot items(Role role, List<ItemStack> items) {
        return new Slot(0, 0, role, items, FluidStack.EMPTY, null, 0, false, null, null, false, false);
    }

    public static Slot item(Role role, ItemStack stack) {
        return items(role, stack.isEmpty() ? List.of() : List.of(stack));
    }

    public static Slot item(Role role, ItemLike item, int count) {
        return item(role, new ItemStack(item, count));
    }

    /** Any item of an ingredient, so many of it. */
    public static Slot ingredient(Role role, net.minecraft.world.item.crafting.Ingredient of, int count) {
        return items(role, java.util.Arrays.stream(of.getItems()).map(i -> i.copyWithCount(count)).toList());
    }

    public static Slot fluid(Role role, FluidStack fluid) {
        return new Slot(0, 0, role, List.of(), fluid, null, 0, false, null, null, false, false);
    }

    /** Something that is neither item nor liquid. */
    public static Slot stuff(Role role, Stuff stuff, long amount) {
        return new Slot(0, 0, role, List.of(), FluidStack.EMPTY, stuff, amount, false, null, null, false, false);
    }
}
