package com.ak.vexi.client;

import com.ak.vexi.api.client.Source;
import com.ak.vexi.api.client.Filler;
import com.ak.vexi.api.client.Painter;
import com.ak.vexi.Viewer;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Area;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.Ask;
import com.ak.vexi.book.Book;
import com.ak.vexi.book.Builds;
import com.ak.vexi.book.GameKinds;
import com.ak.vexi.book.Places;
import com.ak.vexi.find.FindKinds;
import com.ak.vexi.api.Work;
import com.ak.vexi.loader.ClientLoader;
import com.ak.vexi.tree.Pace;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.tree.Way;
import com.ak.vexi.tree.Ways;
import com.ak.vexi.loader.Keys;
import com.ak.vexi.loader.Loader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.datafixers.util.Either;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The recipe window: a tab for each way to make the thing, its recipes below one another, and the words Recipes and Uses at the foot.
 * Only the recipes on screen are worked out; the window goes back to the screen it was opened from.
 */
final class RecipeScreen extends Screen {
    static final int WIDTH = 190;
    private static final int TABS = 7, TAB = 26, MOST = 257, LEAST = 90, FOOT = 21, GAP = 15, HEAD = 19, NAMED = 32, PAGER = 13, SIDE = 4, PLUS = 21, FRAME = 5, AROUND = 12, NAME = 12;   // the buttons beside a recipe with the room before them; HEAD: the line with the machine; NAMED: with the thing's name too; FRAME: from a recipe to the line around it; AROUND: above and below all of them, with that; MOST: three crafting recipes

    private static final Ask NOTHING = new Ask(ItemStack.EMPTY, net.minecraft.world.level.material.Fluids.EMPTY);

    /** What is looked at. ask is empty for all of one kind, and for what only a source knows. */
    private static final class Look {
        final Ask ask;
        final @Nullable Kind<?> kind;
        final Source.@Nullable Topic topic;
        boolean uses;
        int tab, first;

        Look(Ask ask, @Nullable Kind<?> kind, Source.@Nullable Topic topic, boolean uses) {
            this.ask = ask;
            this.kind = kind;
            this.topic = topic;
            this.uses = uses;
        }

        /** Whether it can be made and used, not only listed. */
        boolean both() {
            return topic == null ? kind == null : topic.both();
        }

        boolean same(Look other) {
            return kind == null && other.kind == null && uses == other.uses && (topic == null ? other.topic == null && ask.same(other.ask) : other.topic != null && topic.key().equals(other.topic.key()));
        }
    }

    /** A tab: the viewer's own recipes of a kind, then what the sources have. A recipe is made when it is needed and kept while it is near, as one that draws itself may remember things. */
    private static final class Tab {
        private static final int KEEP = 64;
        final @Nullable Kind<?> kind;
        final Identifier id;
        final Component title;
        final List<ItemStack> stations;
        private final Draw.Icon icon;
        private final Source.@Nullable Picture picture;
        private final int[] own;
        private int @Nullable [] high;
        private int[] gap = {};
        /** The room all its recipes leave at their left. */
        private int empty;
        private int highFor;
        private @Nullable Boolean powered;
        private final List<Source.Found> more = new ArrayList<>();
        private final Map<Integer, Source.Made> made = new LinkedHashMap<>(16, 0.75F, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Integer, Source.Made> eldest) {
                return size() > KEEP;
            }
        };

        Tab(Kind<?> kind, int[] own) {
            this.kind = kind;
            id = kind.id();
            title = kind.title();
            stations = kind.stations();
            icon = new Draw.Icon(kind.icon());
            picture = null;
            this.own = own;
        }

        Tab(Source.Found found) {
            kind = null;
            id = found.id();
            title = found.title();
            stations = found.stations();
            icon = new Draw.Icon(stations.isEmpty() ? ItemStack.EMPTY : stations.getFirst());
            picture = found.icon();
            own = new int[0];
            more.add(found);
        }

        int count() {
            int n = own.length;
            for (Source.Found f : more) n += f.count();
            return n;
        }

        Source.Made recipe(int i) {
            return made.computeIfAbsent(i, this::make);
        }

        Page page(int i) {
            return recipe(i).page();
        }

        private Source.Made make(int i) {
            Source.Made m = null;
            if (i < own.length) {
                Page p = ClientBook.book().page(own[i]);
                if (p != null) m = Source.Made.of(p);
            } else {
                int at = i - own.length;
                for (Source.Found f : more) {
                    if (at < f.count()) {
                        try {
                            m = f.recipe().apply(at);
                        } catch (RuntimeException | LinkageError e) {
                            Viewer.LOG.error("A recipe of {} can not be shown", f.id(), e);
                        }
                        break;
                    }
                    at -= f.count();
                }
            }
            return m != null ? m : Source.Made.of(new Page(0, 0, List.of(), -1, 0, 0, null, List.of()));
        }

        @Nullable ResourceKey<Recipe<?>> key(int i) {
            return i < own.length ? ClientBook.book().key(own[i]) : null;
        }

        /** What it takes and makes, the same after the game starts again; null if it is no recipe or nobody knows. */
        private @Nullable Way read(int i) {
            try {
                Page p = recipe(i).contents();
                return p == null ? null : Way.readAny(id, title, station(), key(i) == null ? null : key(i).identifier(), p, List.of());
            } catch (RuntimeException | LinkageError e) {
                Viewer.LOG.error("A recipe of {} can not be a favourite", id, e);
                return null;
            }
        }

        private ItemStack station() {
            return stations.isEmpty() ? ItemStack.EMPTY : stations.getFirst();
        }

        private static final int LOOKED_AT = 500;

        /** Where a favourite is among its recipes, or -1. Those without a name must be made to be told apart, so not all of very many. */
        int find(String kept) {
            String recipe = ClientBook.book().shown(kept);
            int made = 0;
            for (int i = 0; i < count(); i++) {
                if (key(i) != null) {
                    if (recipe.equals(id + "|" + key(i).identifier())) return i;
                } else if (made++ >= LOOKED_AT) return -1;
                else if (read(i) instanceof Way w && w.id().equals(recipe)) return i;
            }
            return -1;
        }

        /** How fast its machines make one of its recipes. */
        Pace pace(int i) {
            Work.Worker worker = i < own.length && ViewerClient.OVERLAY.saved().power ? ClientBook.works().get(kind.id()) : null;
            return worker == null || page(i).ticks() <= 0 ? Pace.NONE : Pace.of(page(i), Ways.ask(worker, kind.id(), ClientBook.book().recipe(own[i]), page(i)));
        }

        /** What one of the viewer's own pages of this height needs below it for the power under the time; if the first recipe says its power, all do. */
        int under(int high) {
            if (powered == null) powered = own.length > 0 && pace(0).power() != null;
            return powered ? Math.max(0, (high + Page.ARROW_H) / 2 + 2 * line() - high) : 0;
        }

        /** The recipe as its kind knows it, or null for a source's. */
        @Nullable Object own(int i) {
            return i < own.length ? ClientBook.book().recipe(own[i]) : null;
        }

        /** The same recipe as a tree has it, or null if it can not be in one. */
        @Nullable Way way(int i, Ask ask, boolean uses) {
            Thing thing = uses ? made(page(i)) : Thing.of(ask);
            if (thing == null) return null;
            for (Way w : MyTrees.ways().of(thing)) if (MyTrees.ways().from(w) instanceof Object from && is(i, from)) return w;
            return null;
        }

        private static @Nullable Thing made(Page page) {
            for (Slot s : page.slots()) if (s.role() == Slot.Role.OUT && !s.isEmpty()) return Thing.of(Ask.of(s, s.items().isEmpty() ? ItemStack.EMPTY : s.items().getFirst()));
            return null;
        }

        private boolean is(int i, Object from) {
            if (i < own.length) return from instanceof Ways.Place p && p.recipe() == own[i];
            int at = i - own.length;
            for (Source.Found f : more) {
                if (at < f.count()) return from instanceof Lookups.Again a && a.found().id().equals(f.id()) && a.n() == at && a.found().count() == f.count();
                at -= f.count();
            }
            return false;
        }

