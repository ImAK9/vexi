package com.ak.vexi.client;

import com.ak.vexi.api.Area;
import com.ak.vexi.api.client.Source;
import com.ak.vexi.Viewer;
import com.ak.vexi.api.Ask;
import com.ak.vexi.book.Places;
import com.ak.vexi.book.Shelf;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.loader.ClientLoader;
import com.ak.vexi.loader.Keys;
import com.ak.vexi.loader.Loader;
import com.ak.vexi.loader.ScreenListener;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.datafixers.util.Either;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.PreeditEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The item list beside any screen with slots, and beside the recipe window: icons, a page line, a search box, the favourites on
 * the left. It is no widget of the screen, as it lies over every mod's: it draws and listens through the screens' events, and takes
 * a click only where it has something.
 */
final class Overlay implements ScreenListener {
    /** One cell as it is on screen. */
    private record Shown(Shelf.Cell cell, Draw.Icon icon) {}

    private Saved saved;
    private @Nullable EditBox search;
    private String typed = "";
    private List<Shelf.Cell> cells = List.of();
    private int page;
    private Shown[] shown = {};
    private Draw.Icon[] favourites = {}, recents = {};
    /** beside: all the room on the favourites' side, which they share with what was looked up last. */
    private Places list = Places.NONE, beside = Places.NONE, left = Places.NONE, recent = Places.NONE;
    private List<Area> inTheWay = List.of();
    /** The list is there to pick from: what it should not show, or what is in a group of the player's, {@link com.ak.vexi.book.Own#editing}. */
    private boolean picking;
    /** The screen it was last beside, also while the settings are open over it. */
    private @Nullable Screen before;
    private int hiddenThen, ownThen, foldsThen;
    /** Goes up with each group that is opened or closed. */
    private int folds;
    /** Where the borders of open groups are on this page. */
    private int[] edges = {};
    /** The screen these places are for, and what was in the way. */
    private @Nullable Screen screen;
    private @Nullable Object placedFor;
    /** The mouse button that went down on something of ours: its release is ours too. */
    private int pressed = -1;
    /** Something was picked up from the list, or may be. */
    private @Nullable Drag drag;
    private Draw.Icon dragged = new Draw.Icon(ItemStack.EMPTY);
    private boolean failed;
    /** What was found last, for what and in which book: opening a screen must not search again. */
    private int[] found = {};
    private @Nullable Shelf foundIn;
    private String foundFor = "";
    private boolean together, preset;
    /** Only what can be made now shows: these, for what was carried then. */
    private boolean making;
    private java.util.@Nullable BitSet can, foundWith;
    private int carriedThen, ticks;
    /** JEI with its own screens and keys, which our bridge switches off. */
    private final boolean jei = Loader.has("jei") && !Loader.has("vexi_jei");
    private static final Draw.Icon TABLE = Draw.Icon.of(net.minecraft.world.item.Items.CRAFTING_TABLE);

    void register() {
        ClientLoader.tick(this::tick);
        ClientLoader.joined(player -> {
            saved().open(player.registryAccess());
            MyTrees.open(player.registryAccess());
            Chests.open(player.registryAccess());
            favourites();
            making = false;
            can = null;
        });
        ClientLoader.screens(this);
    }

    private void tick() {
        Screen now = Minecraft.getInstance().gui.screen();
        if (now == null) {
            before = null;
            if (picking) stop();
            if (!saved().keepSearch && !typed.isEmpty()) {
                typed = "";
                page = 0;
                placedFor = null;
            }
            return;
        }
        ViewerClient.shown(isOn() && !failed);
        place(now);
        if (making && ready(now) && ++ticks % 5 == 0 && MakeNow.state(screen) != carriedThen) make();
    }

    @Override
    public void placed(Screen s) {
        place(s);
    }

    @Override
    public void closing(Screen s) {
        pressed = -1;
        putBack();
        if (search != null) search.setFocused(false);
        var level = Minecraft.getInstance().level;
        if (level != null) saved().closed(level.registryAccess());
    }

    @Override
    public void draw(Screen s, GuiGraphicsExtractor g, int mx, int my) {
        if (failed || s != screen) return;
        try {
            if (!isOn()) {
                if (!jei) hint(g, mx, my);
            } else draw(g, mx, my);
        } catch (RuntimeException | LinkageError problem) {   // a list that can not be drawn must not take the game down with it
            failed = true;
            Viewer.LOG.error("The item list could not be drawn, so it is off until the game starts again", problem);
        }
    }

    @Override
    public boolean smallEffects() {
        return isOn() && list.size() > 0;
    }

    @Override
    public boolean pressed(Screen s, MouseButtonEvent e, boolean twice) {
        if (!ready(s)) {   // the machines' arrows work without the list too
            if (jei || s != screen || e.button() != InputConstants.MOUSE_BUTTON_LEFT || !carried().isEmpty() || !ViewerClient.arrow(screen, e.x(), e.y())) return false;
            pressed = InputConstants.MOUSE_BUTTON_LEFT;
            return true;
        }
        if (drag != null) return true;   // another button meanwhile
        if (!press(e, twice)) return false;
        pressed = e.button();
        return true;
    }

    @Override
    public boolean released(Screen s, MouseButtonEvent e) {
        if (pressed != e.button()) return false;
        pressed = -1;
        Drag done = drag;
        drag = null;
        if (done != null) try {
            done.release(e.x(), e.y());
        } catch (RuntimeException | LinkageError problem) {
            Viewer.LOG.error("A thing could not be dropped on {}", s.getClass().getName(), problem);
        }
        return true;
    }

    @Override
    public boolean dragged(Screen s, MouseButtonEvent e, double dx, double dy) {
        if (pressed < 0) return false;
        if (search != null && search.isFocused()) search.mouseDragged(e, dx, dy);
        return true;
    }

