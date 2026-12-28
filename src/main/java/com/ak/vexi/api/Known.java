package com.ak.vexi.api;

import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.Recipe;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Every recipe VEXI has loaded. It never changes and works from any thread. You get a new one whenever something reloads, so don't store it. Recipes from a
 * {@code Source} aren't in here.
 */
public interface Known {
    /**
     * One recipe.
     *
     * @param recipe the object that was passed to {@link Kind}
     * @param key    the recipe's id, or null if it's not from a recipe file
     */
    record Entry(Kind<?> kind, Object recipe, @Nullable ResourceKey<Recipe<?>> key, Page page) {}

    /** Every tab that has recipes, in order. */
    List<Kind<?>> kinds();

    /** Does VEXI show this recipe? */
    boolean has(ResourceKey<Recipe<?>> key);

    /** How many recipes there are. */
    int size();

    /** Recipes that make this. The pages are created on every call, so don't do it every frame. */
    List<Entry> making(Ask thing);

    /** Recipes that use this. For a machine, also what it makes. */
    List<Entry> using(Ask thing);

    /** Every recipe in a tab, or an empty list if there's no such tab. */
    List<Entry> all(Identifier kind);
}
