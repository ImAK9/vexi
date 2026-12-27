package com.ak.vexi.client;

import com.ak.vexi.api.Work;
import com.ak.vexi.tree.Factory;
import com.ak.vexi.tree.Flow;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.tree.Trees;
import com.ak.vexi.tree.Way;
import com.ak.vexi.tree.Ways;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The tree screen's fourth part: the machines that make so many each minute, from left to right, with what makes their power. A box is all machines that
 * make one thing, its bar how busy they are; what comes from outside lies left of it as small pictures, and all of that together at the foot.
 */
final class FactoryView {
    private static final int HIGH = 28, SMALL = 13, ICONS = 4;

    /** Something at the foot: what goes in, or is left over. thing: null for power. */
    private record Foot(int x, int y, int w, @Nullable Thing thing, Component text, List<Component> tip) {}

    /** Left of a box: from outside, or from a line that no line on the screen comes from. */
    private record Raw(Thing thing, double rate, Factory.@Nullable Line from) {}

    final Factory factory;
    final Flow<Factory.Line, Factory.Link> flow;
    private final TreeScreen screen;
    private final Font font;
    private final Map<Factory.Line, List<Raw>> raws = new IdentityHashMap<>();
    private final Map<String, Draw.Icon> machines;
    private final List<Foot> foot = new ArrayList<>();
    private int footHeight, overAt = -1;

    /** machines: their pictures, kept from one to the next. */
    FactoryView(TreeScreen screen, Factory factory, Map<String, Draw.Icon> machines) {
        this.screen = screen;
        this.factory = factory;
        this.machines = machines;
        font = screen.getFont();
        List<Factory.Link> drawn = factory.links.stream().filter(l -> l.from() != null && l.to() != null && !l.fuel() && l.from() != l.to()).toList();
        int wide = 100;
        for (Factory.Line l : factory.lines) wide = Math.max(wide, 27 + Math.max(font.width(title(l)), font.width(product(l))));
        for (int round = 0; ; round++) {   // twice if a line would go back: it becomes a picture beside the box
            raws.clear();
            for (Factory.Line l : factory.lines) raws.put(l, new ArrayList<>());
            for (Factory.Link l : factory.links)
                if (l.to() != null && l.what() instanceof Thing t && !(t.isFluid() && Ways.isGathered(t)) && (l.from() == null || !l.fuel() && !drawn.contains(l))) raws.get(l.to()).add(new Raw(t, l.rate(), l.from()));
            var made = new Flow<>(factory.lines, drawn, Factory.Link::from, Factory.Link::to, new Flow.Look<>() {
                @Override
                public int height(Factory.Line l) {
                    return Math.max(HIGH, 8 * (1 + (int) factory.links.stream().filter(k -> k.to() == l && k.from() != null && !k.fuel()).count()));
                }

                @Override
                public int before(Factory.Line l) {
                    int n = Math.min(ICONS, raws.get(l).size());
                    return n == 0 ? 0 : n * SMALL + 1;
                }

                @Override
                public int column(Factory.Line l) {
                    return l.support ? 1 : 0;   // room for what stands behind it
                }

                @Override
                public int band(Factory.Line l) {
                    return l.support ? 1 : 0;
                }
            }, wide);
            if (made.back.isEmpty() || round > 0) {
                flow = made;
                break;
            }
            drawn = drawn.stream().filter(l -> !made.back.contains(l)).toList();
        }
        foot();
    }

    int footHeight() {
        return footHeight;
    }

    /** The box of what it is all for. */
    Flow.@Nullable Box<Factory.Line> goal() {
        for (var b : flow.boxes) if (isGoal(b.of)) return b;
        return null;
    }

    private boolean isGoal(Factory.Line l) {
        return factory.links.stream().anyMatch(k -> k.from() == l && k.to() == null);
    }

    int right() {
        int right = flow.right;
        for (var b : flow.boxes) if (runs(b.of)) right = Math.max(right, b.x + flow.width + 20 + font.width(behind(b.of)));
        return right;
    }

    // ---- words ----

