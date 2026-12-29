package com.ak.vexi.jei;

import com.ak.vexi.api.FluidStack;
import mezz.jei.api.fabric.constants.FabricTypes;
import mezz.jei.api.fabric.ingredients.fluids.IJeiFluidIngredient;
import mezz.jei.api.ingredients.IIngredientType;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;

/** JEI has a class of its own for liquids on each loader. There is one class of this name for each, with the same methods. */
final class Liquids {
    static final IIngredientType<IJeiFluidIngredient> TYPE = FabricTypes.FLUID_STACK;
    static final int BUCKET = 1000;
    private static final int DROPLETS = 81;   // Fabric's in a thousandth of a bucket

    private Liquids() {}

    static IJeiFluidIngredient theirs(FluidStack ours) {
        return new Liquid(FluidVariant.of(ours.getFluid()), (long) ours.getAmount() * DROPLETS);
    }

    static FluidStack ours(IJeiFluidIngredient theirs) {
        return FluidStack.ofDroplets(theirs.getFluidVariant().getFluid(), theirs.getAmount());
    }

    private record Liquid(FluidVariant getFluidVariant, long getAmount) implements IJeiFluidIngredient {}
}
