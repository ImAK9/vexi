package com.ak.vexi.api.client;

import com.ak.vexi.api.AddItems;
import com.ak.vexi.api.AddRecipes;
import com.ak.vexi.api.Known;

/**
 * Your plugin. Add {@link VexiPlugin} to the class and override the methods you need. They all run on the main thread. If one throws an error it's logged,
 * and VEXI and the other plugins keep going.
 */
public interface Plugin {
    /** Runs once after the game has loaded. Set up your screens here. */
    default void screens(AddScreens screens) {}

    /** Runs every time the item list is built: when you join a world, and when tags, the language or resource packs change. */
    default void items(AddItems items) {}

    /** Runs right after {@link #items}. Add your recipes here. */
    default void recipes(AddRecipes recipes) {}

    /** Runs when everything is loaded and you can look up recipes. */
    default void ready(Known known) {}
}
