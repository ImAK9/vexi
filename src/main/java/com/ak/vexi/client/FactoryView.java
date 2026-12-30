package com.ak.vexi.client;

import com.ak.vexi.Nums;
import com.ak.vexi.api.Upgrade;
import com.ak.vexi.api.Work;
import com.ak.vexi.tree.Factory;
import com.ak.vexi.tree.Flow;
import com.ak.vexi.tree.Pace;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.tree.Trees;
import com.ak.vexi.tree.Way;
import com.ak.vexi.tree.Ways;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The tree screen's fourth part: the machines that make so many each minute, from left to right, with what makes their power. A box is all machines that
 * make one thing, its bar how busy they are; what comes from outside lies left of it as small pictures, and all of that together at the foot. While it is
 * being built the bar is how many stand, and the foot says how far it is and what to build next.
 */
final class FactoryView {
    private static final int HIGH = 28, SMALL = 13, ICONS = 4, GROUP = 44, PAD = 5;

    /** Something at the foot: what goes in, or is left over, in a slot with how many below it. x: its slot's. what: a thing, a unit of power, or null for how many more there are, without a slot. */
    private record Foot(int x, int y, boolean over, @Nullable Object what, Component text, Component name, RowTip.Rows tip) {}

    private record Group(int x, int y, int w, Component title) {}

    /** Left of a box: from outside, or from a line that no line on the screen comes from. */
    private record Raw(Thing thing, double rate, Factory.@Nullable Line from) {}

    final Factory factory;
    final Flow<Factory.Line, Factory.Link> flow;
    private final TreeScreen screen;
    private final Font font;
    private final Map<Factory.Line, List<Raw>> raws = new IdentityHashMap<>();
    private final Map<String, Draw.Icon> machines;
    private final List<Foot> foot = new ArrayList<>();
    /** The boxes around what goes in and what is left over. */
    private final List<Group> groups = new ArrayList<>();
    private int footHeight;
    /** What the mouse is on at the foot, and the boxes that lie bright: they take or make it. */
    private @Nullable Foot on;
    private final Set<Factory.Line> bright = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Trees.@Nullable Tree tree;
    private final Map<String, Factory.Power> power;
    /** How far it is built, or null while nobody builds it. */
    final Factory.@Nullable Built built;

