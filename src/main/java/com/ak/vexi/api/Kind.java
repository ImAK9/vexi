package com.ak.vexi.api;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;

/**
 * One tab in the recipe window: crafting, smelting, or your machine. Create one with {@link #of(RecipeMap, RecipeType, Function)} for recipe files or {@link
 * #of(Identifier, Collection, Function)} for anything else, then pass it to {@link AddRecipes#add}.
 *
 * @param title    the name in "Made in ..."
 * @param icon     the tab's icon
 * @param stations the blocks or tools that can do it, most common one first. Empty if there's no machine, like for fuel
 * @param recipes  your recipes, can be any object
 * @param page     creates the page for a recipe. Doesn't run on the main thread and runs again whenever it's opened, so only read data. Recipes that throw
 *                 an error or return null are skipped
 * @param key      the recipe's id, or null. Used by the + button and to tell recipes apart
 */
public record Kind<R>(Identifier id, Component title, ItemStack icon, List<ItemStack> stations, List<R> recipes, Function<R, @Nullable Page> page, Function<R, @Nullable ResourceKey<Recipe<?>>> key) {
    public Kind {
        stations = List.copyOf(stations);
        recipes = List.copyOf(recipes);
    }

    /** Uses the first station as the icon. */
    public Kind(Identifier id, Component title, List<ItemStack> stations, List<R> recipes, Function<R, @Nullable Page> page, Function<R, @Nullable ResourceKey<Recipe<?>>> key) {
        this(id, title, stations.isEmpty() ? ItemStack.EMPTY : stations.getFirst(), stations, recipes, page, key);
    }

    /**
     * Every recipe of this type that the server sent. The tab uses the type's id and every recipe keeps its own id, so the + button and choices in trees
     * just work. The server only sends types that a mod asks for, so call {@code sendRecipes(yourType)} in NeoForge's OnDatapackSyncEvent, or use
     * RecipeSynchronization on Fabric.
     */
    public static <I extends RecipeInput, T extends Recipe<I>> Builder<RecipeHolder<T>> of(RecipeMap recipes, RecipeType<T> type, Function<T, @Nullable Page> page) {
        Identifier id = BuiltInRegistries.RECIPE_TYPE.getKey(type);
        if (id == null) throw new IllegalArgumentException("A recipe type that is not registered: " + type);
        return new Builder<RecipeHolder<T>>(id, recipes.byType(type), h -> page.apply(h.value())).key(RecipeHolder::id);
    }

    /** Anything else you can list: any objects, and a function that creates a page for one. */
    public static <R> Builder<R> of(Identifier id, Collection<R> recipes, Function<R, @Nullable Page> page) {
        return new Builder<>(id, recipes, page);
    }

    /** Builds a tab. Usually you only need to set the stations. Without a title it uses the first station's name. */
    public static final class Builder<R> {
        private final Identifier id;
        private final List<R> recipes;
        private final Function<R, @Nullable Page> page;
        private final List<ItemStack> stations = new ArrayList<>();
        private Function<R, @Nullable ResourceKey<Recipe<?>>> key = r -> null;
        private @Nullable Component title;
        private @Nullable ItemStack icon;

        private Builder(Identifier id, Collection<R> recipes, Function<R, @Nullable Page> page) {
            this.id = id;
            this.recipes = List.copyOf(recipes);
            this.page = page;
        }

        /** The blocks or tools that can do it, most common one first. */
        public Builder<R> stations(ItemLike... blocks) {
            for (ItemLike b : blocks) stations.add(new ItemStack(b));
            return this;
        }

        public Builder<R> title(Component title) {
            this.title = title;
            return this;
        }

        /** The tab's icon, if it shouldn't be the first station. */
        public Builder<R> icon(ItemStack icon) {
            this.icon = icon;
            return this;
        }

        /** Returns a recipe's id, if it has one. */
        public Builder<R> key(Function<R, @Nullable ResourceKey<Recipe<?>>> key) {
            this.key = key;
            return this;
        }

        public Kind<R> build() {
            ItemStack first = stations.isEmpty() ? ItemStack.EMPTY : stations.getFirst();
            return new Kind<>(id, title != null ? title : first.isEmpty() ? Component.literal(id.getPath().replace('_', ' ').replace('/', ' ')) : first.getHoverName(), icon != null ? icon : first, stations, recipes, page, key);
        }
    }
}
