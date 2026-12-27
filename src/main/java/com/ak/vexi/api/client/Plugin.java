package com.ak.vexi.api.client;

import com.ak.vexi.api.AddItems;
import com.ak.vexi.api.AddRecipes;
import com.ak.vexi.api.Known;

/**
 * What a mod tells VEXI. Mark the class with {@link VexiPlugin} and override what you need. All of it is called on the game's thread. If one of them throws,
 * the log says so, and VEXI and the other plugins go on.
 */
public interface Plugin {
    /** Once, when the game has loaded: what your screens have to do with the viewer. */
    default void screens(AddScreens screens) {}

    /** Each time the item list is read: when a world is joined, and when the tags, the language or the resources change. */
    default void items(AddItems items) {}

    /** Each time the recipes are read, right after {@link #items}. */
    default void recipes(AddRecipes recipes) {}

    /** The new recipes are there and can be asked. */
    default void ready(Known known) {}
}
