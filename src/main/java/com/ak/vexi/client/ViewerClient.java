package com.ak.vexi.client;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.Kind;
import com.ak.vexi.book.Ask;
import com.ak.vexi.book.Places;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Supplier;

/** The client side, and what other mods may ask of it. */
@Mod(value = Viewer.ID, dist = Dist.CLIENT)
public final class ViewerClient {
    private static final KeyMapping.Category KEYS = new KeyMapping.Category(Viewer.id("keys"));
    static final KeyMapping RECIPES = key("recipes", KeyModifier.NONE, GLFW.GLFW_KEY_R), USES = key("uses", KeyModifier.NONE, GLFW.GLFW_KEY_U), FAVOURITE = key("favourite", KeyModifier.NONE, GLFW.GLFW_KEY_A),
            SEARCH = key("search", KeyModifier.CONTROL, GLFW.GLFW_KEY_F), TOGGLE = key("toggle", KeyModifier.CONTROL, GLFW.GLFW_KEY_O);
    static final Overlay OVERLAY = new Overlay();
    static final List<Filler> FILLERS = new CopyOnWriteArrayList<>();   // these four: mods add to them while they load, several at once
    private static final Filler GRID = new GridFiller();
    private static final List<Source> SOURCES = new CopyOnWriteArrayList<>();
    private static final Map<Class<?>, Function<Screen, List<Places.Taken>>> TAKEN = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Function<Screen, @Nullable Arrow>> ARROWS = new ConcurrentHashMap<>();

    /** Where a click on a machine's screen shows its recipes, in the whole window's pixels, and the kinds it shows: the first of them there is. */
    public record Arrow(int x, int y, int w, int h, Identifier... kinds) {}

    private static KeyMapping key(String name, KeyModifier modifier, int code) {
        return new KeyMapping("key." + Viewer.ID + "." + name, KeyConflictContext.GUI, modifier, InputConstants.Type.KEYSYM, code, KEYS);
    }