    @Override
    public boolean scrolled(Screen s, double mx, double my, double by) {
        return ready(s) && scroll(mx, my, by);
    }

    /** Before the screen while typing, so that E does not close it; else after it, so that a text field of the screen comes first. JEI takes the same keys before the screen, so with it there we must be earlier. */
    @Override
    public boolean keyBefore(Screen s, KeyEvent e) {
        if (ready(s) && type(e)) return true;
        if (!jei && s == screen && repeats(s, e)) return key(s, e);
        if (!jei || s != screen) return false;
        if (!Keys.is(ViewerClient.TOGGLE, InputConstants.getKey(e))) return key(screen, e);
        toggle(screen);   // and JEI switches its own
        return false;
    }

    /** The game repeats the last recipe or trade with a key that is on R too: on a thing ours comes first, elsewhere the game's. */
    private boolean repeats(Screen s, KeyEvent e) {
        if (!(s instanceof AbstractRecipeBookScreen<?>) && !(s instanceof MerchantScreen) || s.isInputCaptured() || !Minecraft.getInstance().options.keyRepeatRecipeOrTrade.matches(e)) return false;
        Ask under = under(s);
        return under != null && !under.isEmpty();
    }

    @Override
    public boolean keyAfter(Screen s, KeyEvent e) {
        return !jei && s == screen && key(s, e);
    }

    @Override
    public boolean typed(Screen s, CharacterEvent e) {
        if (!typing(s)) return false;
        search.charTyped(e);
        return true;
    }

    @Override
    public boolean composing(Screen s, @Nullable PreeditEvent e) {
        return typing(s) && search.preeditUpdated(e);
    }

    Saved saved() {
        if (saved == null) saved = new Saved();
        return saved;
    }

    boolean isOn() {
        return saved().shown;
    }

    private boolean ready(Screen s) {
        return s == screen && isOn() && !failed;
    }

    private boolean typing(Screen s) {
        return ready(s) && search != null && search.isFocused() && list.size() > 0;
    }

    // ---- where things go ----

    private record Around(Screen screen, int width, int height, int x, int w, boolean on, int changes, List<Area> taken) {}

    /** A list that can not be placed must not take the game down with it. */
    private void place(Screen s) {
        if (!failed) try {
            around(s);
        } catch (RuntimeException | LinkageError problem) {
            failed = true;
            screen = null;
            Viewer.LOG.error("The item list could not be placed beside {}, so it is off until the game starts again", s.getClass().getName(), problem);
        }
    }

    /** Works out the places again if the window, the screen or what is beside it changed. */
    private void around(Screen s) {
        Area window = null;
        boolean no = ViewerClient.noList(s);
        if (no || !(s instanceof AbstractContainerScreen<?>) && !(s instanceof RecipeScreen)) {
            try {
                if (!no) window = ViewerClient.window(s);
            } catch (RuntimeException | LinkageError e) {
                Viewer.LOG.error("Where {} is could not be asked", s.getClass().getName(), e);
            }
            if (window == null) {
                screen = null;
                placedFor = null;
                putBack();
                return;
            }
        }
        int x, w, to, bottom;
        List<Area> taken;
        try {
            taken = ViewerClient.taken(s);
        } catch (RuntimeException | LinkageError e) {
            Viewer.LOG.error("What is beside {} could not be asked", s.getClass().getName(), e);
            taken = new ArrayList<>();
        }
        if (s instanceof AbstractContainerScreen<?> c) {
            Area at = ClientLoader.window(c);
            x = at.x();
            w = at.w();
            bottom = at.y() + at.h() + (s instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen ? 28 : 0);   // with its tabs
            to = x;
            for (var child : s.children()) if (child instanceof AbstractWidget b && b.isVisible()) {
                Area button = new Area(b.getX(), b.getY(), b.getWidth(), b.getHeight());
                if (Places.aside(button, at, s.width, s.height)) taken.add(button);
            }
            if (s instanceof AbstractRecipeBookScreen<?> && x != (s.width - w) / 2) to = (s.width - 147) / 2 - 86 - 32;   // the recipe book is open, with its tabs
            var player = Minecraft.getInstance().player;
            if (s.showsActiveEffects() && player != null && !player.getActiveEffects().isEmpty()) {
                int n = player.getActiveEffects().size();
                taken.add(new Area(x + w + 2, at.y(), 34, 33 + (n - 1) * (n > 5 ? 132 / (n - 1) : 33)));
            }
        } else if (window != null) {
            x = window.x();
            w = window.w();
            bottom = window.y() + window.h();
            to = x;
        } else {
            w = ((RecipeScreen) s).wide() + 24;   // with room for the arrows beside the tabs
            x = (s.width - w) / 2;
            to = x;
            bottom = ((RecipeScreen) s).bottom();
            Area machines = ((RecipeScreen) s).side();
            if (machines != null) taken.add(machines);
        }
        Around around = new Around(s, s.width, s.height, x, w, isOn(), saved.changes, taken);
        if (around.equals(placedFor)) return;
        if (screen != s) {
            pressed = -1;
            putBack();
        }
        screen = before = s;
        placedFor = around;
        int first = page * list.size();
        boolean onLeft = saved.listLeft;
        int bar = saved.searchBar;
        if (bar == 2 && bottom > s.height - 27) bar = 0;   // no room below the window
        list = Places.list(!onLeft, onLeft ? to : x + w, s.width, s.height, saved.columns, bar == 1 ? 43 : Places.TOP, bar == 0 ? Places.BOTTOM : 8, saved.part, taken);
        inTheWay = taken;
        beside = saved.showFavourites || saved.showRecent ? Places.favourites(onLeft, onLeft ? x + w : to, s.width, s.height, saved.favouriteColumns, taken) : Places.NONE;
        page = list.size() == 0 ? 0 : first / list.size();   // what was at the top stays on the page
        Font font = Minecraft.getInstance().font;
        EditBox old = search;
        if (making && (!saved.buttons || picking)) {   // nothing left to switch it off with
            making = false;
            can = null;
        }
        int room = bar == 2 ? Math.min(176, s.width - 12) : list.width();
        buttons = picking ? 2 : !saved.buttons ? 0 : room >= 108 ? 2 : room >= 72 ? 1 : 0;
        int barX = bar == 2 ? Math.clamp(x + (w - room) / 2, 6, s.width - 6 - room) : list.x(), barY = bar == 1 ? 22 : bar == 0 && saved.part < 4 ? list.y() + list.rows() * Places.CELL + 6 : s.height - 24;
        search = new EditBox(font, barX, barY, Math.max(20, room - buttons * 18), 16, Component.translatable("vexi.search"));
        search.setMaxLength(128);
        search.setHint(Component.translatable("vexi.search").withStyle(ChatFormatting.DARK_GRAY));
        search.setValue(typed);
        search.setFocused(old != null && old.isFocused());
        search.setResponder(t -> {
            if (t.equals(typed)) return;
            typed = t;
            page = 0;
            find();
        });
        find();
        favourites();
    }

