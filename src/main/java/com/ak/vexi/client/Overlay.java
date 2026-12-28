package com.ak.vexi.client;

import com.ak.vexi.api.Area;
import com.ak.vexi.api.client.Source;
import com.ak.vexi.Viewer;
import com.ak.vexi.api.Ask;
import com.ak.vexi.book.Places;
import com.ak.vexi.book.Shelf;
import com.ak.vexi.tree.Thing;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.datafixers.util.Either;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The item list beside any screen with slots, and beside the recipe window: icons, a page line, a search box, the favourites on
 * the left. It is no widget of the screen, as it lies over every mod's: it draws and listens through NeoForge's screen events, and takes
 * a click only where it has something.
 */
final class Overlay {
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
    private static final Draw.Icon TABLE = Draw.Icon.of(net.minecraft.world.item.Items.CRAFTING_TABLE);

    void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ScreenEvent.Init.Post e) -> place(e.getScreen()));
        bus.addListener((ClientTickEvent.Post e) -> {
            Screen now = Minecraft.getInstance().screen;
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
        });
        bus.addListener((ScreenEvent.Closing e) -> {
            pressed = -1;
            putBack();
            if (search != null) search.setFocused(false);
            var level = Minecraft.getInstance().level;
            if (level != null) saved().closed(level.registryAccess());
        });
        bus.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> {
            saved().open(e.getPlayer().registryAccess());
            MyTrees.open(e.getPlayer().registryAccess());
            Chests.open(e.getPlayer().registryAccess());
            favourites();
            making = false;
            can = null;
        });
        boolean jei = ModList.get().isLoaded("jei") && !ModList.get().isLoaded("vexi_jei");   // JEI with its own screens and keys, which our bridge switches off
        // a window with slots draws its tooltips and what hangs on the mouse after this, so those lie over the list
        bus.addListener((ContainerScreenEvent.Render.Foreground e) -> {
            GuiGraphics g = e.getGuiGraphics();
            g.pose().pushPose();
            g.pose().translate(-e.getContainerScreen().getGuiLeft(), -e.getContainerScreen().getGuiTop(), 0);
            RenderSystem.enableDepthTest();
            draw(e.getContainerScreen(), g, e.getMouseX(), e.getMouseY(), jei);
            g.flush();
            RenderSystem.disableDepthTest();   // as it was
            g.pose().popPose();
        });
        bus.addListener((ScreenEvent.Render.Post e) -> {
            if (!(e.getScreen() instanceof AbstractContainerScreen<?>)) draw(e.getScreen(), e.getGuiGraphics(), e.getMouseX(), e.getMouseY(), jei);
        });
        bus.addListener(EventPriority.HIGHEST, (ScreenEvent.Render.Pre e) -> Draw.noTip());
        bus.addListener(EventPriority.LOWEST, (ScreenEvent.Render.Post e) -> Draw.tips(e.getGuiGraphics()));   // over everything, our own windows' too
        bus.addListener((ScreenEvent.RenderInventoryMobEffects e) -> {
            if (isOn() && list.size() > 0) e.setCompact(true);
        });
        bus.addListener(EventPriority.HIGH, (ScreenEvent.MouseButtonPressed.Pre e) -> {   // before JEI, which has the machines' arrows too
            if (!ready(e.getScreen())) {   // the machines' arrows work without the list too
                if (jei || e.getScreen() != screen || e.getButton() != 0 || !carried().isEmpty() || !ViewerClient.arrow(screen, e.getMouseX(), e.getMouseY())) return;
                pressed = 0;
                e.setCanceled(true);
                return;
            }
            if (drag != null) e.setCanceled(true);   // another button meanwhile
            else if (press(new Click(e.getMouseX(), e.getMouseY(), e.getButton()))) {
                pressed = e.getButton();
                e.setCanceled(true);
            }
        });
        bus.addListener((ScreenEvent.MouseButtonReleased.Pre e) -> {
            if (pressed != e.getButton()) return;
            pressed = -1;
            e.setCanceled(true);
            Drag done = drag;
            drag = null;
            if (done != null) try {
                done.release(e.getMouseX(), e.getMouseY());
            } catch (RuntimeException | LinkageError problem) {
                Viewer.LOG.error("A thing could not be dropped on {}", e.getScreen().getClass().getName(), problem);
            }
        });
        bus.addListener((ScreenEvent.MouseDragged.Pre e) -> {
            if (pressed < 0) return;
            if (search != null && search.isFocused()) search.mouseDragged(e.getMouseX(), e.getMouseY(), e.getMouseButton(), e.getDragX(), e.getDragY());
            e.setCanceled(true);
        });
        bus.addListener((ScreenEvent.MouseScrolled.Pre e) -> {
            if (ready(e.getScreen()) && scroll(e.getMouseX(), e.getMouseY(), e.getScrollDeltaY())) e.setCanceled(true);
        });
        // before the screen while typing, so that E does not close it; else after it, so that a text field of the screen comes first
        // JEI has the same keys and takes them before the screen, so with it there we must be earlier
        bus.addListener(EventPriority.HIGH, (ScreenEvent.KeyPressed.Pre e) -> {
            if (ready(e.getScreen()) && type(press(e))) e.setCanceled(true);
            else if (jei && e.getScreen() == screen) {
                if (ViewerClient.TOGGLE.isActiveAndMatches(press(e).which())) toggle(screen);   // and JEI switches its own
                else if (key(screen, press(e))) e.setCanceled(true);
            }
        });
        bus.addListener((ScreenEvent.KeyPressed.Post e) -> {
            if (!jei && e.getScreen() == screen && key(e.getScreen(), press(e))) e.setCanceled(true);
        });
        bus.addListener((ScreenEvent.CharacterTyped.Pre e) -> {
            if (!typing(e.getScreen())) return;
            search.charTyped(e.getCodePoint(), e.getModifiers());
            e.setCanceled(true);
        });
    }

    Saved saved() {
        if (saved == null) saved = new Saved();
        return saved;
    }

    boolean isOn() {
        return saved().shown;
    }

    private void draw(Screen on, GuiGraphics g, int mx, int my, boolean jei) {
        if (failed || on != screen) return;
        try {
            if (isOn()) draw(g, mx, my);
            else if (!jei) hint(g, mx, my);
        } catch (RuntimeException | LinkageError problem) {   // a list that can not be drawn must not take the game down with it
            failed = true;
            Viewer.LOG.error("The item list could not be drawn, so it is off until the game starts again", problem);
        }
    }

    private static Press press(ScreenEvent.KeyPressed e) {
        return new Press(e.getKeyCode(), e.getScanCode(), e.getModifiers());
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
            x = c.getGuiLeft();
            w = c.getXSize();
            bottom = c.getGuiTop() + c.getYSize() + (s instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen ? 28 : 0);   // with its tabs
            to = x;
            if (s instanceof net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener && x != (s.width - w) / 2) to = (s.width - 147) / 2 - 86 - 32;   // the recipe book is open, with its tabs
            var player = Minecraft.getInstance().player;
            if (s instanceof net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen<?> e && e.canSeeEffects() && player != null && !player.getActiveEffects().isEmpty()) {
                int n = player.getActiveEffects().size();
                taken.add(new Area(x + w + 2, c.getGuiTop(), 34, 33 + (n - 1) * (n > 5 ? 132 / (n - 1) : 33)));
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
        Screen now = Minecraft.getInstance().screen;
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
        if (Minecraft.getInstance().screen != null && screen != null) place(screen);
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
    private boolean pick(double mx, double my, Click e) {
        if (onDone(mx, my)) {
            click();
            stop();
            return true;
        }
        int at = list.at(mx, my);
        if (at < 0) return false;
        if (at >= shown.length || e.button() > 1 || !carried().isEmpty()) return true;
        Shelf shelf = ClientBook.book().shelf;
        int thing = shown[at].cell.first();
        if (!shown[at].cell.folds() || e.button() == 1 || !e.hasShiftDown()) click();   // else fold does
        if (shown[at].cell.folds()) {
            String group = shown[at].cell.group();
            if (e.button() == 0 && e.hasShiftDown()) {
                fold(shown[at].cell);
                return true;
            }
            if (e.button() == 0) saved.own.edit(group);
            else if (saved.own.isChanged(group)) saved.own.reset(group);
            else if (!saved.own.isOwn(group)) saved.own.flip(group);
            keepGroups();
            find();
            return true;
        }
        String mod = com.ak.vexi.book.Hidden.mod(shelf.item(thing));
        int[] things = e.hasShiftDown() ? shelf.alike(thing) : new int[]{thing};
        if (saved.own.editing() == null) {
            if (e.button() == 1) saved.hidden.toggle(shelf, mod);
            else saved.hidden.toggle(shelf, things);
            saved.hid(Minecraft.getInstance().level.registryAccess());
        } else {
            if (e.button() == 0) saved.own.pick(shelf, things);
            else if (e.hasShiftDown()) saved.own.pick(shelf, mod);   // the right button alone is for groups: one missed must not fill this one
            else return true;
            keepGroups();
        }
        return true;
    }

    // ---- drawing ----

    /** What another mod's arrow says. */
    private void hint(GuiGraphics g, int mx, int my) {
        if (!carried().isEmpty() || !(screen instanceof AbstractContainerScreen<?> c) || c.getSlotUnderMouse() != null) return;
        List<Component> hint = ViewerClient.hint(c, mx, my);
        if (!hint.isEmpty()) Draw.tip(g, Minecraft.getInstance().font, hint, mx, my);
    }

    private void draw(GuiGraphics g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        long now = net.minecraft.Util.getMillis();
        ItemStack tip = ItemStack.EMPTY;
        int more = 0;
        Saved.Favourite of = null;
        Shelf.Cell group = null;
        if (list.size() > 0) {
            int mid = list.x() + list.width() / 2;
            boolean top = my >= 4 && my < 20;
            if (pages() > 1) {
                g.drawString(font, "<", list.x() + 4, 8, top && mx >= list.x() && mx < list.x() + 18 ? Draw.WHITE : 0xFFA8A8A8);
                g.drawString(font, ">", list.x() + list.width() - 9, 8, top && mx >= list.x() + list.width() - 18 && mx < list.x() + list.width() ? Draw.WHITE : 0xFFA8A8A8);
            }
            g.drawCenteredString(font, page + 1 + " / " + pages(), mid, 8, 0xFFE0E0E0);
            int at = list.at(mx, my);
            for (int i = 0; i < shown.length; i++) if (open(shown[i].cell) != null) Draw.group(g, list.xs()[i], list.ys()[i], edges[i]);
            Draw.together(g, () -> {
                for (int i = 0; i < shown.length; i++) shown[i].icon.draw(g, list.xs()[i] + 1, list.ys()[i] + 1, now);
            });
            Draw.next(g);   // the signs and the frame over every icon at once
            if (picking) {
                java.util.BitSet picked = picked();
                boolean in = saved.own.editing() != null;
                for (int i = 0; i < shown.length; i++) if (shown[i].cell.group() != null && saved.own.isOff(shown[i].cell.group())) g.fill(list.xs()[i], list.ys()[i], list.xs()[i] + 18, list.ys()[i] + 18, 0xC0101010);
                else if (!shown[i].cell.folds() && picked.get(shown[i].cell.first())) {
                    int x = list.xs()[i], y = list.ys()[i];
                    g.fill(x, y, x + 18, y + 18, in ? 0x5050C850 : 0xC0101010);
                    if (in) g.renderOutline(x, y, 18, 18, 0xFF50C850);
                }
            }
            for (int i = 0; i < shown.length; i++) {
                if (shown[i].cell.part() == Shelf.Part.CLOSED) Draw.many(g, list.xs()[i] + 1, list.ys()[i] + 1);
                else if (shown[i].cell.part() == Shelf.Part.HEAD) Draw.fewer(g, list.xs()[i] + 1, list.ys()[i] + 1);
            }
            if (at >= 0 && at < shown.length) {
                g.renderOutline(list.xs()[at], list.ys()[at], 18, 18, Draw.WHITE);
                tip = shown[at].icon.stack;
                more = shown[at].cell.members().length - 1;
                if (shown[at].cell.folds()) group = shown[at].cell;
            }
            if (cells.isEmpty() && ClientBook.book().shelf.size() > 0) g.drawCenteredString(font, Component.translatable(making ? "vexi.nothing_to_make" : "vexi.nothing_found"), mid, list.y() + 6, 0xFFA8A8A8);
            search.render(g, mx, my, 0);
            int over = picking ? -1 : button(mx, my);
            if (picking) {
                int x = search.getX() + search.getWidth() + 2, y = search.getY();
                boolean on = onDone(mx, my);
                g.fill(x, y, x + 34, y + 16, on ? Draw.WHITE : 0xFFA0A0A0);
                g.fill(x + 1, y + 1, x + 33, y + 15, 0xFF2F6B2F);
                Component done = net.minecraft.network.chat.CommonComponents.GUI_DONE;
                float k = font.width(done) <= 30 ? 1 : Math.max(0.5F, 30F / font.width(done));
                g.pose().pushPose();
                g.pose().translate(x + 17 - font.width(done) * k / 2 + 0.5F, y + 8 - 4 * k, 0);
                g.pose().scale(k, k, 1);
                g.drawString(font, done, 0, 0, Draw.WHITE);
                g.pose().popPose();
            } else for (int i = 0; i < buttons; i++) {
                int x = search.getX() + search.getWidth() + 2 + i * 18, y = search.getY();
                Draw.dark(g, x, y, i == 0 ? making : saved.cheat && Creative.can(screen, true), i == over);   // green while a click takes things
                if (i == 0) {
                    g.pose().pushPose();
                    g.pose().translate(x + 2, y + 2, 0);
                    g.pose().scale(0.75F, 0.75F, 1);
                    TABLE.draw(g, 0, 0, now);
                    g.pose().popPose();
                } else for (int d = 0; d < 3; d++) g.fill(x + 3 + d * 4, y + 7, x + 5 + d * 4, y + 9, i == over ? Draw.WHITE : 0xFFA8A8A8);
            }
            if (over == 0) Draw.tip(g, font, List.of(Component.translatable(making ? "vexi.make_all" : "vexi.make_now")), mx, my);
            else if (over == 1) {
                List<Component> says = new ArrayList<>(List.of(Component.translatable("vexi.settings.open")));
                if (Creative.can(screen, true)) says.add(Component.translatable(saved.cheat ? "vexi.cheat.stop" : "vexi.cheat.start").withStyle(ChatFormatting.GRAY));
                Draw.tip(g, font, says, mx, my);
            }
        }
        int at = left.at(mx, my);
        for (int i = 0; i < favourites.length; i++) favourites[i].draw(g, left.xs()[i] + 1, left.ys()[i] + 1, now);
        if (at >= 0 && at < favourites.length) {
            Draw.next(g);
            g.renderOutline(left.xs()[at], left.ys()[at], 18, 18, Draw.WHITE);
            tip = favourites[at].stack;
            of = saved.favourites.get(at);
        }
        boolean starred = false;
        for (int i = 0; i < favourites.length; i++) if (saved.favourites.get(i).recipe() != null) {
            if (!starred) Draw.next(g);   // over the icons
            starred = true;
            Draw.star(g, left.xs()[i], left.ys()[i]);
        }
        for (int i = 0; i < recents.length; i++) recents[i].draw(g, recent.xs()[i] + 1, recent.ys()[i] + 1, now);
        if (recents.length > 0) {
            Component name = Component.translatable("vexi.recent");
            Area there = new Area(recent.x() + 1, recent.y() - 11, font.width(name), 10);
            if (inTheWay.stream().noneMatch(t -> t.x() < there.x() + there.w() && t.x() + t.w() > there.x() && t.y() < there.y() + there.h() && t.y() + t.h() > there.y())) g.drawString(font, name, there.x(), there.y(), 0xFFA8A8A8);
            int on = recent.at(mx, my);
            if (on >= 0 && on < recents.length) {
                Draw.next(g);
                g.renderOutline(recent.xs()[on], recent.ys()[on], 18, 18, Draw.WHITE);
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
                Draw.tip(g, font, all, mx, my, ItemStack.EMPTY);
            } else if (card(of) != null) {
                List<Either<FormattedText, TooltipComponent>> all = new ArrayList<>();
                for (Component line : Draw.tooltip(tip, under.toArray(Component[]::new))) all.add(Either.left(line));
                all.add(Math.min(2, all.size()), Either.right(new CardTip.Of(card)));   // under its name and what makes it
                Draw.tip(g, font, all, mx, my, tip);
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
    private void drag(GuiGraphics g, int mx, int my, long now) {
        drag.move(mx, my);
        if (!drag.lit(now)) return;
        Draw.next(g);
        for (Source.Drop d : drag.places()) {
            if (!d.marked()) continue;
            Area a = d.area();
            boolean over = a.has(mx, my);
            g.fill(a.x(), a.y(), a.x() + a.w(), a.y() + a.h(), over ? 0x9050C850 : 0x5050C850);
            if (over) g.renderOutline(a.x() - 1, a.y() - 1, a.w() + 2, a.h() + 2, Draw.WHITE);
        }
        if (!drag.isMoving()) return;
        Draw.next(g);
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

    private boolean press(Click e) {
        double mx = e.x(), my = e.y();
        if (picking && pick(mx, my, e)) return true;   // before a click takes, sends or drags it
        boolean carrying = !carried().isEmpty();
        ItemStack wanted = given(mx, my, e);
        if (!wanted.isEmpty()) {
            Creative.take(screen, wanted, e.button() == 1);
            return true;
        }
        if (list.size() > 0) {
            boolean onSearch = mx >= search.getX() && mx < search.getX() + search.getWidth() && my >= search.getY() && my < search.getY() + search.getHeight();
            search.setFocused(onSearch);
            if (onSearch) {
                if (e.button() == 1) search.setValue("");
                else search.mouseClicked(mx, my, e.button());
                return true;
            }
            int button = button(mx, my);
            if (button >= 0) {
                if (e.button() == 0) press(button);
                else if (e.button() == 1 && button == 1) cheat();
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
                        if (s.cell.folds() && e.button() == 0) fold(s.cell);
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
        if (at < 0 || at >= favourites.length) return e.button() == 0 && !carrying && ViewerClient.arrow(screen, mx, my);
        Saved.Favourite favourite = saved.favourites.get(at);
        if (!carrying) take(favourite.stack(), e, () -> {
            if (favourite.recipe() != null && e.button() == 0) RecipeScreen.open(favourite);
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
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1));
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
    private ItemStack given(double mx, double my, Click e) {
        if (!Creative.can(screen, saved.cheat) || e.button() != 2 && !(saved.cheat && e.button() < 2 && !e.hasShiftDown())) return ItemStack.EMPTY;
        int at = list.at(mx, my);
        if (at >= 0 && at < shown.length && shown[at].cell.folds() && e.button() != 2) return ItemStack.EMPTY;
        Ask mine = mine(mx, my);
        return mine == null ? ItemStack.EMPTY : mine.stack();
    }

    /** A press on a thing of the list: on a screen with somewhere to drop it, it is only a click when the button comes up again. */
    private void take(ItemStack stack, Click e, Runnable click) {
        if (e.button() == 0 && !(screen instanceof RecipeScreen)) {
            Ask thing = Ask.of(stack);
            if (e.hasShiftDown() && ViewerClient.send(screen, thing)) return;
            Source.Drops drops = ViewerClient.drops(screen, thing);
            if (drops != null) {
                drag = new Drag(e.x(), e.y(), net.minecraft.Util.getMillis(), drops, click);
                dragged = new Draw.Icon(stack);
                return;
            }
        }
        click.run();
    }

    private static void look(ItemStack stack, int button) {
        if (button == 0 || button == 1) RecipeScreen.open(Ask.of(stack), button == 1);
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
    private boolean type(Press e) {
        if (picking && e.isEscape() && !typing(screen)) {
            stop();
            return true;
        }
        if (!typing(screen)) return false;
        if (e.isEscape() || e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER) search.setFocused(false);
        else search.keyPressed(e.key(), e.scan(), e.modifiers());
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
        return screen != null && screen == Minecraft.getInstance().screen && ready(screen) && list.size() > 0;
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
        Screen now = Minecraft.getInstance().screen;
        if (window ? !(now instanceof RecipeScreen) : !isListed()) return null;
        double mx = Click.mouseX(), my = Click.mouseY();
        return window ? ((RecipeScreen) now).under(mx, my) : mine(mx, my);
    }

    private boolean key(Screen s, Press e) {
        InputConstants.Key key = e.which();
        if (ViewerClient.TOGGLE.isActiveAndMatches(key)) {
            toggle(s);
            return true;
        }
        if (!ready(s) || writing(s)) return false;
        if (ViewerClient.CHEAT.isActiveAndMatches(key) && cheat()) return true;
        if (Creative.inCreative(s) && carried().isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            for (int i = 0; i < mc.options.keyHotbarSlots.length; i++) if (mc.options.keyHotbarSlots[i].isActiveAndMatches(key)) {
                Ask mine = mine(Click.mouseX(), Click.mouseY());
                if (mine == null || mine.stack().isEmpty()) break;
                Creative.put(mine.stack(), i);
                return true;
            }
        }
        if (ViewerClient.SEARCH.isActiveAndMatches(key) && list.size() > 0) {
            search.setFocused(true);
            return true;
        }
        boolean recipes = ViewerClient.RECIPES.isActiveAndMatches(key), uses = ViewerClient.USES.isActiveAndMatches(key), favourite = ViewerClient.FAVOURITE.isActiveAndMatches(key), tree = ViewerClient.TREE.isActiveAndMatches(key);
        if (!recipes && !uses && !favourite && !tree) return false;
        if (favourite) return keep(s);
        Ask under = under(s);
        if (tree) {
            TreeScreen.open(under == null || under.isEmpty() ? null : Thing.of(under));
            return true;
        }
        if (under == null || under.isEmpty()) {
            double mx = Click.mouseX(), my = Click.mouseY();
            return s instanceof RecipeScreen r ? r.look(mx, my, uses) : ViewerClient.look(s, mx, my, uses);
        }
        RecipeScreen.open(under, uses);
        return true;
    }

    /** Adds what the mouse is on to the favourites or takes it away: on what a recipe makes, that recipe; else the thing. */
    private boolean keep(Screen s) {
        double mx = Click.mouseX(), my = Click.mouseY();
        int at = left.at(mx, my);
        Saved.Favourite f = at >= 0 && at < favourites.length ? saved.favourites.get(at) : mine(mx, my) == null && s instanceof RecipeScreen r ? r.favourite(mx, my) : null;
        if (f == null) {
            Ask under = under(s);
            if (under == null || under.isEmpty()) return false;
            if (under.stack().isEmpty()) return true;
            f = Saved.Favourite.of(under.stack());
        }
        saved().toggle(f, Minecraft.getInstance().level.registryAccess());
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
        double mx = Click.mouseX(), my = Click.mouseY();
        Ask mine = mine(mx, my);
        if (mine != null) return mine;
        if (s instanceof RecipeScreen r) return r.under(mx, my);
        if (s instanceof AbstractContainerScreen<?> c && c.getSlotUnderMouse() != null) return Ask.of(c.getSlotUnderMouse().getItem());
        return ViewerClient.at(s, mx, my);
    }
}