    public ViewerClient(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.registerCategory(KEYS);
            for (KeyMapping k : List.of(RECIPES, USES, FAVOURITE, SEARCH, TOGGLE)) e.register(k);
        });
        modBus.addListener((AddClientReloadListenersEvent e) -> e.addListener(Viewer.id("book"), (ResourceManagerReloadListener) manager -> ClientBook.refresh()));
        ClientBook.register();
        OVERLAY.register();
    }

    /** Parts beside a screen's window that the item list must keep clear of. */
    @SuppressWarnings("unchecked")
    public static <S extends Screen> void addTaken(Class<S> screen, Function<S, List<Places.Taken>> taken) {
        TAKEN.put(screen, (Function<Screen, List<Places.Taken>>) (Function<?, ?>) taken);
    }

    static List<Places.Taken> taken(Screen screen) {
        List<Places.Taken> all = new ArrayList<>();
        TAKEN.forEach((type, areas) -> {
            if (type.isInstance(screen)) all.addAll(areas.apply(screen));
        });
        for (Source s : SOURCES) all.addAll(s.taken(screen));
        return all;
    }

    /** The window of a screen without slots that another mod wants the item list beside. */
    static Places.@Nullable Taken window(Screen screen) {
        for (Source s : SOURCES) {
            Places.Taken window = s.window(screen);
            if (window != null) return window;
        }
        return null;
    }

    static Source.@Nullable Drops drops(Screen screen, Ask thing) {
        for (Source s : SOURCES) try {
            Source.Drops drops = s.drops(screen, thing);
            if (drops != null) return drops;
        } catch (RuntimeException | LinkageError problem) {
            Viewer.LOG.error("{} could not be asked where a thing may be dropped", s.getClass().getName(), problem);
        }
        return null;
    }

    static void shown(boolean on) {
        for (Source s : SOURCES) try {
            s.shown(on);
        } catch (RuntimeException | LinkageError problem) {
            Viewer.LOG.error("{} could not be told whether the list shows", s.getClass().getName(), problem);
        }
    }

    static boolean send(Screen screen, Ask thing) {
        for (Source s : SOURCES) try {
            if (s.send(screen, thing)) return true;
        } catch (RuntimeException | LinkageError problem) {
            Viewer.LOG.error("{} could not take a thing", s.getClass().getName(), problem);
        }
        return false;
    }

    /** A machine's arrow: a click on it shows what the machine makes. null while there is none. JEI's own is left alone while the viewer is hidden or knows no such recipes. */
    @SuppressWarnings("unchecked")
    public static <S extends Screen> void addArrow(Class<S> screen, Function<S, @Nullable Arrow> arrow) {
        ARROWS.put(screen, (Function<Screen, @Nullable Arrow>) (Function<?, ?>) arrow);
    }

    /** A click here: whether it was on an arrow with recipes, which are open now. */
    static boolean arrow(Screen screen, double mx, double my) {
        for (var e : ARROWS.entrySet()) if (e.getKey().isInstance(screen)) try {
            Arrow a = e.getValue().apply(screen);
            if (a != null && mx >= a.x && my >= a.y && mx < a.x + a.w && my < a.y + a.h && show(a.kinds)) return true;
        } catch (RuntimeException | LinkageError problem) {
            Viewer.LOG.error("The arrow of {} could not be asked", screen.getClass().getName(), problem);
        }
        return false;
    }

    /** Another menu's own + on recipes; asked before those added earlier. */
    public static void addFiller(Filler filler) {
        FILLERS.addFirst(filler);
    }

    /**
     * What the + of this recipe does in this screen's menu: what a mod added for it, or else what fills the game's own menus. In another
     * mod's menu a source may know more than its grid, as the chest beside it; of the two the one that works now is taken.
     */
    static Filler.@Nullable Offer offer(AbstractContainerScreen<?> screen, @Nullable Kind<?> kind, @Nullable ResourceKey<Recipe<?>> key, Source.Made made) {
        AbstractContainerMenu menu = screen.getMenu();
        if (made.plus() != null) return guarded(made.plus(), key, () -> made.plus().offer(screen));
        if (kind == null || made.live() != null) return null;
        for (Filler f : FILLERS) {
            Filler.Offer offer = guarded(f, key, () -> f.offer(menu, kind, key, made.page()));
            if (offer != null) return offer;
        }
        Filler.Offer grid = guarded(GRID, key, () -> GRID.offer(menu, kind, key, made.page()));
        boolean game = menu.getClass().getName().startsWith("net.minecraft.");
        if (game && grid != null) return grid;
        for (Source s : SOURCES) {
            Filler.Offer offer = guarded(s, key, () -> s.offer(screen, kind, key, made.page()));
            if (offer != null && (offer.can() || !game)) return better(offer, grid);   // no grey + in the inventory for what needs a table
        }
        return grid;
    }

    static Filler.Offer better(Filler.Offer theirs, Filler.@Nullable Offer grid) {
        return grid == null || theirs.can() || !grid.can() ? theirs : grid;
    }

    /** One that fails is passed over. */
    private static Filler.@Nullable Offer guarded(Object who, @Nullable ResourceKey<Recipe<?>> key, Supplier<Filler.@Nullable Offer> ask) {
        try {
            return ask.get();
        } catch (RuntimeException | LinkageError problem) {
            Viewer.LOG.error("{} could not be asked about {}", who.getClass().getName(), key, problem);
            return null;
        }
    }

    /** Recipes that are looked up only when asked for, as another viewer's. */
    public static void addSource(Source source) {
        SOURCES.add(source);
    }

    /** Reads everything again, beside the game: a source knows more or less than before. The old stays until it is done. */
    public static void refresh() {
        ClientBook.refresh();
    }

    /** The item list after the sources had their say. */
    static List<ItemStack> listed(List<ItemStack> items) {
        for (Source s : SOURCES) try {
            items = List.copyOf(s.items(items));
        } catch (RuntimeException | LinkageError problem) {
            Viewer.LOG.error("{} could not be asked about the item list", s.getClass().getName(), problem);
        }
        return items;
    }

    /** What the sources find. What a mod shows here itself is not taken from them again. */
    static List<Source.Found> find(Ask ask, boolean uses) {
        List<Source.Found> all = new ArrayList<>();
        for (Source s : SOURCES) try {
            for (Source.Found f : s.find(ask, uses, ClientBook.book())) if (!ClientBook.isDirect(f.id().getNamespace())) all.add(f);
        } catch (RuntimeException | LinkageError problem) {
            Viewer.LOG.error("{} could not be asked for recipes", s.getClass().getName(), problem);
        }
        return all;
    }

    /** Opens the recipes of these kinds, as a click on a machine's arrow does. False if there are none, or the viewer is off. */
    public static boolean show(Identifier... kinds) {
        if (!OVERLAY.isOn()) return false;
        for (Identifier id : kinds)
            for (var k : ClientBook.book().kinds()) if (k.id().equals(id)) {
                RecipeScreen.open(k);
                return true;
            }
        return false;
    }
}