    /** A new book of recipes: search it again, and show it if the recipe window is open. */
    void bookChanged() {
        if (making) make();
        else find();
        Screen now = Minecraft.getInstance().gui.screen();
        if (now instanceof RecipeScreen r) r.bookChanged();
        else if (now instanceof TreeScreen t) t.bookChanged();
    }

    /** Works out again what can be made. */
    private void make() {
        try {
            carriedThen = MakeNow.state(screen);
            java.util.BitSet now = MakeNow.of(screen);
            if (now.equals(can) && ClientBook.book().shelf == foundIn) return;
            can = now;
        } catch (RuntimeException | LinkageError e) {
            Viewer.LOG.error("What can be made could not be worked out", e);
            making = false;
            can = null;
        }
        find();
    }

    /** How many buttons are beside the search box: what can be made now, and the settings. */
    private int buttons;

    /** The button under the mouse, from the left, or -1. */
    private int button(double mx, double my) {
        if (search == null || my < search.getY() || my >= search.getY() + 16) return -1;
        int x = (int) Math.floor(mx) - search.getX() - search.getWidth() - 2;
        return x < 0 || x % 18 >= 16 || x / 18 >= buttons ? -1 : x / 18;
    }

    private void find() {
        Shelf shelf = ClientBook.book().shelf;
        int hidden = picking ? -1 : saved().hidden.changes();   // while picking them all are there
        boolean again = shelf != foundIn || !typed.equals(foundFor) || can != foundWith || hidden != hiddenThen;
        if (again) {
            found = search(shelf);
            hiddenThen = hidden;
            if (can != null) found = java.util.Arrays.stream(found).filter(can::get).toArray();
            foundWith = can;
            foundIn = shelf;
            foundFor = typed;
        }
        boolean groups = picking && saved.own.editing() != null, share = groups || !picking && (typed.isBlank() && can == null || found.length > list.size());   // while searching, what fits on one page is shown one by one
        int own = saved.own.changes();
        if (again || share != together || saved.alike != preset || own != ownThen || folds != foldsThen)
            cells = shelf.cells(found, share ? saved.own.in(shelf, saved.alike, groups) : null, saved.open);
        preset = saved.alike;
        ownThen = own;
        foldsThen = folds;
        together = share;
        turn(0);
    }

    /** What fits what is typed, but for what is hidden. */
    private int[] search(Shelf shelf) {
        int[] all = shelf.find(typed);
        java.util.BitSet gone = saved().hidden.of(shelf);
        return picking || gone.isEmpty() ? all : java.util.Arrays.stream(all).filter(i -> !gone.get(i)).toArray();
    }

    private int pages() {
        return Places.pages(cells.size(), list.size());
    }

    private void turn(int by) {
        int n = pages();
        page = by == 0 ? Math.min(page, n - 1) : Math.floorMod(page + by, n);
        int from = page * list.size(), count = Math.max(0, Math.min(list.size(), cells.size() - from));
        shown = new Shown[count];
        Shelf shelf = ClientBook.book().shelf;
        for (int i = 0; i < count; i++) {
            Shelf.Cell c = cells.get(from + i);
            shown[i] = new Shown(c, new Draw.Icon(shelf.item(c.first())));
        }
        edges = list.edges(java.util.Arrays.stream(shown).map(s -> open(s.cell)).toArray(String[]::new), from > 0 && count > 0 ? open(cells.get(from - 1)) : null, from + count < cells.size() ? open(cells.get(from + count)) : null);
    }

    /** The open group a cell belongs to. */
    private static @Nullable String open(Shelf.Cell c) {
        return c.part() == Shelf.Part.HEAD || c.part() == Shelf.Part.INSIDE ? c.group() : null;
    }

    private void favourites() {
        List<Saved.Favourite> all = saved().favourites;
        int kept = saved.showFavourites ? all.size() : 0;
        Places[] parts = !saved.showRecent || saved.recent.isEmpty() ? new Places[]{beside, Places.NONE} : beside.split(kept, 2);   // favourites come first if there is no room for both
        left = saved.showFavourites ? parts[0] : Places.NONE;
        recent = parts[1];
        favourites = new Draw.Icon[Math.min(kept, left.size())];
        for (int i = 0; i < favourites.length; i++) favourites[i] = new Draw.Icon(all.get(i).stack());
        recents = new Draw.Icon[Math.min(saved.recent.size(), recent.size())];
        for (int i = 0; i < recents.length; i++) recents[i] = new Draw.Icon(saved.recent.get(i));
    }

