package com.ak.vexi.api.client;

import com.ak.vexi.api.Area;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Known;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.Ask;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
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
import java.util.function.Supplier;

/**
 * Recipes that are only looked up when a player asks, and that can draw themselves. Use it for another viewer's pages, or if there are too many to list. For
 * normal recipes {@link com.ak.vexi.api.AddRecipes} is better: it's faster and looks like everything else. Register it with {@link AddScreens#source}.
 * Everything here runs on the main thread.
 */
public interface Source {
    /** Changes the item list. Runs every time recipes load. */
    default List<ItemStack> items(List<ItemStack> all) {
        return all;
    }

    /** Finds the recipes that make something, or use it if uses is true. known is what VEXI already has, so you can skip duplicates. */
    List<Found> find(Ask ask, boolean uses, Known known);

    /**
     * One tab. If the id matches an existing tab, the recipes are added to that one.
     *
     * @param icon   the tab's icon, or null to use the first station
     * @param count  how many recipes there are
     * @param recipe creates one of them when it's about to be shown, null if it can't be shown
     * @param hidden VEXI's own recipes to hide
     */
    record Found(Identifier id, Component title, @Nullable Picture icon, List<ItemStack> stations, int count, IntFunction<@Nullable Made> recipe, Set<ResourceKey<Recipe<?>>> hidden) {}

    /**
     * Something to look up that VEXI doesn't know about, like a gas or a fixed set of tabs. Open it with {@link Vexi#showTopic}.
     *
     * @param key     has to be equal for the same thing
     * @param title   null to use the name of the open tab
     * @param picture null to use the icon of the open tab
     * @param kinds   VEXI's own tabs to show with it, with all their recipes
     * @param both    does it have recipes and uses? If not, those two buttons are hidden
     */
    record Topic(Object key, @Nullable Component title, @Nullable Picture picture, List<Identifier> kinds, boolean both, Lookup find) {
        public interface Lookup {
            List<Found> find(boolean uses);
        }
    }

    /** A 16x16 icon. */
    interface Picture {
        void draw(GuiGraphicsExtractor g, int x, int y);
    }

    /**
     * One recipe. page is a normal page. If live is set it draws itself, and the page only gives the size. plus is its + button, or null. holds gives the
     * slots of a live recipe so recipe trees can use it, their positions don't matter. recipe is the recipe itself, for whoever knows its machines.
     */
    record Made(Page page, @Nullable Live live, @Nullable Plus plus, @Nullable Supplier<@Nullable Page> holds, @Nullable Object recipe) {
        public Made(Page page, @Nullable Live live, @Nullable Plus plus, @Nullable Supplier<@Nullable Page> holds) {
            this(page, live, plus, holds, null);
        }

        public static Made of(Page page) {
            return new Made(page, null, null, null);
        }

        public static Made of(Live live, int width, int height) {
            return new Made(new Page(width, height, List.of(), -1, 0, 0, null, List.of()), live, null, null);
        }

        public Made with(Plus plus) {
            return new Made(page, live, plus, holds, recipe);
        }

        public Made holding(Supplier<@Nullable Page> holds) {
            return new Made(page, live, plus, holds, recipe);
        }

        public Made showing(Object recipe) {
            return new Made(page, live, plus, holds, recipe);
        }

        /** What goes in and out, or null if it's not known. */
        public @Nullable Page contents() {
            return holds != null ? holds.get() : live == null ? page : null;
        }
    }

    /** What the + does on this screen, or null for no +. Checked every second. */
    interface Plus {
        Filler.@Nullable Offer offer(AbstractContainerScreen<?> screen);
    }

    /** The + for VEXI's own recipes in this menu. Only used if no {@link Filler} wants it. */
    default Filler.@Nullable Offer offer(AbstractContainerScreen<?> screen, Kind<?> kind, @Nullable ResourceKey<Recipe<?>> key, Page page) {
        return null;
    }

    /** The recipe or uses key was pressed over something that isn't a slot, like a tank. Return true if you opened its recipes. */
    default boolean look(Screen screen, double mx, double my, boolean uses) {
        return false;
    }

    /** A click on something that opens recipes, like a machine's arrow. Return true if you opened them. */
    default boolean click(AbstractContainerScreen<?> screen, double mx, double my) {
        return false;
    }

    /** The tooltip for that area, or an empty list. */
    default List<Component> hint(AbstractContainerScreen<?> screen, double mx, double my) {
        return List.of();
    }

    /** Tells you if VEXI's item list is on. Runs every tick while a screen is open, so another viewer can hide its own list. */
    default void shown(boolean on) {}

    // ---- beside other mods' screens ----

    /** The window of a screen without slots, if the item list should show next to it. Checked every tick. */
    default @Nullable Area window(Screen screen) {
        return null;
    }

    /** Areas next to the window the item list should stay out of. Checked every tick. */
    default List<Area> taken(Screen screen) {
        return List.of();
    }

    /** The player started dragging something from the item list. Return where it can be dropped, or null. */
    default @Nullable Drops drops(Screen screen, Ask thing) {
        return null;
    }

    /** Shift + click on something in the item list. Return true if you used it. */
    default boolean send(Screen screen, Ask thing) {
        return false;
    }

    /** done runs once when the player lets go, no matter where. */
    record Drops(List<Drop> places, Runnable done) {}

    /** A place where something can be dropped. */
    interface Drop {
        Area area();

        /** Should this place light up while dragging? */
        default boolean marked() {
            return true;
        }

        /** It was dropped here. */
        void take();

        static Drop of(Area area, Runnable take) {
            return new Drop() {
                @Override
                public Area area() {
                    return area;
                }

                @Override
                public void take() {
                    take.run();
                }
            };
        }
    }

    /** A recipe that draws itself and handles the mouse. All positions are for the whole window. */
    interface Live {
        void place(int x, int y);

        void draw(GuiGraphicsExtractor g, int mx, int my);

        /** Where its slots and images are. Long text is shrunk so it doesn't run into them. */
        default List<Area> solid() {
            return List.of();
        }

        /** Draws its tooltip. Only runs while the mouse is over it. */
        void tip(GuiGraphicsExtractor g, int mx, int my);

        /** What's under the mouse, or null. */
        @Nullable Ask under(double mx, double my);

        /** A click or key on something that isn't an item or fluid. Return true if you opened its recipes. */
        default boolean look(double mx, double my, boolean uses) {
            return false;
        }

        void tick();

        /** A mouse button or key was pressed or released. Return true if you used it. */
        boolean press(double mx, double my, InputConstants.Key key, InputWithModifiers with, boolean down);

        boolean drag(double mx, double my, InputConstants.Key button, double dx, double dy);

        boolean scroll(double mx, double my, double dx, double dy);
    }
}
