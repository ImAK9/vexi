package com.ak.vexi.client;

import com.ak.vexi.Viewer;
import com.ak.vexi.tree.Pin;
import com.ak.vexi.tree.Plan;
import com.ak.vexi.tree.Pool;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.tree.Trees;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.Util;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** The pinned tree in a corner while one plays: what is still missing, and what can be made of what is carried. It counts anew only when that changes. */
final class Pinned {
    static final int MOST = 12, ROW = 17, LINE = 0xFF5A5A5A, NAME = 0xFFE8E8E8, SOFT = 0xFFB8B8B8, GREEN = 0xFF55C04A, AMBER = 0xFFE09A20;
    /** Ticks it still shows once the player has everything. */
    private static final int LAST = 100;

    /** icon: null for the book of all trees. */
    record Line(@Nullable Thing thing, Draw.Icon icon, Component name, Component count) {}

    private static boolean hidden, stale = true, failed;
    private static Pool owned = new Pool(), stored = new Pool();
    private static @Nullable Pin pin;
    private static Line head;
    private static List<Line> rows = List.of(), fetch = List.of();
    private static final Draw.Icon CHEST = Draw.Icon.of(Items.CHEST);
    private static @Nullable Line next;
    private static int ticks, done, changes;

    private Pinned() {}

    static void stale() {
        stale = true;
    }

    /** Something was pinned: it is not hidden any more. */
    static void show() {
        hidden = false;
        stale = true;
    }

    /** A mistake in here must not close the game. */
    /** Not hidden with its key. */
    static boolean shows() {
        return !hidden && MyTrees.trees.isGuiding();
    }

    static void tick() {
        if (!failed) try {
            look();
            if (pin != null && MyTrees.trees.isGuiding() && !hidden) Guiding.tick(MyTrees.trees.pinned());
        } catch (RuntimeException | LinkageError e) {
            Viewer.LOG.error("The pinned tree could not be kept up to date, so it is off until the game starts again", e);
            failed = true;
            pin = null;
        }
    }