    /** This was looked up. */
    void looked(ItemStack stack) {
        saved().looked(stack);
        favourites();
    }

    /** Whether the list was beside this screen, so that things can be hidden from it. */
    boolean canHide(@Nullable Screen over) {
        return over != null && over == before && isOn() && !failed;
    }

    /** Starts to pick: things for a new group, or what the list should not show. */
    void pick(boolean group) {
        picking = true;
        if (group) saved.own.edit(null);
        making = false;
        can = null;
        placedFor = null;
        if (screen != null) place(screen);
    }

    /** Ends it. */
    private void stop() {
        picking = false;
        if (saved.own.editing() != null) {
            saved.own.stop();
            keepGroups();
        }
        placedFor = null;
        if (Minecraft.getInstance().gui.screen() != null && screen != null) place(screen);
    }

    private void keepGroups() {
        var level = Minecraft.getInstance().level;
        if (level != null) saved.grouped(level.registryAccess());
    }

    /** What is picked by now. */
    private java.util.BitSet picked() {
        Shelf shelf = ClientBook.book().shelf;
        return saved.own.editing() != null ? saved.own.picked(shelf) : saved.hidden.of(shelf);
    }

    private boolean onDone(double mx, double my) {
        return picking && search != null && mx >= search.getX() + search.getWidth() + 2 && mx < search.getX() + search.getWidth() + 36 && my >= search.getY() && my < search.getY() + 16;
    }

