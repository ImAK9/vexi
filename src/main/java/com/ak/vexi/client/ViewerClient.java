package com.ak.vexi.client;

import com.ak.vexi.api.Area;
import com.ak.vexi.api.client.Source;
import com.ak.vexi.api.client.Filler;
import com.ak.vexi.Viewer;
import com.ak.vexi.api.AddItems;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.client.AddScreens;
import com.ak.vexi.api.client.Painter;
import com.ak.vexi.api.Ask;
import com.ak.vexi.book.Book;
import com.ak.vexi.book.Places;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** The client side, and what other mods may ask of it. */
@Mod(value = Viewer.ID, dist = Dist.CLIENT)
public final class ViewerClient {
    private static final KeyMapping.Category KEYS = new KeyMapping.Category(Viewer.id("keys"));
    static final KeyMapping RECIPES = key("recipes", KeyModifier.NONE, GLFW.GLFW_KEY_R), USES = key("uses", KeyModifier.NONE, GLFW.GLFW_KEY_U), FAVOURITE = key("favourite", KeyModifier.NONE, GLFW.GLFW_KEY_A), TREE = key("tree", KeyModifier.NONE, GLFW.GLFW_KEY_T),
            SEARCH = key("search", KeyModifier.CONTROL, GLFW.GLFW_KEY_F), TOGGLE = key("toggle", KeyModifier.CONTROL, GLFW.GLFW_KEY_O),
            CHEAT = new KeyMapping("key." + Viewer.ID + ".cheat", KeyConflictContext.GUI, KeyModifier.NONE, InputConstants.UNKNOWN, KEYS),
            PIN = new KeyMapping("key." + Viewer.ID + ".pin", KeyConflictContext.IN_GAME, KeyModifier.NONE, InputConstants.UNKNOWN, KEYS);
    static final Overlay OVERLAY = new Overlay();
    static final List<Filler> FILLERS = new CopyOnWriteArrayList<>();   // these four: mods add to them while they load, several at once
    private static final Filler GRID = new GridFiller();
    private static final List<Source> SOURCES = new CopyOnWriteArrayList<>();

    /** What mods said about one class of screens. */
    private static final class Said<T> {
        private record One<T>(Class<?> screen, T what) {}

        private final List<One<T>> all = new CopyOnWriteArrayList<>();
        private final Set<Object> failed = ConcurrentHashMap.newKeySet();
        private final String asked;

        Said(String asked) {
            this.asked = asked;
        }

        void add(Class<?> screen, T what) {
            all.add(new One<>(screen, what));
        }

        /** The first answer that is no null. One that fails is named once and passed over. */
        <A> @Nullable A first(Screen screen, Function<T, @Nullable A> ask) {
            for (One<T> o : all) if (o.screen.isInstance(screen)) try {
                A answer = ask.apply(o.what);
                if (answer != null) return answer;
            } catch (RuntimeException | LinkageError problem) {
                if (failed.add(o)) Viewer.LOG.error("A mod could not say {} of {}", asked, screen.getClass().getName(), problem);
            }
            return null;
        }
    }

    private static final Said<Function<Screen, List<Area>>> TAKEN = new Said<>("what is beside the window");
    private static final Said<Function<Screen, @Nullable Area>> WINDOWS = new Said<>("where the window is");
    private static final Said<Function<Screen, AddScreens.@Nullable Arrow>> ARROWS = new Said<>("where the arrow is");
    private static final Said<AddScreens.Under<Screen>> UNDER = new Said<>("what is under the mouse");
    private static final Said<BiFunction<Screen, Ask, List<Source.Drop>>> DROPS = new Said<>("where a thing may be dropped");
    private static final Said<BiPredicate<Screen, Ask>> SENDS = new Said<>("whether it takes a thing");
    private static final Said<Boolean> NO_LIST = new Said<>("whether the list is wanted");
    private static final Map<Identifier, List<Painter>> PAINTERS = new ConcurrentHashMap<>();
    /** Lines under things' names, from the plugins. */
    private static List<AddItems.Tip> tips = List.of();
    private static final Set<AddItems.Tip> NO_TIPS = ConcurrentHashMap.newKeySet();

    private static KeyMapping key(String name, KeyModifier modifier, int code) {
        return new KeyMapping("key." + Viewer.ID + "." + name, KeyConflictContext.GUI, modifier, InputConstants.Type.KEYSYM, code, KEYS);
    }

