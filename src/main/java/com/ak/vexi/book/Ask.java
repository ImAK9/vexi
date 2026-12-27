package com.ak.vexi.book;

import com.ak.vexi.api.Slot;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;

/** What is being looked up: an item, a liquid, or both for a bucket, which also stands for what is in it. */
public record Ask(ItemStack stack, Fluid fluid) {
    public static Ask of(ItemStack stack) {
        ItemStack one = stack.copyWithCount(1);
        Fluid held = Fluids.EMPTY;
        try {
            held = FluidUtil.getFirstStackContained(one).getFluid();
        } catch (RuntimeException e) {
            // another mod's container that can not say: only the item, then
        }
        return new Ask(one, held);
    }

    public static Ask of(FluidStack fluid) {
        return new Ask(ItemStack.EMPTY, fluid.getFluid());
    }

    public static Ask of(Slot slot, ItemStack shown) {
        return slot.fluid().isEmpty() ? of(shown) : of(slot.fluid());
    }

    public boolean isEmpty() {
        return stack.isEmpty() && fluid.isSame(Fluids.EMPTY);
    }

    /** Whether the stacks of this item differ in more than looks: a potion is what is in it, a drill with half its charge is still a drill. */
    public boolean strict() {
        return stack.has(DataComponents.POTION_CONTENTS) || stack.has(DataComponents.STORED_ENCHANTMENTS);
    }

    /** Whether a recipe's stack is the one asked for. A plain one on either side stands for all of its item. */
    public boolean is(ItemStack other) {
        if (!stack.is(other.getItem())) return false;
        return ItemStack.isSameItemSameComponents(stack, other) || !strict() && stack.getComponentsPatch().isEmpty() || other.getComponentsPatch().isEmpty();
    }

    /** Whether this slot holds it. */
    public boolean in(Slot slot) {
        if (!slot.fluid().isEmpty()) return !fluid.isSame(Fluids.EMPTY) && fluid.isSame(slot.fluid().getFluid());
        if (stack.isEmpty()) return false;
        for (ItemStack s : slot.items()) if (is(s)) return true;
        return false;
    }

    public boolean same(Ask other) {
        return fluid == other.fluid && ItemStack.isSameItemSameComponents(stack, other.stack);
    }
}
