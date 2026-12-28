package com.ak.vexi.api;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * One slot of a recipe. It holds items, a fluid or {@link Stuff}, only one of them. Create one with {@link #item}, {@link #items}, {@link #fluid} or {@link
 * #stuff}. {@link Page#flow} and the others place it for you.
 *
 * @param items   the items that fit, shown one after another. The first one's count is how many the recipe needs
 * @param fluid   the fluid and how much
 * @param stuff   something that isn't an item or fluid, or null
 * @param amount  how much of the stuff
 * @param big     true for the big 26 pixel slot
 * @param mark    short text in the corner, like "25%"
 * @param note    a line in the tooltip. On a KEPT slot it replaces "Not used up"
 * @param instead can be used instead of the slot before it, so recipe trees only count the first
 * @param bare    no frame, for pages that draw their own
 */
public record Slot(int x, int y, Role role, List<ItemStack> items, FluidStack fluid, @Nullable Stuff stuff, long amount, boolean big, @Nullable Component mark, @Nullable Component note, boolean instead, boolean bare) {
    /** What the recipe does with it. */
    public enum Role {
        /** Used up. */
        IN,
        /** Needed but not used up, like a mold or a tool. */
        KEPT,
        /** The result. */
        OUT,
        /** Just for show, looking this up won't find the recipe. */
        SHOWN
    }

    public boolean isEmpty() {
        return items.isEmpty() && fluid.isEmpty() && stuff == null;
    }

    /** Size with the frame. */
    public int size() {
        return big ? 26 : 18;
    }

    /** How much the recipe needs or makes: the first item's count, mB of a fluid or the amount of stuff. */
    public long count() {
        return stuff != null ? amount : !fluid.isEmpty() ? fluid.getAmount() : items.isEmpty() ? 0 : items.getFirst().getCount();
    }

    /** Copy at this position. */
    public Slot at(int x, int y) {
        return at(x, y, big);
    }

    /** Copy at this position, big or not. */
    public Slot at(int x, int y, boolean big) {
        return new Slot(x, y, role, items, fluid, stuff, amount, big, mark, note, instead, bare);
    }

    /** Adds short text in the corner and a tooltip line. Either can be null. */
    public Slot marked(@Nullable Component mark, @Nullable Component note) {
        return new Slot(x, y, role, items, fluid, stuff, amount, big, mark, note, instead, bare);
    }

    /** Adds a tooltip line. */
    public Slot noted(Component note) {
        return marked(mark, note);
    }

    /** Only happens some of the time. 0.25 shows "25%" in the corner. Trees and the planner use the average. */
    public Slot chance(double chance) {
        String s = String.format(java.util.Locale.ROOT, chance < 0.01 ? "%.2f" : chance < 0.1 ? "%.1f" : "%.0f", chance * 100);
        return marked(Component.literal((s.contains(".") ? s.replaceAll("\\.?0+$", "") : s) + "%"), note);
    }

    /** Use this or the slot before it, not both. */
    public Slot orThis() {
        return new Slot(x, y, role, items, fluid, stuff, amount, big, mark, note, true, bare);
    }

    /** No frame, if your background already has one. */
    public Slot bared() {
        return new Slot(x, y, role, items, fluid, stuff, amount, big, mark, note, instead, true);
    }

    /** Any of these items. An empty list makes an empty slot. */
    public static Slot items(Role role, List<ItemStack> items) {
        return new Slot(0, 0, role, items, FluidStack.EMPTY, null, 0, false, null, null, false, false);
    }

    public static Slot item(Role role, ItemStack stack) {
        return items(role, stack.isEmpty() ? List.of() : List.of(stack));
    }

    public static Slot item(Role role, ItemLike item, int count) {
        return item(role, new ItemStack(item, count));
    }

    /** Any item that fits the ingredient, with this count. */
    public static Slot ingredient(Role role, net.minecraft.world.item.crafting.Ingredient of, int count) {
        return items(role, java.util.Arrays.stream(of.getItems()).map(i -> i.copyWithCount(count)).toList());
    }

    public static Slot fluid(Role role, FluidStack fluid) {
        return new Slot(0, 0, role, List.of(), fluid, null, 0, false, null, null, false, false);
    }

    /** Something that isn't an item or fluid. */
    public static Slot stuff(Role role, Stuff stuff, long amount) {
        return new Slot(0, 0, role, List.of(), FluidStack.EMPTY, stuff, amount, false, null, null, false, false);
    }
}
