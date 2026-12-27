package com.ak.vexi.client;

import com.ak.vexi.api.client.Source;
import com.ak.vexi.api.client.Filler;
import com.ak.vexi.api.client.Painter;
import com.ak.vexi.Viewer;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.Ask;
import com.ak.vexi.book.Book;
import com.ak.vexi.book.Builds;
import com.ak.vexi.tree.Thing;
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
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import com.mojang.blaze3d.platform.InputConstants;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The recipe window: a tab for each way to make the thing, its recipes below one another, and the words Recipes and Uses at the foot.
 * Only the recipes on screen are worked out; the window goes back to the screen it was opened from.
 */
final class RecipeScreen extends Screen {
    static final int WIDTH = 190;
    private static final int TABS = 7, TAB = 26, MOST = 246, FOOT = 21, GAP = 10, STATIONS = 9, PLUS = 21;   // the + with the room before it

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
        final Component title;
        final List<ItemStack> stations;
        private final Draw.Icon icon;
        private final Source.@Nullable Picture picture;
        private final int[] own;
        private final List<Source.Found> more = new ArrayList<>();
        private final Map<Integer, Source.Made> made = new LinkedHashMap<>(16, 0.75F, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Integer, Source.Made> eldest) {
                return size() > KEEP;
            }
        };

        Tab(Kind<?> kind, int[] own) {
            this.kind = kind;
            title = kind.title();
            stations = kind.stations();
            icon = new Draw.Icon(kind.icon());
            picture = null;
            this.own = own;
        }

        Tab(Source.Found found) {
            kind = null;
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

        /** The recipe as its kind knows it, or null for a source's. */
        @Nullable Object own(int i) {
            return i < own.length ? ClientBook.book().recipe(own[i]) : null;
        }

        void draw(GuiGraphicsExtractor g, int x, int y, long now) {
            if (picture != null) picture.draw(g, x, y);
            else icon.draw(g, x, y, now);
        }
    }

    /** The viewer's tabs with what the sources add to them, and the sources' own behind. */
    private static List<Tab> tabs(List<Book.Tab> own, List<Source.Found> found) {
        Map<Identifier, Tab> all = new LinkedHashMap<>();
        for (Book.Tab t : own) {
            int[] recipes = t.recipes();
            for (Source.Found f : found) if (f.id().equals(t.kind().id()) && !f.hidden().isEmpty()) recipes = Arrays.stream(recipes).filter(i -> !f.hidden().contains(ClientBook.book().key(i))).toArray();
            all.put(t.kind().id(), new Tab(t.kind(), recipes));
        }
        for (Source.Found f : found) {
            Tab there = all.get(f.id());
            if (there != null) there.more.add(f);
            else if (f.count() > 0) all.put(f.id(), new Tab(f));
        }
        return all.values().stream().filter(t -> t.count() > 0).toList();
    }

    /** One recipe on screen. icons: every choice of every slot. fixed: the choice that was asked for, -1 to go through them all. */
    private record Shown(Page page, Source.@Nullable Live live, List<Painter> painters, @Nullable Object recipe, int x, int y, Draw.Icon[][] icons, int[] fixed, List<FormattedCharSequence> lines, Filler.@Nullable Offer offer) {
        int plusX() {
            return x + page.width() + 8;
        }

        int plusY() {
            return y + (page.height() - 13) / 2;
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
    private int firstTab, left, top, high, head, last;
    /** Wider than usual when another mod's page needs it. */
    private int wide = WIDTH;
    private List<Shown> shown = List.of();
    private Draw.Icon icon = new Draw.Icon(ItemStack.EMPTY);
    private Draw.Icon[] stations = {};
    /** A recipe that took a mouse button, until it comes up again. */
    private Source.@Nullable Live held;
    /** Those that failed to draw themselves: not tried again. */
    private final Set<Source.Live> broken = new HashSet<>();
    private static final Set<Painter> BROKEN = new HashSet<>();
    private boolean marksFailed;
    /** What each tab says under the thing's name, if it is not its kind; and whether its pages are from different places, so each must say from which. */
    private Component[] tabFrom = {};
    private boolean[] mixed = {};
    private int ticks;

    private RecipeScreen(@Nullable Screen parent, @Nullable TreeScreen from, Look look) {
        super(Component.translatable("vexi.recipes"));
        this.parent = parent;
        this.from = from;
        this.look = look;
    }

    static void open(Ask ask, boolean uses) {
        if (!ask.isEmpty()) open(new Look(ask, null, null, uses));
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
        if (mc.screen instanceof RecipeScreen r) {
            if (r.look.same(look)) return;
            r.back.push(r.look);
            r.look = look;
            r.answer();
        } else if (mc.screen instanceof TreeScreen t) mc.setScreen(new RecipeScreen(t.parent(), t, look));
        else over(new RecipeScreen(mc.screen, null, look));
    }

    /** Opens a screen over a container's. Closing the inventory's clears the result of its small grid on this side only; the menu stays open, so it is put back. */
    static void over(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        var menu = mc.screen instanceof AbstractContainerScreen<?> c && c.getMenu() instanceof InventoryMenu m ? m : null;
        ItemStack result = menu == null ? ItemStack.EMPTY : menu.getResultSlot().getItem().copy();
        mc.setScreen(screen);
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
        if (look.kind != null) {
            tabs = book.kinds().stream().filter(k -> k.id().equals(look.kind.id())).findFirst().map(k -> tabs(book.all(k), List.of())).orElse(List.of());   // by id: a new book has new kinds
            icon = new Draw.Icon(look.kind.icon());
        } else if (look.topic != null) {
            hasRecipes = look.topic.both() && !topic(book, look.topic, false).isEmpty();
            hasUses = look.topic.both() && !topic(book, look.topic, true).isEmpty();
            tabs = topic(book, look.topic, look.uses);
            icon = new Draw.Icon(ItemStack.EMPTY);
        } else {
            List<Tab> recipes = tabs(book.recipes(look.ask), ViewerClient.find(look.ask, false)), uses = tabs(book.uses(look.ask), ViewerClient.find(look.ask, true));
            hasRecipes = !recipes.isEmpty();
            hasUses = !uses.isEmpty();
            tabs = look.uses ? uses : recipes;
            icon = new Draw.Icon(look.ask.stack());
        }
        held = null;
        tabFrom = new Component[tabs.size()];
        mixed = new boolean[tabs.size()];
        for (int i = 0; i < tabFrom.length; i++) {
            int[] recipes = tabs.get(i).own;
            if (recipes.length == 0) continue;
            Page.From from = page(recipes[0]).extra().from();
            if (from == null) continue;
            String name = from.title().getString();
            mixed[i] = look.uses && tabs.get(i).kind != null && tabs.get(i).kind.id().equals(Builds.ID);   // what a block helps to build, not what it is built from
            for (int r = 1; r < Math.min(recipes.length, 200) && !mixed[i]; r++) {
                Page.From other = page(recipes[r]).extra().from();
                mixed[i] = other == null || !other.title().getString().equals(name);
            }
            if (!mixed[i]) tabFrom[i] = from.title();
        }
        look.tab = Math.clamp(look.tab, 0, Math.max(0, tabs.size() - 1));
        lay();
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
        firstTab = Math.clamp(firstTab, Math.max(0, look.tab - TABS + 1), look.tab);
        firstTab = Math.min(firstTab, Math.max(0, tabs.size() - TABS));
        int most = Math.min(MOST, height - 56);
        if (tabs.isEmpty()) {
            wide = WIDTH;
            left = (width - wide) / 2;
            stations = new Draw.Icon[0];
            shown = List.of();
            head = 30;
            high = 100;
            top = (height - high) / 2 + 11;
            last = 0;
            return;
        }
        Tab tab = tabs.get(look.tab);
        stations = tab.stations.stream().map(Draw.Icon::new).toArray(Draw.Icon[]::new);
        head = stations.length > 1 ? 50 : 30;
        look.first = Math.clamp(look.first, 0, Math.max(0, tab.count() - 1));
        int room = most - head - FOOT - 8;
        List<Page> pages = new ArrayList<>();
        List<Filler.Offer> offers = new ArrayList<>();
        List<List<FormattedCharSequence>> lines = new ArrayList<>();
        int used = 0, i = look.first;
        for (; i < tab.count(); i++) {
            Page p = tab.page(i);
            List<FormattedCharSequence> l = lines(p);
            int h = tall(p, l);
            if (!pages.isEmpty() && used + gap(p) + h > room) break;
            used += h + (pages.isEmpty() ? 0 : gap(p));
            pages.add(p);
            lines.add(l);
        }
        last = i;
        wide = WIDTH;
        for (int n = 0; n < pages.size(); n++) {
            Filler.Offer offer = parent instanceof AbstractContainerScreen<?> c ? ViewerClient.offer(c, tab.kind, tab.key(look.first + n), tab.recipe(look.first + n)) : null;
            offers.add(offer);
            wide = Math.max(wide, pages.get(n).width() + (offer == null ? 16 : 16 + PLUS));
        }
        left = (width - wide) / 2;
        boolean whole = look.first == 0 && last == tab.count();
        high = whole ? Math.clamp(used + head + FOOT + 12, 100, most) : most;   // the same height on every page of a long list
        if (used > room) high = Math.max(high, Math.min(height - 40, used + head + FOOT + 12));   // a single one that is higher than usual
        top = (height - high) / 2 + 11;
        int y = top + head + (pages.getFirst().isListed() ? 4 : Math.max(2, (high - head - FOOT - used) / 2));
        List<Shown> all = new ArrayList<>();
        for (int n = 0; n < pages.size(); n++) {
            Page p = pages.get(n);
            Filler.Offer offer = offers.get(n);
            int x = left + (wide - p.width() - (offer == null ? 0 : PLUS)) / 2;
            Draw.Icon[][] icons = new Draw.Icon[p.slots().size()][];
            int[] fixed = new int[icons.length];
            for (int s = 0; s < icons.length; s++) {
                Slot slot = p.slots().get(s);
                icons[s] = slot.items().stream().map(Draw.Icon::new).toArray(Draw.Icon[]::new);
                fixed[s] = look.kind != null || look.topic != null || (slot.role() == Slot.Role.OUT) == look.uses ? -1 : asked(slot);
            }
            Source.Live live = tab.recipe(look.first + n).live();
            if (live != null) live.place(x, y);
            Object own = tab.own(look.first + n);
            all.add(new Shown(p, live, own == null ? List.of() : ViewerClient.painters(tab.kind.id()), own, x, y, icons, fixed, lines.get(n), offer));
            y += tall(p, lines.get(n)) + gap(p);
        }
        shown = all;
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

    /** Between this and the next. */
    private static int gap(Page p) {
        return p.isListed() ? 1 : GAP;
    }

    private List<FormattedCharSequence> lines(Page p) {
        List<FormattedCharSequence> all = new ArrayList<>();
        if (mixed[look.tab] && !p.isListed() && p.extra().from() != null) all.addAll(font.split(p.extra().from().name(), (int) ((wide - 24) / Draw.small())));
        for (Component c : p.lines()) all.addAll(font.split(c, (int) ((wide - 24) / Draw.small())));
        return all;
    }

    private static int line() {
        return (int) Math.ceil(9 * Draw.small()) + 1;
    }

    private static int tall(Page p, List<FormattedCharSequence> lines) {
        return p.height() + (lines.isEmpty() ? 0 : 3 + lines.size() * line());
    }

    // ---- drawing ----

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float a) {
        super.extractRenderState(g, mx, my, a);
        long now = Util.getMillis();
        for (int i = firstTab; i < Math.min(tabs.size(), firstTab + TABS); i++) if (i != look.tab) tab(g, i, false, now);
        Draw.panel(g, left, top, wide, high);
        if (!tabs.isEmpty()) tab(g, look.tab, true, now);
        if (firstTab > 0) g.text(font, "<", left - 9, top - 13, onTabArrow(mx, my) < 0 ? Draw.WHITE : 0xFFA8A8A8);
        if (firstTab + TABS < tabs.size()) g.text(font, ">", left + wide + 4, top - 13, onTabArrow(mx, my) > 0 ? Draw.WHITE : 0xFFA8A8A8);

        head(g, mx, my, now);
        for (int i = 0; i < shown.size(); i++) {
            if (shown.get(i).page.isListed() && (look.first + i) % 2 == 0) g.fill(shown.get(i).x, shown.get(i).y, shown.get(i).x + Page.LIST_W, shown.get(i).y + Page.LIST_ROW, Draw.STRIPE);
            recipe(g, shown.get(i), mx, my, now);
        }
        if (tabs.isEmpty() && look.both()) {
            Component none = Component.translatable(look.uses ? "vexi.no_uses" : "vexi.no_recipes");
            g.text(font, none, left + (wide - font.width(none)) / 2, top + 50, 0xFF6A6A6A, false);
        }
        foot(g, mx, my);
        if (tabAt(mx, my) >= 0) g.setTooltipForNextFrame(font, tabs.get(tabAt(mx, my)).title, mx, my);
    }

    private void tab(GuiGraphicsExtractor g, int i, boolean on, long now) {
        int x = left + 6 + (i - firstTab) * TAB, y = top - (on ? 22 : 20), k = 0xFF000000, c = on ? Draw.PANEL : 0xFFA3A3A3, light = on ? Draw.LIGHT : 0xFFC4C4C4;
        g.fill(x + 1, y, x + 23, y + 1, k);
        g.fill(x, y + 1, x + 1, top + 1, k);
        g.fill(x + 23, y + 1, x + 24, top + 1, k);
        g.fill(x + 1, y + 1, x + 23, on ? top + 4 : top, c);
        g.fill(x + 1, y + 1, x + 22, y + 2, light);
        g.fill(x + 1, y + 1, x + 2, on ? top + 2 : top, light);
        if (on) g.fill(x + 22, y + 2, x + 23, top + 1, Draw.DARK);
        tabs.get(i).draw(g, x + 4, y + 3, now);
    }

    private void head(GuiGraphicsExtractor g, int mx, int my, long now) {
        Tab on = tabs.isEmpty() ? null : tabs.get(look.tab);
        if (look.topic != null) {
            if (look.topic.picture() != null) look.topic.picture().draw(g, left + 8, top + 7);
            else if (on != null) on.draw(g, left + 8, top + 7, now);
        } else if (look.ask.stuff() != null) Draw.stuff(g, look.ask.stuff(), left + 8, top + 7, now);
        else if (icon.stack.isEmpty() && look.kind == null) Draw.content(g, font, Slot.fluid(Slot.Role.SHOWN, new net.neoforged.neoforge.fluids.FluidStack(look.ask.fluid(), 1)).marked(Component.empty(), Component.empty()), null, left + 8, top + 7, now);
        else icon.draw(g, left + 8, top + 7, now);
        Component name = look.topic != null ? look.topic.title() != null ? look.topic.title() : on != null ? on.title : Component.empty() : look.kind != null ? look.kind.title() : look.ask.stuff() != null ? look.ask.stuff().name() : icon.stack.isEmpty() ? look.ask.fluid().getFluidType().getDescription() : icon.stack.getHoverName();
        line(g, name, left + 28, top + 7, Draw.TEXT);
        Component under = null;
        if (look.kind != null) under = tabs.isEmpty() ? null : Component.translatable("vexi.count", tabs.getFirst().count());
        else if (look.topic != null && look.topic.title() == null) under = on == null ? null : Component.translatable("vexi.count", on.count());
        else if (on != null) {
            Tab k = on;
            under = tabFrom[look.tab] != null ? tabFrom[look.tab] : k.stations.isEmpty() ? k.title : Component.translatable(look.uses ? "vexi.used_in" : "vexi.made_in", k.kind == null ? k.stations.getFirst().getHoverName() : k.title);
        }
        if (under != null) line(g, under, left + 28, top + 18, 0xFF6A6A6A);
        if (stations.length < 2) return;
        int n = stations.length > STATIONS ? STATIONS - 1 : stations.length;
        for (int i = 0; i < n; i++) {
            int x = left + 9 + i * 19, y = top + 30;
            if (over(mx, my, x, y, 16)) {
                g.fill(x, y, x + 16, y + 16, 0xFFE3E3E3);
                Draw.show(g, font, stations[i].stack, Draw.tooltip(stations[i].stack), mx, my);
            }
            stations[i].draw(g, x, y, now);
        }
        if (n < stations.length) {
            int x = left + 9 + n * 19;
            g.text(font, "+" + (stations.length - n), x + 1, top + 34, 0xFF6A6A6A, false);
            if (over(mx, my, x, top + 30, 16)) g.setComponentTooltipForNextFrame(font, java.util.Arrays.stream(stations).skip(n).map(s -> s.stack.getHoverName()).toList(), mx, my);
        }
    }

    /** One line that ends in dots if it is too long. */
    private void line(GuiGraphicsExtractor g, Component text, int x, int y, int colour) {
        int room = left + wide - 8 - x;
        if (font.width(text) <= room) g.text(font, text, x, y, colour, false);
        else g.text(font, font.plainSubstrByWidth(text.getString(), room - font.width("...")) + "...", x, y, colour, false);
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
            Draw.arrow(g, x, y);
            if (p.ticks() > 0) {
                var time = seconds(p.ticks()).getVisualOrderText();
                Draw.smallText(g, font, time, x + (Page.ARROW_W - font.width(time) * Draw.small()) / 2, y + Page.ARROW_H + 1, 0xFF6A6A6A, false);
            }
            if (p.arrowNote() != null && mx >= x && my >= y && mx < x + Page.ARROW_W && my < y + Page.ARROW_H) g.setTooltipForNextFrame(font, p.arrowNote(), mx, my);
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
                tip(g, slot, item, mx, my);
            }
        }
        extra(g, s, mx, my);
        paint(g, s, (painter, page) -> painter.over(g, page), mx, my);
        for (int i = 0; i < s.lines.size(); i++) {
            float w = font.width(s.lines.get(i)) * Draw.small();
            Draw.smallText(g, font, s.lines.get(i), left + (wide - w) / 2, s.y + p.height() + 4 + i * line(), 0xFF6A6A6A, false);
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

    /** Another mod draws here: what goes wrong stays here. */
    private void live(GuiGraphicsExtractor g, Shown s, int mx, int my) {
        if (broken.contains(s.live)) return;
        Matrix3x2f before = new Matrix3x2f(g.pose());
        try {
            Fit.within(left + 6, left + wide - 6, () -> s.live.draw(g, mx, my));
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
            if (painter.click(s.painted(mx, my), button)) return true;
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

    /** The recipe under the mouse that draws itself. */
    private Source.@Nullable Live liveAt(double mx, double my) {
        for (Shown s : shown) if (s.live != null && s.on(mx, my) && !broken.contains(s.live)) return s.live;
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
            int right = s.x + p.width() - 4, count = right - 31;
            Component text = r.name();
            int room = count - (r.count() == null ? 0 : font.width(r.count()) + 4) - s.x - 4;
            g.text(font, font.width(text) <= room ? text : Component.literal(font.plainSubstrByWidth(text.getString(), room - font.width("...")) + "..."), s.x + 4, s.y + 4, Draw.TEXT, false);
            if (r.count() != null) g.text(font, r.count(), count - font.width(r.count()), s.y + 4, Draw.SOFT, false);
            g.text(font, r.value(), right - font.width(r.value()), s.y + 4, Draw.TEXT, false);
            if (mx >= s.x && mx < s.x + p.width() && my >= s.y && my < s.y + p.height()) g.setComponentTooltipForNextFrame(font, r.tip(), mx, my);
            return;
        }
        for (int i = 0; i < rows.size(); i++) {
            Page.Row r = rows.get(i);
            int y = s.y + p.height() - (rows.size() - i) * Page.ROW + 2, x = left + 44, right = left + 146;
            g.text(font, r.name(), x, y, Draw.SOFT, false);
            g.text(font, r.value(), right - font.width(r.value()), y, Draw.TEXT, false);
            if (r.count() != null) g.text(font, r.count(), right - 34 - font.width(r.count()), y, Draw.SOFT, false);
        }
    }

    private static Component seconds(int ticks) {
        return ticks < 2400 ? Component.translatable("vexi.seconds", ticks % 20 == 0 ? String.valueOf(ticks / 20) : String.format(java.util.Locale.ROOT, "%.1f", ticks / 20.0))
                : Component.translatable("vexi.minutes", ticks % 1200 == 0 ? String.valueOf(ticks / 1200) : String.format(java.util.Locale.ROOT, "%.1f", ticks / 1200.0));
    }

    /** What stands in a slot now: the thing asked for if it can, else its choices one after another. */
    private static Draw.@Nullable Icon choice(Shown s, int slot, long now) {
        Draw.Icon[] all = s.icons[slot];
        return all.length == 0 ? null : all[s.fixed[slot] >= 0 ? s.fixed[slot] : (int) (now / 1000 % all.length)];
    }

    private void tip(GuiGraphicsExtractor g, Slot slot, Draw.@Nullable Icon item, int mx, int my) {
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
        if (tabs.isEmpty()) return;
        int all = tabs.get(look.tab).count();
        if (look.first == 0 && last == all) return;
        String text = pager();
        int x = left + wide - 10 - font.width(text);
        g.text(font, text, x, y, Draw.TEXT, false);
        g.text(font, "<", x, y, look.first == 0 ? 0xFFABABAB : Draw.TEXT, false);
        g.text(font, ">", x + font.width(text) - font.width(">"), y, last == all ? 0xFFABABAB : Draw.TEXT, false);
    }

    private String pager() {
        int from = look.first + 1;
        int all = tabs.get(look.tab).count(), room = wide - 20 - (look.both() ? wordX(words() - 1) + font.width(word(words() - 1)) + 6 - left - 10 : 0);
        String text = "<  " + (from == last ? from : from + "-" + last) + " / " + all + "  >";
        if (font.width(text) > room) text = "< " + from + " / " + all + " >";   // beside three words there is less room
        return font.width(text) > room ? "< " + from + " >" : text;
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
        if (my < top - 22 || my >= top) return -1;
        int i = Math.floorDiv((int) Math.floor(mx) - left - 6, TAB);
        return i < 0 || i >= TABS || firstTab + i >= tabs.size() || (mx - left - 6) % TAB >= 24 ? -1 : firstTab + i;
    }

    private int onTabArrow(double mx, double my) {
        if (my < top - 20 || my >= top) return 0;
        return firstTab > 0 && mx >= left - 13 && mx < left ? -1 : firstTab + TABS < tabs.size() && mx >= left + wide && mx < left + wide + 13 ? 1 : 0;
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
        for (Shown s : shown)
            for (int i = 0; i < s.page.slots().size(); i++) {
                Slot slot = s.page.slots().get(i);
                if (slot.isEmpty() || !over(mx, my, s.x + slot.x(), s.y + slot.y(), slot.size())) continue;
                Draw.Icon item = choice(s, i, now);
                return Ask.of(slot, item == null ? ItemStack.EMPTY : item.stack);
            }
        Source.Live live = liveAt(mx, my);
        if (live != null) return live.under(mx, my);
        for (int i = 0; i < Math.min(stations.length, STATIONS); i++) if (stations.length > 1 && over(mx, my, left + 9 + i * 19, top + 30, 16)) return Ask.of(stations[i].stack);
        int t = tabAt(mx, my);
        if (t >= 0 && !tabs.get(t).stations.isEmpty()) return Ask.of(tabs.get(t).stations.getFirst());
        return over(mx, my, left + 8, top + 7, 16) && look.kind == null && look.topic == null ? look.ask : null;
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
                look.tab = look.first = 0;
                answer();
            }
            return true;
        }
        if (!tabs.isEmpty() && my >= top + high - 18 && my < top + high - 3 && !(look.first == 0 && last == tabs.get(look.tab).count())) {
            int w = font.width(pager()), x = left + wide - 10 - w;
            if (mx >= x - 4 && mx < x + 12) return turn(-1);
            if (mx >= x + w - 12 && mx < x + w + 4) return turn(1);
        }
        for (Shown s : shown) if (s.offer != null && over(mx, my, s.plusX(), s.plusY(), 13)) {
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
        Source.Live live = liveAt(mx, my);
        if (live != null && live.press(mx, my, InputConstants.Type.MOUSE.getOrCreate(e.button()), e, true)) {
            held = live;
            return true;
        }
        for (Shown s : shown) if (s.on(mx, my) && under(mx, my) == null && painted(s, mx, my, e.button())) return true;
        Ask under = under(mx, my);
        if (under != null && !under.isEmpty() && (e.button() == 0 || e.button() == 1)) {
            open(under, e.button() == 1);
            return true;
        }
        if (live != null && (e.button() == 0 || e.button() == 1) && live.look(mx, my, e.button() == 1)) return true;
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
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private void choose(int tab) {
        if (tab == look.tab) return;
        look.tab = tab;
        look.first = 0;
        lay();
    }

    /** The recipes after those shown, or as many before them as fit. */
    private boolean turn(int way) {
        if (tabs.isEmpty()) return false;
        Tab all = tabs.get(look.tab);
        if (way > 0) {
            if (last >= all.count()) return true;
            look.first = last;
        } else {
            if (look.first == 0) return true;
            int room = Math.min(MOST, height - 56) - head - FOOT - 8, first = look.first, used = -gap(all.page(first - 1));
            while (first > 0) {
                Page p = all.page(first - 1);
                used += gap(p) + tall(p, lines(p));
                if (used > room && first < look.first) break;
                first--;
            }
            look.first = first;
        }
        lay();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (dy == 0 || mx < left - 13 || mx >= left + wide + 13) return super.mouseScrolled(mx, my, dx, dy);
        Source.Live live = liveAt(mx, my);
        if (live != null && live.scroll(mx, my, dx, dy)) return true;   // a long text on the page
        int way = dy > 0 ? -1 : 1;
        if (my >= top) return turn(way);
        if (!tabs.isEmpty()) choose(Math.clamp(look.tab + way, 0, tabs.size() - 1));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == InputConstants.KEY_BACKSPACE) {
            if (back.isEmpty() && from != null) minecraft.setScreen(from);
            else if (back.isEmpty()) onClose();
            else {
                look = back.pop();
                answer();
            }
            return true;
        }
        if (minecraft.options.keyInventory.isActiveAndMatches(InputConstants.getKey(e))) {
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
        if (player == null || !player.isAlive()) minecraft.setScreen(null);
        else if (parent instanceof AbstractContainerScreen<?> c && c.getMenu() != player.containerMenu) minecraft.setScreen(null);   // the server closed the chest
        else if (++ticks % 20 == 0) lay();   // what the player carries may have changed, and with it the +
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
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
