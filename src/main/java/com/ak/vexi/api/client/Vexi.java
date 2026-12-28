package com.ak.vexi.api.client;

import com.ak.vexi.api.Ask;
import com.ak.vexi.api.Known;
import com.ak.vexi.client.ViewerClient;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** What a mod may ask of the viewer, and have it do, at any time on the game's thread. From a mod that runs without VEXI too, ask if "vexi" is loaded first. */
public final class Vexi {
    private Vexi() {}

    // ---- recipes ----

    /** All the viewer holds now; empty until a world's recipes are read. */
    public static Known known() {
        return ViewerClient.book();
    }

    /** Reads the items and recipes again beside the game, as a plugin would say something else now. The old ones stay until it is done. */
    public static void refresh() {
        ViewerClient.refresh();
    }

    // ---- opening ----

    /** Opens what makes a thing, whether or not anything does. */
    public static void showRecipes(Ask thing) {
        ViewerClient.open(thing, false);
    }

    /** Opens what a thing goes into. */
    public static void showUses(Ask thing) {
        ViewerClient.open(thing, true);
    }

    /** Opens all recipes of the first of these kinds there is, as a click on a machine's arrow does. False if there are none, or the viewer is switched off. */
    public static boolean showKind(ResourceLocation... kinds) {
        return ViewerClient.show(kinds);
    }

    /** Opens something the viewer does not know itself: see {@link Source.Topic}. */
    public static void showTopic(Source.Topic topic, boolean uses) {
        ViewerClient.open(topic, uses);
    }

    /** Opens the recipe tree of a thing; adds it to the player's trees if it is not among them. */
    public static void showTree(Ask thing) {
        ViewerClient.tree(thing);
    }

    /** The screen the recipe window or the trees were opened from, or null if neither is open. */
    public static @Nullable Screen behind() {
        return ViewerClient.behind();
    }

    // ---- the item list ----

    /** Whether the item list stands beside the screen that is open now. */
    public static boolean isListed() {
        return ViewerClient.isListed();
    }

    /** Switches the item list on or off, as its key does. */
    public static void showList(boolean on) {
        ViewerClient.list(on);
    }

    /** The items on the page of the list that shows. */
    public static List<ItemStack> visible() {
        return ViewerClient.visible();
    }

    /** All items that fit what is typed. */
    public static List<ItemStack> found() {
        return ViewerClient.filtered();
    }

    /** What is typed in the search box. */
    public static String search() {
        return ViewerClient.search();
    }

    /** Types this into the search box. */
    public static void search(String text) {
        ViewerClient.search(text);
    }

    /** Whether the search box has the cursor, so that keys are letters. */
    public static boolean isTyping() {
        return ViewerClient.isTyping();
    }

    // ---- under the mouse ----

    /** What the mouse is on in the item list or the favourites, or null. */
    public static @Nullable Ask underInList() {
        return ViewerClient.under(false);
    }

    /** What the mouse is on in the recipe window, or null. */
    public static @Nullable Ask underInWindow() {
        return ViewerClient.under(true);
    }
}