    /** The machine; without a time only how it is done. */
    static Component machine(Factory.Line l) {
        return l.work == null ? TreeScreen.machine(l.way) : l.work.title();
    }

    private static Component title(Factory.Line l) {
        return l.work == null ? machine(l) : Component.literal(l.count() + " ").append(machine(l));
    }

    private static Component product(Factory.Line l) {
        return l.thing == null ? Component.translatable("vexi.factory.power") : l.thing.name();
    }

    /** "300", "19.2", "0.25"; liquids "250 mB", "1.5 B". */
    static Component amount(@Nullable Thing t, double n) {
        if (t == null || !t.isFluid()) return Component.literal(number(n));
        if (!t.unit().equals("mB")) return Component.literal((number(n) + " " + t.unit()).strip());
        return Component.literal(n < 999.5 ? number(n) + " mB" : number(n / 1000) + " B");
    }

    static String number(double n) {
        if (n >= 999_950) return String.format(Locale.ROOT, "%.1fM", n / 1_000_000);
        String s = String.format(Locale.ROOT, n >= 99.95 ? "%,.0f" : n >= 9.95 ? "%.1f" : n >= 0.01 ? "%.2f" : "%.4f", n);
        return s.contains(".") ? s.replaceAll("\\.?0+$", "") : s;
    }

    private static final Component RUNS = Component.translatable("vexi.factory.runs"), POWERS = Component.translatable("vexi.factory.powers"), BUILD = Component.translatable("vexi.factory.build");

    private static Component behind(Factory.Line l) {
        return l.thing == null ? POWERS : RUNS;
    }

    /** Whether all it makes only runs the machines, so no line goes on from it. */
    private boolean runs(Factory.Line l) {
        boolean any = false;
        for (Factory.Link k : factory.links) if (k.from() == l) {
            if (!k.fuel()) return false;
            any = true;
        }
        return any;
    }

    // ---- the foot ----

    private int buildWidth() {
        return font.width(BUILD) + 14;
    }

    private int buildX() {
        return screen.right() - 10 - buildWidth();
    }

    boolean onBuild(double mx, double my) {
        return !factory.lines.isEmpty() && mx >= buildX() && mx < buildX() + buildWidth() && my >= screen.height - 29 && my < screen.height - 13;
    }

    /** Two groups under each other from the bottom up, the button beside the last line. */
    private void foot() {
        foot.clear();
        overAt = -1;
        if (factory.lines.isEmpty()) return;
        List<Foot> in = new ArrayList<>(), over = new ArrayList<>();
        factory.wanted.forEach((unit, n) -> in.add(foot(null, Component.translatable("vexi.factory.tick", number(n / Factory.MINUTE), unit), Component.translatable("vexi.factory.wanted"))));
        factory.in.forEach((t, n) -> in.add(foot(t, amount(t, n), Component.translatable("vexi.factory.each", amount(t, n)))));
        factory.over.forEach((t, n) -> over.add(foot(t, amount(t, n), Component.translatable("vexi.factory.each", amount(t, n)))));
        int y = place(in, 0, 2, over.isEmpty());
        if (!over.isEmpty()) {
            overAt = y + 2;
            y = place(over, overAt, 1, true);
        }
        footHeight = y + 8;
        int top = screen.height - 11 - y;
        foot.replaceAll(f -> new Foot(f.x, f.y + top, f.w, f.thing, f.text, f.tip));
        if (overAt >= 0) overAt += top;
    }

    private Foot foot(@Nullable Thing t, Component text, Component tip) {
        return new Foot(0, 0, (t == null ? 0 : 19) + font.width(text), t, text, List.of(tip));
    }