        void draw(GuiGraphicsExtractor g, int x, int y, long now) {
            if (picture != null) picture.draw(g, x, y);
            else icon.draw(g, x, y, now);
        }
    }

    /** Whether the player wants to see such tabs. */
    private static boolean wanted(Identifier tab) {
        Saved saved = ViewerClient.OVERLAY.saved();
        return switch (FindKinds.rank(tab)) {
            case 1 -> saved.places;
            case 2 -> saved.tags;
            default -> true;
        };
    }

    /** The viewer's tabs with what the sources add to them, and the sources' own behind. */
    private static List<Tab> tabs(List<Book.Tab> own, List<Source.Found> found) {
        Map<Identifier, Tab> all = new LinkedHashMap<>();
        for (Book.Tab t : own) {
            int[] recipes = t.recipes();
            for (Source.Found f : found) if (f.id().equals(t.kind().id()) && !f.hidden().isEmpty()) recipes = ClientBook.book().without(recipes, f.hidden());
            all.put(t.kind().id(), new Tab(t.kind(), recipes));
        }
        for (Source.Found f : found) {
            Tab there = all.get(f.id());
            if (there == null && f.count() > 0) {   // a tab of the viewer that only another mod has something for keeps its picture and machines
                there = ClientBook.book().kinds().stream().filter(k -> k.id().equals(f.id())).findFirst().map(k -> new Tab(k, new int[0])).orElse(null);
                if (there == null) all.put(f.id(), new Tab(f));
                else all.put(f.id(), there);
            }
            if (there != null) there.more.add(f);
        }
        return all.entrySet().stream().filter(t -> t.getValue().count() > 0 && wanted(t.getKey())).sorted(Comparator.comparingInt(t -> FindKinds.rank(t.getKey()))).map(Map.Entry::getValue).toList();   // how to make it comes before where to find it
    }

    /** One recipe on screen. icons: every choice of every slot. fixed: the choice that was asked for, -1 to go through them all. */
    private record Shown(Page page, Source.@Nullable Live live, List<Painter> painters, @Nullable Object recipe, int x, int y, Draw.Icon[][] icons, int[] fixed, List<FormattedCharSequence> lines, Filler.@Nullable Offer offer, @Nullable Way way, Pace pace, int under, List<ItemStack> kept, @Nullable Component name, Draw.@Nullable Icon job) {
        int plusX() {
            return x + page.width() + 8;
        }

        int plusY() {
            return y + (page.height() - (way == null ? 13 : 29)) / 2;
        }

        /** Under the +, or in its place. */
        int treeY() {
            return offer == null ? y + (page.height() - 13) / 2 : plusY() + 16;
        }

        Shown at(int x, int y) {
            return new Shown(page, live, painters, recipe, x, y, icons, fixed, lines, offer, way, pace, under, kept, name, job);
        }

        /** Whether a click on its name shows all there is. */
        boolean opens() {
            return name != null && FindKinds.opens(recipe);
        }

        /** Where its box starts: at the name over it, if it has one. */
        int from() {
            return y - (name == null ? 0 : NAME);
        }

        Painter.Shown painted(double mx, double my) {
            return new Painter.Shown(recipe, page, x, y, (int) Math.floor(mx), (int) Math.floor(my));
        }

        boolean on(double mx, double my) {
            return mx >= x && my >= y && mx < x + page.width() && my < y + page.height();
        }
    }

    private final @Nullable Screen parent;
    /** The trees, if a thing in them was looked up. */
    private final @Nullable TreeScreen from;
    private final Deque<Look> back = new ArrayDeque<>();
    private Look look;
    private List<Tab> tabs = List.of();
    private boolean hasRecipes, hasUses;
    private int firstTab, left, top, high;
    /** How much of a recipe that is higher than the window does not fit, and how far it was moved up. */
    private int over, slid;
    /** Where each page starts, and which one shows. */
    private int[] starts = {0};
    private int page;
    /** Wider than usual when another mod's page needs it. */
    private int wide = WIDTH;
    private List<Shown> shown = List.of();
    private Draw.Icon icon = new Draw.Icon(ItemStack.EMPTY);
    private Draw.Icon[] stations = {};
    /** Since when this page is open, which its arrows fill up from; and which page that is. */
    private long since;
    private @Nullable Object onLook;
    private int onTab, onFirst;
    private Places.Side side = Places.Side.NONE;
    /** Whether there is more than one page. */
    private boolean paged;
    /** The window's size for what is looked at, the same on every tab. */
    private int widest = WIDTH, highest;
    /** A recipe that took a mouse button, until it comes up again. */
    private Source.@Nullable Live held;
    /** Those that failed to draw themselves: not tried again. */
    private final Set<Source.Live> broken = new HashSet<>();
    private static final Set<Painter> BROKEN = new HashSet<>();
    private boolean marksFailed;
    /** What each tab says under the thing's name, if it is not its kind; and whether its pages are from different places, so each must say from which. */
    private Component[] tabFrom = {};
    /** Whether no slot of a tab shows the thing, so its name has to. */
    private boolean[] named = {};
    /** How high the head of the open tab is. */
    private int head = HEAD;
    private boolean[] mixed = {};
    private int ticks;

    private RecipeScreen(@Nullable Screen parent, @Nullable TreeScreen from, Look look) {
        super(Component.translatable("vexi.recipes"));
        this.parent = parent;
        this.from = from;
        this.look = look;
    }

    static void open(Ask ask, boolean uses) {
        if (!ask.isEmpty()) open(new Look(ask, null, null, uses || ask.stuff() instanceof FindKinds.Plant));   // nothing makes a plant, but it drops things
    }

    /** A recipe that is a favourite: the page it is on, or the thing's recipes if it is gone. */
    static void open(Saved.Favourite favourite) {
        open(Ask.of(favourite.stack()), false);
        if (Minecraft.getInstance().gui.screen() instanceof RecipeScreen r && !r.look.uses) r.find(favourite);
    }

    private void find(Saved.Favourite favourite) {
        for (int t = 0; t < tabs.size(); t++) {
            if (!tabs.get(t).id.equals(favourite.tab())) continue;
            int at = tabs.get(t).find(favourite.recipe());
            if (at < 0) return;
            look.tab = t;
            look.first = at;
            lay();
            return;
        }
    }

    /** The recipe under the mouse as a favourite if the mouse is on what it makes, else null. */
    Saved.@Nullable Favourite favourite(double mx, double my) {
        Ask thing = under(mx, my);
        if (thing == null || thing.stack().isEmpty()) return null;
        for (int n = 0; n < shown.size(); n++) {
            Shown s = shown.get(n);
            if (!s.on(mx, my)) continue;
            Tab tab = tabs.get(look.tab);
            Way way = tab.read(look.first + n);
            if (way == null || (s.live == null ? s.page.slots().stream().noneMatch(o -> o.role() == Slot.Role.OUT && over(mx, my, s.x + o.x(), s.y + o.y(), o.size())) : way.makes(Thing.of(thing)) <= 0)) return null;
            String id = ViewerClient.OVERLAY.saved().favourites.stream().map(Saved.Favourite::recipe).filter(f -> f != null && ClientBook.book().shown(f).equals(way.id())).findFirst().orElse(way.id());   // kept by the name of one that is the same
            return new Saved.Favourite(thing.stack().copyWithCount(1), id, tab.id, tab.station());
        }
        return null;
    }

    /** One recipe as this window shows it, drawn elsewhere: in the tooltip of a favourite. */
    static final class Card {
        private final RecipeScreen window;
        private final int empty;
        private Shown shown;
        final int wide, high;

        private Card(RecipeScreen window, Tab tab, int at) {
            this.window = window;
            Page p = tab.page(at);
            empty = tab.recipe(at).live() == null ? Places.empty(p) : 0;
            wide = p.width() - empty + 16;
            window.tabs = List.of(tab);
            window.mixed = new boolean[1];
            window.wide = window.widest = wide;
            window.since = Util.getMillis();
            shown = window.show(tab, at, 0, 0, window.lines(p), null, null, List.of());
            high = tall(p, shown.lines) + shown.under + 13;
        }

        void draw(GuiGraphicsExtractor g, int x, int y) {
            Draw.panel(g, x, y, wide, high);
            window.left = x;
            shown = shown.at(x + 8 - empty, y + 6);
            if (shown.live != null) shown.live.place(shown.x, shown.y);
            window.recipe(g, shown, -9999, -9999, Util.getMillis());
        }
    }

    /** The whole recipe of a favourite, or null if it is gone. */
    static @Nullable Card card(Saved.Favourite favourite) {
        Ask ask = Ask.of(favourite.stack());
        for (Tab t : tabs(ClientBook.book().recipes(ask), ViewerClient.find(ask, false))) {
            if (!t.id.equals(favourite.tab())) continue;
            int at = t.find(favourite.recipe());
            return at < 0 ? null : new Card(new RecipeScreen(null, null, new Look(ask, null, null, false)), t, at);
        }
        return null;
    }

    /** What of this recipe is a favourite. */
    private static List<ItemStack> kept(Tab tab, int i) {
        List<Saved.Favourite> all = ViewerClient.OVERLAY.saved().favourites.stream().filter(f -> f.recipe() != null && tab.id.equals(f.tab())).toList();
        if (all.isEmpty()) return List.of();
        Way way = tab.read(i);
        return way == null ? List.of() : all.stream().filter(f -> ClientBook.book().shown(f.recipe()).equals(way.id())).map(Saved.Favourite::stack).toList();
    }

    /** The favourites changed. */
    void again() {
        lay();
    }

    static void open(Kind<?> kind) {
        open(new Look(NOTHING, kind, null, true));
    }

    static void open(Source.Topic topic, boolean uses) {
        open(new Look(NOTHING, null, topic, uses));
    }

    @Nullable Screen parent() {
        return parent;
    }

    @Nullable TreeScreen from() {
        return from;
    }

    /** R or U on something of a page that is neither item nor liquid. */
    boolean look(double mx, double my, boolean uses) {
        Source.Live live = liveAt(mx, my);
        return live != null && live.look(mx, my, uses);
    }

    private static void open(Look look) {
        Minecraft mc = Minecraft.getInstance();
        ViewerClient.OVERLAY.looked(look.ask.stack());
        if (mc.gui.screen() instanceof RecipeScreen r) {
            if (r.look.same(look)) return;
            r.back.push(r.look);
            r.look = look;
            r.answer();
        } else if (mc.gui.screen() instanceof TreeScreen t) mc.gui.setScreen(new RecipeScreen(t.parent(), t, look));
        else over(new RecipeScreen(mc.gui.screen(), null, look));
    }

    /** Opens a screen over a container's. Closing the inventory's clears the result of its small grid on this side only; the menu stays open, so it is put back. */
    static void over(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        var menu = mc.gui.screen() instanceof AbstractContainerScreen<?> c && c.getMenu() instanceof InventoryMenu m ? m : null;
        ItemStack result = menu == null ? ItemStack.EMPTY : menu.getResultSlot().getItem().copy();
        mc.gui.setScreen(screen);
        if (!result.isEmpty()) menu.getResultSlot().set(result);
    }

    @Override
    protected void init() {
        answer();
    }

    void bookChanged() {
        answer();
    }

    /** Looks up the tabs. */
    private void answer() {
        Book book = ClientBook.book();
        widest = WIDTH;
        highest = Math.min(MOST, height - 56);
        if (look.kind != null) {
            tabs = book.kinds().stream().filter(k -> k.id().equals(look.kind.id())).findFirst().map(k -> tabs(book.all(k), List.of())).orElse(List.of());   // by id: a new book has new kinds
            icon = new Draw.Icon(look.kind.icon());
        } else if (look.topic != null) {
            hasRecipes = look.topic.both() && !topic(book, look.topic, false).isEmpty();
            hasUses = look.topic.both() && !topic(book, look.topic, true).isEmpty();
            tabs = topic(book, look.topic, look.uses);
            icon = new Draw.Icon(ItemStack.EMPTY);
        } else {
            List<Tab> recipes = tabs(sorted(book, look.ask), ViewerClient.find(look.ask, false)), uses = tabs(book.uses(look.ask), ViewerClient.find(look.ask, true));
            hasRecipes = !recipes.isEmpty();
            hasUses = !uses.isEmpty();
            tabs = look.uses ? uses : recipes;
            size(look.uses ? recipes : uses);
            icon = new Draw.Icon(look.ask.stack());
        }
        size(tabs);
        held = null;
        tabFrom = new Component[tabs.size()];
        mixed = new boolean[tabs.size()];
        named = new boolean[tabs.size()];
        for (int i = 0; i < tabFrom.length; i++) {
            named[i] = named(tabs.get(i));
            int[] recipes = tabs.get(i).own;
            if (recipes.length == 0) continue;
            Page.From from = page(recipes[0]).extra().from();
            if (from == null) continue;
            String name = from.title().getString();
            mixed[i] = look.uses && tabs.get(i).kind != null && tabs.get(i).kind.id().equals(Builds.ID);   // what a block helps to build, not what it is built from
            mixed[i] |= from.title() == from.name();   // a name alone does not say what is done there: the tab's own title stays
            mixed[i] |= !look.uses && !page(recipes[0]).isListed() && FindKinds.opens(ClientBook.book().recipe(recipes[0]));   // the name is there to be clicked
            for (int r = 1; r < Math.min(recipes.length, 200) && !mixed[i]; r++) {
                Page.From other = page(recipes[r]).extra().from();
                mixed[i] = other == null || !other.title().getString().equals(name);
            }
            if (!mixed[i]) tabFrom[i] = from.title();
        }
        look.tab = Math.clamp(look.tab, 0, Math.max(0, tabs.size() - 1));
        fit();
        lay();
    }

    private boolean named(Tab tab) {
        if (look.kind != null || look.topic != null || tab.count() == 0 || tab.recipe(0).live() != null) return false;
        return tab.stations.stream().noneMatch(look.ask::is) && tab.page(0).slots().stream().noneMatch(look.ask::in);
    }

    /** Makes the window large enough for the recipes of each of these tabs, so it keeps its size when another is opened. */
    private void size(List<Tab> tabs) {
        for (Tab t : tabs) if (t.count() > 0) widest = Math.max(widest, needs(t.page(0)));
        for (Tab t : tabs) {
            if (!t.more.isEmpty()) higher(tall(t.page(t.own.length), lines(t.page(t.own.length))));
            for (int r : t.own) higher(ClientBook.book().height(r) + t.under(ClientBook.book().height(r)) + (ClientBook.book().texts(r) == 0 ? 0 : 3 + ClientBook.book().texts(r) * line()));
        }
    }

    /** Makes the window only as high as the fullest of its tabs needs. */
    private void fit() {
        if (ViewerClient.OVERLAY.saved().large) return;
        int room = highest - HEAD - FOOT - AROUND, used = 0, machines = 0;
        Book book = ClientBook.book();
        for (Tab t : tabs) {   // without making a page: most things have a tab that fills it
            long all = 0;
            for (int n = 0; n < t.own.length && all <= room; n++) all += book.height(t.own[n]) + t.under(book.height(t.own[n])) + (n == 0 ? 0 : book.isListed(t.own[n]) ? 1 : GAP);
            if (all > room) return;
        }
        for (int i = 0; i < tabs.size() && used < room; i++) {
            Tab t = tabs.get(i);
            if (t.count() * 9L > room) return;
            measure(t, mixed[i]);
            used = Math.max(used, Places.together(t.high, t.gap, room) + (named[i] ? NAMED - HEAD : 0));
            machines = Math.max(machines, t.stations.size());
        }
        highest = Math.min(highest, Math.max(Math.max(LEAST, used + HEAD + FOOT + AROUND), machines < 2 ? 0 : machines * Places.CELL + 16));   // the machines in one column
    }

    /** How wide the window must be for this page, with room for the buttons beside it. */
    private int needs(Page p) {
        boolean found = !p.slots().isEmpty() && p.slots().stream().allMatch(s -> s.role() == Slot.Role.OUT);   // nothing to make it of, so no buttons
        return p.width() + (p.isListed() ? 16 : found ? 20 : 20 + PLUS);
    }

    /** A single recipe that is higher than usual. */
    private void higher(int used) {
        if (used > highest - NAMED - PAGER - FOOT - AROUND) highest = Math.max(highest, Math.min(height - 30, used + NAMED + PAGER + FOOT + AROUND + 2));
    }

    /** Ways to make it, in each tab the usual one first. */
    private static List<Book.Tab> sorted(Book book, Ask ask) {
        List<Book.Tab> all = book.recipes(ask);
        if (all.stream().allMatch(t -> t.recipes().length < 2)) return all;
        Way way = MyTrees.ways().usual(Thing.of(ask));
        int usual = way != null && MyTrees.ways().from(way) instanceof Ways.Place p ? p.recipe() : -1;
        return all.stream().map(t -> new Book.Tab(t.kind(), book.usualFirst(t.recipes(), usual))).toList();
    }

    private static List<Tab> topic(Book book, Source.Topic topic, boolean uses) {
        List<Source.Found> found;
        try {
            found = topic.find().find(uses);
        } catch (RuntimeException | LinkageError e) {
            Viewer.LOG.error("{} could not be looked up", topic.key(), e);
            found = List.of();
        }
        List<Book.Tab> own = new ArrayList<>();
        for (Identifier id : topic.kinds()) book.kinds().stream().filter(k -> k.id().equals(id)).findFirst().ifPresent(k -> own.addAll(book.all(k)));
        return tabs(own, own.isEmpty() ? found : found.stream().filter(f -> !ClientBook.isDirect(f.id().getNamespace())).toList());   // a mod's own kinds are not taken from its JEI pages again
    }

    /** Lays out the recipes from the first one shown. */
    private void lay() {
        if (onLook != look || onTab != look.tab || onFirst != look.first) {   // not when it is only laid out again
            since = Util.getMillis();
            slid = 0;
        }
        over = 0;
        head = tabs.isEmpty() || named[look.tab] ? NAMED : HEAD;
        if (onLook != look || onTab != look.tab) firstTab = Math.clamp(firstTab, Math.max(0, look.tab - TABS + 1), look.tab);   // else the player may have turned to other tabs
        onLook = look;
        onTab = look.tab;
        onFirst = look.first;
        firstTab = Math.min(firstTab, Math.max(0, tabs.size() - TABS));
        wide = widest;
        if (tabs.isEmpty()) {
            left = (width - wide) / 2;
            stations = new Draw.Icon[0];
            side = Places.Side.NONE;
            paged = false;
            shown = List.of();
            high = look.both() && (hasRecipes || hasUses) ? highest : 100;
            top = (height - high) / 2 + 12;
            starts = new int[]{0};
            page = 0;
            return;
        }
        Tab tab = tabs.get(look.tab);
        stations = tab.stations.stream().map(Draw.Icon::new).toArray(Draw.Icon[]::new);
        look.first = Math.clamp(look.first, 0, Math.max(0, tab.count() - 1));
        int room = highest - head - FOOT - AROUND;
        List<Page> pages = new ArrayList<>();
        List<Filler.Offer> offers = new ArrayList<>();
        List<Way> ways = new ArrayList<>();
        boolean buttons = false;
        List<List<FormattedCharSequence>> lines = new ArrayList<>();
        measure(tab, mixed[look.tab]);
        starts = Places.starts(tab.high, tab.gap, room);
        paged = starts.length > 1;
        if (paged) starts = Places.starts(tab.high, tab.gap, room -= PAGER);   // the line with the arrows takes room too
        page = Arrays.binarySearch(starts, look.first);
        if (page < 0) page = -page - 2;   // the page it is on
        look.first = starts[page];
        int used = 0;
        for (int i = look.first; i < (page + 1 < starts.length ? starts[page + 1] : tab.count()); i++) {
            Page p = tab.page(i);
            pages.add(p);
            lines.add(lines(p));
            used += rise(p, mixed[look.tab]) + tall(p, lines.getLast()) + (i < tab.own.length ? tab.under(p.height()) : 0) + (i > look.first ? gap(p) : 0);
        }
        for (int n = 0; n < pages.size(); n++) {
            Filler.Offer offer = parent instanceof AbstractContainerScreen<?> c ? ViewerClient.offer(c, tab.kind, tab.key(look.first + n), tab.recipe(look.first + n)) : null;
            Way way = look.kind != null || look.topic != null || !ViewerClient.OVERLAY.saved().treeButton ? null : tab.way(look.first + n, look.ask, look.uses);
            offers.add(offer);
            ways.add(way);
            buttons |= offer != null || way != null;
            wide = widest = Math.max(widest, needs(pages.get(n)));
        }
        if (used > room) higher(used);
        high = highest;
        left = (width - wide) / 2;
        top = (height - high) / 2 + 12;
        side = stations.length < 2 ? Places.Side.NONE : Places.Side.of(stations.length, left, high);
        int usual = head + (paged ? PAGER : 0) + FRAME + 1, lowest = high - FOOT - 2 - FRAME - used, broad = 0;
        int y = top + Math.max(head + (paged ? PAGER : 0) + (pages.getFirst().isListed() ? 2 : FRAME), Math.min(usual, lowest));   // from the top, on every tab
        over = Math.max(0, used + 2 * FRAME - (high - FOOT - 2 - (paged ? head + PAGER : head)));
        slid = Math.min(slid, over);
        if (over > 0) y = top + (paged ? head + PAGER : head) + FRAME - slid;
        for (Page p : pages) broad = Math.max(broad, p.width());
        int x = left + (wide - broad - tab.empty - (buttons ? PLUS : 0)) / 2;   // what is really there stands in the middle, arrow under arrow
        List<Shown> all = new ArrayList<>();
        for (int n = 0; n < pages.size(); n++) {
            Page p = pages.get(n);
            y += rise(p, mixed[look.tab]);
            Shown one = show(tab, look.first + n, x, y, lines.get(n), offers.get(n), ways.get(n), kept(tab, look.first + n));
            if (one.live != null) one.live.place(x, y);
            all.add(one);
            y += tall(p, lines.get(n)) + one.under + gap(p);
        }
        shown = all;
    }

    private Shown show(Tab tab, int i, int x, int y, List<FormattedCharSequence> lines, Filler.@Nullable Offer offer, @Nullable Way way, List<ItemStack> kept) {
        Page p = tab.page(i);
        Draw.Icon[][] icons = new Draw.Icon[p.slots().size()][];
        int[] fixed = new int[icons.length];
        for (int s = 0; s < icons.length; s++) {
            Slot slot = p.slots().get(s);
            icons[s] = slot.items().stream().map(Draw.Icon::new).toArray(Draw.Icon[]::new);
            fixed[s] = look.kind != null || look.topic != null || (slot.role() == Slot.Role.OUT) == look.uses ? -1 : asked(slot);
        }
        Object own = tab.own(i);
        ItemStack job = FindKinds.job(own);
        return new Shown(p, tab.recipe(i).live(), own == null ? List.of() : ViewerClient.painters(tab.kind.id()), own, x, y, icons, fixed, lines, offer, way, tab.pace(i), own == null ? 0 : tab.under(p.height()), kept, name(p, mixed[look.tab]), job.isEmpty() ? null : new Draw.Icon(job));
    }

    /** How high each recipe of a tab is with its texts, and what is between it and the one before. */
    private void measure(Tab tab, boolean mixed) {
        if (tab.high != null && tab.highFor == widest) return;
        int all = tab.count(), own = tab.own.length, i = own;
        tab.high = new int[all];
        tab.gap = new int[all];
        tab.highFor = widest;
        tab.empty = all == 0 || own > 0 && !ViewerClient.painters(tab.kind.id()).isEmpty() ? 0 : 127;
        Book book = ClientBook.book();
        for (int n = 0; n < own; n++) {
            int texts = book.texts(tab.own[n]);
            boolean look = mixed || texts > 0 && own <= 500;   // a text may take several lines; of very many, one is assumed
            tab.high[n] = tab.under(book.height(tab.own[n])) + (look ? rise(page(tab.own[n]), mixed) + tall(page(tab.own[n]), lines(page(tab.own[n]))) : book.height(tab.own[n]) + (texts == 0 ? 0 : 3 + texts * line()));
            tab.gap[n] = book.isListed(tab.own[n]) ? 1 : GAP;
            tab.empty = Math.min(tab.empty, book.empty(tab.own[n]));
        }
        for (Source.Found f : tab.more) {
            if (f.count() == 0) continue;
            boolean each = tab.recipe(i).live() == null && f.count() <= 500;   // another viewer's pages of one kind are all as high as the first
            for (int n = 0; n < f.count(); n++) {
                Page p = tab.page(each ? i + n : i);
                tab.high[i + n] = rise(p, mixed) + tall(p, lines(p));
                tab.gap[i + n] = gap(p);
                tab.empty = Math.min(tab.empty, tab.recipe(i).live() == null ? Places.empty(p) : 0);
            }
            i += f.count();
        }
    }

    private static Page page(int recipe) {
        Page p = ClientBook.book().page(recipe);
        return p != null ? p : new Page(0, 0, List.of(), -1, 0, 0, null, List.of());
    }

    /** Which choice of a slot is the thing asked for. */
    private int asked(Slot slot) {
        if (look.ask.stack().isEmpty()) return -1;
        for (int i = 0; i < slot.items().size(); i++) if (slot.items().get(i).is(look.ask.stack().getItem())) return i;
        return -1;
    }

    /** Between this and the next: room for the frames around both, none in a list. */
    private static int gap(Page p) {
        return p.isListed() ? 1 : GAP;
    }

    private List<FormattedCharSequence> lines(Page p) {
        List<FormattedCharSequence> all = new ArrayList<>();
        for (Component c : p.lines()) all.addAll(font.split(c, (int) ((widest - 24) / Draw.small())));
        return all;
    }

    /** The mob, block or dimension this recipe is about, written over it if each one of a tab has another. */
    private static @Nullable Component name(Page p, boolean mixed) {
        return mixed && !p.isListed() && p.extra().from() != null ? p.extra().from().name() : null;
    }

    /** The room that name takes. */
    private static int rise(Page p, boolean mixed) {
        return name(p, mixed) == null ? 0 : NAME;
    }

    private static int line() {
        return (int) Math.ceil(9 * Draw.small()) + 1;
    }

    /** How much of a page its small table takes; the texts stand over it. */
    private static int table(Page p) {
        return p.isListed() || p.extra().rows().isEmpty() ? 0 : 7 + p.extra().rows().size() * Page.ROW;
    }

    private static int tall(Page p, List<FormattedCharSequence> lines) {
        return p.height() + (lines.isEmpty() ? 0 : 3 + lines.size() * line());
    }

    // ---- drawing ----

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        int mx = g.mouseX(), my = g.mouseY();
        long now = Util.getMillis();
        for (int i = firstTab; i < Math.min(tabs.size(), firstTab + TABS); i++) if (i != look.tab) tab(g, i, false, now);
        side(g, mx, my, now);
        Draw.panel(g, left, top, wide, high);
        if (look.tab >= firstTab && look.tab < Math.min(tabs.size(), firstTab + TABS)) tab(g, look.tab, true, now);
        if (firstTab > 0) Draw.turn(g, left - 15, top - 18, false, true, onTabArrow(mx, my) < 0);
        if (firstTab + TABS < tabs.size()) Draw.turn(g, left + wide + 2, top - 18, true, true, onTabArrow(mx, my) > 0);

        head(g, mx, my, now);
        pager(g, mx, my);
        boolean on = seen(my);
        int px = on ? mx : -9999, py = on ? my : -9999;   // what is hidden can not be hovered
        if (over > 0) {
            g.enableScissor(left + 3, first(), left + wide - 3, top + high - FOOT);
            int length = top + high - FOOT - first() - 2, bar = Math.max(12, length * length / (length + over)), at = first() + 1 + (length - bar) * slid / over;
            g.fill(left + wide - 6, at, left + wide - 4, at + bar, 0xFF8B8B8B);
        }
        for (Shown s : shown) if (!s.page.isListed()) Draw.frame(g, left + 7, s.from() - FRAME, wide - 14, s.y - s.from() + tall(s.page, s.lines) + s.under + 2 * FRAME);
        for (int i = 0; i < shown.size(); i++) {
            if (shown.get(i).page.isListed() && (look.first + i) % 2 == 0) g.fill(shown.get(i).x, shown.get(i).y, shown.get(i).x + Page.LIST_W, shown.get(i).y + Page.LIST_ROW, Draw.STRIPE);
            Shown s = shown.get(i);
            if (s.name != null) name(g, s, px, py);
            recipe(g, s, px, py, now);
        }
        if (over > 0) g.disableScissor();
        if (tabs.isEmpty() && look.both()) {
            var none = font.split(Component.translatable(unsent() ? "vexi.no_server" : look.uses ? "vexi.no_uses" : "vexi.no_recipes"), wide - 20);
            for (int i = 0; i < none.size(); i++) g.text(font, none.get(i), left + (wide - font.width(none.get(i))) / 2, top + 55 - none.size() * 5 + i * 10, 0xFF6A6A6A, false);
        }
        foot(g, mx, my);
        if (tabAt(mx, my) >= 0) g.setTooltipForNextFrame(font, tabs.get(tabAt(mx, my)).title, mx, my);
    }

    /** Where a recipe's name begins and how wide it is, with the block of its job before it. */
    private int[] nameAt(Shown s) {
        int job = s.job == null ? 0 : 19, w = Math.min(font.width(plain(s.name)), wide - 24 - job);
        return new int[]{left + (wide - w + job) / 2, w};
    }

    private boolean onName(Shown s, double mx, double my) {
        if (!s.opens() || my < s.from() - 2 || my >= s.from() + 11) return false;
        int[] at = nameAt(s);
        return mx >= at[0] - 2 && mx < at[0] + at[1] + 2;
    }

    private boolean onJob(Shown s, double mx, double my) {
        return s.job != null && over(mx, my, nameAt(s)[0] - 19, s.from() - 4, 16);
    }

    private void name(GuiGraphicsExtractor g, Shown s, int mx, int my) {
        int[] at = nameAt(s);
        boolean on = onName(s, mx, my);
        Draw.line(g, font, plain(s.name), at[0], s.from(), at[1], on ? 0xFF000000 : Draw.TEXT);
        if (s.opens()) g.fill(at[0], s.from() + 9, at[0] + at[1], s.from() + 10, on ? 0xFF000000 : Draw.MID);
        if (on && ViewerClient.OVERLAY.saved().hints) g.setTooltipForNextFrame(font, Component.translatable("vexi.click_inside"), mx, my);
        if (s.job == null) return;
        s.job.draw(g, at[0] - 19, s.from() - 4, 0);
        if (onJob(s, mx, my)) g.setComponentTooltipForNextFrame(font, Draw.tooltip(s.job.stack), mx, my);
    }

    /** Whether the server has no VEXI: it only sends the recipes some mod asks for. */
    private boolean unsent() {
        return minecraft.player != null && !ClientLoader.hears(com.ak.vexi.net.FillGrid.TYPE);
    }

    private void tab(GuiGraphicsExtractor g, int i, boolean on, long now) {
        int x = left + 6 + (i - firstTab) * TAB, y = top - (on ? 25 : 23), k = 0xFF000000, c = on ? Draw.PANEL : 0xFFA3A3A3, light = on ? Draw.LIGHT : 0xFFC4C4C4;
        g.fill(x + 1, y, x + 23, y + 1, k);
        g.fill(x, y + 1, x + 1, top + 1, k);
        g.fill(x + 23, y + 1, x + 24, top + 1, k);
        g.fill(x + 1, y + 1, x + 23, on ? top + 4 : top, c);
        g.fill(x + 1, y + 1, x + 22, y + 2, light);
        g.fill(x + 1, y + 1, x + 2, on ? top + 2 : top, light);
        if (on) g.fill(x + 22, y + 2, x + 23, top + 1, Draw.DARK);
        tabs.get(i).draw(g, x + 4, y + 4, now);
    }

    private void head(GuiGraphicsExtractor g, int mx, int my, long now) {
        if (head == HEAD) {
            Tab on = tabs.get(look.tab);
            Component name = look.kind != null ? look.kind.title() : look.topic != null && !look.topic.both() && look.topic.title() != null ? look.topic.title() : tabFrom[look.tab] != null ? tabFrom[look.tab]
                    : on.kind != null || on.stations.isEmpty() ? on.title : on.stations.getFirst().getHoverName();
            line(g, name, Math.max(left + 8, left + (wide - font.width(plain(name))) / 2), top + 7, Draw.TEXT);
            return;
        }
        g.fill(left + 7, top + NAMED - 3, left + wide - 7, top + NAMED - 2, Draw.LINE);   // sets the thing apart from its recipes
        Tab on = tabs.isEmpty() ? null : tabs.get(look.tab);
        if (look.topic != null) {
            if (look.topic.picture() != null) look.topic.picture().draw(g, left + 8, top + 7);
            else if (on != null) on.draw(g, left + 8, top + 7, now);
        } else if (look.ask.stuff() != null) Draw.stuff(g, look.ask.stuff(), left + 8, top + 7, now);
        else if (icon.stack.isEmpty() && look.kind == null) Draw.content(g, font, Slot.fluid(Slot.Role.SHOWN, new net.neoforged.neoforge.fluids.FluidStack(look.ask.fluid(), 1)).marked(Component.empty(), Component.empty()), null, left + 8, top + 7, now);
        else icon.draw(g, left + 8, top + 7, now);
        Component name = look.topic != null ? look.topic.title() != null ? look.topic.title() : on != null ? on.title : Component.empty() : look.kind != null ? look.kind.title() : look.ask.stuff() != null ? look.ask.stuff().name() : icon.stack.isEmpty() ? Loader.name(look.ask.fluid()) : icon.stack.getHoverName();
        line(g, name, left + 28, top + 7, Draw.TEXT);
        Component under = null;
        if (look.kind != null) under = tabs.isEmpty() ? null : count(tabs.getFirst());
        else if (look.topic != null && look.topic.title() == null) under = on == null ? null : count(on);
        else if (on != null) {
            Tab k = on;
            under = tabFrom[look.tab] != null ? tabFrom[look.tab] : k.stations.isEmpty() ? k.title : look.uses && look.topic == null && !icon.stack.isEmpty() && k.stations.stream().anyMatch(s -> s.is(icon.stack.getItem())) ? Component.translatable("vexi.makes") : Component.translatable(look.uses ? "vexi.used_in" : "vexi.made_in", k.kind == null ? k.stations.getFirst().getHoverName() : k.title);
        }
        if (under != null) line(g, under, left + 28, top + 18, 0xFF6A6A6A);
    }

    private static Component count(Tab tab) {
        return tab.count() == 1 ? Component.translatable("vexi.count_one") : Component.translatable("vexi.count", tab.count());
    }

    /** The machines that can do it, in a panel at the window's left. One alone is named in the window already. */
    private void side(GuiGraphicsExtractor g, int mx, int my, long now) {
        if (side.columns() == 0) return;
        int px = left - side.width(), py = top + SIDE;
        Draw.panel(g, px, py, side.width() + 6, side.height());   // the window covers its right edge
        int on = side.at(mx - px, my - py);
        for (int i = 0; i < side.shown(); i++) {
            int x = px + 5 + i / side.rows() * Places.CELL, y = py + 5 + i % side.rows() * Places.CELL;
            Draw.slot(g, x - 1, y - 1, Places.CELL);
            if (i == on) {
                g.fill(x, y, x + 16, y + 16, Draw.HOVER);
                ItemStack stack = stations[i].stack;
                Draw.show(g, font, stack, speed(stack).map(s -> Draw.tooltip(stack, s)).orElseGet(() -> Draw.tooltip(stack)), mx, my);
            }
            stations[i].draw(g, x, y, now);
        }
        int more = stations.length - side.shown();
        if (more == 0) return;
        Component text = Component.literal("+" + more);
        g.text(font, text, px + 5 + side.shown() / side.rows() * Places.CELL + (16 - font.width(text)) / 2, py + 9 + side.shown() % side.rows() * Places.CELL, 0xFF6A6A6A, false);
        if (on == side.shown()) g.setComponentTooltipForNextFrame(font, java.util.Arrays.stream(stations).skip(side.shown()).map(s -> s.stack.getHoverName()).toList(), mx, my);
    }

    /** What a machine gets to at full speed, for its tooltip; only with a single recipe on the page, as nobody could tell which one it is for. */
    private Optional<Component> speed(ItemStack machine) {
        Pace.Row row = shown.size() == 1 ? shown.getFirst().pace.of(machine) : null;
        if (row == null) return Optional.empty();
        return Optional.of(Component.empty().append(row.time().copy().withStyle(ChatFormatting.WHITE)).append("   ").append(row.takes().copy().withStyle(ChatFormatting.GRAY)));
    }

    /** Where the window ends. */
    int bottom() {
        return top + high;
    }

    /** Where the machines are, for what stands beside the window; null for nowhere. */
    @Nullable Area side() {
        return side.columns() == 0 ? null : new Area(left - side.width(), top + SIDE, side.width(), side.height());
    }

    private void line(GuiGraphicsExtractor g, Component text, int x, int y, int colour) {
        Draw.line(g, font, plain(text), x, y, left + wide - 8 - x, colour);
    }

    /** Without colours of its own: names are often bright, made for dark tooltips, and can not be read on the light window. */
    private static Component plain(Component text) {
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        text.visitUnbounded((style, part) -> {
            out.append(Component.literal(part.replaceAll("\u00a7[0-9a-fA-F]", "")).withStyle(style.withColor((net.minecraft.network.chat.TextColor) null)));
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return out;
    }

    private void recipe(GuiGraphicsExtractor g, Shown s, int mx, int my, long now) {
        Page p = s.page;
        if (s.live != null) live(g, s, mx, my);
        paint(g, s, (painter, page) -> painter.behind(g, page), mx, my);
        for (Page.Part part : p.extra().parts()) {
            Draw.part(g, font, part, s.x, s.y, now);
            if (part instanceof Page.Part.Hover(var area, var tip) && area.has(mx - s.x, my - s.y)) g.setComponentTooltipForNextFrame(font, tip, mx, my);   // a slot on it says its own after this
        }
        if (p.arrowX() >= 0) {
            int x = s.x + p.arrowX(), y = s.y + p.arrowY();
            Draw.arrow(g, x, y, p.ticks() > 0 && ViewerClient.OVERLAY.saved().arrows ? Pace.fill(now - since, p.ticks(), Page.ARROW_W) : 0);
            if (p.ticks() > 0) {
                var time = Pace.time(p.ticks()).getVisualOrderText();
                Draw.smallText(g, font, time, x + (Page.ARROW_W - font.width(time) * Draw.small()) / 2, y + Page.ARROW_H + 1, 0xFF6A6A6A, false);
            }
            if (s.pace.power() != null) {
                var power = s.pace.power().getVisualOrderText();
                Draw.smallText(g, font, power, x + (Page.ARROW_W - font.width(power) * Draw.small()) / 2, y + Page.ARROW_H + 1 + line(), 0xFF6A6A6A, false);
            }
            if (!s.pace.rows().isEmpty() && mx >= x && my >= y && mx < x + Page.ARROW_W && my < y + Page.ARROW_H + 1 + (s.pace.power() == null ? 1 : 2) * line()) {
                List<Either<FormattedText, TooltipComponent>> tip = new ArrayList<>();
                if (p.arrowNote() != null) tip.add(Either.left(p.arrowNote()));
                tip.add(Either.left(Component.translatable("vexi.pace").withStyle(ChatFormatting.GRAY)));
                tip.add(Either.right(new PaceTip.Of(s.pace.rows())));
                ClientLoader.show(g, font, tip, ItemStack.EMPTY, mx, my);
            }
            float note = p.arrowNote() == GameKinds.ANY_ORDER ? font.width(p.arrowNote()) * Draw.small() : 99;
            if (note <= 35) Draw.smallText(g, font, p.arrowNote().getVisualOrderText(), x + (Page.ARROW_W - note) / 2, y + Page.ARROW_H + 1, 0xFF6A6A6A, false);   // between the grid and what it makes
            else if (p.arrowNote() != null && s.pace.rows().isEmpty() && mx >= x && my >= y && mx < x + Page.ARROW_W && my < y + Page.ARROW_H) g.setTooltipForNextFrame(font, p.arrowNote(), mx, my);
        }
        boolean onPlus = s.offer != null && over(mx, my, s.plusX(), s.plusY(), 13);
        boolean[] missing = onPlus && !s.offer.can() && s.offer.own() == null ? wrong(p, s.offer) : null;
        for (int i = 0; i < p.slots().size(); i++) {
            Slot slot = p.slots().get(i);
            int x = s.x + slot.x(), y = s.y + slot.y(), in = slot.big() ? 5 : 1;
            if (!slot.bare()) Draw.slot(g, x, y, slot.size());
            if (missing != null && missing[i]) g.fill(x + 1, y + 1, x + slot.size() - 1, y + slot.size() - 1, 0x80C03030);
            Draw.Icon item = choice(s, i, now);
            Draw.content(g, font, slot, item, x + in, y + in, now);
            if (!slot.isEmpty() && over(mx, my, x, y, slot.size())) {
                g.nextStratum();
                g.fill(x + 1, y + 1, x + slot.size() - 1, y + slot.size() - 1, Draw.HOVER);
                tip(g, s, slot, item, mx, my);
            }
        }
        many(g, s);
        stars(g, s);
        extra(g, s, mx, my);
        paint(g, s, (painter, page) -> painter.over(g, page), mx, my);
        for (int i = 0; i < s.lines.size(); i++) {
            float w = font.width(s.lines.get(i)) * Draw.small();
            Draw.smallText(g, font, s.lines.get(i), left + (wide - w) / 2, s.y + p.height() - table(p) + s.under + 4 + i * line(), 0xFF6A6A6A, false);
        }
        if (s.way != null) {
            boolean on = over(mx, my, s.plusX(), s.treeY(), 13);
            Draw.tree(g, s.plusX(), s.treeY(), on);
            if (on) g.setTooltipForNextFrame(font, Component.translatable("vexi.tree.with"), mx, my);
        }
        if (s.offer != null) {
            Draw.plus(g, s.plusX(), s.plusY(), s.offer.can(), onPlus);
            Filler.Own own = s.offer.own();
            if (own != null && own.tint() != 0) g.fill(s.plusX(), s.plusY(), s.plusX() + 13, s.plusY() + 13, own.tint());
            if (!onPlus) return;
            List<Component> tip = new ArrayList<>(List.of(s.offer.tip()));
            if (own != null) {
                tip.addAll(own.more());
                marks(g, s, own, mx, my);
            }
            g.setComponentTooltipForNextFrame(font, tip, mx, my);
        }
    }

    /** The small + on slots that take one of several things. */
    private static void many(GuiGraphicsExtractor g, Shown s) {
        boolean first = true;
        for (Slot slot : s.page.slots()) {
            if (slot.role() != Slot.Role.IN && slot.role() != Slot.Role.KEPT || slot.items().size() < 2) continue;
            if (first) g.nextStratum();   // over the items
            first = false;
            int in = slot.big() ? 5 : 1;
            Draw.many(g, s.x + slot.x() + in, s.y + slot.y() + in - (slot.mark() != null || slot.count() > 1 ? 10 : 0));   // a number has the lower corner
        }
    }

    /** On what a favourite recipe makes; beside a page that draws itself. */
    private static void stars(GuiGraphicsExtractor g, Shown s) {
        if (s.kept.isEmpty()) return;
        g.nextStratum();
        if (s.live != null) Draw.star(g, s.plusX() + 3, (s.offer != null || s.way == null ? s.plusY() : s.treeY()) - 10);
        else for (Slot slot : s.page.slots()) if (slot.role() == Slot.Role.OUT && slot.items().stream().anyMatch(o -> s.kept.stream().anyMatch(k -> ItemStack.isSameItemSameComponents(o, k)))) Draw.star(g, s.x + slot.x() + 1, s.y + slot.y() + 1);
    }

    /** Another mod draws here: what goes wrong stays here. */
    private void live(GuiGraphicsExtractor g, Shown s, int mx, int my) {
        if (broken.contains(s.live)) return;
        Matrix3x2f before = new Matrix3x2f(g.pose());
        try {
            List<Area> solid = new ArrayList<>(s.live.solid());
            if (s.offer != null || s.way != null) solid.add(new Area(s.plusX(), s.offer != null ? s.plusY() : s.treeY(), 13, s.offer != null && s.way != null ? 29 : 13));
            Fit.within(left + 9, left + wide - 9, s.live, solid, () -> s.live.draw(g, mx, my));
            if (s.on(mx, my)) s.live.tip(g, mx, my);
        } catch (RuntimeException | LinkageError e) {
            g.pose().set(before);
            broken.add(s.live);
            Viewer.LOG.error("A recipe of {} can not be drawn", tabs.get(look.tab).title.getString(), e);
        }
    }

    /** A plugin draws here with code. */
    private static void paint(GuiGraphicsExtractor g, Shown s, java.util.function.BiConsumer<Painter, Painter.Shown> how, int mx, int my) {
        for (Painter painter : s.painters) {
            if (BROKEN.contains(painter)) continue;
            Matrix3x2f before = new Matrix3x2f(g.pose());
            try {
                how.accept(painter, s.painted(mx, my));
            } catch (RuntimeException | LinkageError e) {
                g.pose().set(before);
                broken(painter, e);
            }
        }
    }

    private static void broken(Painter painter, Throwable e) {
        BROKEN.add(painter);
        Viewer.LOG.error("{} failed, so it is not asked again", painter.getClass().getName(), e);
    }

    private static boolean painted(Shown s, double mx, double my, int button) {
        for (Painter painter : s.painters) if (!BROKEN.contains(painter)) try {
            if (painter.click(s.painted(mx, my), button == InputConstants.MOUSE_BUTTON_LEFT ? 0 : button == InputConstants.MOUSE_BUTTON_RIGHT ? 1 : button)) return true;
        } catch (RuntimeException | LinkageError e) {
            broken(painter, e);
        }
        return false;
    }

    /** Another mod marks what is missing. */
    private void marks(GuiGraphicsExtractor g, Shown s, Filler.Own own, int mx, int my) {
        if (marksFailed) return;
        Matrix3x2f before = new Matrix3x2f(g.pose());
        try {
            g.nextStratum();
            own.marks().draw(g, mx, my, s.x, s.y);
        } catch (RuntimeException | LinkageError e) {
            g.pose().set(before);
            marksFailed = true;
            Viewer.LOG.error("What is missing for a recipe of {} can not be marked", tabs.get(look.tab).title.getString(), e);
        }
    }

    /** Where the recipes begin if they are cut. */
    private int first() {
        return top + head + (paged ? PAGER : -1);
    }

    /** Whether what is at this height is not hidden by the head or the foot. */
    private boolean seen(double my) {
        return over == 0 || my >= first() && my < top + high - FOOT;
    }

    /** The recipe under the mouse that draws itself. */
    private Source.@Nullable Live liveAt(double mx, double my) {
        if (seen(my)) for (Shown s : shown) if (s.live != null && s.on(mx, my) && !broken.contains(s.live)) return s.live;
        return null;
    }

    /** The chart and the rows of a page that has them. */
    private void extra(GuiGraphicsExtractor g, Shown s, int mx, int my) {
        Page p = s.page;
        Page.Chart c = p.extra().chart();
        if (c != null) {
            Draw.chart(g, font, c, s.x, s.y);
            int in = Page.CHART_W - 4, at = mx - s.x - 2;
            if (at >= 0 && at < in && my >= s.y && my < s.y + Page.CHART_H) {
                g.fill(mx, s.y + 1, mx + 1, s.y + Page.CHART_H - 1, Draw.HOVER);
                List<Component> tip = new ArrayList<>(List.of(Component.translatable("vexi.height", c.bottom() + at * (c.top() - c.bottom()) / in)));
                c.tip().forEach(t -> tip.add(t.copy().withStyle(ChatFormatting.GRAY)));
                g.setComponentTooltipForNextFrame(font, tip, mx, my);
            }
        }
        List<Page.Row> rows = p.extra().rows();
        if (p.isListed()) {
            Page.Row r = rows.getFirst();
            boolean on = mx >= s.x && mx < s.x + p.width() && my >= s.y && my < s.y + p.height(), opens = on && FindKinds.opens(s.recipe);
            if (opens) g.fill(s.x, s.y, s.x + p.width(), s.y + p.height(), Draw.HOVER);
            int right = s.x + p.width() - 4, count = right - 31;
            Component text = r.name();
            int room = count - (r.count() == null ? 0 : font.width(r.count()) + 4) - s.x - 4;
            Draw.line(g, font, text, s.x + 4, s.y + 4, room, Draw.TEXT);
            if (r.count() != null) g.text(font, r.count(), count - font.width(r.count()), s.y + 4, Draw.SOFT, false);
            g.text(font, r.value(), right - font.width(r.value()), s.y + 4, Draw.TEXT, false);
            if (on) {
                List<Component> tip = new ArrayList<>(r.tip());
                if (opens && ViewerClient.OVERLAY.saved().hints) tip.add(Component.translatable("vexi.click_inside").withStyle(ChatFormatting.GRAY));
                g.setComponentTooltipForNextFrame(font, tip, mx, my);
            }
            return;
        }
        int names = 0, values = 0;
        for (Page.Row r : rows) {
            names = Math.max(names, font.width(r.name()));
            values = Math.max(values, font.width(r.value()) + (r.count() == null ? 0 : 34 - font.width(r.value()) + font.width(r.count())));
        }
        int broad = Math.min(wide - 24, Math.max(102, names + 10 + values)), x = left + (wide - broad) / 2, right = x + broad;
        for (int i = 0; i < rows.size(); i++) {
            Page.Row r = rows.get(i);
            int y = s.y + tall(p, s.lines) - (rows.size() - i) * Page.ROW + 2;
            Draw.line(g, font, r.name(), x, y, broad - values - 4, Draw.SOFT);
            g.text(font, r.value(), right - font.width(r.value()), y, Draw.TEXT, false);
            if (r.count() != null) g.text(font, r.count(), right - 34 - font.width(r.count()), y, Draw.SOFT, false);
        }
    }

    /** What stands in a slot now: the thing asked for if it can, else its choices one after another. */
    private static Draw.@Nullable Icon choice(Shown s, int slot, long now) {
        Draw.Icon[] all = s.icons[slot];
        return all.length == 0 ? null : all[s.fixed[slot] >= 0 ? s.fixed[slot] : (int) (now / 1000 % all.length)];
    }

    private void tip(GuiGraphicsExtractor g, Shown of, Slot slot, Draw.@Nullable Icon item, int mx, int my) {
        List<Component> extra = new ArrayList<>();
        if (item == null) {
            String amount = String.format(java.util.Locale.ROOT, "%,d", slot.count());
            if (slot.stuff() == null) extra.add(Component.translatable("vexi.amount", amount).withStyle(ChatFormatting.GRAY));
            else if (slot.amount() > 0) extra.add(Component.literal((amount + " " + slot.stuff().unit()).strip()).withStyle(ChatFormatting.GRAY));
        } else if (slot.role() == Slot.Role.IN || slot.role() == Slot.Role.KEPT) {
            int have = have(slot);
            extra.add(have > 0 ? Component.translatable("vexi.have", have).withStyle(ChatFormatting.GREEN) : Component.translatable("vexi.have_none").withStyle(ChatFormatting.GRAY));
        }
        if (slot.items().size() > 1) extra.add(Component.translatable("vexi.any_of", slot.items().size()).withStyle(ChatFormatting.GRAY));
        if (slot.role() == Slot.Role.KEPT && slot.note() == null) extra.add(Component.translatable("vexi.kept").withStyle(ChatFormatting.GRAY));
        if (slot.note() != null) extra.add(slot.note().copy().withStyle(ChatFormatting.GRAY));
        if (item != null && slot.role() == Slot.Role.OUT && ViewerClient.OVERLAY.saved().hints && !ViewerClient.FAVOURITE.isUnbound() && of.page.extra().from() == null)
            extra.add(Component.translatable(of.kept.stream().anyMatch(k -> ItemStack.isSameItemSameComponents(k, item.stack)) ? "vexi.recipe.forget" : "vexi.recipe.keep", ViewerClient.FAVOURITE.getTranslatedKeyMessage()).withStyle(ChatFormatting.GRAY));
        ResourceKey<Recipe<?>> id = slot.role() == Slot.Role.OUT && ViewerClient.OVERLAY.saved().ids ? tabs.get(look.tab).key(look.first + shown.indexOf(of)) : null;
        if (id != null) extra.add(Component.literal(id.identifier().toString()).withStyle(ChatFormatting.DARK_GRAY));
        if (item == null) g.setComponentTooltipForNextFrame(font, Draw.tooltip(Ask.of(slot, ItemStack.EMPTY), slot.stuff() != null ? slot.stuff().name() : slot.fluid().getHoverName(), extra), mx, my);
        else Draw.show(g, font, item.stack, Draw.tooltip(item.stack, extra.toArray(Component[]::new)), mx, my);
    }

    /** Everything the player has that fits the slot. */
    private int have(Slot slot) {
        int n = 0;
        var inventory = minecraft.player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack s = inventory.getItem(i);
            if (!s.isEmpty() && slot.items().stream().anyMatch(c -> c.is(s.getItem()))) n += s.getCount();
        }
        return n;
    }

    /** Which slots keep the + from working. */
    private boolean[] wrong(Page p, Filler.Offer offer) {
        if (offer.wrong() == null) return missing(p);
        boolean[] wrong = new boolean[p.slots().size()];
        for (int i = 0; i < wrong.length; i++) wrong[i] = offer.wrong().test(p.slots().get(i));
        return wrong;
    }

    /** Which slots what the player carries does not reach. */
    private boolean[] missing(Page p) {
        var inventory = minecraft.player.getInventory();
        int[] rest = new int[inventory.getContainerSize()];
        for (int i = 0; i < rest.length; i++) rest[i] = inventory.getItem(i).getCount();
        boolean[] missing = new boolean[p.slots().size()];
        for (int s = 0; s < missing.length; s++) {
            Slot slot = p.slots().get(s);
            if (slot.role() != Slot.Role.IN || slot.items().isEmpty()) continue;
            int need = slot.items().getFirst().getCount();
            for (int i = 0; i < rest.length && need > 0; i++) {
                ItemStack in = inventory.getItem(i);
                if (rest[i] == 0 || slot.items().stream().noneMatch(c -> c.is(in.getItem()))) continue;
                int take = Math.min(need, rest[i]);
                rest[i] -= take;
                need -= take;
            }
            missing[s] = need > 0;
        }
        return missing;
    }

    private void foot(GuiGraphicsExtractor g, int mx, int my) {
        g.fill(left + 7, top + high - FOOT, left + wide - 7, top + high - FOOT + 1, Draw.LINE);
        int y = top + high - 15;
        if (look.both()) for (int i = 0; i < words(); i++) {
            boolean on = i < 2 && look.uses == (i == 1), any = i == 1 ? hasUses : hasRecipes;
            Component word = word(i);
            int x = wordX(i), w = font.width(word);
            g.text(font, word, x, y, on ? Draw.TEXT : !any ? 0xFFABABAB : wordAt(mx, my) == i ? 0xFF606060 : Draw.MID, false);
            if (on) g.fill(x, y + 9, x + w - 1, y + 10, Draw.TEXT);
        }
    }

    /** Which page this is, between two arrows that stay where they are. */
    private void pager(GuiGraphicsExtractor g, int mx, int my) {
        if (!paged) return;
        int on = pagerAt(mx, my), y = top + head + 2;
        boolean before = page > 0, after = page + 1 < starts.length;
        Draw.turn(g, left + 7, y - 3, false, before, on < 0);
        Draw.turn(g, left + wide - 20, y - 3, true, after, on > 0);
        Component text = Component.translatable("vexi.page", page + 1, starts.length);
        g.text(font, text, left + (wide - font.width(text)) / 2, y, 0xFF6A6A6A, false);
    }

    /** -1 on the arrow back, 1 on the one forward, else 0. */
    private int pagerAt(double mx, double my) {
        if (!paged || my < top + head - 1 || my >= top + head + 12) return 0;
        return mx >= left + 7 && mx < left + 20 ? -1 : mx >= left + wide - 20 && mx < left + wide - 7 ? 1 : 0;
    }

    private static Component word(int i) {
        return Component.translatable(i == 0 ? "vexi.recipes" : i == 1 ? "vexi.uses" : "vexi.tree");
    }

    /** Recipes, Uses, and Tree for an item or a liquid. */
    private int words() {
        return look.topic == null ? 3 : 2;
    }

    private int wordX(int i) {
        int x = left + 10;
        for (int n = 0; n < i; n++) x += font.width(word(n)) + (words() > 2 ? 8 : 10);
        return x;
    }

    // ---- listening ----

    private static boolean over(double mx, double my, int x, int y, int size) {
        return mx >= x && my >= y && mx < x + size && my < y + size;
    }

    private int tabAt(double mx, double my) {
        if (my < top - 25 || my >= top) return -1;
        int i = Math.floorDiv((int) Math.floor(mx) - left - 6, TAB);
        return i < 0 || i >= TABS || firstTab + i >= tabs.size() || (mx - left - 6) % TAB >= 24 ? -1 : firstTab + i;
    }

    private int onTabArrow(double mx, double my) {
        if (my < top - 18 || my >= top - 5) return 0;
        return firstTab > 0 && mx >= left - 15 && mx < left - 2 ? -1 : firstTab + TABS < tabs.size() && mx >= left + wide + 2 && mx < left + wide + 15 ? 1 : 0;
    }

    private int wordAt(double mx, double my) {
        if (!look.both() || my < top + high - 18 || my >= top + high - 3) return -1;
        for (int i = 0; i < words(); i++) if (mx >= wordX(i) - 3 && mx < wordX(i) + font.width(word(i)) + 3) return i;
        return -1;
    }

    /** The window's width, for what stands beside it. */
    int wide() {
        return wide;
    }

    @Nullable Ask under(double mx, double my) {
        long now = Util.getMillis();
        if (seen(my)) for (Shown s : shown)
            for (int i = 0; i < s.page.slots().size(); i++) {
                Slot slot = s.page.slots().get(i);
                if (slot.isEmpty() || !over(mx, my, s.x + slot.x(), s.y + slot.y(), slot.size())) continue;
                Draw.Icon item = choice(s, i, now);
                return Ask.of(slot, item == null ? ItemStack.EMPTY : item.stack);
            }
        if (seen(my)) for (Shown s : shown) if (onJob(s, mx, my)) return Ask.of(s.job.stack);
        Source.Live live = liveAt(mx, my);
        if (live != null) return live.under(mx, my);
        int machine = mx < left ? side.at(mx - left + side.width(), my - top - SIDE) : -1;
        if (machine >= 0) return machine < side.shown() ? Ask.of(stations[machine].stack) : null;
        int t = tabAt(mx, my);
        if (t >= 0 && !tabs.get(t).stations.isEmpty()) return Ask.of(tabs.get(t).stations.getFirst());
        return head == NAMED && over(mx, my, left + 8, top + 7, 16) && look.kind == null && look.topic == null ? look.ask : null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        double mx = e.x(), my = e.y();
        int t = tabAt(mx, my), arrow = onTabArrow(mx, my), word = wordAt(mx, my);
        if (t >= 0) {
            if (t != look.tab) click();
            choose(t);
            return true;
        }
        if (arrow != 0) {
            firstTab = Math.clamp(firstTab + arrow * TABS, 0, Math.max(0, tabs.size() - TABS));
            click();
            return true;
        }
        if (word == 2) {
            if (hasRecipes) {
                click();
                TreeScreen.open(Thing.of(look.ask));
            }
            return true;
        }
        if (word >= 0) {
            if (look.uses != (word == 1)) {
                click();
                look.uses = word == 1;
                look.tab = look.first = firstTab = 0;
                answer();
            }
            return true;
        }
        int way = pagerAt(mx, my);
        if (way != 0) return turn(way);
        if (seen(my)) for (Shown s : shown) if (s.offer != null && over(mx, my, s.plusX(), s.plusY(), 13)) {
            if (s.offer.can()) {
                click();
                try {
                    s.offer.run().accept(e.hasShiftDown());
                } catch (RuntimeException | LinkageError problem) {
                    Viewer.LOG.error("The + of a recipe of {} failed", tabs.get(look.tab).title.getString(), problem);
                }
                onClose();
            }
            return true;
        }
        if (seen(my)) for (Shown s : shown) if (s.way != null && over(mx, my, s.plusX(), s.treeY(), 13)) {
            click();
            TreeScreen.open(look.uses ? Tab.made(s.page) : Thing.of(look.ask), s.way.id());
            return true;
        }
        Source.Live live = liveAt(mx, my);
        if (live != null && live.press(mx, my, InputConstants.Type.MOUSE.getOrCreate(e.button()), e, true)) {
            held = live;
            return true;
        }
        if (seen(my)) for (Shown s : shown) if (s.on(mx, my) && under(mx, my) == null && painted(s, mx, my, e.button())) return true;
        if (seen(my) && e.button() == InputConstants.MOUSE_BUTTON_LEFT) for (Shown s : shown) if ((s.page.isListed() ? s.on(mx, my) : onName(s, mx, my)) && FindKinds.inside(s.recipe) instanceof FindKinds.Inside all) {
            click();
            open(Inside.topic(all, font, Math.max(54, Math.min(MOST, height - 56) - HEAD - FOOT - AROUND - PAGER)), false);
            return true;
        }
        Ask under = under(mx, my);
        if (under != null && !under.isEmpty() && (e.button() == InputConstants.MOUSE_BUTTON_LEFT || e.button() == InputConstants.MOUSE_BUTTON_RIGHT)) {
            open(under, e.button() == InputConstants.MOUSE_BUTTON_RIGHT);
            return true;
        }
        if (live != null && (e.button() == InputConstants.MOUSE_BUTTON_LEFT || e.button() == InputConstants.MOUSE_BUTTON_RIGHT) && live.look(mx, my, e.button() == InputConstants.MOUSE_BUTTON_RIGHT)) return true;
        return super.mouseClicked(e, twice);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        Source.Live live = held;
        held = null;
        return live != null && live.press(e.x(), e.y(), InputConstants.Type.MOUSE.getOrCreate(e.button()), e, false) || super.mouseReleased(e);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        return held != null && held.drag(e.x(), e.y(), InputConstants.Type.MOUSE.getOrCreate(e.button()), dx, dy) || super.mouseDragged(e, dx, dy);
    }

    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
    }

    private void choose(int tab) {
        if (tab == look.tab) return;
        look.tab = tab;
        look.first = 0;
        lay();
    }

    /** To the next page, or the one before. */
    private boolean turn(int way) {
        if (tabs.isEmpty()) return false;
        if (page + way < 0 || page + way >= starts.length) return true;
        look.first = starts[page + way];
        lay();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (dy == 0 || mx < left - 13 || mx >= left + wide + 13) return super.mouseScrolled(mx, my, dx, dy);
        Source.Live live = liveAt(mx, my);
        if (live != null && live.scroll(mx, my, dx, dy)) return true;   // a long text on the page
        int way = dy > 0 ? -1 : 1;
        if (my >= top && over > 0 && (way < 0 ? slid > 0 : slid < over)) {   // first the rest of this recipe
            slid = Math.clamp(slid + way * 20, 0, over);
            lay();
            return true;
        }
        if (my >= top) return turn(way);
        if (!tabs.isEmpty()) choose(Math.clamp(look.tab + way, 0, tabs.size() - 1));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == InputConstants.KEY_BACKSPACE) {
            if (back.isEmpty() && from != null) minecraft.gui.setScreen(from);
            else if (back.isEmpty()) onClose();
            else {
                look = back.pop();
                answer();
            }
            return true;
        }
        if (Keys.is(minecraft.options.keyInventory, InputConstants.getKey(e))) {
            onClose();
            return true;
        }
        double mx = minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()), my = minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
        Source.Live live = liveAt(mx, my);
        return live != null && live.press(mx, my, InputConstants.getKey(e), e, true) || super.keyPressed(e);
    }

    @Override
    public void tick() {
        for (Shown s : shown) if (s.live != null && !broken.contains(s.live)) s.live.tick();
        var player = minecraft.player;
        if (player == null || !player.isAlive()) minecraft.gui.setScreen(null);
        else if (parent instanceof AbstractContainerScreen<?> c && c.getMenu() != player.containerMenu) minecraft.gui.setScreen(null);   // the server closed the chest
        else if (++ticks % 20 == 0) lay();   // what the player carries may have changed, and with it the +
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean isInGameUi() {
        return true;
    }

    @Override
    public Component getNarrationMessage() {
        return CommonComponents.joinForNarration(getTitle(), look.kind != null ? look.kind.title() : look.ask.stack().getHoverName());
    }
}
