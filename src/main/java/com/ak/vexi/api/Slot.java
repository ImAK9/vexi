package com.ak.vexi.api;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * One slot of a recipe. items: what may lie in it, shown one after another; or fluid, a liquid and how much (then items is empty).
 * big: the 26 pixel slot of a single result. mark: a very short text in the slot's corner ("25%"), the upper
 * one if a count or an amount has the lower. note: a line in its tooltip; a KEPT slot's note stands in place of "Not used up".
 * instead: does in place of the slot before it, not with it, so the recipe tree counts only the first of them.
 */
public record Slot(int x, int y, Role role, List<ItemStack> items, FluidStack fluid, boolean big, @Nullable Component mark, @Nullable Component note, boolean instead) {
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
        return items.isEmpty() && fluid.isEmpty();
    }

    /** Its size with the frame. */
    public int size() {
        return big ? 26 : 18;
    }

    Slot at(int x, int y, boolean big) {
        return new Slot(x, y, role, items, fluid, big, mark, note, instead);
    }

    public Slot marked(@Nullable Component mark, @Nullable Component note) {
        return new Slot(x, y, role, items, fluid, big, mark, note, instead);
    }

    /** This or the one before it, not both. */
    public Slot orThis() {
        return new Slot(x, y, role, items, fluid, big, mark, note, true);
    }

    public static Slot items(Role role, List<ItemStack> items) {
        return new Slot(0, 0, role, items, FluidStack.EMPTY, false, null, null, false);
    }

    public static Slot item(Role role, ItemStack stack) {
        return items(role, stack.isEmpty() ? List.of() : List.of(stack));
    }

    public static Slot fluid(Role role, FluidStack fluid) {
        return new Slot(0, 0, role, List.of(), fluid, false, null, null, false);
    }
}