    public ViewerClient(IEventBus modBus, ModContainer mod) {
        mod.registerExtensionPoint(IConfigScreenFactory.class, (of, parent) -> new SettingsScreen(parent));
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.registerCategory(KEYS);
            for (KeyMapping k : List.of(RECIPES, USES, TREE, FAVOURITE, SEARCH, TOGGLE, CHEAT, PIN)) e.register(k);
        });
        modBus.addListener((AddClientReloadListenersEvent e) -> e.addListener(Viewer.id("book"), (ResourceManagerReloadListener) manager -> ClientBook.refresh()));
        modBus.addListener((RegisterClientTooltipComponentFactoriesEvent e) -> {
            e.register(PaceTip.Of.class, t -> new PaceTip(t.rows()));
            e.register(CardTip.Of.class, t -> new CardTip(t.card()));
            e.register(GroupTip.Of.class, t -> new GroupTip(t.icons()));
        });
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerAbove(VanillaGuiLayers.AFTER_CAMERA_DECORATIONS, Viewer.id("pinned"), (g, time) -> Pinned.draw(g)));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> Pinned.tick());
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (RenderTooltipEvent.GatherComponents e) -> Draw.nameOnce(e.getTooltipElements()));
        modBus.addListener((FMLLoadCompleteEvent e) -> e.enqueueWork(Plugins::load));
        Chests.register();
        ClientBook.register();
        OVERLAY.register();
    }

    /** Parts beside a screen's window that the item list must keep clear of. */
    @SuppressWarnings("unchecked")
    public static <S extends Screen> void addTaken(Class<S> screen, Function<S, List<Area>> taken) {
        TAKEN.add(screen, (Function<Screen, List<Area>>) (Function<?, ?>) taken);
    }

    static List<Area> taken(Screen screen) {
        List<Area> all = new ArrayList<>();
        TAKEN.first(screen, areas -> {
            all.addAll(areas.apply(screen));
            return null;
        });
        for (Source s : SOURCES) all.addAll(s.taken(screen));
        return all;
    }

    /** The window of a screen without slots that another mod wants the item list beside. */
    static @Nullable Area window(Screen screen) {
        Area told = WINDOWS.first(screen, w -> w.apply(screen));
        if (told != null) return told;
        for (Source s : SOURCES) {
            Area window = s.window(screen);
            if (window != null) return window;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    public static <S extends Screen> void addWindow(Class<S> screen, Function<S, @Nullable Area> window) {
        WINDOWS.add(screen, (Function<Screen, @Nullable Area>) (Function<?, ?>) window);
    }

    public static void addNoList(Class<? extends Screen> screen) {
        NO_LIST.add(screen, true);
    }

    static boolean noList(Screen screen) {
        return NO_LIST.first(screen, b -> b) != null;
    }

    @SuppressWarnings("unchecked")
    public static <S extends Screen> void addUnder(Class<S> screen, AddScreens.Under<S> under) {
        UNDER.add(screen, (AddScreens.Under<Screen>) under);
    }

    /** What lies here in another mod's screen without being a slot. */
    static @Nullable Ask at(Screen screen, double mx, double my) {
        return UNDER.first(screen, u -> {
            Ask a = u.at(screen, mx, my);
            return a == null || a.isEmpty() ? null : a;
        });
    }

    @SuppressWarnings("unchecked")
    public static <S extends Screen> void addDrops(Class<S> screen, BiFunction<S, Ask, List<Source.Drop>> places) {
        DROPS.add(screen, (BiFunction<Screen, Ask, List<Source.Drop>>) (BiFunction<?, ?, ?>) places);
    }

    @SuppressWarnings("unchecked")
    public static <S extends Screen> void addSend(Class<S> screen, BiPredicate<S, Ask> taken) {
        SENDS.add(screen, (BiPredicate<Screen, Ask>) (BiPredicate<?, ?>) taken);
    }

    public static void addSlots(Class<?> menu, Identifier kind, int[] slots) {
        FILLERS.addLast(new SlotFiller(menu, kind, slots.clone()));
    }

    public static void addPainter(Identifier kind, Painter painter) {
        PAINTERS.computeIfAbsent(kind, k -> new CopyOnWriteArrayList<>()).add(painter);
    }

    static List<Painter> painters(Identifier kind) {
        return PAINTERS.getOrDefault(kind, List.of());
    }

    static void tips(List<AddItems.Tip> said) {
        tips = said;
    }

    /** What the plugins say under a thing's name. */
    static List<Component> tips(Supplier<Ask> thing) {
        if (tips.isEmpty()) return List.of();
        Ask ask = thing.get();
        List<Component> all = new ArrayList<>();
        for (AddItems.Tip t : tips) if (!NO_TIPS.contains(t)) try {
            all.addAll(t.of(ask));
        } catch (RuntimeException | LinkageError problem) {
            NO_TIPS.add(t);
            Viewer.LOG.error("{} could not say anything about a thing", t.getClass().getName(), problem);
        }
        return all;
    }

    static Source.@Nullable Drops drops(Screen screen, Ask thing) {
        List<Source.Drop> told = DROPS.first(screen, d -> {
            List<Source.Drop> places = d.apply(screen, thing);
            return places.isEmpty() ? null : places;
        });
        if (told != null) return new Source.Drops(told, () -> {});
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
        if (SENDS.first(screen, s -> s.test(screen, thing) ? true : null) != null) return true;
        return any("was given a thing", s -> s.send(screen, thing));
    }

    /** A machine's arrow: a click on it shows what the machine makes. null while there is none. JEI's own is left alone while the viewer is hidden or knows no such recipes. */
    @SuppressWarnings("unchecked")
    public static <S extends Screen> void addArrow(Class<S> screen, Function<S, AddScreens.@Nullable Arrow> arrow) {
        ARROWS.add(screen, (Function<Screen, AddScreens.@Nullable Arrow>) (Function<?, ?>) arrow);
    }

    /** A click here: whether it was on an arrow with recipes, which are open now. */
    static boolean arrow(Screen screen, double mx, double my) {
        if (ours(screen, mx, my)) return true;
        return screen instanceof AbstractContainerScreen<?> c && any("took a click", s -> s.click(c, mx, my));
    }

    /** R or U on something that is no slot. */
    static boolean look(Screen screen, double mx, double my, boolean uses) {
        return any("was asked what is under the mouse", s -> s.look(screen, mx, my, uses));
    }

    static List<Component> hint(AbstractContainerScreen<?> screen, double mx, double my) {
        for (Source s : SOURCES) try {
            List<Component> hint = s.hint(screen, mx, my);
            if (!hint.isEmpty()) return hint;
        } catch (RuntimeException | LinkageError problem) {
            if (SILENT.add(s)) Viewer.LOG.error("{} could not be asked what a place says", s.getClass().getName(), problem);
        }
        return List.of();
    }

    /** Asked on every frame, so what fails is said once. */
    private static final Set<Source> SILENT = ConcurrentHashMap.newKeySet();

    private static boolean any(String what, Predicate<Source> ask) {
        for (Source s : SOURCES) try {
            if (ask.test(s)) return true;
        } catch (RuntimeException | LinkageError problem) {
            Viewer.LOG.error("{} failed when it {}", s.getClass().getName(), what, problem);
        }
        return false;
    }

    private static boolean ours(Screen screen, double mx, double my) {
        return ARROWS.first(screen, f -> {
            AddScreens.Arrow a = f.apply(screen);
            return a != null && a.area().has(mx, my) && show(a.kinds()) ? true : null;
        }) != null;
    }

    /** The kinds this screen's arrow shows. */
    static List<Identifier> makes(Screen screen) {
        AddScreens.Arrow a = ARROWS.first(screen, f -> f.apply(screen));
        return a == null ? List.of() : List.of(a.kinds());
    }

    /** Whether a mod's own + says that this menu can not make this. */
    static boolean refused(AbstractContainerMenu menu, Kind<?> kind, @Nullable ResourceKey<Recipe<?>> key, Page page) {
        for (Filler f : FILLERS) {
            Filler.Offer offer = guarded(f, key, () -> f.offer(menu, kind, key, page));
            if (offer != null) return !offer.can();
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

    // ---- what other mods may ask of the viewer ----

    /** All the viewer holds now. */
    public static Book book() {
        return ClientBook.book();
    }

    /** Opens what makes this, or what it goes into, whether or not there is anything. */
    public static void open(Ask ask, boolean uses) {
        RecipeScreen.open(ask, uses);
    }

    /** Opens the tree of this thing. */
    public static void tree(Ask ask) {
        if (!ask.isEmpty()) TreeScreen.open(com.ak.vexi.tree.Thing.of(ask));
    }

    public static void open(Source.Topic topic, boolean uses) {
        RecipeScreen.open(topic, uses);
    }

    /** The screen the recipe window or the trees were opened from, or null if neither is open. */
    public static @Nullable Screen behind() {
        Screen now = Minecraft.getInstance().screen;
        return now instanceof RecipeScreen r ? r.parent() : now instanceof TreeScreen t ? t.parent() : null;
    }

    /** What the mouse is on in the recipe window or the item list, or null. */
    public static @Nullable Ask under(boolean window) {
        return OVERLAY.under(window);
    }

    /** Whether the item list stands beside the screen that is open now. */
    public static boolean isListed() {
        return OVERLAY.isListed();
    }

    /** The items on the page of the list that shows. */
    public static List<ItemStack> visible() {
        return OVERLAY.visible();
    }

    /** All items that fit what is typed. */
    public static List<ItemStack> filtered() {
        return OVERLAY.filtered();
    }

    /** Whether the search box has the cursor. */
    public static boolean isTyping() {
        return OVERLAY.isTyping();
    }

    public static String search() {
        return OVERLAY.text();
    }

    public static void search(String text) {
        OVERLAY.text(text);
    }

    /** Switches the item list on or off, as its key does. */
    public static void list(boolean on) {
        OVERLAY.turn(on);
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
