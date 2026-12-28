package com.ak.vexi.api;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * What is being looked up: an item, a liquid, or both for a bucket, which also stands for what is in it; or {@link Stuff}.
 *
 * @param stack empty if no item is meant
 * @param fluid Fluids.EMPTY if no liquid is meant
 * @param stuff null if none is meant
 */
public record Ask(ItemStack stack, Fluid fluid, @Nullable Stuff stuff) {
    /** What tells the stacks of an item apart, as mods said it with {@link AddItems#variants}. */
    static volatile Map<Item, Function<ItemStack, @Nullable Object>> variants = Map.of();

    public Ask(ItemStack stack, Fluid fluid) {
        this(stack, fluid, null);
    }

    /** An item, and what is in it if it is a bucket, a cell or a can. */
    public static Ask of(ItemStack stack) {
        ItemStack one = stack.copyWithCount(1);
        Fluid held = Fluids.EMPTY;
        try {
            held = FluidUtil.getFluidContained(one).orElse(net.neoforged.neoforge.fluids.FluidStack.EMPTY).getFluid();
        } catch (RuntimeException e) {
            // another mod's container that can not say: only the item, then
        }
        return new Ask(one, held);
    }

    public static Ask of(ItemLike item) {
        return of(new ItemStack(item));
    }

    public static Ask of(FluidStack fluid) {
        return new Ask(ItemStack.EMPTY, fluid.getFluid());
    }

    public static Ask of(Stuff stuff) {
        return new Ask(ItemStack.EMPTY, Fluids.EMPTY, stuff);
    }

    /** What lies in a slot; shown: which of its items, if it holds items. */
    public static Ask of(Slot slot, ItemStack shown) {
        return slot.stuff() != null ? of(slot.stuff()) : slot.fluid().isEmpty() ? of(shown) : of(slot.fluid());
    }

    public boolean isEmpty() {
        return stack.isEmpty() && fluid.isSame(Fluids.EMPTY) && stuff == null;
    }

    /** What makes this stack another thing than others of its item, or null if nothing does or no mod said so. */
    public static @Nullable Object variant(ItemStack stack) {
        var f = variants.get(stack.getItem());
        return f == null ? null : f.apply(stack);
    }

    /** Whether the stacks of this item differ in more than looks: a potion is what is in it, a drill with half its charge is still a drill. */
    public boolean strict() {
        return stack.has(DataComponents.POTION_CONTENTS) || stack.has(DataComponents.STORED_ENCHANTMENTS) || variant(stack) != null;
    }

    /** Whether a recipe's stack is the one asked for. A plain one on either side stands for all of its item. */
    public boolean is(ItemStack other) {
        if (!stack.is(other.getItem())) return false;
        if (ItemStack.isSameItemSameComponents(stack, other)) return true;
        if (variants.containsKey(stack.getItem())) {   // what else is in it does not matter: its charge
            Object a = variant(stack), b = variant(other);
            return a == null || b == null || Objects.equals(a, b);
        }
        return !strict() && stack.getComponentsPatch().isEmpty() || other.getComponentsPatch().isEmpty();
    }

    /** Whether this slot holds it. */
    public boolean in(Slot slot) {
        if (slot.stuff() != null) return stuff != null && stuff.id().equals(slot.stuff().id());
        if (!slot.fluid().isEmpty()) return !fluid.isSame(Fluids.EMPTY) && fluid.isSame(slot.fluid().getFluid());
        if (stack.isEmpty()) return false;
        for (ItemStack s : slot.items()) if (is(s)) return true;
        return false;
    }

    /** Whether both mean the same. */
    public boolean same(Ask other) {
        return fluid == other.fluid && ItemStack.isSameItemSameComponents(stack, other.stack) && (stuff == null ? other.stuff == null : other.stuff != null && stuff.id().equals(other.stuff.id()));
    }
}