    private static void look() {
        while (ViewerClient.PIN.consumeClick()) hidden = !hidden;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            pin = null;
            stale = true;
            Guiding.forget();
            return;
        }
        if (mc.screen != null) {   // it does not show, and the trees may change
            stale = true;
            return;
        }
        if (hidden || ClientBook.book().size() == 0) return;
        if (stale) done = 0;
        else if (pin != null && pin.done() && ++done >= LAST) {
            MyTrees.trees.pin(null, false);
            MyTrees.save();
            pin = null;
            return;
        }
        if (!stale && ++ticks % 5 != 0) return;
        List<Trees.Tree> on = MyTrees.trees.pinned();
        Pool now = on.isEmpty() ? owned : MyTrees.owned(null);
        Pool chests = on.isEmpty() ? stored : MyTrees.stored();
        boolean guided = MyTrees.trees.isGuiding() && !on.isEmpty();
        if (!stale && chests == stored && now.equals(owned) && !(guided && (Chests.changes() != changes || Guiding.isStale()))) return;
        stale = false;
        owned = now;
        stored = chests;
        work(on);
        if (guided && pin != null && !pin.done()) Guiding.work(on, owned);
        else Guiding.forget();
        changes = Chests.changes();   // it forgets what is gone
    }

    private static void work(List<Trees.Tree> on) {
        pin = null;
        if (on.isEmpty()) return;
        try {
            Pin made = Pin.of(MyTrees.plan(on, owned), owned);
            if (!made.done()) done = 0;
            Trees.Tree tree = MyTrees.trees.isPinned(null) ? null : on.getFirst();
            head = tree == null ? new Line(null, TreeScreen.BOOK, Component.translatable("vexi.tree.all"), Component.empty())
                    : line(tree.thing, !tree.name.isEmpty() ? Component.literal(tree.name) : tree.count == 1 && !tree.thing.isFluid() ? tree.thing.name() : TreeScreen.count(tree.thing, tree.count, true), Component.empty());
            rows = new ArrayList<>();
            for (Plan.Cost c : made.missing()) {
                if (rows.size() == MOST) break;
                rows.add(line(c.thing, c.thing.name(), TreeScreen.count(c.thing, c.left, false)));
            }
            fetch = new ArrayList<>();
            for (var e : made.fetch()) {
                if (fetch.size() == MOST) break;
                fetch.add(line(e.getKey(), e.getKey().name(), TreeScreen.count(e.getKey(), e.getValue(), false)));
            }
            Pin.Next n = made.next();
            next = n == null ? null : new Line(null, new Draw.Icon(n.make().way.station()), Component.translatable("vexi.pin.make", TreeScreen.count(n.make().thing, n.count(), true)), TreeScreen.machine(n.make().way));
            pin = made;
        } catch (RuntimeException | LinkageError e) {   // another mod's recipe; not tried again until something changes
            Viewer.LOG.error("The pinned tree could not be worked out", e);
        }
    }

    private static Line line(Thing thing, Component name, Component count) {
        return new Line(thing, new Draw.Icon(thing.stack), name, count);
    }

    static void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (pin == null || hidden || mc.screen != null || mc.options.hideGui || mc.player == null || mc.getDebugOverlay().showDebugScreen()) return;
        boolean right = MyTrees.trees.pinRight;
        int top = 4;
        if (right) for (MobEffectInstance e : mc.player.getActiveEffects()) if (e.showIcon()) top = Math.max(top, e.getEffect().value().isBeneficial() ? 28 : 54);
        try {
            draw(g, mc.font, right, top, g.guiWidth(), g.guiHeight(), Util.getMillis());
        } catch (RuntimeException | LinkageError e) {   // it is drawn on every frame, and still pinned after a crash
            Viewer.LOG.error("The pinned tree could not be drawn", e);
            pin = null;
        }
    }

    static void draw(GuiGraphics g, Font font, boolean right, int y, int width, int height, long now) {
        Saved saved = ViewerClient.OVERLAY.saved();
        if (Guiding.isOn()) {
            guided(g, font, right, y, width, height, now);
            return;
        }
        Line last = pin.done() || !saved.pinNext ? null : next;
        // room for the hotbar and what stands above it
        int fit = Math.clamp((height - y - 25 - 13 - (last == null ? 0 : 29) - (fetch.isEmpty() ? 0 : 28) - 50) / ROW, 1, saved.pinLines);
        List<Line> rows = Pinned.rows.subList(0, Math.min(Math.max(1, fit - Math.min(2, fetch.size())), Pinned.rows.size()));   // two are kept for the chests
        List<Line> fetch = Pinned.fetch.subList(0, Math.min(fit - rows.size(), Pinned.fetch.size()));
        Component chests = fetch.isEmpty() ? null : Component.translatable("vexi.pin.chests");
        Component others = fetch.isEmpty() || pin.fetch().size() == fetch.size() ? null : Component.translatable("vexi.pin.more", pin.fetch().size() - fetch.size());
        int more = pin.missing().size() - rows.size();
        Component below = pin.done() ? Component.translatable(MyTrees.trees.isPinned(null) ? "vexi.pin.done_all" : "vexi.pin.done") : more > 0 ? Component.translatable("vexi.pin.more", more) : null;
        int most = Math.max(90, width / 2 - 110);   // clear of the top centre, where bosses and Jade are: what is longer is written small
        int w = wide(font, head.name, most);
        for (List<Line> all : List.of(rows, fetch)) for (Line l : all) w = Math.max(w, wide(font, l.name, most - 14 - font.width(l.count)) + 14 + font.width(l.count));
        if (chests != null) w = Math.max(w, font.width(chests));
        if (others != null) w = Math.max(w, font.width(others));
        if (below != null) w = Math.max(w, font.width(below));
        if (last != null) w = Math.max(w, Math.max(wide(font, last.name, most), wide(font, last.count, most)));
        w += 30;
        int h = 25 + ROW * rows.size() + (below == null ? 0 : 13) + (last == null ? 0 : 28) + (rows.isEmpty() && fetch.isEmpty() ? 0 : 1) + (chests == null ? 0 : 15 + ROW * fetch.size()) + (others == null ? 0 : 13);
        int x = right ? width - 4 - w : 4;
        if (saved.pinBack > 0) g.fill(x, y, x + w, y + h, saved.pinBack == 2 ? 0xA8000000 : 0x50000000);
        head(g, font, x, y, w, most, now);
        y += 24;
        y = rows(g, font, rows, x, y, w, most, now);
        if (below != null) {
            g.drawString(font, below, x + 22, y + 2, SOFT, true);
            y += 13;
        }
        if (chests != null) {
            if (!rows.isEmpty()) g.fill(x + 4, y + 1, x + w - 4, y + 2, LINE);
            Draw.small(g, CHEST, x + 7, y + 4, now);
            g.drawString(font, chests, x + 22, y + 5, SOFT, true);
            y = rows(g, font, fetch, x, y + 15, w, most, now);
        }
        if (others != null) {
            g.drawString(font, others, x + 22, y + 2, SOFT, true);
            y += 13;
        }
        if (last == null) return;
        if (!rows.isEmpty() || chests != null) g.fill(x + 4, y + 2, x + w - 4, y + 3, LINE);
        icon(g, last, x + 3, y + 7, now);
        text(g, font, last.name, x + 22, y + 6, most, Draw.WHITE);
        text(g, font, last.count, x + 22, y + 16, most, SOFT);
    }

    /** The same head, then only the next step. */
    private static void guided(GuiGraphics g, Font font, boolean right, int y, int width, int height, long now) {
        Saved saved = ViewerClient.OVERLAY.saved();
        int most = Math.max(90, width / 2 - 110), lines = Math.clamp((height - y - 25 - 72 - 13 - 50) / ROW, 0, saved.pinLines);
        int w = Math.max(wide(font, head.name, most), Guiding.width(font, most, lines)) + 30, h = 25 + Guiding.draw(null, font, 0, 0, w, most, lines, now);
        int x = right ? width - 4 - w : 4;
        if (saved.pinBack > 0) g.fill(x, y, x + w, y + h, saved.pinBack == 2 ? 0xA8000000 : 0x50000000);
        head(g, font, x, y, w, most, now);
        Guiding.draw(g, font, x, y + 24, w, most, lines, now);
    }

    private static void head(GuiGraphics g, Font font, int x, int y, int w, int most, long now) {
        icon(g, head, x + 3, y + 2, now);
        text(g, font, head.name, x + 22, y + 6, most, Draw.WHITE);
        g.fill(x + 4, y + 20, x + w - 4, y + 21, LINE);
        float ready = pin.done() ? 1 : pin.ready();
        if (ready > 0) g.fill(x + 4, y + 20, x + 4 + Math.max(1, (int) ((w - 8) * ready)), y + 21, ready >= 1 ? GREEN : AMBER);
    }

    /** Returns where they end. */
    static int rows(GuiGraphics g, Font font, List<Line> rows, int x, int y, int w, int most, long now) {
        for (Line l : rows) {
            icon(g, l, x + 3, y, now);
            text(g, font, l.name, x + 22, y + 4, most - 14 - font.width(l.count), NAME);
            g.drawString(font, l.count, x + w - 4 - font.width(l.count), y + 4, Draw.WHITE, true);
            y += ROW;
        }
        return y;
    }

    static void icon(GuiGraphics g, Line l, int x, int y, long now) {
        if (l.thing != null && l.thing.stuff != null) Draw.stuff(g, l.thing.stuff, x, y, now);
        else if (l.thing != null && l.thing.isFluid()) Draw.fluid(g, new FluidStack(l.thing.fluid, 1), x, y);
        else l.icon.draw(g, x, y, now);
    }

    static int wide(Font font, Component text, int most) {
        int w = font.width(text);
        return w <= most ? w : (int) Math.ceil(w * Draw.small());
    }

    static void text(GuiGraphics g, Font font, Component text, int x, int y, int most, int colour) {
        if (font.width(text) <= most) g.drawString(font, text, x, y, colour, true);
        else Draw.smallText(g, font, text.getVisualOrderText(), x, y + 1, colour, true);
    }
}