    /** machines: their pictures, kept from one to the next. */
    /** tree: null for all together. */
    FactoryView(TreeScreen screen, Factory factory, Trees.@Nullable Tree tree, Map<String, Draw.Icon> machines) {
        this.screen = screen;
        this.factory = factory;
        this.machines = machines;
        this.tree = tree;
        power = factory.power();
        built = tree != null && tree.building && !factory.lines.isEmpty() ? factory.built(tree.built) : null;
        font = net.minecraft.client.Minecraft.getInstance().font;
        List<Factory.Link> drawn = factory.links.stream().filter(l -> l.from() != null && l.to() != null && !l.fuel() && l.from() != l.to()).toList();
        for (int round = 0; ; round++) {   // twice if a line would go back: it becomes a picture beside the box
            raws.clear();
            for (Factory.Line l : factory.lines) raws.put(l, new ArrayList<>());
            for (Factory.Link l : factory.links)
                if (l.to() != null && l.what() instanceof Thing t && !(t.isFluid() && Ways.isGathered(t)) && (l.from() == null || !l.fuel() && !drawn.contains(l))) raws.get(l.to()).add(new Raw(t, l.rate(), l.from()));
            var made = new Flow<>(factory.lines, drawn, Factory.Link::from, Factory.Link::to, new Flow.Look<>() {
                @Override
                public int width(Factory.Line l) {
                    return Math.max(70, 27 + Math.max(font.width(title(l)), font.width(second(l)) + (built == null || l.work == null ? 0 : 8 + font.width(number(l.count()) + "/" + number(l.count()))) + (l.upgrades.isEmpty() ? 0 : 5 + 9 * l.upgrades.size())));
                }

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

                @Override
                public int words(Factory.Line l) {
                    return runs(l) ? 10 * behind(l).size() : 0;
                }
            });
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
        for (var b : flow.boxes) if (runs(b.of)) right = Math.max(right, b.x + b.w + 20 + behind(b.of).stream().mapToInt(font::width).max().orElse(0));
        return right;
    }

    // ---- words ----

    /** The machine; without a time only how it is done. */
    static Component machine(Factory.Line l) {
        return l.work == null ? TreeScreen.machine(l.way) : Thing.plain(l.work.title());
    }

    private Component title(Factory.Line l) {
        return l.work == null || built != null ? machine(l) : Component.literal(l.count() + " ").append(machine(l));
    }

    private static Component product(Factory.Line l) {
        return l.thing == null ? Component.translatable("vexi.factory.power") : l.thing.name();
    }

    /** The line below: what it makes, and how many of what it is all for. */
    private Component second(Factory.Line l) {
        double n = factory.goals.stream().filter(g -> g.thing().equals(l.thing)).mapToDouble(Factory.Goal::rate).sum();
        return n <= 0 ? product(l) : Component.literal("").append(each(l.thing, n)).append(" ").append(product(l));
    }

    private long stands(Factory.Line l) {
        return Math.min(l.count(), tree.built.getOrDefault(l.built(), 0));
    }

    private String stand(Factory.Line l) {
        return number(stands(l)) + "/" + number(l.count());
    }

    /** How wide what says how many stand is: a number, or a tick. */
    private int mark(Factory.Line l) {
        return stands(l) >= l.count() ? 7 : font.width(stand(l));
    }

    private static Component tick(double n, String unit) {
        return Component.literal(number(n) + " " + unit + (Pace.isStress(unit) ? "" : "/t"));
    }

    /** "20 EU/t on average", "24 EU/t at most"; one line if that is the same. */
    private static List<Component> power(Factory.Power p, String unit) {
        Component average = tick(p.average(), unit), most = tick(p.most(), unit);
        return average.equals(most) || Pace.isStress(unit) ? List.of(most) : List.of(Component.translatable("vexi.factory.average", average), Component.translatable("vexi.factory.most", most));
    }

    /** So many each second, minute or hour; "in", "over" and the like. */
    static Component text(String key, Object... with) {
        return text(MyTrees.trees.per, key, with);
    }

    private static Component text(Factory.Per per, String key, Object... with) {
        return Component.translatable("vexi.factory." + key + (per == Factory.Per.MINUTE ? "" : "_" + per.name().toLowerCase(Locale.ROOT)), with);
    }

    /** What is so many each minute, for the time the player wants to see. */
    private static Component each(@Nullable Thing t, double minute) {
        return amount(t, MyTrees.trees.per.of(minute));
    }

    /** "300", "19.2", "0.25"; liquids "250 mB", "1.5 B". */
    static Component amount(@Nullable Thing t, double n) {
        if (t == null || !t.isFluid()) return Component.literal(number(n));
        if (!t.unit().equals("mB")) return Component.literal((number(n) + " " + t.unit()).strip());
        return Component.literal(n < 999.5 ? number(n) + " mB" : number(n / 1000) + " B");
    }

    static String number(double n) {
        if (n >= 999_950) return String.format(Locale.ROOT, "%.1fM", n / 1_000_000);
        String s = String.format(Locale.ROOT, n >= 99.95 ? "%,.0f" : n >= 9.95 ? "%.1f" : n >= 0.0995 ? "%.2f" : n >= 0.00995 ? "%.3f" : "%.4f", n);
        return s.contains(".") ? s.replaceAll("\\.?0+$", "") : s;
    }

    private static final Component RUNS = Component.translatable("vexi.factory.runs"), BUILD = Component.translatable("vexi.factory.build"), BUILD_IT = Component.translatable("vexi.factory.build_it");

    private List<Component> behind(Factory.Line l) {
        Factory.Power p = l.unit == null ? null : power.get(l.unit);
        return p == null ? List.of(RUNS) : power(p, l.unit);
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

    private Component buildWord() {
        return tree == null ? BUILD : BUILD_IT;
    }

    private int buildWidth() {
        return font.width(buildWord()) + 14;
    }

    private int buildX() {
        return screen.right() - 10 - buildWidth();
    }

    boolean onBuild(double mx, double my) {
        return !factory.lines.isEmpty() && mx >= buildX() && mx < buildX() + buildWidth() && my >= screen.height - 29 && my < screen.height - 13;
    }

    /** What goes in and beside it what is left over, or below it if there is no room; the button is at the right of the last. */
    private void foot() {
        foot.clear();
        groups.clear();
        if (factory.lines.isEmpty()) return;
        if (built != null) {
            footHeight = 60;
            return;
        }
        List<Foot> in = new ArrayList<>(), over = new ArrayList<>();
        factory.wanted.forEach((unit, n) -> {
            RowTip.Rows tip = new RowTip.Rows();
            power(power.get(unit), unit).forEach(tip::note);
            in.add(new Foot(0, 0, false, unit, tick(power.get(unit).most(), unit), Component.translatable("vexi.factory.wanted"), tip));
        });
        factory.in.forEach((t, n) -> in.add(foot(t, each(t, n), false)));
        factory.over.forEach((t, n) -> over.add(foot(t, each(t, n), true)));
        int left = screen.left() + 8, end = buildX() - 6, high = GROUP, beside = left + Math.max(font.width(IN), wide(in)) + 2 * PAD + 4;
        if (over.isEmpty()) place(in, IN, left, 0, end);
        else if (beside + Math.max(font.width(BESIDE), wide(over)) + 2 * PAD <= end) {
            place(in, IN, left, 0, beside - 4);
            place(over, BESIDE, beside, 0, end);
        } else {
            place(in, IN, left, 0, screen.right() - 8);
            place(over, OVER, left, GROUP + 3, end);
            high += GROUP + 3;
        }
        footHeight = high + 8;
        int top = screen.height - 13 - high;   // they end where the button does
        foot.replaceAll(f -> new Foot(f.x, f.y + top, f.over, f.what, f.text, f.name, f.tip));
        groups.replaceAll(o -> new Group(o.x, o.y + top, o.w, o.title));
    }

    private final Component IN = text("in"), OVER = text("over"), BESIDE = Component.translatable("vexi.tree.over");

    private Foot foot(Thing t, Component text, boolean over) {
        RowTip.Rows tip = new RowTip.Rows().fact(text("rate"), text).head(over ? "vexi.tip.from" : "vexi.tip.into");
        Map<Factory.Line, Double> all = new IdentityHashMap<>();
        if (!over) for (Factory.Link k : factory.links) if (k.from() == null && k.to() != null && k.what().equals(t)) all.merge(k.to(), k.rate(), Double::sum);
        List<Factory.Line> lines = new ArrayList<>(factory.lines.stream().filter(l -> over ? l.makes(t) : all.containsKey(l)).toList());
        if (!over) lines.sort(Comparator.comparingDouble(l -> -all.get(l)));
        for (Factory.Line l : lines.subList(0, Math.min(6, lines.size()))) tip.part(icon(l.way, l.work)::draw, machine(l), over ? product(l) : each(t, all.get(l)));
        if (lines.size() > 6) tip.part(null, Component.translatable("vexi.tree.into_more", lines.size() - 6), Component.empty());
        return new Foot(0, 0, over, t, text, t.name(), tip.hint("click", "recipe"));
    }

    /** How far one slot of a group is from the next: all alike, wide enough for the longest number. */
    private int cell(List<Foot> all) {
        return Math.max(18, all.stream().mapToInt(f -> font.width(f.text)).max().orElse(0)) + 5;
    }

    /** How far the first slot is behind the start: it or its number, whichever is wider, is right there. */
    private int first(List<Foot> all) {
        return Math.max(0, font.width(all.get(0).text) - 18) / 2;
    }

    /** How wide a group is, from the start of its first slot or number to the end of the last. */
    private int wide(List<Foot> all) {
        return all.isEmpty() ? 0 : first(all) + (all.size() - 1) * cell(all) + 9 + Math.max(18, font.width(all.get(all.size() - 1).text) + 1) / 2;
    }

    /** A box with one line of slots below a word; what is too much is only told of. */
    private void place(List<Foot> all, Component title, int left, int y, int end) {
        groups.add(new Group(left, y, end - left, title));
        if (all.isEmpty()) return;
        left += PAD;
        end -= PAD;
        int show = all.size();
        if (left + wide(all) > end) while (--show > 1 && left + show * cell(all.subList(0, show)) + 18 > end);
        int cell = cell(all.subList(0, show)), x = left + first(all);
        for (int i = 0; i < show; i++) {
            Foot f = all.get(i);
            foot.add(new Foot(x + i * cell, y + 13, f.over, f.what, f.text, f.name, f.tip));
        }
        if (show == all.size()) return;
        RowTip.Rows rest = new RowTip.Rows();
        for (Foot r : all.subList(show, all.size())) rest.fact(r.what instanceof Thing t ? screen.picture(t) : Draw::bolt, r.name, r.text);
        foot.add(new Foot(x + show * cell - (cell - 18) / 2 + 2, y + 13, false, null, Component.literal("+" + (all.size() - show)), title, rest));
    }

    private @Nullable Foot footOf(double mx, double my) {
        for (Foot f : foot) if (mx >= f.x && my >= f.y && mx < f.x + 18 && my < f.y + (f.what == null ? 18 : 28)) return f;
        return null;
    }

    /** What lies there at the foot. */
    @Nullable Thing footAt(double mx, double my) {
        Foot f = footOf(mx, my);
        return f != null && f.what instanceof Thing t ? t : null;
    }

    /** What the mouse is on, before anything is drawn. */
    void point(boolean free, double mx, double my) {
        on = free ? footOf(mx, my) : null;
        bright.clear();
        if (on != null && on.what != null) for (Factory.Line l : factory.lines) if (on.over ? on.what instanceof Thing t && l.makes(t) : factory.takes(l, on.what)) bright.add(l);
    }

    /** Whether what the mouse is on above takes this from outside or leaves it over. */
    private boolean isOf(Foot f, TreeScreen.@Nullable Spot under) {
        if (f.what == null || under == null || under.line() == null) return false;
        if (under.raw() >= 0) return !f.over && f.what.equals(raws.get(under.line()).get(under.raw()).thing);
        return f.over ? f.what instanceof Thing t && under.line().makes(t) : factory.takes(under.line(), f.what);
    }

    void drawFoot(GuiGraphics g, TreeScreen.@Nullable Spot under, int mx, int my, boolean free, long now) {
        if (factory.lines.isEmpty()) return;
        int left = screen.left() + 10, top = screen.height - 3 - footHeight;
        if (built != null) progress(g, left, top, now);
        for (Group o : groups) {
            Draw.box(g, o.x, o.y, o.w, GROUP, Draw.MID, TreeScreen.CARD);
            g.drawString(font, o.title, o.x + PAD, o.y + 3, Draw.SOFT, false);
        }
        for (Foot f : foot) {
            if (f.what == null) {
                g.drawString(font, f.text, f.x, f.y + 5, f == on ? Draw.TEXT : Draw.SOFT, false);
                continue;
            }
            if (f == on || isOf(f, under)) Draw.box(g, f.x, f.y, 18, 18, Draw.TEXT, Draw.LIGHT);
            else Draw.slot(g, f.x, f.y, 18);
            if (f.what instanceof Thing t) screen.icon(t, g, f.x + 1, f.y + 1, now);
            else Draw.bolt(g, f.x + 1, f.y + 1, now);
            g.drawString(font, f.text, f.x + 9 - font.width(f.text) / 2, f.y + 20, Draw.TEXT, false);
        }
        int x = buildX(), y = screen.height - 29;
        g.fill(x, y, x + buildWidth(), y + 16, built != null || free && onBuild(mx, my) ? Draw.LIGHT : TreeScreen.CHOSEN);
        g.renderOutline(x, y, buildWidth(), 16, built != null ? Draw.TEXT : Draw.MID);
        g.drawString(font, buildWord(), x + 7, y + 4, Draw.TEXT, false);
        if (free && onBuild(mx, my)) screen.lines(g, tree == null ? List.of(Component.translatable("vexi.factory.build_tip")) : List.of(Component.translatable("vexi.factory.build_it_tip"), Component.translatable("vexi.factory.build_it_cost")), mx, my);
        else if (on != null && on.what instanceof Thing t) screen.tip(g, t, on.tip, mx, my);
        else if (on != null) screen.tip(g, on.name, on.tip, mx, my);
    }

    /** How much stands and what that makes, and what to build next. */
    private void progress(GuiGraphics g, int left, int top, long now) {
        int end = screen.right() - 10;
        Factory.Goal goal = factory.goals.get(0);
        Component stand = Component.translatable("vexi.factory.built", number(built.built()), number(built.all()));
        Component makes = text("now", each(goal.thing(), goal.rate() * built.rate()), each(goal.thing(), goal.rate()));
        g.drawString(font, stand, left, top, Draw.TEXT, false);
        if (left + font.width(stand) + 10 + font.width(makes) <= end) g.drawString(font, makes, end - font.width(makes), top, Draw.SOFT, false);
        g.fill(left, top + 13, end, top + 16, 0xFFA8A8A8);
        g.fill(left, top + 13, left + (int) ((end - left) * built.built() / Math.max(1, built.all())), top + 16, TreeScreen.GREEN);
        int y = top + 31, x = left + 24, most = buildX() - 8 - x;
        Draw.slot(g, left, y, 18);
        Factory.Line next = built.next();
        if (next == null) {
            screen.icon(goal.thing(), g, left + 1, y + 1, now);
            words(g, Component.translatable("vexi.factory.all_built"), x, y + 5, most, Draw.TEXT);
            return;
        }
        icon(next.way, next.work).draw(g, left + 1, y + 1, now);
        words(g, Component.translatable("vexi.factory.next", number(built.more()), machine(next)), x, y, most, Draw.TEXT);
        words(g, built.rate() >= 1 ? Component.translatable("vexi.factory.then_all") : built.then() - built.rate() > 1e-9 ? text("then", each(goal.thing(), goal.rate() * built.then())) : product(next), x, y + 10, most, Draw.SOFT);
    }

    /** In one line, small if it would not fit. */
    private void words(GuiGraphics g, Component text, int x, int y, int most, int colour) {
        if (font.width(text) <= most) g.drawString(font, text, x, y, colour, false);
        else Draw.smallText(g, font, font.split(text, (int) (most / Draw.small())).get(0), x, y + 1, colour, false);
    }

    // ---- the boxes ----

    List<TreeScreen.Spot> spots() {
        List<TreeScreen.Spot> all = new ArrayList<>();
        for (var b : flow.boxes) {
            List<Raw> raw = raws.get(b.of);
            for (int i = 0; i < Math.min(ICONS, raw.size()); i++) all.add(TreeScreen.Spot.raw(rawX(b, i), b.y + (b.h - 12) / 2, raw.get(i).thing, b.of, i));
            all.add(TreeScreen.Spot.line(b.x, b.y, b.w, b.h, b.of));
        }
        return all;
    }

    private int rawX(Flow.Box<Factory.Line> b, int i) {
        return b.x - 1 - (Math.min(ICONS, raws.get(b.of).size()) - i) * SMALL;
    }

    /** under: what the mouse is on. */
    void draw(GuiGraphics g, TreeScreen.@Nullable Spot under, long now, double left, double top, double right, double bottom) {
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
            if (b.x > right || b.x + b.w < left - 4 * SMALL || b.y > bottom || b.y + b.h < top) continue;
            box(g, b, b.of == hot && under.raw() < 0 || bright.contains(b.of), now);
            if (!bright.isEmpty() && !bright.contains(b.of)) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 250);   // over the things' pictures too
                g.fill(rawX(b, 0), b.y, b.x + b.w, b.y + b.h, 0xA0000000 | Draw.CANVAS & 0xFFFFFF);
                g.pose().popPose();
            }
        }
    }

    private void small(GuiGraphics g, Thing t, int x, int y, long now) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75F, 0.75F, 1);
        screen.icon(t, g, 0, 0, now);
        g.pose().popPose();
    }

    private static void wire(GuiGraphics g, int[] p, boolean on) {
        int colour = on ? Draw.TEXT : Draw.SOFT, wide = on ? 2 : 1;
        for (int i = 2; i < p.length; i += 2) {
            int x0 = p[i - 2], x1 = p[i], y0 = Math.min(p[i - 1], p[i + 1]), y1 = Math.max(p[i - 1], p[i + 1]);
            if (x0 != x1 || y0 != y1) g.fill(x0, y0, x1 + (y0 == y1 ? 0 : wide), y1 + wide, colour);
        }
        int x = p[p.length - 2], y = p[p.length - 1];
        for (int i = 0; i < 4; i++) g.fill(x - 4 + i, y - 3 + i, x - 3 + i, y + 4 - i, colour);
    }

    private void box(GuiGraphics g, Flow.Box<Factory.Line> b, boolean hot, long now) {
        Factory.Line l = b.of;
        int x = b.x, y = b.y, w = b.w;
        boolean goal = isGoal(l), held = factory.held == l, next = built != null && built.next() == l;
        Draw.box(g, x, y, w, b.h, held ? TreeScreen.AMBER : goal || hot ? Draw.TEXT : Draw.MID, goal ? Draw.LIGHT : hot ? 0xFFEDEDED : TreeScreen.CARD);
        if (l.work != null || !l.way.station().isEmpty()) icon(l.way, l.work).draw(g, x + 4, y + (b.h - 18) / 2, now);
        int text = y + (b.h - 22) / 2;
        g.drawString(font, title(l), x + 24, text, held ? TreeScreen.AMBER_TEXT : Draw.TEXT, false);
        g.drawString(font, second(l), x + 24, text + 10, Draw.SOFT, false);
        int in = x + w - 4 - 9 * l.upgrades.size() - (built == null || l.work == null ? 0 : 4 + mark(l));
        for (Upgrade u : l.upgrades.keySet()) {
            g.pose().pushPose();
            g.pose().translate(in, text + 10, 0);
            g.pose().scale(0.5F, 0.5F, 1);
            upgrade(u).draw(g, 0, 0, now);
            g.pose().popPose();
            in += 9;
        }
        if (l.work != null) {
            g.fill(x + 1, y + b.h - 3, x + w - 1, y + b.h - 1, 0xFFB4B4B4);
            int part = built == null ? Math.max(1, (int) ((w - 2) * l.load())) : (int) ((w - 2) * stands(l) / l.count());
            g.fill(x + 1, y + b.h - 3, x + 1 + part, y + b.h - 1, built == null ? held ? TreeScreen.AMBER : TreeScreen.GREEN : next ? TreeScreen.AMBER : TreeScreen.GREEN);
            if (built != null) {
                int at = x + w - 5 - mark(l);
                if (stands(l) < l.count()) g.drawString(font, stand(l), at, text + 10, next ? TreeScreen.AMBER_TEXT : Draw.SOFT, false);
                else for (int i = 0; i < 7; i++) {
                    int down = text + 11 + (i < 3 ? 3 + i : 7 - i);
                    g.fill(at + i, down, at + i + 1, down + 2, TreeScreen.GREEN);
                }
            }
        }
        List<Raw> raw = raws.get(l);
        for (int i = 0; i < Math.min(ICONS, raw.size()); i++) small(g, raw.get(i).thing, rawX(b, i), y + (b.h - 12) / 2, now);
        if (runs(l)) {
            int m = y + b.h / 2;
            g.fill(x + w, m, x + w + 12, m + 1, Draw.SOFT);
            for (int i = 0; i < 4; i++) g.fill(x + w + 11 + i, m - 3 + i, x + w + 12 + i, m + 4 - i, Draw.SOFT);
            List<Component> words = behind(l);
            for (int i = 0; i < words.size(); i++) g.drawString(font, words.get(i), x + w + 20, m - words.size() * 5 + 1 + i * 10, i == 0 ? Draw.TEXT : Draw.SOFT, false);
        }
    }

    private Draw.Icon upgrade(Upgrade u) {
        return machines.computeIfAbsent(com.ak.vexi.tree.Machines.id(u), k -> new Draw.Icon(u.item()));
    }

    private Draw.Icon icon(Way way, @Nullable Work work) {
        return machines.computeIfAbsent(work == null ? way.kind().toString() : work.id(), k -> new Draw.Icon(work == null ? way.station() : work.machine()));
    }

    void tip(GuiGraphics g, TreeScreen.Spot s, int mx, int my) {
        Factory.Line l = s.line();
        RowTip.Rows rows = new RowTip.Rows();
        if (s.raw() >= 0) {
            Raw r = raws.get(l).get(s.raw());
            rows.fact(text("rate"), each(r.thing, r.rate));
            if (r.from != null) rows.fact(Component.translatable("vexi.tip.from"), machine(r.from));
            if (raws.get(l).size() > ICONS) rows.note(Component.translatable("vexi.tree.into_more", raws.get(l).size() - ICONS));
            screen.tip(g, r.thing, rows.hint("click", "recipe"), mx, my);
            return;
        }
        if (l.thing == null) rows.fact(Component.translatable("vexi.factory.power"), tick(l.made / Factory.MINUTE, l.unit));
        else rows.fact(screen.picture(l.thing), l.thing.name(), text("each", each(l.thing, l.made)));
        if (l.thing != null && !l.thing.isFluid()) for (Factory.Goal goal : factory.goals)
            if (goal.thing().equals(l.thing)) rows.fact(Component.translatable("vexi.tip.take", 64), Pace.time(64 / goal.rate() * Factory.MINUTE));
        if (l.work == null) rows.note(Component.translatable("vexi.factory.unknown"));
        else {
            double energy = 0;
            String unit = "";
            for (Factory.Link k : factory.links) if (k.to() == l && k.what() instanceof String u) {
                energy += k.rate();
                unit = u;
            }
            if (energy > 0) rows.fact(Component.translatable("vexi.factory.power"), tick(Pace.isStress(unit) ? l.work.energy() / l.work.ticks() * l.count() : energy / Factory.MINUTE, unit));
            rows.fact(Component.translatable("vexi.tip.busy"), Component.literal(Math.round(100 * l.load()) + "%"));
            if (built != null) rows.fact(Component.translatable("vexi.tip.built"), Component.literal(number(stands(l)) + " / " + number(l.count())));
            if (l.work.unit() == null) rows.note(Component.translatable("vexi.factory.unknown_fuel"));
        }
        if (!l.upgrades.isEmpty()) rows.head("vexi.tip.upgrades");
        l.upgrades.forEach((u, n) -> rows.part(upgrade(u)::draw, u.item().getHoverName(), Component.literal(number(n))));
        // what is left over elsewhere, and what comes from outside for the rest
        List<Factory.Link> burns = factory.links.stream().filter(k -> k.to() == l && l.support && k.what() instanceof Thing t && !t.isFluid()).toList();
        if (!burns.isEmpty()) rows.head("vexi.tip.burns");
        for (Factory.Link k : burns) if (k.what() instanceof Thing t) rows.part(screen.picture(t), t.name(), each(t, k.rate()));
        into(l, rows);
        if (built != null && l.work != null) {
            rows.hint("click", "more").hint("right", "less");
            if (l.count() > 10) rows.hint("ctrl", "ten");
            if (l.count() > 1) rows.hint("shift", "all");
        } else if (l.work == null) rows.hint("click", "recipe");
        else {
            rows.hint("click", l.thing == null ? "source" : "machine");
            if (l.thing != null) rows.hint("right", "recipe");
        }
        screen.tip(g, machine(l), rows, mx, my);
    }

    /** What it goes into, if that is more than one thing. */
    private void into(Factory.Line l, RowTip.Rows rows) {
        if (l.thing == null) return;
        Map<Component, Double> to = new LinkedHashMap<>();
        Map<Component, Factory.Line> by = new HashMap<>();
        for (Factory.Link k : factory.links) if (k.from() == l && k.to() != null && l.thing.equals(k.what())) {
            Component into = k.fuel() ? Component.translatable("vexi.tip.machines") : product(k.to());
            to.merge(into, k.rate(), Double::sum);
            if (!k.fuel()) by.putIfAbsent(into, k.to());
        }
        if (to.size() < 2) return;
        rows.head("vexi.tip.into");
        int n = 0;
        for (var e : to.entrySet().stream().sorted(Map.Entry.<Component, Double>comparingByValue().reversed()).toList()) {
            if (n++ == 8) {
                rows.part(null, Component.translatable("vexi.tree.into_more", to.size() - 8), Component.empty());
                break;
            }
            Factory.Line line = by.get(e.getKey());
            rows.part(line == null ? null : line.thing == null ? icon(line.way, line.work)::draw : screen.picture(line.thing), e.getKey(), each(l.thing, e.getValue()));
        }
    }

    // ---- what the player starts from ----

    /** What the rate comes from now; null for the rate itself. */
    Factory.@Nullable Start start() {
        return tree == null || tree.start == null || factory.full.times(tree.start) <= 0 ? null : tree.start;
    }

    Component name(Factory.@Nullable Start s) {
        if (s == null) return text("rate");
        if (s.thing() != null) return s.thing().name();
        if (s.unit() != null) return Component.translatable("vexi.factory.power");
        return factory.lines.stream().filter(l -> l.key().equals(s.line())).findFirst().map(FactoryView::machine).orElse(Component.empty());
    }

    /** Its number as the player sees and types it. */
    static double shown(Factory.Start s) {
        return s.thing() == null ? s.n() : MyTrees.trees.per.of(s.n());
    }

    static Component value(Factory.Start s) {
        return s.unit() != null ? tick(s.n(), s.unit()) : Component.literal(number(shown(s)) + (s.thing() == null ? "" : " " + s.thing().unit()).stripTrailing());
    }

    /** What the player may know: how many come out, how many machines there are, how much power, how much of something goes in. */
    final class Starts extends TreeScreen.Popup {
        private static final int LINE = 20;

        /** start: null for the rate, per: what for. more: what the machine makes, if there are others like it. */
        private record Entry(Factory.@Nullable Start start, Factory.@Nullable Per per, Component name, @Nullable Component more, Component value, RowTip.@Nullable Picture icon, @Nullable Thing thing) {}

        private final List<Entry> all = new ArrayList<>();
        private final int shown;
        private int first;

        Starts(int right, int top) {
            screen.super();
            Factory f = factory.full;
            Factory.Goal goal = f.goals.get(0);
            for (Factory.Per p : Factory.Per.values()) all.add(new Entry(null, p, text(p, "rate"), null, amount(goal.thing(), p.of(goal.rate())), null, goal.thing()));
            List<Factory.Line> known = f.lines.stream().filter(l -> l.work != null && !l.support).toList();
            for (Factory.Line l : known) {
                boolean like = known.stream().anyMatch(o -> o != l && o.work.id().equals(l.work.id()));
                Factory.Start s = new Factory.Start(l.key(), null, null, l.count());
                all.add(new Entry(s, null, machine(l), like ? product(l) : null, value(s), icon(l.way, l.work)::draw, null));
            }
            f.power().forEach((unit, p) -> {
                Factory.Start s = new Factory.Start(null, unit, null, p.most());
                all.add(new Entry(s, null, name(s), null, value(s), Draw::bolt, null));
            });
            f.in.forEach((t, n) -> {
                if (t.isFluid() && Ways.isGathered(t)) return;
                Factory.Start s = new Factory.Start(null, null, t, n);
                all.add(new Entry(s, null, t.name(), null, value(s), null, t));
            });
            shown = Math.min(all.size(), Math.min(8, (screen.height - top - 8) / LINE));
            for (Entry e : all) w = Math.max(w, 25 + font.width(e.name) + (e.more == null ? 0 : 5 + font.width(e.more)) + 14 + font.width(e.value) + 8);
            h = shown * LINE + 2;
            x = Math.max(4, right - w);
            y = top;
            for (int i = 0; i < all.size(); i++) if (isChosen(all.get(i))) first = Nums.clamp(i - shown + 1, 0, all.size() - shown);
        }

        private boolean isChosen(Entry e) {
            Factory.Start now = start();
            return e.start == null ? now == null && e.per == MyTrees.trees.per : e.start.isLike(now);
        }

        private int entry(double mx, double my) {
            int i = Math.floorDiv((int) my - y - 1, LINE);
            return on(mx, my) && i >= 0 && i < shown ? first + i : -1;
        }

        @Override
        void draw(GuiGraphics g, int mx, int my, long now) {
            g.fill(x + 2, y + 2, x + w + 2, y + h + 2, 0x50000000);
            Draw.box(g, x, y, w, h, Draw.TEXT, TreeScreen.CHOSEN);
            int on = entry(mx, my);
            for (int i = 0; i < shown; i++) {
                Entry e = all.get(first + i);
                int at = y + 1 + i * LINE;
                boolean chosen = isChosen(e);
                if (chosen || first + i == on) g.fill(x + 1, at, x + w - 1, at + LINE, chosen ? Draw.LIGHT : 0x80FFFFFF);
                if (e.icon != null) e.icon.draw(g, x + 4, at + 2, now);
                else screen.icon(e.thing, g, x + 4, at + 2, now);
                g.drawString(font, e.name, x + 25, at + 6, Draw.TEXT, false);
                if (e.more != null) g.drawString(font, e.more, x + 30 + font.width(e.name), at + 6, Draw.SOFT, false);
                g.drawString(font, e.value, x + w - 8 - font.width(e.value), at + 6, chosen ? Draw.TEXT : Draw.SOFT, false);
            }
            int line = Factory.Per.values().length - first;   // below the times
            if (line > 0 && line < shown) g.fill(x + 5, y + line * LINE, x + w - 5, y + line * LINE + 1, Draw.LINE);
            if (all.size() > shown) {
                int track = shown * LINE - 2, bar = Math.max(6, track * shown / all.size()), from = y + 2 + (track - bar) * first / (all.size() - shown);
                g.fill(x + w - 4, from, x + w - 2, from + bar, Draw.MID);
            }
        }

        @Override
        void click(double mx, double my) {
            int i = entry(mx, my);
            if (i < 0) return;
            Entry e = all.get(i);
            if (e.per != null) MyTrees.trees.per = e.per;
            screen.startFrom(e.start == null ? null : isChosen(e) ? start() : e.start);
        }

        @Override
        void wheel(double mx, double my, int way) {
            first = Nums.clamp(first + way, 0, all.size() - shown);
        }
    }

    // ---- picking the machine ----

    /** Which machine a line has, how many of each it would take, what is in them, and how many the player has. */
    final class Machines extends TreeScreen.Popup {
        private static final int LINE = 20, MOST = 8;

        private record Entry(Way way, Work work, long count, boolean chosen) {}

        private final Factory.Line line;
        private final Trees.@Nullable Tree tree;
        private final List<Entry> all = new ArrayList<>();
        private int numbers;
        /** What fits into the machine that is picked. */
        private final Upgrade.@Nullable Slots slots;
        private int first;

        Machines(Factory.Line held, Trees.@Nullable Tree tree) {
            screen.super();
            this.tree = tree;
            Factory.Line full = factory.full.lines.stream().filter(l -> l.key().equals(held.key())).findFirst().orElse(held);   // as many as it would take if nothing held it back
            line = full;
            if (line.unit == null) for (Work w : line.way.works()) all.add(new Entry(line.way, w, line.count(factory.full.upgraded(line.way, w)), w.id().equals(line.work.id())));
            else for (Way way : MyTrees.ways().power(line.unit)) for (Work w : way.works()) if (w.energy() < 0)
                {
                Work with = factory.full.upgraded(way, w);
                all.add(new Entry(way, w, Math.max(1, (long) Math.ceil(line.gives() * with.ticks() / -with.energy() - 1e-6)), way.id().equals(line.way.id()) && w.id().equals(line.work.id())));
            }
            slots = MyTrees.ways().upgrades(line.work);
            int number = 0, name = 0;
            for (Entry e : all) {
                number = Math.max(number, font.width(FactoryView.number(e.count)));
                name = Math.max(name, font.width(Thing.plain(e.work.title())) + (line.unit == null ? 0 : 20));
            }
            numbers = number;
            w = Math.max(30 + numbers + 7 + name + 12, tree == null ? 0 : 10 + font.width(HAVE) + 54);
            if (slots != null) for (Upgrade u : slots.upgrades()) w = Math.max(w, 29 + font.width(u.item().getHoverName()) + 62);
            h = 10 + shown() * LINE + (fit() == 0 ? 0 : 5 + fit() * LINE) + (tree == null ? 0 : 26);
        }

        /** Stays where the one before was, so that the button just clicked is still under the mouse when the numbers get shorter or longer. */
        void after(Machines old) {
            numbers = Math.max(numbers, old.numbers);
            w = Math.max(w, old.w + Math.max(0, numbers - old.numbers));
            x = old.x + old.w - w;
            y = old.y;
        }

        /** How many kinds of upgrades fit, one a row. */
        private int fit() {
            return slots == null ? 0 : slots.upgrades().size();
        }

        private int fitY() {
            return y + 9 + shown() * LINE;
        }

        private int row(double mx, double my) {
            int i = Math.floorDiv((int) my - fitY(), LINE);
            return on(mx, my) && i >= 0 && i < fit() ? i : -1;
        }

        /** 1 on the +, -1 on the other, else 0. */
        private int button(double mx, double my) {
            if (row(mx, my) < 0 || Math.floorMod((int) my - fitY(), LINE) < 3 || Math.floorMod((int) my - fitY(), LINE) >= 14) return 0;
            return mx >= x + w - 19 && mx < x + w - 8 ? 1 : mx >= x + w - 49 && mx < x + w - 38 ? -1 : 0;
        }

        private int in(Upgrade u) {
            return line.upgrades.getOrDefault(u, 0);
        }

        /** Whether only one of them can be in. */
        private static boolean instead(Upgrade u, Upgrade other) {
            return u.place() != null && u.place().equals(other.place()) && !u.item().is(other.item().getItem());
        }

        /** How many more go in. */
        private int room(Upgrade u) {
            int free = slots.slots() == 0 ? u.most() : slots.slots() - line.upgrades.entrySet().stream().filter(e -> !instead(u, e.getKey())).mapToInt(Map.Entry::getValue).sum();
            return Nums.clamp(u.most() - in(u), 0, Math.max(0, free));
        }

        /** every: in all machines of the factory it fits into. */
        private void put(Upgrade u, int by, boolean every) {
            by = Nums.clamp(by, -in(u), room(u));
            if (by == 0 && !every) return;
            String id = com.ak.vexi.tree.Machines.id(u);
            int n = in(u) + by;
            List<Trees.Tree> trees = tree == null ? MyTrees.trees.active() : List.of(tree);
            for (Factory.Line l : every ? factory.full.lines : List.of(line)) {
                Upgrade.Slots s = l.work == null ? null : MyTrees.ways().upgrades(l.work);
                if (s == null || s.upgrades().stream().noneMatch(o -> com.ak.vexi.tree.Machines.id(o).equals(id))) continue;
                Map<String, Integer> all = new HashMap<>(MyTrees.trees.upgrades(trees, l.way.kind().toString()));
                if (n > 0) for (Upgrade o : s.upgrades()) if (instead(u, o)) all.remove(com.ak.vexi.tree.Machines.id(o));
                if (n > 0) all.put(id, n);
                else all.remove(id);
                MyTrees.trees.upgrade(l.way.kind().toString(), all);
            }
            screen.again(line.key(), this);
        }

        private void small(GuiGraphics g, int bx, int by, boolean plus, boolean can, boolean on) {
            bx += plus ? 2 : 1;   // smaller than what takes the click
            by++;
            g.fill(bx, by, bx + 9, by + 9, can && on ? Draw.LIGHT : can ? TreeScreen.CHOSEN : 0xFFCBCBCB);
            g.renderOutline(bx, by, 9, 9, can && on ? Draw.TEXT : Draw.MID);
            int c = can ? Draw.TEXT : 0xFFA0A0A0;
            g.fill(bx + 3, by + 4, bx + 6, by + 5, c);
            if (plus) g.fill(bx + 4, by + 3, bx + 5, by + 6, c);
        }

        private void upgrades(GuiGraphics g, int mx, int my, long now) {
            g.fill(x + 7, fitY() - 2, x + w - 7, fitY() - 1, Draw.LINE);
            int over = button(mx, my), at = row(mx, my);
            for (int i = 0; i < fit(); i++) {
                Upgrade u = slots.upgrades().get(i);
                int ry = fitY() + i * LINE;
                upgrade(u).draw(g, x + 8, ry, now);
                g.drawString(font, u.item().getHoverName(), x + 29, ry + 5, Draw.TEXT, false);
                small(g, x + w - 49, ry + 3, false, in(u) > 0, at == i && over < 0);
                small(g, x + w - 19, ry + 3, true, room(u) > 0, at == i && over > 0);
                String n = String.valueOf(in(u));
                g.drawString(font, n, x + w - 28 - font.width(n) / 2, ry + 5, Draw.TEXT, false);
            }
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
        void draw(GuiGraphics g, int mx, int my, long now) {
            Draw.panel(g, x, y, w, h);
            int on = entry(mx, my);
            for (int i = 0; i < shown(); i++) {
                Entry e = all.get(first + i);
                int at = y + 5 + i * LINE;
                if (e.chosen || first + i == on) g.fill(x + 5, at, x + w - 5, at + LINE - 1, e.chosen ? TreeScreen.CHOSEN : 0x40FFFFFF);
                icon(e.way, e.work).draw(g, x + 8, at + 1, now);
                String n = FactoryView.number(e.count);
                g.drawString(font, n, x + 30 + numbers - font.width(n), at + 6, Draw.TEXT, false);
                g.drawString(font, Thing.plain(e.work.title()), x + 37 + numbers, at + 6, Draw.TEXT, false);
                if (line.unit != null && !e.way.in().isEmpty()) screen.icon(e.way.in().get(0).any().get(0), g, x + w - 26, at + 1, now);
            }
            if (all.size() > MOST) {
                int track = MOST * LINE - 2, bar = Math.max(6, track * MOST / all.size()), from = y + 6 + (track - bar) * first / (all.size() - MOST);
                g.fill(x + w - 5, from, x + w - 4, from + bar, Draw.MID);
            }
            if (fit() > 0) upgrades(g, mx, my, now);
            if (row(mx, my) >= 0) {
                Upgrade u = slots.upgrades().get(row(mx, my));
                RowTip.Rows rows = new RowTip.Rows();
                if (button(mx, my) == 0) screen.tip(g, Thing.of(u.item()), rows, mx, my);
                else screen.tip(g, u.item().getHoverName(), rows.hint("click", button(mx, my) > 0 ? "more" : "less").hint("shift", "all").hint("ctrl", "everywhere"), mx, y + h + 64 < screen.height ? y + h + 16 : y - 48);   // beside the popup: the number stays in sight
            }
            if (tree == null) return;
            int fx = x + w - 46, fy = haveY();
            g.fill(x + 7, fy - 3, x + w - 7, fy - 2, Draw.LINE);
            g.drawString(font, HAVE, x + 10, fy + 5, Draw.TEXT, false);
            TreeScreen.field(g, fx, fy, 38);
            Integer n = tree.have.get(line.key());
            g.drawCenteredString(font, n == null ? "-" : String.valueOf(n), fx + 19, fy + 5, Draw.WHITE);
            if (onHave(mx, my)) screen.lines(g, List.of(Component.translatable("vexi.factory.have_tip")), mx, my);
        }

        @Override
        void click(double mx, double my) {
            int i = entry(mx, my);
            if (i >= 0) {
                Entry e = all.get(i);
                if (line.unit != null) MyTrees.trees.power(line.unit, e.way.id());
                MyTrees.trees.machine(e.way.kind().toString(), e.work.id());
                screen.done(null);
            } else if (button(mx, my) != 0) {
                Upgrade u = slots.upgrades().get(row(mx, my));
                put(u, button(mx, my) * (screen.shift ? u.most() : 1), screen.control);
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
            if (row(mx, my) >= 0) put(slots.upgrades().get(row(mx, my)), -way, false);
            else first = Nums.clamp(first + way, 0, Math.max(0, all.size() - MOST));
        }
    }

    private static final Component HAVE = Component.translatable("vexi.factory.have");
}
