package com.ak.vexi.test.example;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

import java.util.function.Supplier;

/** A recipe of the example mod: a thing and a mold go in, one thing comes out. */
public record PressRecipe(Ingredient ingredient, int count, Ingredient mold, ItemStack result, int ticks) implements Recipe<SingleRecipeInput> {
    private static final RecipeType<PressRecipe> PRESS = new RecipeType<>() {};
    public static final Supplier<RecipeType<PressRecipe>> TYPE = () -> PRESS;
    public static final RecipeSerializer<PressRecipe> SERIALIZER = new RecipeSerializer<>() {
        private static final MapCodec<PressRecipe> CODEC = RecordCodecBuilder.mapCodec(r -> r.group(Ingredient.CODEC.fieldOf("ingredient").forGetter(PressRecipe::ingredient), Codec.INT.fieldOf("count").forGetter(PressRecipe::count),
                Ingredient.CODEC.fieldOf("mold").forGetter(PressRecipe::mold), ItemStack.CODEC.fieldOf("result").forGetter(PressRecipe::result), Codec.INT.fieldOf("ticks").forGetter(PressRecipe::ticks)).apply(r, PressRecipe::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, PressRecipe> STREAM_CODEC = StreamCodec.composite(Ingredient.CONTENTS_STREAM_CODEC, PressRecipe::ingredient, ByteBufCodecs.VAR_INT, PressRecipe::count,
                Ingredient.CONTENTS_STREAM_CODEC, PressRecipe::mold, ItemStack.STREAM_CODEC, PressRecipe::result, ByteBufCodecs.VAR_INT, PressRecipe::ticks, PressRecipe::new);

        @Override
        public MapCodec<PressRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, PressRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    };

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
        return SERIALIZER;
    }

    @Override
    public RecipeType<PressRecipe> getType() {
        return TYPE.get();
    }
}
