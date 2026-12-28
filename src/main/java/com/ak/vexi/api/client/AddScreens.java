package com.ak.vexi.api.client;

import com.ak.vexi.api.Area;
import com.ak.vexi.api.Ask;
import com.ak.vexi.client.ViewerClient;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Function;

/**
 * Connects your screens to VEXI. Anything you register for a class also works for its subclasses. All positions are for the whole window, so add leftPos and
 * topPos.
 */
public final class AddScreens {
    /** The clickable area on a machine's screen, and the tabs it can open. The first one with recipes is used. */
    public record Arrow(Area area, ResourceLocation... kinds) {
        public Arrow(int x, int y, int w, int h, ResourceLocation... kinds) {
            this(new Area(x, y, w, h), kinds);
        }
    }

    /** Finds what's at a position on your screen. */
    @FunctionalInterface
    public interface Under<S extends Screen> {
        /** What's at this position, or null. */
        @Nullable Ask at(S screen, double mx, double my);
    }

    /** Areas the item list and favourites should stay out of, like side panels. Checked every tick. */
    public <S extends Screen> void keepClear(Class<S> screen, Function<S, List<Area>> areas) {
        ViewerClient.addTaken(screen, areas);
    }

    /** Shows the item list next to a screen that has no slots. Return the area of your window, or null to hide the list for now. Checked every tick. */
    public <S extends Screen> void listBeside(Class<S> screen, Function<S, @Nullable Area> window) {
        ViewerClient.addWindow(screen, window);
    }

    /** Never shows the item list on this screen. */
    public void noList(Class<? extends Screen> screen) {
        ViewerClient.addNoList(screen);
    }

    /** Makes your machine's arrow open its recipes. Return null if there's no arrow right now. */
    public <S extends Screen> void arrow(Class<S> screen, Function<S, @Nullable Arrow> arrow) {
        ViewerClient.addArrow(screen, arrow);
    }

    /** Makes things that aren't slots, like the fluid in a tank, work with the recipe, uses and tree keys. Item slots already do. */
    public <S extends Screen> void under(Class<S> screen, Under<S> under) {
        ViewerClient.addUnder(screen, under);
    }

    /**
     * Where something from the item list can be dropped, like filter slots. Runs when the player starts dragging. The places light up while they do. Return
     * an empty list if there are none.
     */
    public <S extends Screen> void drops(Class<S> screen, BiFunction<S, Ask, List<Source.Drop>> places) {
        ViewerClient.addDrops(screen, places);
    }

    /** Shift + click on something in the item list. Put it in your first free slot and return true, or return false if you didn't use it. */
    public <S extends Screen> void send(Class<S> screen, BiPredicate<S, Ask> taken) {
        ViewerClient.addSend(screen, taken);
    }

    /**
     * Adds the + button for a machine. It moves the items from the player's inventory into these slots, Shift fills in as many as possible. VEXI has to be
     * on the server too, and the server checks every move.
     *
     * @param slots the menu's slot numbers, in the same order as the page's IN and KEPT slots. Skip fluids and {@link com.ak.vexi.api.Stuff}
     */
    public void plus(Class<? extends AbstractContainerMenu> menu, ResourceLocation kind, int... slots) {
        ViewerClient.addSlots(menu, kind, slots);
    }

    /** Adds a + button that does whatever you want, like locking a machine to a recipe. These run before all others. */
    public void plus(Filler filler) {
        ViewerClient.addFiller(filler);
    }

    /** Draws on the pages of a tab. Also works on tabs from vanilla and other mods. */
    public void paint(ResourceLocation kind, Painter painter) {
        ViewerClient.addPainter(kind, painter);
    }

    /** Adds recipes that are only looked up when someone asks for them. You probably don't need it, see {@link Source}. */
    public void source(Source source) {
        ViewerClient.addSource(source);
    }
}
