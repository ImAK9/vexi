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
 * Where a plugin tells how its screens and the viewer go together. What is said about a screen's class goes for the classes made from it too. All places on
 * a screen are the whole window's pixels: leftPos and topPos are part of them.
 */
public final class AddScreens {
    /** Where a click on a machine's screen shows its recipes, and the kinds it shows: the first of them there is. */
    public record Arrow(Area area, ResourceLocation... kinds) {
        public Arrow(int x, int y, int w, int h, ResourceLocation... kinds) {
            this(new Area(x, y, w, h), kinds);
        }
    }

    /** What lies at a point of a screen. */
    @FunctionalInterface
    public interface Under<S extends Screen> {
        /** The thing at this point, or null for nothing. */
        @Nullable Ask at(S screen, double mx, double my);
    }

    /** Asked every tick for parts beside the window, such as side panels and tabs. The item list and the favourites keep clear of them. */
    public <S extends Screen> void keepClear(Class<S> screen, Function<S, List<Area>> areas) {
        ViewerClient.addTaken(screen, areas);
    }

    /** Shows the item list beside a screen that has no slots. Where its window is, asked every tick; null for no list now. */
    public <S extends Screen> void listBeside(Class<S> screen, Function<S, @Nullable Area> window) {
        ViewerClient.addWindow(screen, window);
    }

    /** Never shows the item list beside this screen. */
    public void noList(Class<? extends Screen> screen) {
        ViewerClient.addNoList(screen);
    }

    /** A machine's arrow: a click on it shows what the machine makes. null while there is none. */
    public <S extends Screen> void arrow(Class<S> screen, Function<S, @Nullable Arrow> arrow) {
        ViewerClient.addArrow(screen, arrow);
    }

    /** What lies in this screen without being a slot, as the liquid in a tank: the keys for recipes, uses and the tree work on it. Item slots work by themselves. */
    public <S extends Screen> void under(Class<S> screen, Under<S> under) {
        ViewerClient.addUnder(screen, under);
    }

    /**
     * Where a thing from the item list may be dropped, as a filter's slots. Asked when the player picks one up; an empty list for nowhere. The places light up
     * while it is dragged.
     */
    public <S extends Screen> void drops(Class<S> screen, BiFunction<S, Ask, List<Source.Drop>> places) {
        ViewerClient.addDrops(screen, places);
    }

    /** Shift and a click on a thing in the item list: whether your screen took it, as into its first free filter slot. */
    public <S extends Screen> void send(Class<S> screen, BiPredicate<S, Ask> taken) {
        ViewerClient.addSend(screen, taken);
    }

    /**
     * The + for a machine's window: it lays a recipe of this kind into these slots from what the player carries, Shift as often as fits. Everything on the
     * server is done as if the player had moved it by hand. Works if VEXI is on the server too.
     *
     * @param slots the numbers of the menu's slots that take what the page's IN and KEPT slots hold, in the page's order. Slots of the page with a liquid or
     *              stuff are passed over and need no number
     */
    public void plus(Class<? extends AbstractContainerMenu> menu, ResourceLocation kind, int... slots) {
        ViewerClient.addSlots(menu, kind, slots);
    }

    /** A + that does whatever you like, as locking a machine to the recipe. Asked before all others. */
    public void plus(Filler filler) {
        ViewerClient.addFiller(filler);
    }

    /** Draws on the pages of a kind, your own or another's. */
    public void paint(ResourceLocation kind, Painter painter) {
        ViewerClient.addPainter(kind, painter);
    }

    /** Recipes that are looked up only when asked for. Rarely needed: see {@link Source}. */
    public void source(Source source) {
        ViewerClient.addSource(source);
    }
}
