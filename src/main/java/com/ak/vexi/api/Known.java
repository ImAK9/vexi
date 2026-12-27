package com.ak.vexi.api;

import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.Recipe;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Every recipe the viewer holds, to be asked. It never changes: when the server's recipes, the language or a plugin's answers change there is a new one, so
 * do not keep it. Any thread may ask. What a {@code Source} looks up is not in it.
 */
public interface Known {
    /**
     * One recipe.
     *
     * @param recipe as its kind knows it: what was given to {@link Kind}
     * @param key    its name on the server, or null if it is no recipe of the server
     */
    record Entry(Kind<?> kind, Object recipe, @Nullable ResourceKey<Recipe<?>> key, Page page) {}

    /** Every kind with recipes, in the tabs' order. */
    List<Kind<?>> kinds();

    /** Whether a page here shows this recipe. */
    boolean has(ResourceKey<Recipe<?>> key);

    /** How many recipes there are. */
    int size();

    /** What makes it. Each page is made anew, so ask once, not on every frame. */
    List<Entry> making(Ask thing);

    /** What it goes into, and what is made in it if it is a machine. */
    List<Entry> using(Ask thing);

    /** All of one kind; none if there is no such kind. */
    List<Entry> all(Identifier kind);
}
