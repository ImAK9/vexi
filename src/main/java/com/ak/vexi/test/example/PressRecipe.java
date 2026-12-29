package com.ak.vexi.test.example;

import com.google.gson.JsonObject;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.function.Supplier;

/** A recipe of the example mod: a thing and a mold go in, one thing comes out. */
public record PressRecipe(ResourceLocation id, Ingredient ingredient, int count, Ingredient mold, ItemStack result, int ticks) implements Recipe<Container> {
    private static final RecipeType<PressRecipe> PRESS = new RecipeType<>() {};
    public static final Supplier<RecipeType<PressRecipe>> TYPE = () -> PRESS;
    public static final RecipeSerializer<PressRecipe> SERIALIZER = new RecipeSerializer<>() {
        @Override
        public PressRecipe fromJson(ResourceLocation id, JsonObject json) {
            return new PressRecipe(id, Ingredient.fromJson(json.get("ingredient")), GsonHelper.getAsInt(json, "count"), Ingredient.fromJson(json.get("mold")),
                    ShapedRecipe.itemStackFromJson(json.getAsJsonObject("result")), GsonHelper.getAsInt(json, "ticks"));
        }

        @Override
        public PressRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            return new PressRecipe(id, Ingredient.fromNetwork(buf), buf.readVarInt(), Ingredient.fromNetwork(buf), buf.readItem(), buf.readVarInt());
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, PressRecipe recipe) {
            recipe.ingredient.toNetwork(buf);
            buf.writeVarInt(recipe.count);
            recipe.mold.toNetwork(buf);
            buf.writeItem(recipe.result);
            buf.writeVarInt(recipe.ticks);
        }
    };

    @Override
    public boolean matches(Container input, Level level) {
        return ingredient.test(input.getItem(0));
    }

    @Override
    public ItemStack assemble(Container input, RegistryAccess registries) {
        return result.copy();
    }

    @Override
    public ItemStack getResultItem(RegistryAccess registries) {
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
    public ResourceLocation getId() {
        return id;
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
