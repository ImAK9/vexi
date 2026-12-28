package com.ak.vexi.api;

import com.ak.vexi.loader.Loader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * So much of a liquid, in thousandths of a bucket. It never changes. Fabric counts 81 where this counts 1, see {@link #ofDroplets}.
 * <p>
 * Only on Fabric: on NeoForge its own class of this name is used.
 */
public final class FluidStack {
    public static final FluidStack EMPTY = new FluidStack(Fluids.EMPTY, 0);
    private static final int DROPLETS = 81;

    private final Fluid fluid;
    private final int amount;

    /** amount: 1000 is a bucket. */
    public FluidStack(Fluid fluid, int amount) {
        this.fluid = amount > 0 ? fluid : Fluids.EMPTY;
        this.amount = this.fluid == Fluids.EMPTY ? 0 : amount;
    }

    /** From an amount as Fabric counts it, 81000 a bucket. Less than a thousandth of a bucket counts as one. */
    public static FluidStack ofDroplets(Fluid fluid, long droplets) {
        return droplets <= 0 ? EMPTY : new FluidStack(fluid, (int) Math.clamp(droplets / DROPLETS, 1, Integer.MAX_VALUE));
    }

    public boolean isEmpty() {
        return amount == 0;
    }

    public Fluid getFluid() {
        return fluid;
    }

    public int getAmount() {
        return amount;
    }

    public FluidStack copyWithAmount(int amount) {
        return new FluidStack(fluid, amount);
    }

    public Component getHoverName() {
        return Loader.name(fluid);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof FluidStack o && o.fluid == fluid && o.amount == amount;
    }

    @Override
    public int hashCode() {
        return 31 * fluid.hashCode() + amount;
    }

    @Override
    public String toString() {
        return amount + " " + BuiltInRegistries.FLUID.getKey(fluid);
    }
}
