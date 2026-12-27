package com.ak.vexi.tree;

import com.ak.vexi.api.Slot;
import com.ak.vexi.book.Ask;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/** An item or a liquid without an amount, to be told apart in a map. An item without anything of its own stands for all of that item, as in {@link Ask}. */
public final class Thing {
    /** Empty for a liquid. Never changed. */
    public final ItemStack stack;
    public final Fluid fluid;
    private final int hash;

    private Thing(ItemStack stack, Fluid fluid) {
        this.stack = stack;
        this.fluid = fluid;
        hash = stack.isEmpty() ? System.identityHashCode(fluid) : ItemStack.hashItemAndComponents(stack);
    }

    /** Wear does not matter: a worn pickaxe is made like a new one. */
    public static Thing of(ItemStack stack) {
        ItemStack one = stack.copyWithCount(1);
        if (one.isDamaged()) one.setDamageValue(0);
        return new Thing(one, Fluids.EMPTY);
    }

    public static Thing of(Fluid fluid) {
        return new Thing(ItemStack.EMPTY, fluid);
    }

    /** What is looked up: a bucket stays a bucket. */
    public static Thing of(Ask ask) {
        return ask.stack().isEmpty() ? of(ask.fluid()) : of(ask.stack());
    }

    public boolean isFluid() {
        return stack.isEmpty();
    }

    /** For looking up: only the item, not what is in a bucket. */
    public Ask ask() {
        return new Ask(stack, fluid);
    }

    /** Its item or liquid. */
    Object base() {
        return isFluid() ? fluid : stack.getItem();
    }

    /** Whether the other does for it. */
    boolean takes(Thing other) {
        return equals(other) || !isFluid() && !other.isFluid() && stack.is(other.stack.getItem()) && stack.getComponentsPatch().isEmpty() && !ask().strict() && !other.ask().strict();
    }

    /** Whether a recipe that makes the other makes it. */
    boolean madeAs(Thing other) {
        return isFluid() || other.isFluid() ? equals(other) : ask().is(other.stack);
    }

    /** Whether it comes out of this slot. */
    public boolean isMadeBy(Slot slot) {
        return madeAs(slot.fluid().isEmpty() ? of(slot.items().getFirst()) : of(slot.fluid().getFluid()));
    }

    public Identifier id() {
        return isFluid() ? BuiltInRegistries.FLUID.getKey(fluid) : BuiltInRegistries.ITEM.getKey(stack.getItem());
    }

    public Component name() {
        return isFluid() ? fluid.getFluidType().getDescription() : stack.getHoverName();
    }

    /** As a slot with nothing said about how much. */
    public Slot slot() {
        return isFluid() ? Slot.fluid(Slot.Role.SHOWN, new FluidStack(fluid, 1)).marked(Component.empty(), null) : Slot.item(Slot.Role.SHOWN, stack);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Thing t && fluid == t.fluid && hash == t.hash && ItemStack.isSameItemSameComponents(stack, t.stack);
    }

    @Override
    public int hashCode() {
        return hash;
    }

    @Override
    public String toString() {
        return id().toString();
    }
}
