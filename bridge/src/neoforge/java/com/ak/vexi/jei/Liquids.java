package com.ak.vexi.jei;

import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.neoforge.NeoForgeTypes;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidInstance;

/** JEI has a class of its own for liquids on each loader. There is one class of this name for each, with the same methods. */
final class Liquids {
    static final IIngredientType<FluidStack> TYPE = NeoForgeTypes.FLUID_STACK;
    static final int BUCKET = FluidInstance.BUCKET_VOLUME;

    private Liquids() {}

    static FluidStack theirs(FluidStack ours) {
        return ours;
    }

    static FluidStack ours(FluidStack theirs) {
        return theirs;
    }
}