    /** In at most so many lines below a word; what is too much is only told of. Returns where they end. */
    private int place(List<Foot> all, int y, int most, boolean last) {
        int left = screen.left() + 10, x = left, line = 1;
        y += 11;
        for (int i = 0; i < all.size(); i++) {
            Foot f = all.get(i);
            // the button is beside the last line, and whether this is the last is only known behind it
            int end = last ? buildX() - 8 : screen.right() - 10, more = i + 1 < all.size() && line == most ? 28 : 0;
            if (x > left && x + f.w + more > end) {
                if (line == most) {
                    List<Component> rest = new ArrayList<>();
                    for (Foot r : all.subList(i, all.size())) rest.add(r.thing == null ? r.text : Component.literal(r.text.getString() + " ").append(r.thing.name()));
                    Component text = Component.literal("+" + rest.size());
                    foot.add(new Foot(x, y, font.width(text), null, text, rest));
                    break;
                }
                line++;
                x = left;
                y += 19;
            }
            foot.add(new Foot(x, y, f.w, f.thing, f.text, f.tip));
            x += f.w + 12;
        }
        return y + 18;
    }

    private @Nullable Foot footOf(double mx, double my) {
        for (Foot f : foot) if (mx >= f.x && my >= f.y && mx < f.x + f.w && my < f.y + 16) return f;
        return null;
    }

    /** What lies there at the foot. */
    @Nullable Thing footAt(double mx, double my) {
        Foot f = footOf(mx, my);
        return f == null ? null : f.thing;
    }

    void drawFoot(GuiGraphicsExtractor g, int mx, int my, boolean free, long now) {
        if (factory.lines.isEmpty()) return;
        int left = screen.left() + 10, top = screen.height - 3 - footHeight;
        g.fill(screen.left() + 7, top - 6, screen.right() - 7, top - 5, Draw.LINE);
        g.text(font, Component.translatable("vexi.factory.in"), left, top, Draw.SOFT, false);
        if (overAt >= 0) g.text(font, Component.translatable("vexi.factory.over"), left, overAt, Draw.SOFT, false);
        Foot on = free ? footOf(mx, my) : null;
        for (Foot f : foot) {
            if (f == on) g.fill(f.x - 2, f.y - 1, f.x + f.w + 2, f.y + 17, 0x40FFFFFF);
            if (f.thing != null) screen.icon(f.thing, g, f.x, f.y, now);
            g.text(font, f.text, f.x + (f.thing == null ? 0 : 19), f.y + 4, Draw.TEXT, false);
        }
        int x = buildX(), y = screen.height - 29;
        g.fill(x, y, x + buildWidth(), y + 16, free && onBuild(mx, my) ? Draw.LIGHT : TreeScreen.CHOSEN);
        g.outline(x, y, buildWidth(), 16, Draw.MID);
        g.text(font, BUILD, x + 7, y + 4, Draw.TEXT, false);
        if (free && onBuild(mx, my)) screen.lines(g, List.of(Component.translatable("vexi.factory.build_tip")), mx, my);
        else if (on != null && on.thing == null) screen.lines(g, on.tip, mx, my);
        else if (on != null) {
            List<Component> tip = new ArrayList<>(on.tip);
            tip.add(Component.translatable("vexi.tree.click"));
            screen.tip(g, on.thing, tip, mx, my);
        }
    }

    // ---- the boxes ----

    List<TreeScreen.Spot> spots() {
        List<TreeScreen.Spot> all = new ArrayList<>();
        for (var b : flow.boxes) {
            List<Raw> raw = raws.get(b.of);
            for (int i = 0; i < Math.min(ICONS, raw.size()); i++) all.add(TreeScreen.Spot.raw(rawX(b, i), b.y + (b.h - 12) / 2, raw.get(i).thing, b.of, i));
            all.add(TreeScreen.Spot.line(b.x, b.y, flow.width, b.h, b.of));
        }
        return all;
    }

    private int rawX(Flow.Box<Factory.Line> b, int i) {
        return b.x - 1 - (Math.min(ICONS, raws.get(b.of).size()) - i) * SMALL;
    }

