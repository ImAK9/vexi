package com.ak.viewer.api;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Function;

/**
 * One way of making things, a tab in the recipe window: crafting, smelting, one machine.
 *
 * @param title    the machine's name: "Made in ..."
 * @param icon     what stands on its tab
 * @param stations every block or tool that does it, the usual one first; none for what is no making in a machine, like fuel
 * @param recipes  what it makes, any objects
 * @param page     draws one of them. Called away from the game's main thread, and again each time one is looked at, so it may
 *                 only read; one that throws is left out
 * @param key      the recipe's own key, for the + button and for telling recipes apart, or null
 */
public record Kind<R>(Identifier id, Component title, ItemStack icon, List<ItemStack> stations, List<R> recipes, Function<R, Page> page, Function<R, @Nullable ResourceKey<Recipe<?>>> key) {
    public Kind {
        stations = List.copyOf(stations);
        recipes = List.copyOf(recipes);
    }

    /** With its first station on the tab. */
    public Kind(Identifier id, Component title, List<ItemStack> stations, List<R> recipes, Function<R, Page> page, Function<R, @Nullable ResourceKey<Recipe<?>>> key) {
        this(id, title, stations.isEmpty() ? ItemStack.EMPTY : stations.getFirst(), stations, recipes, page, key);
    }
}
