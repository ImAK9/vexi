package com.ak.vexi.client;

import com.ak.vexi.api.Kind;
import com.ak.vexi.Viewer;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.book.Ask;
import com.ak.vexi.book.Book;
import com.ak.vexi.book.Places;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.tree.Ways;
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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.function.Supplier;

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

    /**
     * Something to look up that the viewer itself does not know: a gas, or a choice of tabs. Opened with {@link ViewerClient#open(Topic, boolean)}.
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
        @Nullable Page contents() {
            return holds != null ? holds.get() : live == null ? page : null;
        }
    }

    /** The so-manieth recipe of what was found, made again when it is needed. */
    record Again(Found found, int n) {}

    /** Other mods' recipes of one tab that a tree looks at for one thing: each is laid out for it. */
    int MOST = 64;

    /** Gives a tree what was found to make a thing. Returns which of the viewer's own recipes are hidden. */
    static Set<ResourceKey<Recipe<?>>> give(List<Found> found, Thing thing, Book book, Ways.Taker to) {
        Set<ResourceKey<Recipe<?>>> hidden = new HashSet<>();
        for (Found f : found) {
            hidden.addAll(f.hidden);
            if (Ways.isNone(f.id)) continue;
            ItemStack station = f.stations.isEmpty() ? ItemStack.EMPTY : f.stations.getFirst();
            if (station.isEmpty()) for (Kind<?> k : book.kinds()) if (k.id().equals(f.id)) station = k.stations().isEmpty() ? k.icon() : k.stations().getFirst();
            for (int i = 0; i < Math.min(MOST, f.count); i++) try {
                int n = i;
                Made made = f.recipe.apply(i);
                Page page = made == null ? null : made.contents();
                if (page != null) to.take(f.id, f.title, station, null, made.live == null ? page : sure(page, thing), new Again(f, n));
            } catch (RuntimeException | LinkageError e) {
                Viewer.LOG.error("A recipe of {} can not be in a tree", f.id, e);
                break;   // the others would fail too
            }
        }
        return hidden;
    }

    /** Whether something always comes is often only drawn on such a page. So of several results only the first and what is asked for count. */
    private static Page sure(Page page, Thing thing) {
        List<Slot> slots = new ArrayList<>();
        boolean first = true;
        for (Slot s : page.slots()) {
            boolean out = s.role() == Slot.Role.OUT && !s.isEmpty();
            if (!out || first || thing.isMadeBy(s)) slots.add(s);
            first &= !out;
        }
        return new Page(page.width(), page.height(), slots, -1, 0, 0, null, List.of());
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
    default Places.@Nullable Taken window(Screen screen) {
        return null;
    }

    /** What stands beside a screen's window: the item list keeps clear of it. */
    default List<Places.Taken> taken(Screen screen) {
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

    /** marked: whether the viewer shows that it can be dropped here. */
    interface Drop {
        Places.Taken area();

        boolean marked();

        void take();
    }

    /** A recipe on screen that draws itself and listens to the mouse. All places are the whole window's pixels. */
    interface Live {
        void place(int x, int y);

        void draw(GuiGraphicsExtractor g, int mx, int my);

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