    /** under: what the mouse is on. */
    void draw(GuiGraphicsExtractor g, TreeScreen.@Nullable Spot under, long now, double left, double top, double right, double bottom) {
        Factory.Line hot = under == null ? null : under.line();
        for (int k = 0; k < 2; k++) for (var w : flow.wires) {   // those of the box under the mouse lie above the others
            boolean on = hot != null && under.raw() < 0 && (w.of().from() == hot || w.of().to() == hot);
            if (on == (k == 1)) wire(g, w.points(), on);
        }
        for (var w : flow.wires) if (w.of().what() instanceof Thing t && !t.equals(w.of().from().thing)) {   // what comes out beside: it stands on the line
            int[] p = w.points();
            int best = 2;
            for (int i = 4; i < p.length; i += 2) if (p[i] - p[i - 2] > p[best] - p[best - 2]) best = i;
            small(g, t, (p[best] + p[best - 2]) / 2 - 6, p[best - 1] - 6, now);
        }
        for (var b : flow.boxes) {
            if (b.x > right || b.x + flow.width < left - 4 * SMALL || b.y > bottom || b.y + b.h < top) continue;
            box(g, b, b.of == hot && under.raw() < 0, now);
        }
    }

    private void small(GuiGraphicsExtractor g, Thing t, int x, int y, long now) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.75F, 0.75F);
        screen.icon(t, g, 0, 0, now);
        g.pose().popMatrix();
    }

    private static void wire(GuiGraphicsExtractor g, int[] p, boolean on) {
        int colour = on ? Draw.TEXT : Draw.MID, wide = on ? 2 : 1;
        for (int i = 2; i < p.length; i += 2) {
            int x0 = p[i - 2], x1 = p[i], y0 = Math.min(p[i - 1], p[i + 1]), y1 = Math.max(p[i - 1], p[i + 1]);
            if (x0 != x1 || y0 != y1) g.fill(x0, y0, x1 + (y0 == y1 ? 0 : wide), y1 + wide, colour);
        }
        int x = p[p.length - 2], y = p[p.length - 1];
        for (int i = 0; i < 4; i++) g.fill(x - 4 + i, y - 3 + i, x - 3 + i, y + 4 - i, colour);
    }

    private void box(GuiGraphicsExtractor g, Flow.Box<Factory.Line> b, boolean hot, long now) {
        Factory.Line l = b.of;
        int x = b.x, y = b.y, w = flow.width;
        boolean goal = isGoal(l), held = factory.held == l;
        g.fill(x, y, x + w, y + b.h, goal ? Draw.LIGHT : hot ? 0xFFEDEDED : TreeScreen.CARD);
        g.outline(x, y, w, b.h, held ? TreeScreen.AMBER : goal || hot ? Draw.TEXT : Draw.MID);
        if (l.work != null || !l.way.station().isEmpty()) icon(l.way, l.work).draw(g, x + 4, y + (b.h - 18) / 2, now);
        int text = y + (b.h - 22) / 2;
        g.text(font, title(l), x + 24, text, held ? TreeScreen.AMBER_TEXT : Draw.TEXT, false);
        g.text(font, product(l), x + 24, text + 10, Draw.SOFT, false);
        if (l.work != null) {
            g.fill(x + 1, y + b.h - 3, x + w - 1, y + b.h - 1, 0xFFB4B4B4);
            g.fill(x + 1, y + b.h - 3, x + 1 + Math.max(1, (int) ((w - 2) * l.load())), y + b.h - 1, held ? TreeScreen.AMBER : TreeScreen.GREEN);
        }
        List<Raw> raw = raws.get(l);
        for (int i = 0; i < Math.min(ICONS, raw.size()); i++) small(g, raw.get(i).thing, rawX(b, i), y + (b.h - 12) / 2, now);
        if (runs(l)) {
            int m = y + b.h / 2;
            g.fill(x + w, m, x + w + 12, m + 1, Draw.MID);
            for (int i = 0; i < 4; i++) g.fill(x + w + 11 + i, m - 3 + i, x + w + 12 + i, m + 4 - i, Draw.MID);
            g.text(font, behind(l), x + w + 20, m - 4, Draw.SOFT, false);
        }
    }

    private Draw.Icon icon(Way way, @Nullable Work work) {
        return machines.computeIfAbsent(work == null ? way.kind().toString() : work.id(), k -> new Draw.Icon(work == null ? way.station() : work.machine()));
    }

    void tip(GuiGraphicsExtractor g, TreeScreen.Spot s, int mx, int my) {
        Factory.Line l = s.line();
        List<Component> tip = new ArrayList<>();
        if (s.raw() >= 0) {
            Raw r = raws.get(l).get(s.raw());
            tip.add(Component.translatable("vexi.factory.each", amount(r.thing, r.rate)));
            if (r.from != null) tip.add(Component.translatable("vexi.factory.from", machine(r.from)));
            if (raws.get(l).size() > ICONS) tip.add(Component.translatable("vexi.tree.into_more", raws.get(l).size() - ICONS));
            tip.add(Component.translatable("vexi.tree.click"));
            screen.tip(g, r.thing, tip, mx, my);
            return;
        }
        if (l.thing == null) tip.add(Component.translatable("vexi.factory.tick", number(l.made / Factory.MINUTE), l.unit));
        else tip.add(Component.translatable("vexi.factory.each", amount(l.thing, l.made)));
        Map<Component, Double> to = new LinkedHashMap<>();
        double energy = 0;
        String unit = "";
        for (Factory.Link k : factory.links) {
            if (k.from() == l && k.to() != null && l.thing != null && k.what() instanceof Thing) {
                if (k.what().equals(l.thing)) to.merge(k.fuel() ? RUNS : product(k.to()), k.rate(), Double::sum);
            }
            if (k.to() == l && k.what() instanceof String u) {
                energy += k.rate();
                unit = u;
            }
        }
        int n = 0;
        if (to.size() > 1) for (var e : to.entrySet().stream().sorted(Map.Entry.<Component, Double>comparingByValue().reversed()).toList()) {
            if (n++ == 8) {
                tip.add(Component.translatable("vexi.tree.into_more", to.size() - 8));
                break;
            }
            tip.add(e.getKey() == RUNS ? Component.translatable("vexi.factory.for_machines", amount(l.thing, e.getValue())) : Component.translatable("vexi.tree.into", amount(l.thing, e.getValue()), e.getKey()));
        }
        if (l.work == null) tip.add(Component.translatable("vexi.factory.unknown"));
        else {
            tip.add(Component.translatable("vexi.factory.busy", Math.round(100 * l.load())));
            if (energy > 0) tip.add(Component.translatable("vexi.factory.takes", number(energy / Factory.MINUTE), unit));
            if (l.work.unit() == null) tip.add(Component.translatable("vexi.factory.unknown_fuel"));
        }
        tip.add(Component.translatable(l.work == null ? "vexi.tree.click" : l.thing == null ? "vexi.factory.click_power" : "vexi.factory.click"));
        if (l.thing != null) screen.tip(g, l.thing, tip, mx, my);
        else {
            tip.addFirst(machine(l));
            screen.lines(g, tip, mx, my);
        }
    }

    // ---- picking the machine ----

    /** Which machine a line has, how many of each it would take, and how many the player has. */
    final class Machines extends TreeScreen.Popup {
        private static final int LINE = 20, MOST = 8;

        private record Entry(Way way, Work work, long count, boolean chosen) {}

        private final Factory.Line line;
        private final Trees.@Nullable Tree tree;
        private final List<Entry> all = new ArrayList<>();
        private final int numbers;
        private int first;

        Machines(Factory.Line held, Trees.@Nullable Tree tree) {
            screen.super();
            this.tree = tree;
            Factory.Line full = factory.full.lines.stream().filter(l -> l.key().equals(held.key())).findFirst().orElse(held);   // as many as it would take if nothing held it back
            line = full;
            if (line.unit == null) for (Work w : line.way.works()) all.add(new Entry(line.way, w, line.count(w), w.id().equals(line.work.id())));
            else for (Way way : MyTrees.ways().power(line.unit)) for (Work w : way.works()) if (w.energy() < 0)
                all.add(new Entry(way, w, Math.max(1, (long) Math.ceil(line.made / Factory.MINUTE * w.ticks() / -w.energy() - 1e-6)), way.id().equals(line.way.id()) && w.id().equals(line.work.id())));
            int number = 0, name = 0;
            for (Entry e : all) {
                number = Math.max(number, font.width(FactoryView.number(e.count)));
                name = Math.max(name, font.width(e.work.title()) + (line.unit == null ? 0 : 20));
            }
            numbers = number;
            w = Math.max(30 + numbers + 7 + name + 12, tree == null ? 0 : 10 + font.width(HAVE) + 54);
            h = 10 + shown() * LINE + (tree == null ? 0 : 26);
        }

        private int shown() {
            return Math.min(MOST, all.size());
        }

        private int haveY() {
            return y + h - 25;
        }

        private boolean onHave(double mx, double my) {
            return tree != null && mx >= x + w - 46 && mx < x + w - 8 && my >= haveY() && my < haveY() + 18;
        }

        private int entry(double mx, double my) {
            int i = Math.floorDiv((int) my - y - 5, LINE);
            return on(mx, my) && i >= 0 && i < shown() ? first + i : -1;
        }

        @Override
        void draw(GuiGraphicsExtractor g, int mx, int my, long now) {
            Draw.panel(g, x, y, w, h);
            int on = entry(mx, my);
            for (int i = 0; i < shown(); i++) {
                Entry e = all.get(first + i);
                int at = y + 5 + i * LINE;
                if (e.chosen || first + i == on) g.fill(x + 5, at, x + w - 5, at + LINE - 1, e.chosen ? TreeScreen.CHOSEN : 0x40FFFFFF);
                icon(e.way, e.work).draw(g, x + 8, at + 1, now);
                String n = FactoryView.number(e.count);
                g.text(font, n, x + 30 + numbers - font.width(n), at + 6, Draw.TEXT, false);
                g.text(font, e.work.title(), x + 37 + numbers, at + 6, Draw.TEXT, false);
                if (line.unit != null && !e.way.in().isEmpty()) screen.icon(e.way.in().getFirst().any().getFirst(), g, x + w - 26, at + 1, now);
            }
            if (all.size() > MOST) {
                int track = MOST * LINE - 2, bar = Math.max(6, track * MOST / all.size()), from = y + 6 + (track - bar) * first / (all.size() - MOST);
                g.fill(x + w - 5, from, x + w - 4, from + bar, Draw.MID);
            }
            if (tree == null) return;
            int fx = x + w - 46, fy = haveY();
            g.fill(x + 7, fy - 3, x + w - 7, fy - 2, Draw.LINE);
            g.text(font, HAVE, x + 10, fy + 5, Draw.TEXT, false);
            TreeScreen.field(g, fx, fy, 38);
            Integer n = tree.have.get(line.key());
            g.centeredText(font, n == null ? "-" : String.valueOf(n), fx + 19, fy + 5, Draw.WHITE);
            if (onHave(mx, my)) screen.lines(g, List.of(Component.translatable("vexi.factory.have_tip")), mx, my);
        }

        @Override
        void click(double mx, double my) {
            int i = entry(mx, my);
            if (i >= 0) {
                Entry e = all.get(i);
                if (line.unit != null) MyTrees.trees.power.put(line.unit, e.way.id());
                MyTrees.trees.machines.put(e.way.kind().toString(), e.work.id());
                screen.done(null);
            } else if (onHave(mx, my)) {
                Integer n = tree.have.get(line.key());
                screen.edit(x + w - 45, haveY() + 1, 36, n == null ? "" : String.valueOf(n), text -> {
                    long typed = com.ak.vexi.tree.Sum.of(text);
                    if (typed > 0) tree.have.put(line.key(), (int) typed);
                    else tree.have.remove(line.key());
                    screen.done(tree);
                });
            }
        }

        @Override
        void wheel(double mx, double my, int way) {
            first = Math.clamp(first + way, 0, Math.max(0, all.size() - MOST));
        }
    }

    private static final Component HAVE = Component.translatable("vexi.factory.have");
}
