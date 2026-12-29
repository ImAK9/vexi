package com.ak.vexi.jei;

import mezz.jei.api.forge.ForgeTypes;
import mezz.jei.api.ingredients.IIngredientType;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;

/** JEI has a class of its own for liquids on each loader. There is one class of this name for each, with the same methods. */
final class Liquids {
    static final IIngredientType<FluidStack> TYPE = ForgeTypes.FLUID_STACK;
    static final int BUCKET = FluidType.BUCKET_VOLUME;

    private Liquids() {}

    static FluidStack theirs(FluidStack ours) {
        return ours;
    }

    static FluidStack ours(FluidStack theirs) {
        return theirs;
    }
}
