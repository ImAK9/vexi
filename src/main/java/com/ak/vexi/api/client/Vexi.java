package com.ak.vexi.api.client;

import com.ak.vexi.api.Ask;
import com.ak.vexi.api.Known;
import com.ak.vexi.client.ViewerClient;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Call VEXI from your own code. Only use it on the main thread, and if VEXI is optional for your mod check that "vexi" is loaded first. */
public final class Vexi {
    private Vexi() {}

    // ---- recipes ----

    /** Every recipe VEXI has loaded. Empty until you're in a world. */
    public static Known known() {
        return ViewerClient.book();
    }

    /** Loads items and recipes again in the background, for when your plugin has something new to say. The old ones stay until it's done. */
    public static void refresh() {
        ViewerClient.refresh();
    }

    // ---- opening ----

    /** Opens the recipes for something, even if there are none. */
    public static void showRecipes(Ask thing) {
        ViewerClient.open(thing, false);
    }

    /** Opens the uses of something. */
    public static void showUses(Ask thing) {
        ViewerClient.open(thing, true);
    }

    /** Opens the first of these tabs that has recipes, with all of them. Returns false if there are none or VEXI is turned off. */
    public static boolean showKind(ResourceLocation... kinds) {
        return ViewerClient.show(kinds);
    }

    /** Opens something VEXI doesn't know about, see {@link Source.Topic}. */
    public static void showTopic(Source.Topic topic, boolean uses) {
        ViewerClient.open(topic, uses);
    }

    /** Opens the recipe tree for something, and adds it to the player's trees if it isn't there yet. */
    public static void showTree(Ask thing) {
        ViewerClient.tree(thing);
    }

    /** The screen that was open before the recipe window or trees, or null if neither is open. */
    public static @Nullable Screen behind() {
        return ViewerClient.behind();
    }

    // ---- the item list ----

    /** Is the item list showing right now? */
    public static boolean isListed() {
        return ViewerClient.isListed();
    }

    /** Turns the item list on or off, like the key does. */
    public static void showList(boolean on) {
        ViewerClient.list(on);
    }

    /** The items on the current page of the list. */
    public static List<ItemStack> visible() {
        return ViewerClient.visible();
    }

    /** Every item that matches the search. */
    public static List<ItemStack> found() {
        return ViewerClient.filtered();
    }

    /** The text in the search box. */
    public static String search() {
        return ViewerClient.search();
    }

    /** Sets the text in the search box. */
    public static void search(String text) {
        ViewerClient.search(text);
    }

    /** Is the player typing in the search box? */
    public static boolean isTyping() {
        return ViewerClient.isTyping();
    }

    // ---- under the mouse ----

    /** What the mouse is over in the item list or favourites, or null. */
    public static @Nullable Ask underInList() {
        return ViewerClient.under(false);
    }

    /** What the mouse is over in the recipe window, or null. */
    public static @Nullable Ask underInWindow() {
        return ViewerClient.under(true);
    }
}
