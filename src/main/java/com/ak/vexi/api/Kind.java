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
 * One way of making things, a tab in the recipe window: crafting, smelting, one machine. Make one with {@link #of(RecipeMap, RecipeType, Function)} for
 * recipe files or {@link #of(Identifier, Collection, Function)} for anything else, and give it to {@link AddRecipes#add}.
 *
 * @param title    the machine's name: "Made in ..."
 * @param icon     what stands on its tab
 * @param stations every block or tool that does it, the usual one first; none for what is no making in a machine, like fuel
 * @param recipes  what it makes, any objects
 * @param page     draws one of them. Called away from the game's main thread, and again each time one is looked at, so it may
 *                 only read; one that throws or gives null is left out
 * @param key      the recipe's own key, for the + button and for telling recipes apart, or null
 */
public record Kind<R>(Identifier id, Component title, ItemStack icon, List<ItemStack> stations, List<R> recipes, Function<R, @Nullable Page> page, Function<R, @Nullable ResourceKey<Recipe<?>>> key) {
    public Kind {
        stations = List.copyOf(stations);
        recipes = List.copyOf(recipes);
    }

    /** With its first station on the tab. */
    public Kind(Identifier id, Component title, List<ItemStack> stations, List<R> recipes, Function<R, @Nullable Page> page, Function<R, @Nullable ResourceKey<Recipe<?>>> key) {
        this(id, title, stations.isEmpty() ? ItemStack.EMPTY : stations.getFirst(), stations, recipes, page, key);
    }

    /**
     * Every recipe of one type that the server sent. The kind has the type's id and each recipe its own key, so the + and choices in trees work by themselves.
     * The server only sends types some mod asks for: call {@code sendRecipes(yourType)} in NeoForge's OnDatapackSyncEvent.
     */
    public static <I extends RecipeInput, T extends Recipe<I>> Builder<RecipeHolder<T>> of(RecipeMap recipes, RecipeType<T> type, Function<T, @Nullable Page> page) {
        Identifier id = BuiltInRegistries.RECIPE_TYPE.getKey(type);
        if (id == null) throw new IllegalArgumentException("A recipe type that is not registered: " + type);
        return new Builder<RecipeHolder<T>>(id, recipes.byType(type), h -> page.apply(h.value())).key(RecipeHolder::id);
    }

    /** Anything else that can be listed: any objects, and how a page is made of one. */
    public static <R> Builder<R> of(Identifier id, Collection<R> recipes, Function<R, @Nullable Page> page) {
        return new Builder<>(id, recipes, page);
    }

    /** What makes a kind step by step. Only the stations matter for most; without a title the first station's name is taken. */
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

        /** The blocks or tools that do it, the usual one first. */
        public Builder<R> stations(ItemLike... blocks) {
            for (ItemLike b : blocks) stations.add(new ItemStack(b));
            return this;
        }

        public Builder<R> title(Component title) {
            this.title = title;
            return this;
        }

        /** What stands on the tab, if not the first station. */
        public Builder<R> icon(ItemStack icon) {
            this.icon = icon;
            return this;
        }

        /** Each recipe's name on the server, if it has one. */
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
