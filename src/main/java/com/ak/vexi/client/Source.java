package com.ak.vexi.client;

import com.ak.vexi.api.Page;
import com.ak.vexi.book.Ask;
import com.ak.vexi.book.Book;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.function.IntFunction;

/**
 * Recipes the viewer does not hold itself: they are looked up when someone asks, and may draw themselves. For another viewer's
 * pages; a mod with its own recipes is better off with {@link com.ak.vexi.api.AddKindsEvent}, whose pages are looked up faster and
 * look like all others. Added with {@link ViewerClient#addSource}. Everything here is called on the game's thread.
 */
public interface Source {
    /** The item list as it should be shown: some taken out, others added. Called each time the viewer reads its recipes. */
    default List<ItemStack> items(List<ItemStack> all) {
        return all;
    }

    /** What makes the thing, or what it goes into. book: what the viewer holds itself, so nothing is shown twice. */
    List<Found> find(Ask ask, boolean uses, Book book);

    /**
     * A tab. One with the id of a kind the viewer has joins that kind's tab.
     *
     * @param icon   on the tab, or null for the first station
     * @param count  how many recipes
     * @param recipe makes one of them; called when it comes on screen. null if it can not be shown
     * @param hidden the viewer's own recipes that should not be shown
     */
    record Found(Identifier id, Component title, @Nullable Picture icon, List<ItemStack> stations, int count, IntFunction<@Nullable Made> recipe, Set<ResourceKey<Recipe<?>>> hidden) {}

    /** 16 by 16 pixels. */
    interface Picture {
        void draw(GuiGraphicsExtractor g, int x, int y);
    }

    /** One recipe: a page like any other, or one that draws itself, then the page only says how large it is. */
    record Made(Page page, @Nullable Live live) {
        public static Made of(Page page) {
            return new Made(page, null);
        }

        public static Made of(Live live, int width, int height) {
            return new Made(new Page(width, height, List.of(), -1, 0, 0, null, List.of()), live);
        }
    }

    /** A recipe on screen that draws itself and listens to the mouse. All places are the whole window's pixels. */
    interface Live {
        void place(int x, int y);

        void draw(GuiGraphicsExtractor g, int mx, int my);

        /** Its tooltip; only called while the mouse is on it. */
        void tip(GuiGraphicsExtractor g, int mx, int my);

        /** The thing under the mouse that can be looked up, or null. */
        @Nullable Ask under(double mx, double my);

        void tick();

        /** A mouse button or key goes down, or comes up again: whether that did something. */
        boolean press(double mx, double my, InputConstants.Key key, InputWithModifiers with, boolean down);

        boolean drag(double mx, double my, InputConstants.Key button, double dx, double dy);

        boolean scroll(double mx, double my, double dx, double dy);
    }
}