    /** A click on the list while picking: one thing, with Shift all that are like it, with the right button its whole mod. For a group that needs Shift too. On a group: changes it, with Shift opens it, with the right button turns it off. */
    private boolean pick(double mx, double my, MouseButtonEvent e) {
        if (onDone(mx, my)) {
            click();
            stop();
            return true;
        }
        int at = list.at(mx, my);
        if (at < 0) return false;
        if (at >= shown.length || e.button() != InputConstants.MOUSE_BUTTON_LEFT && e.button() != InputConstants.MOUSE_BUTTON_RIGHT || !carried().isEmpty()) return true;
        Shelf shelf = ClientBook.book().shelf;
        int thing = shown[at].cell.first();
        if (!shown[at].cell.folds() || e.button() == InputConstants.MOUSE_BUTTON_RIGHT || !e.hasShiftDown()) click();   // else fold does
        if (shown[at].cell.folds()) {
            String group = shown[at].cell.group();
            if (e.button() == InputConstants.MOUSE_BUTTON_LEFT && e.hasShiftDown()) {
                fold(shown[at].cell);
                return true;
            }
            if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) saved.own.edit(group);
            else if (saved.own.isChanged(group)) saved.own.reset(group);
            else if (!saved.own.isOwn(group)) saved.own.flip(group);
            keepGroups();
            find();
            return true;
        }
        String mod = com.ak.vexi.book.Hidden.mod(shelf.item(thing));
        int[] things = e.hasShiftDown() ? shelf.alike(thing) : new int[]{thing};
        if (saved.own.editing() == null) {
            if (e.button() == InputConstants.MOUSE_BUTTON_RIGHT) saved.hidden.toggle(shelf, mod);
            else saved.hidden.toggle(shelf, things);
            saved.hid(Minecraft.getInstance().level.registryAccess());
        } else {
            if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) saved.own.pick(shelf, things);
            else if (e.hasShiftDown()) saved.own.pick(shelf, mod);   // the right button alone is for groups: one missed must not fill this one
            else return true;
            keepGroups();
        }
        return true;
    }

    // ---- drawing ----

    /** What another mod's arrow says. */
    private void hint(GuiGraphicsExtractor g, int mx, int my) {
        if (!carried().isEmpty() || !(screen instanceof AbstractContainerScreen<?> c) || ClientLoader.hovered(c) != null) return;
        List<Component> hint = ViewerClient.hint(c, mx, my);
        if (!hint.isEmpty()) g.setComponentTooltipForNextFrame(Minecraft.getInstance().font, hint, mx, my);
    }

    private void draw(GuiGraphicsExtractor g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        long now = net.minecraft.util.Util.getMillis();
        ItemStack tip = ItemStack.EMPTY;
        int more = 0;
        Saved.Favourite of = null;
        Shelf.Cell group = null;
        if (list.size() > 0) {
            int mid = list.x() + list.width() / 2;
            boolean top = my >= 4 && my < 20;
            if (pages() > 1) {
                g.text(font, "<", list.x() + 4, 8, top && mx >= list.x() && mx < list.x() + 18 ? Draw.WHITE : 0xFFA8A8A8);
                g.text(font, ">", list.x() + list.width() - 9, 8, top && mx >= list.x() + list.width() - 18 && mx < list.x() + list.width() ? Draw.WHITE : 0xFFA8A8A8);
            }
            g.centeredText(font, page + 1 + " / " + pages(), mid, 8, 0xFFE0E0E0);
            int at = list.at(mx, my);
            for (int i = 0; i < shown.length; i++) if (open(shown[i].cell) != null) Draw.group(g, list.xs()[i], list.ys()[i], edges[i]);
            for (int i = 0; i < shown.length; i++) {
                int x = list.xs()[i], y = list.ys()[i];
                shown[i].icon.draw(g, x + 1, y + 1, now);
            }
            g.nextStratum();   // the signs and the frame over every icon at once
            if (picking) {
                java.util.BitSet picked = picked();
                boolean in = saved.own.editing() != null;
                for (int i = 0; i < shown.length; i++) if (shown[i].cell.group() != null && saved.own.isOff(shown[i].cell.group())) g.fill(list.xs()[i], list.ys()[i], list.xs()[i] + 18, list.ys()[i] + 18, 0xC0101010);
                else if (!shown[i].cell.folds() && picked.get(shown[i].cell.first())) {
                    int x = list.xs()[i], y = list.ys()[i];
                    g.fill(x, y, x + 18, y + 18, in ? 0x5050C850 : 0xC0101010);
                    if (in) g.outline(x, y, 18, 18, 0xFF50C850);
                }
            }
            for (int i = 0; i < shown.length; i++) {
                if (shown[i].cell.part() == Shelf.Part.CLOSED) Draw.many(g, list.xs()[i] + 1, list.ys()[i] + 1);
                else if (shown[i].cell.part() == Shelf.Part.HEAD) Draw.fewer(g, list.xs()[i] + 1, list.ys()[i] + 1);
            }
            if (at >= 0 && at < shown.length) {
                g.outline(list.xs()[at], list.ys()[at], 18, 18, Draw.WHITE);
                tip = shown[at].icon.stack;
                more = shown[at].cell.members().length - 1;
                if (shown[at].cell.folds()) group = shown[at].cell;
            }
            if (cells.isEmpty() && ClientBook.book().shelf.size() > 0) g.centeredText(font, Component.translatable(making ? "vexi.nothing_to_make" : "vexi.nothing_found"), mid, list.y() + 6, 0xFFA8A8A8);
            search.extractRenderState(g);
            int over = picking ? -1 : button(mx, my);
            if (picking) {
                int x = search.getX() + search.getWidth() + 2, y = search.getY();
                boolean on = onDone(mx, my);
                g.fill(x, y, x + 34, y + 16, on ? Draw.WHITE : 0xFFA0A0A0);
                g.fill(x + 1, y + 1, x + 33, y + 15, 0xFF2F6B2F);
                Component done = net.minecraft.network.chat.CommonComponents.GUI_DONE;
                float k = font.width(done) <= 30 ? 1 : Math.max(0.5F, 30F / font.width(done));
                g.pose().pushMatrix();
                g.pose().translate(x + 17 - font.width(done) * k / 2 + 0.5F, y + 8 - 4 * k);
                g.pose().scale(k, k);
                g.text(font, done, 0, 0, Draw.WHITE);
                g.pose().popMatrix();
            } else for (int i = 0; i < buttons; i++) {
                int x = search.getX() + search.getWidth() + 2 + i * 18, y = search.getY();
                Draw.dark(g, x, y, i == 0 ? making : saved.cheat && Creative.can(screen, true), i == over);   // green while a click takes things
                if (i == 0) {
                    g.pose().pushMatrix();
                    g.pose().translate(x + 2, y + 2);
                    g.pose().scale(0.75F, 0.75F);
                    TABLE.draw(g, 0, 0, now);
                    g.pose().popMatrix();
                } else for (int d = 0; d < 3; d++) g.fill(x + 3 + d * 4, y + 7, x + 5 + d * 4, y + 9, i == over ? Draw.WHITE : 0xFFA8A8A8);
            }
            if (over == 0) g.setComponentTooltipForNextFrame(font, List.of(Component.translatable(making ? "vexi.make_all" : "vexi.make_now")), mx, my);
            else if (over == 1) {
                List<Component> says = new ArrayList<>(List.of(Component.translatable("vexi.settings.open")));
                if (Creative.can(screen, true)) says.add(Component.translatable(saved.cheat ? "vexi.cheat.stop" : "vexi.cheat.start").withStyle(ChatFormatting.GRAY));
                g.setComponentTooltipForNextFrame(font, says, mx, my);
            }
        }
        int at = left.at(mx, my);
        for (int i = 0; i < favourites.length; i++) favourites[i].draw(g, left.xs()[i] + 1, left.ys()[i] + 1, now);
        if (at >= 0 && at < favourites.length) {
            g.nextStratum();
            g.outline(left.xs()[at], left.ys()[at], 18, 18, Draw.WHITE);
            tip = favourites[at].stack;
            of = saved.favourites.get(at);
        }
        boolean starred = false;
        for (int i = 0; i < favourites.length; i++) if (saved.favourites.get(i).recipe() != null) {
            if (!starred) g.nextStratum();   // over the icons
            starred = true;
            Draw.star(g, left.xs()[i], left.ys()[i]);
        }
        for (int i = 0; i < recents.length; i++) recents[i].draw(g, recent.xs()[i] + 1, recent.ys()[i] + 1, now);
        if (recents.length > 0) {
            Component name = Component.translatable("vexi.recent");
            Area there = new Area(recent.x() + 1, recent.y() - 11, font.width(name), 10);
            if (inTheWay.stream().noneMatch(t -> t.x() < there.x() + there.w() && t.x() + t.w() > there.x() && t.y() < there.y() + there.h() && t.y() + t.h() > there.y())) g.text(font, name, there.x(), there.y(), 0xFFA8A8A8);
            int on = recent.at(mx, my);
            if (on >= 0 && on < recents.length) {
                g.nextStratum();
                g.outline(recent.xs()[on], recent.ys()[on], 18, 18, Draw.WHITE);
                tip = recents[on].stack;
            }
        }
        if (drag != null) {
            drag(g, mx, my, now);
            return;
        }
        if (of == null) card(null);
        if (tip.isEmpty()) hint(g, mx, my);
        if (!tip.isEmpty() && carried().isEmpty()) {
            List<Component> under = new ArrayList<>();
            if (!saved.hints) more = 0;
            if (of != null && of.recipe() != null) under.add(Component.translatable("vexi.made_in", madeIn(of)).withStyle(ChatFormatting.GRAY));
            if (picking && group != null) {
                under.add(Component.translatable("vexi.group.change").withStyle(ChatFormatting.WHITE));
                if (!saved.own.isOwn(group.group())) under.add(Component.translatable(saved.own.isChanged(group.group()) ? "vexi.group.reset" : saved.own.isOff(group.group()) ? "vexi.group.turn_on" : "vexi.group.turn_off").withStyle(ChatFormatting.GRAY));
                under.add(Component.translatable("vexi.group.unfold").withStyle(ChatFormatting.GRAY));
            } else if (picking && list.at(mx, my) >= 0) {
                boolean in = saved.own.editing() != null, has = picked().get(shown[list.at(mx, my)].cell.first());
                under.add(Component.translatable(in ? has ? "vexi.group.out" : "vexi.group.in" : has ? "vexi.hide.back" : "vexi.hide").withStyle(ChatFormatting.WHITE));
                under.add(Component.translatable("vexi.hide.alike").withStyle(ChatFormatting.GRAY));
                under.add(Component.translatable(in ? "vexi.group.mod" : "vexi.hide.mod", ClientBook.modName(com.ak.vexi.book.Hidden.mod(tip))).withStyle(ChatFormatting.GRAY));
            } else if (more > 0) under.add(group.part() == Shelf.Part.HEAD ? Component.translatable("vexi.less").withStyle(ChatFormatting.GRAY)
                    : (more < GroupTip.MOST ? Component.translatable("vexi.group.open") : Component.translatable("vexi.more", more + 1 - GroupTip.MOST)).withStyle(ChatFormatting.GRAY));
            else if (saved.hints && Creative.can(screen, saved.cheat)) under.add(Component.translatable(saved.cheat ? "vexi.take.click" : "vexi.take").withStyle(ChatFormatting.GRAY));
            if (group != null) {   // what it holds, and nothing of its first thing but the name
                com.ak.vexi.book.Own.Group own = saved.own.get(group.group());
                List<Either<FormattedText, TooltipComponent>> all = new ArrayList<>();
                all.add(Either.left(own != null && own.name() != null ? Component.translatable(own.name()) : tip.getHoverName()));
                if (group.part() == Shelf.Part.CLOSED) all.add(Either.right(new GroupTip.Of(preview(group))));
                for (Component line : under) all.add(Either.left(line));
                ClientLoader.show(g, font, all, ItemStack.EMPTY, mx, my);
            } else if (card(of) != null) {
                List<Either<FormattedText, TooltipComponent>> all = new ArrayList<>();
                for (Component line : Draw.tooltip(tip, under.toArray(Component[]::new))) all.add(Either.left(line));
                all.add(Math.min(2, all.size()), Either.right(new CardTip.Of(card)));   // under its name and what makes it
                ClientLoader.show(g, font, all, tip, mx, my);
            } else Draw.show(g, font, tip, Draw.tooltip(tip, under.toArray(Component[]::new)), mx, my);
        }
    }

    /** What is drawn in a closed group's tooltip, made once for as long as the mouse is on it. */
    private List<Draw.Icon> preview = List.of();
    private Shelf.@Nullable Cell previewOf;

    private List<Draw.Icon> preview(Shelf.Cell group) {
        if (previewOf != group) {
            Shelf shelf = ClientBook.book().shelf;
            preview = java.util.Arrays.stream(group.members()).limit(GroupTip.MOST).mapToObj(i -> new Draw.Icon(shelf.item(i))).toList();
            previewOf = group;
        }
        return preview;
    }

    /** The recipe that is drawn in the tooltip, made once for as long as the mouse is on it. */
    private RecipeScreen.@Nullable Card card;
    private @Nullable Object cardOf, cardIn;

    private RecipeScreen.@Nullable Card card(Saved.@Nullable Favourite of) {
        if (of == null || of.recipe() == null) {
            card = null;
            cardOf = null;
        } else if (cardOf != of || cardIn != ClientBook.book()) {
            cardOf = of;
            cardIn = ClientBook.book();
            card = RecipeScreen.card(of);
        }
        return card;
    }

    private static Component madeIn(Saved.Favourite f) {
        for (var k : ClientBook.book().kinds()) if (k.id().equals(f.tab())) return k.title();
        return f.station().isEmpty() ? Component.literal(ClientBook.modName(f.tab().getNamespace())) : f.station().getHoverName();
    }

    /** Where it may go lights up, and it hangs on the mouse. */
    private void drag(GuiGraphicsExtractor g, int mx, int my, long now) {
        drag.move(mx, my);
        if (!drag.lit(now)) return;
        g.nextStratum();
        for (Source.Drop d : drag.places()) {
            if (!d.marked()) continue;
            Area a = d.area();
            boolean over = a.has(mx, my);
            g.fill(a.x(), a.y(), a.x() + a.w(), a.y() + a.h(), over ? 0x9050C850 : 0x5050C850);
            if (over) g.outline(a.x() - 1, a.y() - 1, a.w() + 2, a.h() + 2, Draw.WHITE);
        }
        if (!drag.isMoving()) return;
        g.nextStratum();
        dragged.draw(g, mx - 8, my - 8, now);
    }

    /** The screen is gone before it was dropped. */
    private void putBack() {
        Drag old = drag;
        drag = null;
        if (old != null) try {
            old.end();
        } catch (RuntimeException | LinkageError problem) {
            Viewer.LOG.error("A thing could not be put back", problem);
        }
    }

    private ItemStack carried() {
        return screen instanceof AbstractContainerScreen<?> c ? c.getMenu().getCarried() : ItemStack.EMPTY;
    }

    // ---- listening ----

    private boolean press(MouseButtonEvent e, boolean twice) {
        double mx = e.x(), my = e.y();
        if (picking && pick(mx, my, e)) return true;   // before a click takes, sends or drags it
        boolean carrying = !carried().isEmpty();
        ItemStack wanted = given(mx, my, e);
        if (!wanted.isEmpty()) {
            Creative.take(screen, wanted, e.button() == InputConstants.MOUSE_BUTTON_RIGHT);
            return true;
        }
        if (list.size() > 0) {
            boolean onSearch = mx >= search.getX() && mx < search.getX() + search.getWidth() && my >= search.getY() && my < search.getY() + search.getHeight();
            search.setFocused(onSearch);
            if (onSearch) {
                if (e.button() == InputConstants.MOUSE_BUTTON_RIGHT) search.setValue("");
                else search.mouseClicked(e, twice);
                return true;
            }
            int button = button(mx, my);
            if (button >= 0) {
                if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) press(button);
                else if (e.button() == InputConstants.MOUSE_BUTTON_RIGHT && button == 1) cheat();
                return true;
            }
            if (my >= 4 && my < 20 && mx >= list.x() && mx < list.x() + list.width()) {
                if (mx < list.x() + 18) turn(-1);
                else if (mx >= list.x() + list.width() - 18) turn(1);
                return true;
            }
            int at = list.at(mx, my);
            if (at >= 0) {
                if (at < shown.length && !carrying) {
                    Shown s = shown[at];
                    take(s.icon.stack, e, () -> {
                        if (s.cell.folds() && e.button() == InputConstants.MOUSE_BUTTON_LEFT) fold(s.cell);
                        else look(s.icon.stack, e.button());
                    });
                }
                return true;   // an empty cell too: a click that misses an icon must not throw away what is carried
            }
        }
        int again = recent.at(mx, my);
        if (again >= 0 && again < recents.length) {
            ItemStack stack = recents[again].stack;
            if (!carrying) take(stack, e, () -> look(stack, e.button()));
            return true;
        }
        int at = left.at(mx, my);
        if (at < 0 || at >= favourites.length) return e.button() == InputConstants.MOUSE_BUTTON_LEFT && !carrying && ViewerClient.arrow(screen, mx, my);
        Saved.Favourite favourite = saved.favourites.get(at);
        if (!carrying) take(favourite.stack(), e, () -> {
            if (favourite.recipe() != null && e.button() == InputConstants.MOUSE_BUTTON_LEFT) RecipeScreen.open(favourite);
            else look(favourite.stack(), e.button());
        });
        return true;
    }

    /** Opens a group, or closes it: its first cell stays where it is. */
    private void fold(Shelf.Cell group) {
        click();
        saved.fold(group.group());
        folds++;
        find();
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK));
    }

    /** Switches cheat mode, where the player may cheat. */
    private boolean cheat() {
        if (!Creative.can(screen, true)) return false;
        click();
        saved.cheat = !saved.cheat;
        saved.changed();
        return true;
    }

    private void press(int button) {
        click();
        if (button == 1) {
            RecipeScreen.over(new SettingsScreen(screen));
            return;
        }
        making = !making;
        can = null;
        page = 0;
        if (making) make();
        else find();
    }

    /** What a click gives in creative mode: with the middle button, or with any in cheat mode, which works in survival too. A cell of several opens first. */
    private ItemStack given(double mx, double my, MouseButtonEvent e) {
        if (!Creative.can(screen, saved.cheat) || e.button() != InputConstants.MOUSE_BUTTON_MIDDLE && !(saved.cheat && (e.button() == InputConstants.MOUSE_BUTTON_LEFT || e.button() == InputConstants.MOUSE_BUTTON_RIGHT) && !e.hasShiftDown())) return ItemStack.EMPTY;
        int at = list.at(mx, my);
        if (at >= 0 && at < shown.length && shown[at].cell.folds() && e.button() != InputConstants.MOUSE_BUTTON_MIDDLE) return ItemStack.EMPTY;
        Ask mine = mine(mx, my);
        return mine == null ? ItemStack.EMPTY : mine.stack();
    }

    /** A press on a thing of the list: on a screen with somewhere to drop it, it is only a click when the button comes up again. */
    private void take(ItemStack stack, MouseButtonEvent e, Runnable click) {
        if (e.button() == InputConstants.MOUSE_BUTTON_LEFT && !(screen instanceof RecipeScreen)) {
            Ask thing = Ask.of(stack);
            if (e.hasShiftDown() && ViewerClient.send(screen, thing)) return;
            Source.Drops drops = ViewerClient.drops(screen, thing);
            if (drops != null) {
                drag = new Drag(e.x(), e.y(), net.minecraft.util.Util.getMillis(), drops, click);
                dragged = new Draw.Icon(stack);
                return;
            }
        }
        click.run();
    }

    private static void look(ItemStack stack, int button) {
        if (button == InputConstants.MOUSE_BUTTON_LEFT || button == InputConstants.MOUSE_BUTTON_RIGHT) RecipeScreen.open(Ask.of(stack), button == InputConstants.MOUSE_BUTTON_RIGHT);
    }

    private boolean scroll(double mx, double my, double by) {
        if (by == 0) return false;
        if (drag != null) return true;
        int way = by > 0 ? -1 : 1;
        if (list.size() == 0 || mx < list.x() || mx >= list.x() + list.width() || my < 4) return false;
        turn(way);
        return true;
    }

    /** A key while the search box has the cursor. */
    private boolean type(KeyEvent e) {
        if (picking && e.isEscape() && !typing(screen)) {
            stop();
            return true;
        }
        if (!typing(screen)) return false;
        if (e.isEscape() || e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER) search.setFocused(false);
        else search.keyPressed(e);
        return true;
    }

    /** Whether a text field of the screen itself has the cursor: then R is a letter. */
    private static boolean writing(Screen s) {
        for (var c : s.children()) if (c instanceof EditBox b && b.canConsumeInput()) return true;
        return s.getFocused() instanceof EditBox b && b.canConsumeInput();
    }

    private void toggle(Screen s) {
        turn(!isOn());
        place(s);
    }

    void turn(boolean on) {
        if (isOn() == on) return;
        saved.shown = on;
        saved.save();
    }

    // ---- for other mods ----

    boolean isListed() {
        return screen != null && screen == Minecraft.getInstance().gui.screen() && ready(screen) && list.size() > 0;
    }

    boolean isTyping() {
        return isListed() && typing(screen);
    }

    List<ItemStack> visible() {
        return isListed() ? java.util.Arrays.stream(shown).filter(s -> s.cell.part() != Shelf.Part.HEAD).map(s -> s.icon.stack).toList() : List.of();
    }

    List<ItemStack> filtered() {
        Shelf shelf = ClientBook.book().shelf;
        return java.util.Arrays.stream(foundIn == shelf ? found : search(shelf)).mapToObj(shelf::item).toList();
    }

    String text() {
        return typed;
    }

    void text(String text) {
        if (text.equals(typed)) return;
        if (search != null) search.setValue(text);
        else typed = text;
    }

    /** window: in the recipe window, else in the list and the favourites. */
    @Nullable Ask under(boolean window) {
        Screen now = Minecraft.getInstance().gui.screen();
        if (window ? !(now instanceof RecipeScreen) : !isListed()) return null;
        Minecraft mc = Minecraft.getInstance();
        double mx = mc.mouseHandler.getScaledXPos(mc.getWindow()), my = mc.mouseHandler.getScaledYPos(mc.getWindow());
        return window ? ((RecipeScreen) now).under(mx, my) : mine(mx, my);
    }

    private boolean key(Screen s, KeyEvent e) {
        InputConstants.Key key = InputConstants.getKey(e);
        if (Keys.is(ViewerClient.TOGGLE, key)) {
            toggle(s);
            return true;
        }
        if (!ready(s) || writing(s)) return false;
        if (Keys.is(ViewerClient.CHEAT, key) && cheat()) return true;
        if (Creative.inCreative(s) && carried().isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            for (int i = 0; i < mc.options.keyHotbarSlots.length; i++) if (Keys.is(mc.options.keyHotbarSlots[i], key)) {
                Ask mine = mine(mc.mouseHandler.getScaledXPos(mc.getWindow()), mc.mouseHandler.getScaledYPos(mc.getWindow()));
                if (mine == null || mine.stack().isEmpty()) break;
                Creative.put(mine.stack(), i);
                return true;
            }
        }
        if (Keys.is(ViewerClient.SEARCH, key) && list.size() > 0) {
            search.setFocused(true);
            return true;
        }
        boolean recipes = Keys.is(ViewerClient.RECIPES, key), uses = Keys.is(ViewerClient.USES, key), favourite = Keys.is(ViewerClient.FAVOURITE, key), tree = Keys.is(ViewerClient.TREE, key);
        if (!recipes && !uses && !favourite && !tree) return false;
        if (favourite) return keep(s);
        Ask under = under(s);
        if (tree) {
            TreeScreen.open(under == null || under.isEmpty() ? null : Thing.of(under));
            return true;
        }
        if (under == null || under.isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            double mx = mc.mouseHandler.getScaledXPos(mc.getWindow()), my = mc.mouseHandler.getScaledYPos(mc.getWindow());
            return s instanceof RecipeScreen r ? r.look(mx, my, uses) : ViewerClient.look(s, mx, my, uses);
        }
        RecipeScreen.open(under, uses);
        return true;
    }

    /** Adds what the mouse is on to the favourites or takes it away: on what a recipe makes, that recipe; else the thing. */
    private boolean keep(Screen s) {
        Minecraft mc = Minecraft.getInstance();
        double mx = mc.mouseHandler.getScaledXPos(mc.getWindow()), my = mc.mouseHandler.getScaledYPos(mc.getWindow());
        int at = left.at(mx, my);
        Saved.Favourite f = at >= 0 && at < favourites.length ? saved.favourites.get(at) : mine(mx, my) == null && s instanceof RecipeScreen r ? r.favourite(mx, my) : null;
        if (f == null) {
            Ask under = under(s);
            if (under == null || under.isEmpty()) return false;
            if (under.stack().isEmpty()) return true;
            f = Saved.Favourite.of(under.stack());
        }
        saved().toggle(f, mc.level.registryAccess());
        favourites();
        if (s instanceof RecipeScreen r) r.again();
        return true;
    }

    private @Nullable Ask mine(double mx, double my) {
        int at = list.at(mx, my);
        if (at >= 0 && at < shown.length) return Ask.of(shown[at].icon.stack);
        at = recent.at(mx, my);
        if (at >= 0 && at < recents.length) return Ask.of(recents[at].stack);
        at = left.at(mx, my);
        return at >= 0 && at < favourites.length ? Ask.of(favourites[at].stack) : null;
    }

    /** What the mouse is on: ours first, then the screen's own slot. */
    private @Nullable Ask under(Screen s) {
        Minecraft mc = Minecraft.getInstance();
        double mx = mc.mouseHandler.getScaledXPos(mc.getWindow()), my = mc.mouseHandler.getScaledYPos(mc.getWindow());
        Ask mine = mine(mx, my);
        if (mine != null) return mine;
        if (s instanceof RecipeScreen r) return r.under(mx, my);
        if (s instanceof AbstractContainerScreen<?> c && ClientLoader.hovered(c) instanceof net.minecraft.world.inventory.Slot slot) return Ask.of(slot.getItem());
        return ViewerClient.at(s, mx, my);
    }
}
