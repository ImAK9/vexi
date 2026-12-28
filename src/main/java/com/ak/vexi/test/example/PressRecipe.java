package com.ak.vexi.test.example;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A recipe of the example mod: a thing and a mold go in, one thing comes out. */
public record PressRecipe(Ingredient ingredient, int count, Ingredient mold, ItemStack result, int ticks) implements Recipe<SingleRecipeInput> {
    public static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, "example");
    public static final DeferredHolder<RecipeType<?>, RecipeType<PressRecipe>> TYPE = TYPES.register("press", () -> RecipeType.simple(ResourceLocation.parse("example:press")));

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return ingredient.test(input.item());
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    /** It is for no crafting grid. */
    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public RecipeSerializer<PressRecipe> getSerializer() {
        throw new UnsupportedOperationException("The example is never sent");
    }

    @Override
    public RecipeType<PressRecipe> getType() {
        return TYPE.get();
    }
}
