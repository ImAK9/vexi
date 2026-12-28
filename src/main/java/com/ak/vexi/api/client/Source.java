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
 * Recipes the viewer does not hold itself: they are looked up when someone asks, and may draw themselves. For another viewer's
 * pages, or for so many recipes that they can not be listed; a mod with its own recipes is better off with {@link com.ak.vexi.api.AddRecipes}, whose pages are
 * looked up faster and look like all others. Added with {@link AddScreens#source}. Everything here is called on the game's thread.
 */
public interface Source {
    /** The item list as it should be shown: some taken out, others added. Called each time the viewer reads its recipes. */
    default List<ItemStack> items(List<ItemStack> all) {
        return all;
    }

    /** What makes the thing, or what it goes into. known: what the viewer holds itself, so nothing is shown twice. */
    List<Found> find(Ask ask, boolean uses, Known known);

    /**
     * A tab. One with the id of a kind the viewer has joins that kind's tab.
     *
     * @param icon   on the tab, or null for the first station
     * @param count  how many recipes
     * @param recipe makes one of them; called when it comes on screen. null if it can not be shown
     * @param hidden the viewer's own recipes that should not be shown
     */
    record Found(Identifier id, Component title, @Nullable Picture icon, List<ItemStack> stations, int count, IntFunction<@Nullable Made> recipe, Set<ResourceKey<Recipe<?>>> hidden) {}

    /**
     * Something to look up that the viewer itself does not know: a gas, or a choice of tabs. Opened with {@link Vexi#showTopic}.
     *
     * @param key   the same for the same thing
     * @param title null for the name of the tab that is open, as its picture then
     * @param kinds the viewer's own kinds that are shown whole with it
     * @param both  whether it has recipes and uses; else the two words at the foot are left out
     */
    record Topic(Object key, @Nullable Component title, @Nullable Picture picture, List<Identifier> kinds, boolean both, Lookup find) {
        public interface Lookup {
            List<Found> find(boolean uses);
        }
    }

    /** 16 by 16 pixels. */
    interface Picture {
        void draw(GuiGraphicsExtractor g, int x, int y);
    }

    /** One recipe: a page like any other, or one that draws itself, then the page only says how large it is. plus: its +, or null for none. holds: the slots of one that draws itself, for the recipe tree; their places do not matter. */
    record Made(Page page, @Nullable Live live, @Nullable Plus plus, @Nullable Supplier<@Nullable Page> holds) {
        public static Made of(Page page) {
            return new Made(page, null, null, null);
        }

        public static Made of(Live live, int width, int height) {
            return new Made(new Page(width, height, List.of(), -1, 0, 0, null, List.of()), live, null, null);
        }

        public Made with(Plus plus) {
            return new Made(page, live, plus, holds);
        }

        public Made holding(Supplier<@Nullable Page> holds) {
            return new Made(page, live, plus, holds);
        }

        /** What it takes and makes, or null if only its mod knows. */
        public @Nullable Page contents() {
            return holds != null ? holds.get() : live == null ? page : null;
        }
    }

    /** What the + does in the menu of this screen, or null for no +. Asked again every second. */
    interface Plus {
        Filler.@Nullable Offer offer(AbstractContainerScreen<?> screen);
    }

    /** What the + of one of the viewer's own recipes does in this menu, if no {@link Filler} knows it. */
    default Filler.@Nullable Offer offer(AbstractContainerScreen<?> screen, Kind<?> kind, @Nullable ResourceKey<Recipe<?>> key, Page page) {
        return null;
    }

    /** R or U on something in this screen that is no slot, as the liquid in a tank: whether its recipes are open now. */
    default boolean look(Screen screen, double mx, double my, boolean uses) {
        return false;
    }

    /** A click on something in this screen that shows recipes, as a machine's arrow: whether they are open now. */
    default boolean click(AbstractContainerScreen<?> screen, double mx, double my) {
        return false;
    }

    /** What such a place says while the mouse is on it, or nothing. */
    default List<Component> hint(AbstractContainerScreen<?> screen, double mx, double my) {
        return List.of();
    }

    /** Whether the viewer's item list is switched on. Called every tick while a screen is open, so that another viewer's list can make room. */
    default void shown(boolean on) {}

    // ---- beside other mods' screens ----

    /** Where the window of a screen without slots is, if the item list should stand beside it. Asked every tick, as the next. */
    default @Nullable Area window(Screen screen) {
        return null;
    }

    /** What stands beside a screen's window: the item list keeps clear of it. */
    default List<Area> taken(Screen screen) {
        return List.of();
    }

    /** A thing is picked up from the item list: where it may be dropped, or null for nowhere. */
    default @Nullable Drops drops(Screen screen, Ask thing) {
        return null;
    }

    /** A click with shift on a thing in the item list: whether it went somewhere. */
    default boolean send(Screen screen, Ask thing) {
        return false;
    }

    /** done: called once when it was dropped, anywhere. */
    record Drops(List<Drop> places, Runnable done) {}

    /** One place where a thing may be dropped. */
    interface Drop {
        Area area();

        /** Whether the viewer shows that it can be dropped here. */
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

    /** A recipe on screen that draws itself and listens to the mouse. All places are the whole window's pixels. */
    interface Live {
        void place(int x, int y);

        void draw(GuiGraphicsExtractor g, int mx, int my);

        /** Where its slots and pictures are on the screen. A long line of its text is made smaller to end before them. */
        default List<Area> solid() {
            return List.of();
        }

        /** Its tooltip; only called while the mouse is on it. */
        void tip(GuiGraphicsExtractor g, int mx, int my);

        /** The thing under the mouse that can be looked up, or null. */
        @Nullable Ask under(double mx, double my);

        /** R, U or a click on something that is neither item nor liquid: whether its recipes are open now. */
        default boolean look(double mx, double my, boolean uses) {
            return false;
        }

        void tick();

        /** A mouse button or key goes down, or comes up again: whether that did something. */
        boolean press(double mx, double my, InputConstants.Key key, InputWithModifiers with, boolean down);

        boolean drag(double mx, double my, InputConstants.Key button, double dx, double dy);

        boolean scroll(double mx, double my, double dx, double dy);
    }
}
