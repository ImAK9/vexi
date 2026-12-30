package com.ak.vexi.client;

import com.ak.vexi.api.client.Source;
import com.ak.vexi.api.client.Filler;
import com.ak.vexi.Viewer;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.tree.Chain;
import com.ak.vexi.tree.Factory;
import com.ak.vexi.tree.Plan;
import com.ak.vexi.tree.Pool;
import com.ak.vexi.tree.Share;
import com.ak.vexi.tree.Spread;
import com.ak.vexi.tree.Sum;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.tree.Trees;
import com.ak.vexi.tree.Way;
import com.ak.vexi.tree.Ways;
import com.ak.vexi.loader.Keys;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The player's trees on the left, on the right the one that shows, or all of them together. One thing at a time: the tree, what goes into which,
 * dragged and zoomed as EMI's is; the materials, how many there are and are needed; the steps, what to make one after another; or the factory, which machines make so many each minute.
 */
final class TreeScreen extends Screen {
    /** Where the ground of the list starts. */
    private static final int LIST = 33;
    static final int GREEN = 0xFF3E9B35, GREEN_TEXT = 0xFF2F7A28, AMBER = 0xFFD08A18, AMBER_TEXT = 0xFF9A5F00, CARD = 0xFFD9D9D9, CHOSEN = 0xFFE4E4E4, GREY_TEXT = 0xFF8B8B8B;
    private static final int TOP = 58, NAME = 58, ROW = 19, MOST = 5;

    private enum View {TREE, MATERIALS, STEPS, FACTORY}

    private static View view = View.TREE;
    /** More boxes than this are too many at once. */
    private static final int SMALL = 14;
    private static @Nullable Tree gone;

    /** What was deleted last, to be brought back. */
    private record Tree(Trees.Tree tree, Trees.Group group) {}

    /** What a box of the tree says. */
    private record Card(List<FormattedCharSequence> name, @Nullable Component under, int colour, Draw.@Nullable Icon station, int w, int h) {}

    /** Something in the open part that has a thing: its place there, and what it is a part of. */
    record Spot(int x, int y, int w, int h, Thing thing, Spread.@Nullable Box<Plan.Node> box, Plan.@Nullable Cost cost, Plan.@Nullable Make make, Factory.@Nullable Line line, int raw) {
        private Spot(int x, int y, int w, int h, Thing thing, Spread.@Nullable Box<Plan.Node> box, Plan.@Nullable Cost cost, Plan.@Nullable Make make) {
            this(x, y, w, h, thing, box, cost, make, null, -1);
        }

        /** The machines of a factory that make one thing; for power the machine itself is the thing. */
        static Spot line(int x, int y, int w, int h, Factory.Line line) {
            return new Spot(x, y, w, h, line.thing != null ? line.thing : Thing.of(line.way.station()), null, null, null, line, -1);
        }

        /** What a line takes from outside, the so-manieth. */
        static Spot raw(int x, int y, Thing thing, Factory.Line line, int raw) {
            return new Spot(x, y, 12, 12, thing, null, null, null, line, raw);
        }

        boolean has(double mx, double my) {
            return mx >= x && my >= y && mx < x + w && my < y + h;
        }
    }

    /** One line of the list; neither group nor tree for the materials. */
    private record Row(Trees.@Nullable Group group, Trees.@Nullable Tree tree, List<FormattedCharSequence> name, int y, int h) {}

    private final @Nullable Screen parent;
    /** The recipe window that Backspace goes back to. */
    private final @Nullable RecipeScreen from;

    private static final Draw.Icon CHEST = Draw.Icon.of(Items.CHEST);
    private static final Component CHESTS = Component.translatable("vexi.tree.with_chests");

    private Pool owned = new Pool(), stored = new Pool();
    private Plan plan = new Plan(List.of(), MyTrees.trees.choices(List.of(), MyTrees.ways()), owned);
    /** The trees the plan is for. */
    private List<Trees.Tree> counted = List.of();
    private final Map<Trees.Tree, Float> ready = new IdentityHashMap<>();
    private @Nullable Spread<Plan.Node> spread;
    private @Nullable FactoryView factory;
    /** What the factory is to start from once its number is typed. */
    private Factory.@Nullable Start picked;
    private final Map<Plan.Node, Card> cards = new IdentityHashMap<>();
    private final Map<Thing, Draw.Icon> icons = new HashMap<>();
    private final Map<String, Draw.Icon> stations = new HashMap<>(), machines = new HashMap<>();
    /** The open branches, by the way to them. */
    private Set<List<Thing>> opened = new HashSet<>();
    private List<Spot> spots = List.of();
    private List<Row> rows = List.of();
    private int listed, scrolled;
    /** What is still to be made, in order. */
    private List<Plan.Make> makes = List.of();
    /** Where what is left over begins, or -1; how far down it goes, how wide it is and one column of it. */
    private int overAt, bottom, wide, column, columns;
    /** Widths in a line of materials or steps. */
    private int haveW, needW, inW, nameW;
    /** A line of steps: how many things that go in show, the gap before the machine, whether its name stands there, and whether the product's is small. */
    private int most, gap;
    private boolean named, tight;
    /** What the button above the steps crafts now. */
    private Chain chain = Chain.NONE;
    /** That button shows, as something here is made in a crafting table. */
    private boolean hasCraft;
    /** The line whose + the mouse is on. */
    private @Nullable Spot plus;
    /** What the + of a step does in the window behind, asked when it is in sight; null for no +. */
    private final Map<Plan.Make, Filler.@Nullable Offer> offers = new IdentityHashMap<>();
    private final Map<Way, Source.Made> mades = new IdentityHashMap<>();
    private double offX, offY;
    /** What was held at a click into a popup. */
    boolean shift, control;
    /** Pixels of the screen for one of ours. */
    private int zoom;
    /** What was just copied or pasted, for a moment. */
    private @Nullable Component notice;
    private long noticed;
    private static final Component SHARE = Component.translatable("vexi.share");

    private @Nullable EditBox edit;
    private Consumer<String> edited = s -> {};
    private @Nullable Popup popup;
    /** The mouse went down here and has not come up; far: it moved, so it is no click. */
    private double pressX, pressY;
    private int pressed = -1;
    private boolean far;
    private @Nullable Row held;
    private int ticks;

    private TreeScreen(@Nullable Screen parent, @Nullable RecipeScreen from) {
        super(Component.translatable("vexi.tree"));
        this.parent = parent;
        this.from = from;
    }

    /** Shows the tree of a thing, a new one if there is none; or what showed last. */
    static void open(@Nullable Thing thing) {
        Minecraft mc = Minecraft.getInstance();
        if (thing != null) MyTrees.shown = treeOf(thing);
        if (mc.gui.screen() instanceof TreeScreen t) t.show(MyTrees.shown);
        else if (mc.gui.screen() instanceof RecipeScreen r) {
            TreeScreen t = r.from() != null ? r.from() : new TreeScreen(r.parent(), r);
            if (MyTrees.shown != null) t.ready.remove(MyTrees.shown);   // it may have another recipe now
            mc.gui.setScreen(t);
            t.show(MyTrees.shown);
        } else RecipeScreen.over(new TreeScreen(mc.gui.screen(), null));
    }

    /** The tree of a thing, made with this recipe in it. */
    static void open(Thing thing, String way) {
        MyTrees.shown = treeOf(thing);
        MyTrees.trees.choose(MyTrees.shown, thing, way);
        MyTrees.save();
        open(thing);
    }

    private static Trees.Tree treeOf(Thing thing) {
        return MyTrees.trees.all().stream().filter(t -> t.thing.equals(thing)).findFirst().orElseGet(() -> added(new Trees.Tree(thing)));
    }

    /** Behind the one that shows, if its group is not set aside. */
    private static Trees.Tree added(Trees.Tree tree) {
        Trees trees = MyTrees.trees;
        Trees.Group group = MyTrees.shown == null ? null : trees.groupOf(MyTrees.shown);
        if (group == null || group.aside) group = trees.groups.getFirst();
        int at = MyTrees.shown == null ? -1 : group.trees.indexOf(MyTrees.shown);
        group.trees.add(at < 0 ? group.trees.size() : at + 1, tree);
        group.folded = false;
        MyTrees.save();
        return tree;
    }

    @Nullable Screen parent() {
        return parent;
    }

    // ---- working it out ----

    @Override
    protected void init() {
        popup = null;
        finish(false);
        owned = MyTrees.owned(parent);
        ready.clear();
        work();
        home();
    }

    void bookChanged() {
        popup = null;
        mades.clear();
        icons.clear();
        ready.clear();
        work();
    }

    private void show(Trees.@Nullable Tree tree) {
        finish(true);
        popup = null;
        MyTrees.shown = tree;
        opened.clear();
        work();
        home();
    }

    /** Something was changed: which trees must be worked out again. */
    private void changed(Trees.@Nullable Tree only) {
        if (only == null) ready.clear();
        else ready.remove(only);
        MyTrees.save();
        work();
    }

    private int listWidth() {
        return Math.clamp(width * 18L / 100, 104, 150);
    }

    int left() {
        return listWidth() + 8;
    }

    int right() {
        return width - 6;
    }

    /** Something in a popup was picked. */
    void done(Trees.@Nullable Tree only) {
        popup = null;
        sound();
        changed(only);
    }

    /** What is in a machine was changed: its popup stays open. */
    void again(String line, FactoryView.Machines old) {
        sound();
        MyTrees.save();
        work();
        popup = null;
        if (factory == null) return;
        factory.factory.lines.stream().filter(l -> l.key().equals(line)).findFirst().ifPresent(l -> {
            FactoryView.Machines now = factory.new Machines(l, MyTrees.shown);
            now.after(old);
            popup = now;
        });
    }

    /** Where the part that shows ends; the factory has its foot below. */
    private int openBottom() {
        if (factory != null && factory.footHeight() > 0) return height - 10 - factory.footHeight();
        return height - (view() == View.TREE || factory != null ? 14 : 10);
    }

    /** Where the part that shows starts: a tree or a factory lies on a ground of its own. */
    private int openTop() {
        return isBoard() ? 55 : TOP;
    }

    private int openLeft() {
        return left() + (isBoard() ? 8 : 4);
    }

    private int openRight() {
        return right() - (isBoard() ? 8 : 4);
    }

    private void work() {
        if (MyTrees.shown != null && MyTrees.trees.groupOf(MyTrees.shown) == null) MyTrees.shown = null;
        boolean whole = factory != null && isWhole();
        try {
            stored = MyTrees.stored();
            counted = MyTrees.shown == null ? MyTrees.trees.active() : List.of(MyTrees.shown);
            plan = MyTrees.plan(counted, owned);
            factory = view() == View.FACTORY ? new FactoryView(this, MyTrees.trees.factory(counted, MyTrees.ways(), true), MyTrees.shown, machines) : null;
            costs();
            for (Trees.Tree t : MyTrees.trees.all()) if (!ready.containsKey(t)) ready.put(t, MyTrees.plan(List.of(t), owned).ready());
        } catch (RuntimeException | LinkageError e) {   // another mod's recipe
            Viewer.LOG.error("The recipe tree could not be worked out", e);
            counted = List.of();
            plan = MyTrees.plan(counted, owned);
            factory = null;
        }
        cards.clear();
        spread = null;
        if (view() == View.TREE && !plan.roots.isEmpty()) {
            Plan.Node root = plan.roots.getFirst();
            if (opened.isEmpty()) unfold(root);
            spread = spread(root);
        }
        list();
        if (whole && factory != null && !isWhole()) home();   // boxes got wider: all of it stays in sight
        else lay();
    }

    /** While a factory is built its group costs what is still to be built. */
    private void costs() {
        if (factory == null || factory.built == null || factory.factory.held != null) return;
        Trees.Group group = MyTrees.trees.group(buildName());
        if (group == null) return;
        List<Trees.Tree> before = List.copyOf(group.trees);
        MyTrees.trees.build(factory.factory, group.name, MyTrees.shown.built);
        if (!group.trees.equals(before)) ready.clear();
    }

    private static View view() {
        return MyTrees.shown == null && view == View.TREE ? View.MATERIALS : view;
    }

    /** Beside each other if that can be read well, else what has nothing under it in piles, as low as they can be for the largest text. */
    private Spread<Plan.Node> spread(Plan.Node root) {
        Spread<Plan.Node> best = placed(root, 1);
        for (int high = 2, most = (int) best.boxes.stream().filter(b -> b.kids.isEmpty()).count(); high <= most && zoom(best) < gui(); high++) {
            Spread<Plan.Node> s = placed(root, high);
            if (s.right - s.left < best.right - best.left && (zoom(s) > zoom(best) || best.right - best.left > room())) best = s;
        }
        return best;
    }

    /** How large all of it can be. */
    private int zoom(Spread<Plan.Node> s) {
        return zoom(s.right - s.left, s.bottom);
    }

    private int zoom(int wide, int high) {
        int zoom = gui();
        while (zoom / (float) gui() > least() && (wide * zoom / (float) gui() > openWidth() - 6 || high * zoom / (float) gui() > openBottom() - TOP - 14)) zoom--;
        return zoom;
    }

    private Spread<Plan.Node> placed(Plan.Node root, int high) {
        return new Spread<>(root, high, n -> isOpen(n) ? kids(n) : List.of(), n -> card(n).w, n -> card(n).h);
    }

    private double room() {
        return (openWidth() - 6) / least();
    }

    private boolean fits(Plan.Node root) {
        Spread<Plan.Node> s = spread(root);
        return s.right - s.left <= room() && s.bottom <= (height - TOP - 28) / least();
    }

    /** What is below it, but for water, which is everywhere. A branch only from what is left over has nothing in it. */
    private static List<Plan.Node> kids(Plan.Node n) {
        return n.kids.stream().filter(k -> k.need > 0 && !(k.thing.isFluid() && Ways.isGathered(k.thing))).toList();
    }

    private static List<Thing> path(Plan.Node n) {
        List<Thing> all = new ArrayList<>();
        for (Plan.Node k = n; k != null; k = k.up) all.add(k.thing);
        return all;
    }

    private boolean isOpen(Plan.Node n) {
        return opened.contains(path(n));
    }

    /** A small tree is open at first, each thing in one place only; of a large one only the first row, or nobody could read it. */
    private void unfold(Plan.Node root) {
        Set<Thing> seen = new HashSet<>();
        List<Plan.Node> next = new ArrayList<>(List.of(root));
        boolean whole = ViewerClient.OVERLAY.saved().wholeTrees;
        int most = whole ? 500 : SMALL;
        for (int i = 0; i < next.size() && next.size() <= most; i++) {
            Plan.Node n = next.get(i);
            if (kids(n).isEmpty() || n.up != null && n.left == 0 || !seen.add(n.thing)) continue;   // what is there need not be made
            opened.add(path(n));
            next.addAll(kids(n));
        }
        if (whole || next.size() <= SMALL && fits(root)) return;
        opened.clear();
        opened.add(path(root));
    }

    /** Opens or folds a branch. If there is no room for it, those beside it are folded. */
    private void turn(Plan.Node n) {
        List<Thing> path = path(n);
        if (opened.contains(path)) fold(n);
        else {
            opened.add(path);
            if (n.up != null && !fits(plan.roots.getFirst())) for (Plan.Node other : n.up.kids) if (other != n) fold(other);
        }
        work();
        home();
    }

    private void fold(Plan.Node n) {
        List<Thing> path = path(n);
        opened.removeIf(p -> p.size() >= path.size() && p.subList(p.size() - path.size(), p.size()).equals(path));
    }

    private Card card(Plan.Node n) {
        return cards.computeIfAbsent(n, k -> {
            List<FormattedCharSequence> lines = split(n.isBuild ? Component.translatable("vexi.build") : n.up == null ? n.thing.name() : n.need == 1 && !n.thing.isFluid() ? n.thing.name() : count(n.thing, n.need, true));   // the amount stands on top, and one needs no number
            Component under = null;
            int colour = Draw.SOFT;
            Draw.Icon station = null;
            if (n.left == 0) {
                under = Component.translatable(n.isCovered() ? "vexi.tree.covered" : n.spare == n.need ? "vexi.tree.spare" : "vexi.tree.have_all");
                colour = GREEN_TEXT;
            } else if (n.way != null && !n.way.station().isEmpty()) station = station(n.way);
            else if (n.way != null) under = machine(n.way);
            else if (n.left < n.need) under = Component.translatable("vexi.tree.have_some", count(n.thing, n.need - n.left, false));
            int w = under == null ? 0 : font.width(under);
            for (var l : lines) w = Math.max(w, font.width(l));
            return new Card(lines, under, colour, station, 24 + w + (station == null ? 4 : 22) + (kids(n).isEmpty() ? 0 : 12), Math.max(20, lines.size() * 10 + (under == null ? 4 : 14)));
        });
    }

    /** The machine that makes it. */
    static Component machine(Way way) {
        return Thing.plain(!MyTrees.ways().isForeign(way.kind()) || way.station().isEmpty() ? way.title() : way.station().getHoverName());   // ours are named after the machine
    }

    /** Narrow, but in three lines if that can be, no word broken and no number alone. */
    private List<FormattedCharSequence> split(Component text) {
        String[] words = text.getString().split(" ");
        int w = NAME;
        for (String word : words) w = Math.max(w, font.width(word));
        for (int i = 1; i < words.length && Character.isDigit(words[0].charAt(0)); i++) {   // "40 mB Lubricant" up to the name
            w = Math.max(w, font.width(String.join(" ", List.of(words).subList(0, i + 1))));
            if (!words[i].equals("mB") && !words[i].equals("B")) break;
        }
        while (w < 2 * NAME && font.split(text, w).size() > 3) w += 6;
        return font.split(text, w);
    }

    private Draw.Icon icon(Thing t) {
        return icons.computeIfAbsent(t, k -> new Draw.Icon(k.stack));
    }

    private Draw.Icon station(Way w) {
        return stations.computeIfAbsent(w.kind().toString(), k -> new Draw.Icon(w.station()));
    }

    /** "4 Motor", "250 mB Steam"; without the name "4" and "250 mB". */
    static Component count(Thing t, long n, boolean named) {
        String s = !t.isFluid() ? number(n) : !t.unit().equals("mB") ? (number(n) + " " + t.unit()).strip() : n < 1000 ? n + " mB" : number(n / 1000.0) + " B";
        return named ? Component.literal(s + " ").append(t.name()) : Component.literal(s);
    }

    private static String number(double n) {
        if (n >= 1_000_000) return String.format(Locale.ROOT, "%.1fM", n / 1_000_000);
        return n == Math.rint(n) ? String.format(Locale.ROOT, "%,d", (long) n) : String.format(Locale.ROOT, "%,.1f", n);
    }

    // ---- where things are ----

    private void list() {
        int room = listWidth() - 12, y = LIST + 2;
        List<Row> all = new ArrayList<>();
        for (Trees.Group g : MyTrees.trees.groups) {
            if (g != MyTrees.trees.groups.getFirst()) {
                y += 5;
                var name = font.split(Component.literal(g.name), room - 22);
                all.add(new Row(g, null, name, y, name.size() * 10 + 1));
                y += name.size() * 10 + 2;
            }
            if (g.folded) continue;
            for (Trees.Tree t : g.trees) {
                var name = font.split(Component.literal(t.count == 1 ? t.title() : number(t.count) + " " + t.title()), room - 27);   // as in the tree's boxes
                int high = Math.max(24, name.size() * 10 + 11);
                all.add(new Row(g, t, name, y, high));
                y += high + 2;
            }
        }
        rows = all;
        listed = y;
        scroll(0);
    }

    private int listBottom() {
        return height - 6 - 24;
    }

    private void scroll(int by) {
        scrolled = Math.clamp(scrolled + by, 0, Math.max(0, listed + 6 - listBottom()));
    }

    private int openWidth() {
        return right() - left() - (view() == View.TREE || view() == View.FACTORY ? 16 : 8);
    }

    /** Places the tree or the lines. The middle is 0. */
    private void lay() {
        List<Spot> all = new ArrayList<>();
        makes = plan.makes.stream().filter(m -> m.left > 0).toList();
        offers.clear();
        overAt = -1;
        wide = openWidth() - 16;
        int from = -wide / 2, y = 0;
        if (factory != null) {
            all.addAll(factory.spots());
            y = factory.flow.bottom;
        } else if (spread != null) {
            for (var b : spread.boxes) all.add(new Spot(b.left(), b.y, b.width, b.height, b.of.thing, b, null, null));
            y = spread.bottom;
        } else if (view() == View.MATERIALS && !plan.costs.isEmpty()) {
            haveW = font.width(HAVE);
            needW = font.width(NEED);
            nameW = Chests.isEmpty() ? 0 : chestsWidth() - 14;
            int goals = 0;
            boolean fetched = false;
            for (Plan.Cost c : plan.costs) {
                haveW = Math.max(haveW, font.width(count(c.thing, c.need - c.left, false)));
                needW = Math.max(needW, font.width(count(c.thing, c.need, false)));
                nameW = Math.max(nameW, font.width(c.thing.name()));
                goals = Math.max(goals, goals(c.by).size());
                fetched |= c.isFetched();
            }
            if (fetched) haveW += 12;
            columns = Math.clamp((wide + 20) / (24 + nameW + 14 + haveW + 12 + needW + goals * 17 + 24), 1, 2);
            column = (wide + 20) / columns - 20;
            y = 14;
            int tall = (plan.costs.size() + columns - 1) / columns;
            for (int i = 0; i < plan.costs.size(); i++) all.add(new Spot(from + i / tall * (column + 20), y + i % tall * ROW, column, 16, plan.costs.get(i).thing, null, plan.costs.get(i), null));
            y += tall * ROW;
            if (!plan.over.isEmpty()) {
                overAt = y += 10;
                y += 14;
                int x = from;
                for (var e : plan.over.entrySet()) {
                    int w = 22 + font.width(count(e.getKey(), e.getValue(), true));
                    if (x > from && x + w > from + wide) {
                        x = from;
                        y += ROW;
                    }
                    all.add(new Spot(x, y, w, 16, e.getKey(), null, null, null));
                    x += w + 14;
                }
                y += ROW;
            }
        } else if (view() == View.STEPS) {
            chain = Crafts.isThere() ? Crafts.chain(menu(), makes, owned) : Chain.NONE;
            hasCraft = Crafts.isThere() && makes.stream().anyMatch(m -> Crafts.fits(m, 3, 3));
            if (hasCraft) y = 20;
            layStep(MOST, 16, true, false);
            // no name is cut: first the machines' go, as they show on hover, then it gets narrower
            if (stepWidth() > wide) layStep(MOST, 16, false, false);
            if (stepWidth() > wide) layStep(MOST, 8, false, false);
            for (int n = MOST; stepWidth() > wide && n > 1; n--) layStep(n, 8, false, true);
            for (Plan.Make m : makes) {
                all.add(new Spot(from, y, wide, 18, m.thing, null, null, m));
                y += ROW + 2;
            }
        }
        bottom = y;
        spots = all;
        hold();
    }

    private void layStep(int most, int gap, boolean named, boolean tight) {
        this.most = most;
        this.gap = gap;
        this.named = named;
        this.tight = tight;
        inW = nameW = 0;
        for (Plan.Make m : makes) {
            inW = Math.max(inW, Math.min(most, in(m).size()) * 17);
            nameW = Math.max(nameW, (int) Math.ceil(font.width(count(m.thing, m.left, true)) * (tight ? Draw.small() : 1)));
        }
    }

    /** Where the machine stands in a line of steps, from its left end. */
    private int machineAt() {
        return font.width(String.valueOf(makes.size())) + 8 + inW + 23 + 21 + nameW + gap;
    }

    private int plusAt() {
        int name = 0;
        if (named) for (Plan.Make m : makes) name = Math.max(name, font.width(machine(m.way)) + 5);
        return machineAt() + 16 + name + 6;
    }

    private int stepWidth() {
        return parent instanceof AbstractContainerScreen<?> ? plusAt() + 13 : plusAt() - 6;
    }

    /** What the + of a step does in the window behind, or null for no +. */
    private Filler.@Nullable Offer offer(Plan.Make m) {
        if (!offers.containsKey(m)) offers.put(m, ask(m));
        return offers.get(m);
    }

    private Filler.@Nullable Offer ask(Plan.Make m) {
        if (!(parent instanceof AbstractContainerScreen<?> c)) return null;
        try {
            Object from = MyTrees.ways().from(m.way);
            if (from instanceof Ways.Place p) {
                Page page = p.book().page(p.recipe());
                return page == null ? null : ViewerClient.offer(c, p.book().kind(p.recipe()), p.book().key(p.recipe()), Source.Made.of(page));
            }
            if (!(from instanceof Lookups.Again again)) return null;
            Source.Made made = mades.get(m.way);
            if (made == null) {
                made = again.found().recipe().apply(again.n());
                if (made == null) return null;
                mades.put(m.way, made);
            }
            Kind<?> kind = ClientBook.book().kinds().stream().filter(k -> k.id().equals(m.way.kind())).findFirst().orElse(null);
            return ViewerClient.offer(c, kind, null, made);
        } catch (RuntimeException | LinkageError e) {
            Viewer.LOG.error("The + for {} could not be asked for", m.way.id(), e);
            return null;
        }
    }

    /** Whether the mouse is on the + of this line. */
    private boolean onPlus(Spot s, double mx, double my) {
        return s.make != null && offer(s.make) != null && over(inX(mx), inY(my), s.x + plusAt(), s.y + 2, 13, 13);
    }

    /** How often the + makes it: what the step needs, if there is enough for it. */
    private static int times(Plan.Make m, Filler.Times t) {
        return (int) Math.min(m.runsLeft, t.most());
    }

    /** Lays the step out in the window behind and goes back to it. */
    private void fill(Plan.Make m, boolean shift) {
        Filler.Offer offer = offer(m);
        if (!offer.can()) return;
        sound();
        try {
            if (offer.times() != null && !shift) offer.times().run().accept(times(m, offer.times()));
            else offer.run().accept(shift);
        } catch (RuntimeException | LinkageError e) {
            Viewer.LOG.error("The + for {} failed", m.way.id(), e);
        }
        onClose();
    }

    /** What the + of a step says. */
    private List<Component> plusTip(Plan.Make m) {
        Filler.Offer offer = offer(m);
        List<Component> lines = new ArrayList<>();
        if (offer.can() && offer.times() != null) {
            long made = Math.min(m.left, (long) (times(m, offer.times()) * m.way.makes(m.thing) + 1e-6));
            lines.add(Component.translatable("vexi.fill.for", count(m.thing, made, true)));
            lines.add(Component.translatable("vexi.fill.shift").withStyle(ChatFormatting.GRAY));
            return lines;
        }
        Map<Way.Part, Long> missing = missing(m, offer);
        if (!missing.isEmpty()) {
            lines.add(Component.translatable("vexi.fill.need"));
            missing.forEach((p, n) -> {
                Component part = count(MyTrees.trees.pick(p, m.thing), n, true);
                lines.add((stored.count(p.any()) > 0 ? Component.translatable("vexi.fill.in_chests", part) : part.copy()).withStyle(ChatFormatting.GRAY));
            });
            return lines;
        }
        lines.add(offer.tip());
        if (offer.own() != null) lines.addAll(offer.own().more());
        return lines;
    }

    /** What the player lacks for a grey +, if it does not say itself what is wrong. */
    private Map<Way.Part, Long> missing(Plan.Make m, Filler.Offer offer) {
        return offer.can() || offer.wrong() != null || offer.own() != null ? Map.of() : m.missing(owned);
    }

    /** What goes into it, but for water. */
    private static List<Way.Part> in(Plan.Make m) {
        return m.way.in().stream().filter(p -> !(p.any().getFirst().isFluid() && Ways.isGathered(p.any().getFirst()))).toList();
    }

    /** Which trees it is for, only told where there are several. */
    private List<Trees.Tree> goals(Map<Integer, Long> by) {
        return counted.size() < 2 ? List.of() : by.keySet().stream().map(counted::get).limit(5).toList();
    }

    private float scale() {
        return (float) zoom / gui();
    }

    private int gui() {
        return Math.max(1, minecraft.getWindow().getGuiScale());
    }

    /** The smallest that can still be read. */
    private float least() {
        return Math.max(1, (gui() + 1) / 2) / (float) gui();
    }

    /** Back to the top, as large as fits, but not so small that nobody can read it. */
    private void home() {
        zoom = isBoard() ? zoom(boardRight() - boardLeft(), boardBottom()) : gui();
        offX = isBoard() ? -(boardLeft() + boardRight()) / 2.0 : 0;
        offY = 0;
        if (spread != null && (spread.right - spread.left) * scale() > openWidth() - 6) offX = -(spread.boxes.getFirst().x + spread.boxes.getFirst().width / 2.0);   // wider than the view: what is made in the middle
        var goal = factory == null ? null : factory.goal();
        if (goal != null) {   // a large factory starts at its end
            double wide = (openWidth() - 12) / scale(), high = (openBottom() - TOP - 14) / scale();
            if (boardRight() > wide) offX = wide / 2 - boardRight();
            if (boardBottom() * scale() <= openBottom() - openTop()) offY = ((openTop() + openBottom()) / 2.0 - TOP - 8) / scale() - boardBottom() / 2.0;
            else if (boardBottom() > high) offY = Math.min(0, high / 2 - goal.y - goal.h / 2.0);
        }
        lay();
    }

    /** Whether it is dragged and zoomed: a tree or a factory. */
    private boolean isBoard() {
        return spread != null || factory != null;
    }

    /** Whether all of it is in sight. */
    private boolean isWhole() {
        return inX(openLeft()) <= boardLeft() && inX(openRight()) >= boardRight() && inY(openTop()) <= 0 && inY(openBottom()) >= boardBottom();
    }

    private int boardLeft() {
        return factory != null ? 0 : spread.left;
    }

    private int boardRight() {
        return factory != null ? factory.right() : spread.right;
    }

    private int boardBottom() {
        return factory != null ? factory.flow.bottom : spread.bottom;
    }

    /** Some of the tree stays in sight; lines only move up and down. */
    private void hold() {
        if (!isBoard()) {
            offX = 0;
            offY = Math.clamp(offY, -Math.max(0, bottom + 12 - (height - TOP - 18)), 0);
            return;
        }
        offX = Math.clamp(offX, -boardRight(), -boardLeft());
        offY = Math.clamp(offY, -Math.max(0, bottom - 30), Math.max(0, (height - TOP) / Math.max(0.1, scale()) - 60));
        // a tree is mostly gaps, so its edges alone may still leave nothing but one of them to see
        double[] by = Spread.intoSight(spots, Spot::x, Spot::y, Spot::w, Spot::h, inX(openLeft()), inY(openTop()), inX(openRight()), inY(openBottom()), 20);
        offX += by[0];
        offY += by[1];
    }

    private double originX() {
        return (left() + right()) / 2.0;
    }

    /** From the screen's place to the open part's. */
    private double inX(double mx) {
        return (mx - originX()) / scale() - offX;
    }

    private double inY(double my) {
        return (my - TOP - 8) / scale() - offY;
    }

    private boolean inOpen(double mx, double my) {
        return mx >= openLeft() && mx < openRight() && my >= openTop() && my < openBottom();
    }

    private @Nullable Spot spot(double mx, double my) {
        if (!inOpen(mx, my)) return null;
        double x = inX(mx), y = inY(my);
        for (Spot s : spots) if (s.has(x, y)) return s;
        return null;
    }

    private @Nullable Row row(double mx, double my) {
        if (mx < 10 || mx >= listWidth() + 2 || my < LIST + 1 || my >= listBottom()) return null;
        for (Row r : rows) if (my >= r.y - scrolled && my < r.y - scrolled + r.h) return r;
        return null;
    }

    private static boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private boolean onMaterials(double mx, double my) {
        return over(mx, my, 12, 10, listWidth() - 12, 20);
    }

    private boolean onNewGroup(double mx, double my) {
        return over(mx, my, 10, height - 27, listWidth() - 10 - shareWidth(), 16);
    }

    private int shareWidth() {
        return font.width(SHARE) + 12;
    }

    private boolean onShare(double mx, double my) {
        return over(mx, my, listWidth() + 2 - shareWidth(), height - 27, shareWidth(), 16);
    }

    /** How many of the tree's thing, or how many the factory makes each minute. */
    private String amount() {
        if (factory == null) return number(MyTrees.shown.count);
        Factory.Start start = picked != null ? picked : factory.start();
        if (start != null) return FactoryView.value(start).getString();
        var goals = factory.factory.goals;
        return goals.isEmpty() ? "0" : FactoryView.number(MyTrees.trees.per.of(goals.getFirst().rate()));
    }

    private int amountWidth() {
        return MyTrees.shown == null ? 0 : Math.max(32, font.width(amount()) + 12);
    }

    private boolean onAmount(double mx, double my) {
        return MyTrees.shown != null && over(mx, my, right() - 10 - amountWidth(), 12, amountWidth(), 18);
    }

    /** What the factory starts from can be chosen beside the number. */
    private boolean hasStart() {
        return factory != null && MyTrees.shown != null && !factory.factory.lines.isEmpty();
    }

    private Component startWord() {
        return factory.name(picked != null ? picked : factory.start());
    }

    private int startWidth() {
        int w = font.width(startWord());
        return (w > 90 ? (int) (w * Draw.small()) + 1 : w) + 20;
    }

    private int startX() {
        return right() - 14 - amountWidth() - startWidth();
    }

    private boolean onStart(double mx, double my) {
        return hasStart() && over(mx, my, startX(), 12, startWidth(), 18);
    }

    /** null: from how many come out. It counts only once its number is typed. */
    void startFrom(Factory.@Nullable Start start) {
        popup = null;
        sound();
        Trees.Tree tree = MyTrees.shown;
        if (start == null && tree.start != null) {
            tree.rate = factory.factory.full.goals.getFirst().rate();
            tree.start = null;
        }
        if (start == null) changed(tree);   // another time may be wanted
        picked = start;
        editRate();
    }

    /** What the player typed, as it is kept: what goes in and comes out for a minute. */
    private static double minute(Factory.@Nullable Start start, double shown) {
        return start == null || start.thing() != null ? MyTrees.trees.per.minute(shown) : shown;
    }

    private void editRate() {
        Factory.Start start = picked != null ? picked : factory.start();
        double n = start == null ? factory.factory.full.goals.getFirst().rate() : start.n();
        int w = Math.max(70, amountWidth());
        String now = FactoryView.number(start == null ? MyTrees.trees.per.of(n) : FactoryView.shown(start)).replace(",", "");
        edit(right() - 10 - w, 13, w, now, text -> rate(start, text.equals(now) ? n : minute(start, Sum.exact(text))));
    }

    // ---- crafting all steps ----

    private @Nullable AbstractContainerMenu menu() {
        return parent instanceof AbstractContainerScreen<?> c ? c.getMenu() : null;
    }

    private static Component craftWord() {
        return Component.translatable(Crafts.isBusy() ? "vexi.craft.stop" : "vexi.craft.all");
    }

    private int craftWidth() {
        return font.width(craftWord()) + 14;
    }

    private boolean onCraft(double mx, double my) {
        return factory == null && view() == View.STEPS && !spots.isEmpty() && hasCraft && inOpen(mx, my) && over(inX(mx), inY(my), -wide / 2, -4, craftWidth(), 15);
    }

    private void drawCraft(GuiGraphicsExtractor g, boolean on) {
        int x = -wide / 2, w = craftWidth();
        boolean can = Crafts.isBusy() || !chain.links().isEmpty();
        if (can) g.fill(x, -4, x + w, 11, on ? Draw.LIGHT : CHOSEN);
        g.outline(x, -4, w, 15, can ? Draw.MID : Draw.LINE);
        g.text(font, craftWord(), x + 7, 0, can ? Draw.TEXT : GREY_TEXT, false);
        if (!Crafts.isBusy() && Crafts.isFull()) g.text(font, Component.translatable("vexi.craft.full"), x + w + 8, 0, AMBER_TEXT, false);
    }

    private List<Component> craftTip() {
        if (chain.links().isEmpty()) {
            boolean table = menu() instanceof AbstractCraftingMenu c && c.getGridWidth() >= 3 && c.getGridHeight() >= 3;
            return List.of(Component.translatable(table ? "vexi.craft.none" : "vexi.craft.table"));
        }
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("vexi.craft.now"));
        List<Chain.Link> all = chain.links();
        int show = all.size() > 9 ? 8 : all.size();
        for (Chain.Link l : all.subList(0, show)) lines.add(count(l.make().thing, l.count(), true).copy().withStyle(ChatFormatting.GRAY));
        if (show < all.size()) lines.add(Component.translatable("vexi.pin.more", all.size() - show).withStyle(ChatFormatting.GRAY));
        return lines;
    }

    /** The tree stays open, so its steps can be seen getting done. */
    private void craft() {
        if (!(menu() instanceof AbstractCraftingMenu grid) || !Crafts.isBusy() && chain.links().isEmpty()) return;
        sound();
        if (Crafts.isBusy()) Crafts.stop(grid.containerId);
        else Crafts.start(grid, chain);
    }

    private int chestsWidth() {
        return font.width(CHESTS) + 20;
    }

    /** The switch above the materials: whether what lies in chests counts. It is only there once there is a chest. */
    private boolean onChests(double mx, double my) {
        return factory == null && view() == View.MATERIALS && !plan.costs.isEmpty() && !Chests.isEmpty() && inOpen(mx, my) && over(inX(mx), inY(my), -wide / 2, -4, chestsWidth(), 15);
    }

    /** What the button says: short if there is no room beside the tabs. */
    private Component pin() {
        if (MyTrees.trees.isPinned(MyTrees.shown) && !MyTrees.trees.isGuiding()) return Component.translatable("vexi.tree.unpin");
        Component name = Component.translatable("vexi.tree.pin");
        return font.width(name) + font.width(guide()) + 31 <= beside() ? name : Component.translatable("vexi.tree.pin_short");
    }

    /** The room beside the tabs. */
    private int beside() {
        int tabs = left() + 10;
        for (View v : views()) tabs += font.width(word(v)) + 17;
        return right() - 10 - tabs;
    }

    private Component guide() {
        return Component.translatable(MyTrees.trees.isPinned(MyTrees.shown) && MyTrees.trees.isGuiding() ? "vexi.tree.unguide" : "vexi.tree.guide");
    }

    private int guideWidth() {
        return font.width(guide()) + 14;
    }

    /** In a very small window only the pin is there. */
    private boolean hasGuide() {
        return guideWidth() + 3 + pinWidth() <= beside();
    }

    private boolean onGuide(double mx, double my) {
        return hasGuide() && over(mx, my, right() - 13 - pinWidth() - guideWidth(), 35, guideWidth(), 15);
    }

    private int pinWidth() {
        return font.width(pin()) + 14;
    }

    private boolean onPin(double mx, double my) {
        return over(mx, my, right() - 10 - pinWidth(), 35, pinWidth(), 15);
    }

    // ---- drawing ----

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float a) {
        super.extractRenderState(g, mx, my, a);
        long now = Util.getMillis();
        boolean free = popup == null;
        Draw.panel(g, 6, 6, listWidth(), height - 12);
        Draw.panel(g, left(), 6, right() - left(), height - 12);
        if (isBoard()) Draw.canvas(g, openLeft() - 1, openTop() - 1, openRight() - openLeft() + 2, openBottom() - openTop() + 2);
        g.enableScissor(openLeft(), openTop(), openRight(), openBottom());
        g.pose().pushMatrix();
        g.pose().translate((float) originX(), TOP + 8);
        g.pose().scale(scale(), scale());
        g.pose().translate((float) offX, (float) offY);
        Spot under = free ? spot(mx, my) : null;
        if (factory != null) factory.point(free, mx, my);
        plus = under != null && !far && onPlus(under, mx, my) ? under : null;
        boolean onChests = free && !far && onChests(mx, my), onCraft = free && !far && onCraft(mx, my);
        open(g, under, now);
        if (spread == null && factory == null && view() == View.MATERIALS && !plan.costs.isEmpty() && !Chests.isEmpty()) {
            int x = -wide / 2, w = chestsWidth();
            if (MyTrees.trees.chests || onChests) g.fill(x, -4, x + w, 11, onChests ? Draw.LIGHT : CHOSEN);
            g.outline(x, -4, w, 15, MyTrees.trees.chests ? Draw.MID : Draw.LINE);
            Draw.small(g, CHEST, x + 3, -1, now);
            g.text(font, CHESTS, x + 15, 0, MyTrees.trees.chests ? Draw.TEXT : GREY_TEXT, false);
        }
        if (factory == null && view() == View.STEPS && !spots.isEmpty() && hasCraft) drawCraft(g, onCraft);
        g.pose().popMatrix();
        g.disableScissor();
        if (spots.isEmpty()) {
            Component none = Component.translatable(MyTrees.trees.all().isEmpty() ? "vexi.tree.none" : factory != null && !counted.isEmpty() ? "vexi.factory.none" : counted.isEmpty() ? "vexi.tree.none_active" : "vexi.tree.nothing_left");
            int y = height / 2 - 10;
            for (var l : font.split(none, openWidth() - 30)) {
                g.text(font, l, (int) originX() - font.width(l) / 2, y, Draw.SOFT, false);
                y += 11;
            }
        }
        if (spread != null && opened.size() == 1 && plan.roots.getFirst().way != null) {
            Component hint = Component.translatable("vexi.tree.hint");
            g.text(font, hint, (int) originX() - font.width(hint) / 2, height - 24, Draw.SOFT, false);
        }
        head(g, mx, my, now);
        list(g, mx, my, now);
        if (factory != null) factory.drawFoot(g, under, mx, my, free, now);
        if (edit != null && popup == null) edit.extractRenderState(g, mx, my, a);
        if (held != null && far && held.tree != null) {
            g.nextStratum();
            icon(held.tree.thing, g, mx - 8, my - 8, now);
        }
        if (popup != null) {
            g.nextStratum();
            popup.draw(g, mx, my, now);
            if (edit != null) edit.extractRenderState(g, mx, my, a);
        } else if (onChests) lines(g, List.of(Component.translatable(MyTrees.trees.chests ? "vexi.tree.chests_tip" : "vexi.tree.chests_off_tip"), Component.translatable("vexi.tree.chests_seen")), mx, my);
        else if (onCraft && !Crafts.isBusy()) lines(g, craftTip(), mx, my);
        else if (under != null && !far) tip(g, under, mx, my);
    }

    void icon(Thing t, GuiGraphicsExtractor g, int x, int y, long now) {
        if (t.stuff != null) Draw.stuff(g, t.stuff, x, y, now);
        else if (t.isFluid()) Draw.fluid(g, new net.neoforged.neoforge.fluids.FluidStack(t.fluid, 1), x, y);
        else icon(t).draw(g, x, y, now);
    }

    private static int state(long left, long need) {
        return left == 0 ? GREEN : Draw.MID;
    }

    private void open(GuiGraphicsExtractor g, @Nullable Spot under, long now) {
        // only what is in sight
        double l = inX(left()), r = inX(right()), t = inY(openTop()), b = inY(openBottom());
        if (factory != null) {
            factory.draw(g, under, now, l, t, r, b);
            return;
        }
        int from = -wide / 2;
        if (spread != null) for (var box : spread.boxes) if (!box.kids.isEmpty()) {
            int y = box.y + box.height, down = box.kids.getFirst().y;
            if (y > b) continue;
            int from1 = Math.min(box.x, box.kids.getFirst().line()), to1 = box.x;
            for (var kid : box.kids) if (kid.pile <= 0) to1 = Math.max(to1, kid.line());
            g.fill(box.x, y, box.x + 1, down - 10, Draw.SOFT);
            g.fill(from1, down - 10, to1 + 1, down - 9, Draw.SOFT);
            for (var kid : box.kids) {
                int c = kid.of.left == 0 ? GREEN : Draw.SOFT, at = kid.line();
                if (kid.pile < 0) g.fill(at, down - 9, at + 1, down, c);
                else {
                    int middle = kid.y + kid.height / 2, over = kid.pile == 0 ? down - 9 : box.kids.get(box.kids.indexOf(kid) - 1).y + box.kids.get(box.kids.indexOf(kid) - 1).height / 2 + 1;
                    g.fill(at, over, at + 1, middle + 1, Draw.SOFT);
                    g.fill(at + 1, middle, kid.left(), middle + 1, c);
                }
            }
        }
        if (spread == null && view() == View.MATERIALS && !plan.costs.isEmpty()) for (int i = 0; i < columns; i++) {
            int end = from + i * (column + 20) + needEnd();
            g.text(font, NEED, end - font.width(NEED), 0, Draw.SOFT, false);
            g.text(font, HAVE, end - needW - 12 - font.width(HAVE), 0, Draw.SOFT, false);
        }
        if (overAt >= 0) {
            g.fill(from, overAt - 6, from + wide, overAt - 5, Draw.LINE);
            g.text(font, Component.translatable("vexi.tree.over"), from, overAt, Draw.SOFT, false);
        }
        for (Spot s : spots) {
            if (s.x > r || s.x + s.w < l || s.y > b || s.y + s.h < t) continue;
            if (s.box != null) box(g, s, s == under, now);
            else {
                if (s == under) g.fill(s.x - 2, s.y - 1, s.x + s.w + 2, s.y + s.h + 1, CHOSEN);
                if (s.make != null) make(g, s, plus == s, now);
                else if (s.cost != null) cost(g, s, now);
                else {
                    icon(s.thing, g, s.x, s.y, now);
                    g.text(font, count(s.thing, plan.over.getOrDefault(s.thing, 0L), true), s.x + 21, s.y + 4, Draw.SOFT, false);
                }
            }
        }
    }

    /** Where the machine stands in a box. */
    private int stationAt(Spot s) {
        return s.x + s.w - 19 - (kids(s.box.of).isEmpty() ? 0 : 12);
    }

    private void box(GuiGraphicsExtractor g, Spot s, boolean hot, long now) {
        Plan.Node n = s.box.of;
        Card c = card(n);
        if (n.up == null) {   // what it is all for
            g.fill(s.x - 1, s.y - 1, s.x + s.w + 1, s.y + s.h + 1, n.left == 0 ? GREEN : 0xFF404040);
            g.fill(s.x, s.y, s.x + s.w, s.y + s.h, Draw.LIGHT);
        } else {
            Draw.box(g, s.x, s.y, s.w, s.h, state(n.left, n.need), hot ? 0xFFEDEDED : CARD);
        }
        icon(n.isBuild ? n.kids.getFirst().thing : n.thing, g, s.x + 4, s.y + (s.h - 16) / 2, now);
        int y = s.y + (s.h - c.name.size() * 10 - (c.under == null ? 0 : 10)) / 2 + 1;
        for (var line : c.name) {
            g.text(font, line, s.x + 24, y, Draw.TEXT, false);
            y += 10;
        }
        if (c.under != null) g.text(font, c.under, s.x + 24, y, c.colour, false);
        if (c.station != null) c.station.draw(g, stationAt(s), s.y + (s.h - 16) / 2, now);
        if (!kids(n).isEmpty()) {   // more below: open or fold it
            int x = s.x + s.w - 12, at = s.y + s.h / 2;
            g.fill(x, at - 4, x + 9, at + 5, hot ? 0xFF7E88BF : Draw.SOFT);
            g.fill(x + 2, at, x + 7, at + 1, Draw.LIGHT);
            if (!isOpen(n)) g.fill(x + 4, at - 2, x + 5, at + 3, Draw.LIGHT);
        }
    }

    /** Where the numbers of a line of materials end; the trees it is for stand behind them. */
    private int needEnd() {
        int goals = 0;
        for (Plan.Cost c : plan.costs) goals = Math.max(goals, goals(c.by).size());
        return column - (goals == 0 ? 0 : goals * 17 + 14);
    }

    private void cost(GuiGraphicsExtractor g, Spot s, long now) {
        Plan.Cost c = s.cost;
        boolean there = c.left == 0, done = there && !c.isFetched();
        int end = s.x + needEnd();
        Component have = count(c.thing, c.need - c.left, false), need = count(c.thing, c.need, false);
        icon(c.thing, g, s.x, s.y, now);
        g.text(font, c.thing.name(), s.x + 21, s.y + 4, done ? GREY_TEXT : Draw.TEXT, false);
        g.text(font, need, end - font.width(need), s.y + 4, done ? GREEN_TEXT : Draw.TEXT, false);
        g.text(font, have, end - needW - 12 - font.width(have), s.y + 4, there ? GREEN_TEXT : c.left == c.need ? GREY_TEXT : AMBER_TEXT, false);
        if (c.isFetched()) Draw.small(g, CHEST, end - needW - 12 - font.width(have) - 12, s.y + 3, now);
        goals(g, s, c.by, s.y, now);
        g.fill(s.x, s.y + 17, s.x + s.w, s.y + 18, 0xFFBDBDBD);
    }

    /** Its number, what goes in, an arrow, what comes out, the machine and a +. */
    private void make(GuiGraphicsExtractor g, Spot s, boolean onPlus, long now) {
        Plan.Make m = s.make;
        String step = String.valueOf(makes.indexOf(m) + 1);
        int x = s.x + font.width(String.valueOf(makes.size()));
        g.text(font, step, x - font.width(step), s.y + 5, Draw.SOFT, false);
        x += 8;
        List<Way.Part> in = in(m);
        Filler.Offer offer = offer(m);
        Set<Way.Part> missing = onPlus && offer != null ? missing(m, offer).keySet() : Set.of();
        int n = Math.min(most, in.size()), at = x + inW - n * 17;
        for (int i = 0; i < n; i++, at += 17) {
            boolean rest = i == most - 1 && in.size() > most;
            if (rest ? in.subList(i, in.size()).stream().anyMatch(missing::contains) : missing.contains(in.get(i))) g.fill(at - 1, s.y, at + 17, s.y + 18, 0x80C03030);
            if (rest) g.text(font, "+" + (in.size() - i), at + 1, s.y + 5, Draw.SOFT, false);
            else icon(MyTrees.trees.pick(in.get(i), m.thing), g, at, s.y + 1, now);
        }
        x += inW + 5;
        g.fill(x, s.y + 8, x + 6, s.y + 11, Draw.MID);
        for (int i = 0; i < 6; i++) g.fill(x + 6 + i, s.y + 4 + i, x + 7 + i, s.y + 15 - i, Draw.MID);
        x += 18;
        icon(m.thing, g, x, s.y + 1, now);
        Component name = count(m.thing, m.left, true);
        if (tight) Draw.smallText(g, font, name.getVisualOrderText(), x + 21, s.y + 6, Draw.TEXT, false);
        else g.text(font, name, x + 21, s.y + 5, Draw.TEXT, false);
        x = s.x + machineAt();
        if (!m.way.station().isEmpty()) station(m.way).draw(g, x, s.y + 1, now);
        if (named) g.text(font, machine(m.way), x + 21, s.y + 5, Draw.SOFT, false);
        if (offer != null) {
            int px = s.x + plusAt(), py = s.y + 2;
            Draw.plus(g, px, py, offer.can(), onPlus);
            if (offer.own() != null && offer.own().tint() != 0) g.fill(px, py, px + 13, py + 13, offer.own().tint());
        }
        g.fill(s.x, s.y + 19, s.x + s.w, s.y + 20, 0xFFBDBDBD);
    }

    /** An arrow and the trees it is for, at the right end. Returns where they begin. */
    private int goals(GuiGraphicsExtractor g, Spot s, Map<Integer, Long> by, int y, long now) {
        List<Trees.Tree> goals = goals(by);
        int x = s.x + s.w - goals.size() * 17;
        if (goals.isEmpty()) return x;
        for (int i = 0; i < goals.size(); i++) icon(goals.get(i).thing, g, x + i * 17, y, now);
        g.fill(x - 9, y + 8, x - 3, y + 9, Draw.MID);
        for (int i = 0; i < 4; i++) g.fill(x - 6 + i, y + 5 + i, x - 5 + i, y + 12 - i, Draw.MID);
        return x - 14;
    }

    private void head(GuiGraphicsExtractor g, int mx, int my, long now) {
        int x = left() + 10, end = right() - 10;
        if (!isBoard()) g.fill(left() + 7, 53, right() - 7, 54, Draw.LINE);
        int tab = x;
        for (View v : views()) {
            int w = font.width(word(v)) + 14;
            boolean on = popup == null && over(mx, my, tab, 35, w, 15);
            if (v == view()) {
                g.fill(tab, 35, tab + w, 50, CHOSEN);
                g.outline(tab, 35, w, 15, Draw.MID);
            } else if (on) g.fill(tab, 35, tab + w, 50, 0x40FFFFFF);
            g.text(font, word(v), tab + 7, 39, v == view() ? Draw.TEXT : Draw.SOFT, false);
            tab += w + 3;
        }
        int pin = end - pinWidth();
        boolean onPin = popup == null && onPin(mx, my);
        g.fill(pin, 35, end, 50, onPin ? Draw.LIGHT : CHOSEN);
        g.outline(pin, 35, pinWidth(), 15, Draw.MID);
        g.text(font, pin(), pin + 7, 39, Draw.TEXT, false);
        if (hasGuide()) {
            pin -= guideWidth() + 3;
            boolean onGuide = popup == null && onGuide(mx, my);
            g.fill(pin, 35, pin + guideWidth(), 50, onGuide ? Draw.LIGHT : CHOSEN);
            g.outline(pin, 35, guideWidth(), 15, Draw.MID);
            g.text(font, guide(), pin + 7, 39, Draw.TEXT, false);
            if (onGuide) lines(g, List.of(Component.translatable("vexi.tree.guide_tip"), Component.translatable("vexi.tree.pin_side")), mx, 66);
        }
        if (onPin) lines(g, List.of(Component.translatable("vexi.tree.pin_tip"), Component.translatable("vexi.tree.pin_side")), mx, 66);   // below it
        if (factory != null && factory.factory.held != null) {
            Component held = Component.translatable("vexi.factory.held", FactoryView.machine(factory.factory.held));
            if (tab + 6 + font.width(held) < pin) g.text(font, held, pin - 6 - font.width(held), 39, AMBER_TEXT, false);
        }
        Component title;
        Trees.Tree tree = MyTrees.shown;
        if (tree == null) {
            BOOK.draw(g, x, 13, now);
            title = Component.translatable("vexi.tree.all");
        } else {
            icon(tree.thing, g, x, 13, now);
            title = Component.translatable(plan.isDone() && factory == null ? "vexi.tree.done" : "vexi.tree.making", tree.thing.name());
            if (!tree.name.isEmpty()) title = Component.literal(tree.name + ": ").append(title);
            int w = amountWidth();
            boolean on = popup == null && onAmount(mx, my);
            end -= w;
            boolean typing = edit != null && edit.getX() > left();
            if (!typing) field(g, end, 12, w);
            if (on && !typing) {
                g.fill(end + 1, 13, end + w - 1, 29, 0x40FFFFFF);
                g.setComponentTooltipForNextFrame(font, List.of(Component.translatable("vexi.tree.amount_tip"), Component.translatable("vexi.tree.amount_wheel").withStyle(ChatFormatting.GRAY)), mx, my);
            }
            if (!typing) g.centeredText(font, amount(), end + w / 2, 17, Draw.WHITE);
            if (hasStart()) {
                Component word = startWord();
                int wide = startWidth();
                boolean open = popup instanceof FactoryView.Starts, onStart = popup == null && onStart(mx, my);
                end = startX();
                if (typing) end -= Math.max(0, right() - 10 - edit.getX() - w);   // the field grows while one types
                g.fill(end, 12, end + wide, 30, open || onStart ? Draw.LIGHT : CHOSEN);
                g.outline(end, 12, wide, 18, open ? Draw.TEXT : Draw.MID);
                if (font.width(word) <= 90) g.text(font, word, end + 6, 17, Draw.TEXT, false);
                else Draw.smallText(g, font, word.getVisualOrderText(), end + 6, 18, Draw.TEXT, false);
                for (int i = 0; i < 4; i++) g.fill(end + wide - 12 + i, 19 + i, end + wide - 5 - i, 20 + i, Draw.SOFT);
                if (onStart) lines(g, List.of(Component.translatable("vexi.factory.start_tip")), mx, my);
            } else {
                Component word = factory != null ? FactoryView.text("rate") : Component.translatable("vexi.tree.amount");
                end -= 5 + font.width(word);
                g.text(font, word, end, 17, Draw.SOFT, false);
            }
        }
        if (font.width(title) <= end - 8 - x - 20) g.text(font, title, x + 20, 17, Draw.TEXT, false);
        else {   // a long one in two small lines
            var lines = font.split(title, (int) ((end - 8 - x - 20) / Draw.small()));
            for (int i = 0; i < Math.min(2, lines.size()); i++) Draw.smallText(g, font, lines.get(i), x + 20, (lines.size() > 1 ? 13 : 18) + i * 8, Draw.TEXT, false);
        }
    }

    /** Where a number stands that can be typed. */
    static void field(GuiGraphicsExtractor g, int x, int y, int w) {
        g.fill(x, y, x + w, y + 18, Draw.MID);
        g.fill(x, y, x + w - 1, y + 1, Draw.SLOT_DARK);
        g.fill(x, y, x + 1, y + 17, Draw.SLOT_DARK);
        g.fill(x + 1, y + 17, x + w, y + 18, Draw.LIGHT);
        g.fill(x + w - 1, y + 1, x + w, y + 18, Draw.LIGHT);
    }

    private static final Component HAVE = Component.translatable("vexi.tree.have"), NEED = Component.translatable("vexi.tree.need");

    private static List<View> views() {
        return MyTrees.shown == null ? List.of(View.MATERIALS, View.STEPS, View.FACTORY) : List.of(View.values());
    }

    private static Component word(View v) {
        return Component.translatable("vexi.tree." + switch (v) {
            case TREE -> "tree";
            case MATERIALS -> "materials";
            case STEPS -> "steps";
            case FACTORY -> "factory";
        });
    }

    static final Draw.Icon BOOK = Draw.Icon.of(Items.WRITABLE_BOOK);

    private void list(GuiGraphicsExtractor g, int mx, int my, long now) {
        boolean free = popup == null;
        int w = listWidth(), x = 13, end = w - 1;
        card(g, 10, 10, w - 8, 20, MyTrees.shown == null, free && onMaterials(mx, my));
        BOOK.draw(g, x, 12, now);
        Component every = Component.translatable("vexi.tree.all");
        if (x + 19 + font.width(every) <= w) g.text(font, every, x + 19, 16, Draw.TEXT, false);
        else Draw.smallText(g, font, every.getVisualOrderText(), x + 19, 17, Draw.TEXT, false);
        Draw.canvas(g, 10, LIST, w - 8, listBottom() + 1 - LIST);
        g.enableScissor(11, LIST + 1, w + 1, listBottom());
        Row over = free ? row(mx, my) : null;
        for (Row r : rows) {
            int y = r.y - scrolled;
            if (y + r.h < LIST || y > listBottom()) continue;
            if (r.tree == null) {
                int c = r.group.aside ? GREY_TEXT : Draw.SOFT;
                for (int i = 0; i < 3; i++) {
                    if (r.group.folded) g.fill(x + i, y + 1 + i, x + 1 + i, y + 6 - i, c);
                    else g.fill(x + i, y + 2 + i, x + 5 - i, y + 3 + i, c);
                }
                for (int i = 0; i < r.name.size(); i++) g.text(font, r.name.get(i), x + 9, y + i * 10, over == r ? Draw.TEXT : c, false);
                if (r.group.aside) pause(g, end - 6, y);
                continue;
            }
            boolean aside = r.tree.aside || r.group.aside;
            int c = aside ? GREY_TEXT : Draw.TEXT;
            card(g, 12, y, w - 12, r.h, r.tree == MyTrees.shown, over == r);
            int at = y + (r.h - 18) / 2;
            Draw.slot(g, x + 1, at, 18);
            icon(r.tree.thing, g, x + 2, at + 1, now);
            boolean naming = edit != null && edit.getX() == 33 && edit.getY() == y + 1;
            for (int i = 0; i < r.name.size() && !naming; i++) g.text(font, r.name.get(i), x + 22, y + 4 + i * 10, c, false);
            if (aside) {
                g.nextStratum();
                g.fill(x + 2, at + 1, x + 18, at + 17, 0x908B8B8B);
                if (r.tree.aside && !r.group.aside) pause(g, end - 6, y + r.h - 9);
                continue;
            }
            float part = ready.getOrDefault(r.tree, 0F);
            int bar = end - x - 24, low = y + r.h - 7;
            g.fill(x + 22, low, x + 22 + bar, low + 3, 0xFFA8A8A8);
            if (part > 0) g.fill(x + 22, low, x + 22 + Math.max(1, (int) (bar * part)), low + 3, part >= 1 ? GREEN : AMBER);
        }
        if (held != null && far) {
            Row at = row(mx, my);
            if (at != null) g.fill(12, at.tree == null ? at.y + at.h - scrolled : at.y - scrolled - 1, w, at.tree == null ? at.y + at.h + 1 - scrolled : at.y - scrolled, 0xFF404040);
        }
        g.disableScissor();
        Component group = Component.translatable("vexi.tree.new_group_short");
        int wide = shareWidth(), room = w - 10 - wide;
        boolean cut = font.width(group) > room - 6;
        if (cut) group = Component.literal("+");
        card(g, 10, height - 27, room, 16, false, free && onNewGroup(mx, my));
        g.text(font, group, 10 + (room - font.width(group)) / 2, height - 23, Draw.TEXT, false);
        card(g, w + 2 - wide, height - 27, wide, 16, popup instanceof Sharing, free && onShare(mx, my));
        g.text(font, SHARE, w + 8 - wide, height - 23, Draw.TEXT, false);
        if (cut && free && onNewGroup(mx, my)) lines(g, List.of(Component.translatable("vexi.tree.new_group")), mx, my);
        if (notice != null && now < noticed + 3000) {
            int n = font.width(notice);
            Draw.box(g, 10, height - 46, n + 12, 16, Draw.TEXT, Draw.WHITE);
            g.text(font, notice, 16, height - 42, Draw.TEXT, false);
        }
        if (listed > listBottom()) {   // where in it one is
            int track = listBottom() - LIST - 2, bar = Math.max(8, track * track / Math.max(1, listed - LIST + 6)), top = LIST + 1 + (track - bar) * scrolled / Math.max(1, listed + 6 - listBottom());
            g.fill(w, top, w + 1, top + bar, Draw.DARK);
        }
    }

    /** A box of the list; the one whose tree is open is white with a dark edge, as the finished thing in a tree is. */
    private static void card(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean open, boolean hot) {
        Draw.box(g, x, y, w, h, open ? Draw.TEXT : Draw.MID, open ? Draw.WHITE : hot ? CHOSEN : CARD);
    }

    private static void pause(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y + 1, x + 2, y + 7, GREY_TEXT);
        g.fill(x + 4, y + 1, x + 6, y + 7, GREY_TEXT);
    }

    /** A tooltip of a thing, with these rows below its name. */
    void tip(GuiGraphicsExtractor g, Thing t, RowTip.Rows rows, int mx, int my) {
        Draw.show(g, font, t.stack, t.isFluid() ? Draw.tooltip(t.ask(), t.name(), List.of()) : Draw.tooltip(t.stack), rows, mx, my);
    }

    /** One with a name of its own. */
    void tip(GuiGraphicsExtractor g, Component name, RowTip.Rows rows, int mx, int my) {
        Draw.show(g, font, ItemStack.EMPTY, List.of(name), rows, mx, my);
    }

    RowTip.Picture picture(Thing t) {
        return (g, x, y, now) -> icon(t, g, x, y, now);
    }

    /** One of words, the first white. */
    void lines(GuiGraphicsExtractor g, List<Component> lines, int mx, int my) {
        List<Component> all = new ArrayList<>(List.of(lines.getFirst()));
        for (Component c : lines.subList(1, lines.size())) all.add(c.copy().withStyle(ChatFormatting.GRAY));
        g.setComponentTooltipForNextFrame(font, all, mx, my);
    }

    /** How much is carried and where the rest lies; nothing if no chest has it. */
    private boolean places(Thing t, RowTip.Rows rows) {
        List<Chests.Lies> all = Chests.lines(t);
        if (all.isEmpty()) return false;
        rows.fact(Component.translatable("vexi.tip.carry"), count(t, owned.count(List.of(t)), false));
        for (Chests.Lies l : all) rows.fact(l.where(), l.count());
        return true;
    }

    private void tip(GuiGraphicsExtractor g, Spot s, int mx, int my) {
        if (s.line != null) {
            factory.tip(g, s, mx, my);
            return;
        }
        if (s == plus) {
            g.setComponentTooltipForNextFrame(font, plusTip(s.make), mx, my);
            return;
        }
        RowTip.Rows rows = new RowTip.Rows();
        Map<Integer, Long> by = Map.of();
        if (s.box != null) {
            Plan.Node n = s.box.of;
            int at = stationAt(s);
            if (card(n).station != null && inX(mx) >= at && inX(mx) < at + 16) {   // the machine's name
                g.setComponentTooltipForNextFrame(font, List.of(machine(n.way)), mx, my);
                return;
            }
            if (n.isBuild) {
                tip(g, Component.translatable("vexi.build"), rows.hint("click", "show").hint("right", "leave"), mx, my);
                return;
            }
            if (n.isKept()) rows.note(Component.translatable("vexi.kept"));
            if (n.isCovered()) rows.note(Component.translatable("vexi.tree.covered_tip"));
            else rows.fact(Component.translatable("vexi.tree.have"), Component.empty().append(count(n.thing, n.need - n.left, false)).append(" / ").append(count(n.thing, n.need, false)));
            if (n.fetched > 0) places(n.thing, rows);
            if (n.way != null && n.runsLeft > 0) rows.fact(machine(n.way), Component.literal(number(n.runsLeft) + "x"));
            if (n.part != null && n.part.any().size() > 1) rows.note(Component.translatable("vexi.any_of", n.part.any().size()));
            if (!n.isKept()) {
                boolean folds = n.way != null && !kids(n).isEmpty();
                if (folds) rows.hint("click", isOpen(n) ? "close" : "open");
                rows.hint(folds ? "right" : "click", "recipe");
            }
        } else if (s.cost != null) {
            if (s.cost.left > 0) rows.fact(Component.translatable("vexi.tip.still"), count(s.thing, s.cost.left, false));
            if (MyTrees.trees.chests && !places(s.thing, rows) && s.cost.isFetched()) rows.note(Component.translatable("vexi.tree.less"));
            var into = s.cost.into.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue(), a.getValue())).toList();
            if (!into.isEmpty()) rows.head("vexi.tip.into");
            for (var e : into.subList(0, Math.min(8, into.size()))) rows.part(picture(e.getKey()), e.getKey().name(), count(s.thing, e.getValue(), false));
            if (into.size() > 8) rows.part(null, Component.translatable("vexi.tree.into_more", into.size() - 8), Component.empty());
            by = s.cost.by;
        } else if (s.make != null) {
            rows.fact(machine(s.make.way), Component.literal(number(s.make.runsLeft) + "x"));
            rows.head("vexi.tip.from");
            for (Way.Part p : s.make.way.in()) {
                Thing part = MyTrees.trees.pick(p, s.thing);
                rows.part(picture(part), part.name(), count(part, p.kept() ? p.count() : p.times(s.make.runsLeft), false));
            }
            by = s.make.by;
        }
        if (counted.size() > 1 && !by.isEmpty()) {
            rows.head("vexi.tree.in_all");
            by.forEach((goal, n) -> rows.part(picture(counted.get(goal).thing), Component.literal(counted.get(goal).title()), count(s.thing, n, false)));
        }
        tip(g, s.thing, rows, mx, my);
    }

    // ---- what opens over it ----

    abstract class Popup {
        int x, y, w, h;

        void at(double mx, double my) {
            x = Math.clamp((int) mx + 4, 4, Math.max(4, width - w - 4));
            y = Math.clamp((int) my - 8, 4, Math.max(4, height - h - 4));
        }

        boolean on(double mx, double my) {
            return over(mx, my, x, y, w, h);
        }

        abstract void draw(GuiGraphicsExtractor g, int mx, int my, long now);

        abstract void click(double mx, double my);

        void wheel(double mx, double my, int way) {}
    }

    private final class Menu extends Popup {
        private record Entry(Component name, Runnable does) {}

        private final List<Entry> all = new ArrayList<>();

        Menu add(String name, Runnable does) {
            all.add(new Entry(Component.translatable("vexi.tree." + name), does));
            w = Math.max(w, font.width(all.getLast().name) + 20);
            h = all.size() * 15 + 10;
            return this;
        }

        private int entry(double mx, double my) {
            int i = Math.floorDiv((int) my - y - 5, 15);
            return on(mx, my) && i >= 0 && i < all.size() ? i : -1;
        }

        @Override
        void draw(GuiGraphicsExtractor g, int mx, int my, long now) {
            Draw.panel(g, x, y, w, h);
            int on = entry(mx, my);
            for (int i = 0; i < all.size(); i++) {
                if (i == on) g.fill(x + 5, y + 5 + i * 15, x + w - 5, y + 20 + i * 15, CHOSEN);
                g.text(font, all.get(i).name, x + 10, y + 9 + i * 15, Draw.TEXT, false);
            }
        }

        @Override
        void click(double mx, double my) {
            int i = entry(mx, my);
            if (i < 0) return;
            popup = null;
            sound();
            all.get(i).does.run();
        }
    }

    /** Copies trees as text and takes those somebody sent. */
    private final class Sharing extends Popup {
        private static final int LINE = 20;

        /** does: null if there is nothing to paste. */
        private record Entry(Component name, String key, @Nullable Runnable does) {}

        private final List<Entry> all = new ArrayList<>();

        Sharing() {
            Trees.Tree tree = MyTrees.shown;
            List<Trees.Tree> every = MyTrees.trees.all();
            if (tree != null) all.add(new Entry(Component.translatable("vexi.share.copy", tree.title()), "Ctrl+C", () -> share(List.of(tree))));
            if (!every.isEmpty() && (tree == null || every.size() > 1)) all.add(new Entry(Component.translatable("vexi.share.all"), tree == null ? "Ctrl+C" : "", () -> share(every)));
            all.add(new Entry(Component.translatable("vexi.share.paste"), "Ctrl+V", Share.isIn(minecraft.keyboardHandler.getClipboard()) ? TreeScreen.this::paste : null));
            for (Entry e : all) w = Math.max(w, font.width(e.name) + 34 + font.width(e.key));
            h = all.size() * LINE + 2;
            x = listWidth() + 2 - shareWidth();
            y = height - 29 - h;
        }

        private int entry(double mx, double my) {
            int i = Math.floorDiv((int) my - y - 1, LINE);
            return on(mx, my) && i >= 0 && i < all.size() ? i : -1;
        }

        @Override
        void draw(GuiGraphicsExtractor g, int mx, int my, long now) {
            g.fill(x + 2, y + 2, x + w + 2, y + h + 2, 0x50000000);
            Draw.box(g, x, y, w, h, Draw.TEXT, CHOSEN);
            int on = entry(mx, my);
            for (int i = 0; i < all.size(); i++) {
                Entry e = all.get(i);
                int at = y + 1 + i * LINE;
                if (i == on && e.does != null) g.fill(x + 1, at, x + w - 1, at + LINE, Draw.LIGHT);
                g.text(font, e.name, x + 7, at + 6, e.does == null ? GREY_TEXT : Draw.TEXT, false);
                g.text(font, e.key, x + w - 7 - font.width(e.key), at + 6, e.does == null ? GREY_TEXT : Draw.SOFT, false);
            }
        }

        @Override
        void click(double mx, double my) {
            int i = entry(mx, my);
            if (i < 0 || all.get(i).does == null) return;
            popup = null;
            sound();
            all.get(i).does.run();
        }
    }

    /** Which recipe a thing is made with, and which of several things is taken. */
    private final class Choose extends Popup {
        private static final int LINE = 22, INS = 4;
        private final Thing thing;
        private final Trees.@Nullable Tree tree;
        private final List<Thing> any;
        private final List<Way> ways;
        private final boolean top;
        private final Component name;
        private boolean all;
        private int first, firstAny, lines;
        private final int textAt;

        Choose(Thing thing, Plan.@Nullable Node node, Trees.@Nullable Tree tree) {
            this.thing = thing;
            this.tree = tree;
            any = node == null || node.part == null || node.part.any().size() < 2 ? List.of() : node.part.any();
            ways = MyTrees.ways().of(thing);
            top = node != null && node.up == null || factory != null && counted.stream().anyMatch(t -> t.thing.equals(thing));   // what it is all for must be made
            all = tree == null || !tree.ways.containsKey(thing);
            name = thing.name();
            int ins = 1, text = Math.max(font.width(Component.translatable("vexi.tree.gather")) - 60, 60);
            for (Way way : ways) {
                ins = Math.max(ins, Math.min(INS, way.in().size()));
                text = Math.max(text, font.width(machine(way)));
            }
            textAt = 32 + ins * 18 + 44;
            w = Math.min(width - 8, Math.max(textAt + text + 12, 40 + font.width(name)));
            lines = Math.clamp((height - 8 - fixed()) / LINE, 1, Math.max(1, Math.min(8, ways.size())));
            h = fixed() + lines * LINE;
            Way now = current();
            first = now == null ? 0 : Math.clamp(ways.indexOf(now) - lines / 2, 0, Math.max(0, ways.size() - lines));
        }

        private int fixed() {
            return 29 + (any.isEmpty() ? 0 : 20) + (top ? 0 : 20) + (tree == null ? 5 : 20);
        }

        private @Nullable Way current() {
            return factory != null ? MyTrees.trees.factory(counted, MyTrees.ways()).way(thing) : MyTrees.trees.way(tree, thing, MyTrees.ways());
        }

        private int waysAt() {
            return y + 28 + (any.isEmpty() ? 0 : 20);
        }

        private int noneAt() {
            return waysAt() + lines * LINE;
        }

        private int perRow() {
            return (w - 16) / 18;
        }

        private void row(GuiGraphicsExtractor g, int at, int high, boolean chosen, boolean hot) {
            if (chosen || hot) g.fill(x + 7, at, x + w - 7, at + high, chosen ? CHOSEN : 0x40FFFFFF);
            if (chosen) g.outline(x + 7, at, w - 14, high, Draw.MID);
        }

        @Override
        void draw(GuiGraphicsExtractor g, int mx, int my, long now) {
            Draw.panel(g, x, y, w, h);
            icon(thing, g, x + 8, y + 7, now);
            g.text(font, name, x + 28, y + 11, Draw.TEXT, false);
            RowTip.Rows tip = new RowTip.Rows();
            Thing tipped = null;
            for (int i = 0; i < Math.min(perRow(), any.size() - firstAny); i++) {
                Thing t = any.get(firstAny + i);
                int ax = x + 8 + i * 18, ay = y + 27;
                if (t.equals(thing)) {
                    g.fill(ax, ay, ax + 18, ay + 18, CHOSEN);
                    g.outline(ax, ay, 18, 18, Draw.MID);
                }
                icon(t, g, ax + 1, ay + 1, now);
                if (over(mx, my, ax, ay, 18, 18)) {
                    tipped = t;
                    tip = new RowTip.Rows().note(Component.translatable("vexi.tree.take"));
                }
            }
            Way chosen = current();
            boolean none = chosen == null;
            if (ways.isEmpty()) g.text(font, Component.translatable("vexi.no_recipes"), x + 12, waysAt() + 7, GREY_TEXT, false);
            for (int i = 0; i < Math.min(lines, ways.size()); i++) {
                Way way = ways.get(first + i);
                int at = waysAt() + i * LINE;
                row(g, at, LINE - 1, way == chosen, over(mx, my, x + 7, at, w - 14, LINE - 1));
                if (!way.station().isEmpty()) station(way).draw(g, x + 11, at + 2, now);
                int n = Math.min(INS, way.in().size()), ix = x + 32;
                boolean more = way.in().size() > INS;
                for (int k = 0; k < n; k++, ix += 18) {
                    if (more && k == n - 1) {
                        g.text(font, "+" + (way.in().size() - n + 1), ix + 2, at + 7, Draw.SOFT, false);
                        break;
                    }
                    Way.Part p = way.in().get(k);
                    icon(MyTrees.trees.pick(p, thing), g, ix, at + 2, now);
                }
                int ax = x + textAt - 40;
                g.fill(ax, at + 9, ax + 8, at + 12, Draw.MID);
                for (int k = 0; k < 6; k++) g.fill(ax + 8 + k, at + 5 + k, ax + 9 + k, at + 16 - k, Draw.MID);
                icon(thing, g, ax + 17, at + 2, now);
                g.text(font, machine(way), x + textAt, at + 7, Draw.TEXT, false);
                if (tipped == null && over(mx, my, x + 7, at, w - 14, LINE - 1)) {
                    tipped = thing;
                    tip = needs(way);
                }
            }
            if (ways.size() > lines) {
                int track = lines * LINE - 2, bar = Math.max(6, track * lines / ways.size()), from = waysAt() + (track - bar) * first / (ways.size() - lines);
                g.fill(x + w - 6, from, x + w - 5, from + bar, Draw.MID);
            }
            if (!top) {
                row(g, noneAt(), 18, none, over(mx, my, x + 7, noneAt(), w - 14, 18));
                g.text(font, Component.translatable("vexi.tree.gather"), x + 12, noneAt() + 5, Draw.TEXT, false);
            }
            if (tree != null) {
                int ty = y + h - 18;
                g.fill(x + 7, ty - 2, x + w - 7, ty - 1, Draw.LINE);
                g.fill(x + 10, ty + 2, x + 20, ty + 12, Draw.SLOT_DARK);
                g.fill(x + 11, ty + 3, x + 19, ty + 11, Draw.LIGHT);
                if (all) for (int i = 0; i < 6; i++) g.fill(x + 12 + i, ty + (i < 2 ? 6 + i : 9 - i), x + 13 + i, ty + (i < 2 ? 8 + i : 11 - i), GREEN);
                g.text(font, Component.translatable("vexi.tree.in_all"), x + 25, ty + 3, Draw.TEXT, false);
            }
            if (tipped != null) TreeScreen.this.tip(g, tipped, tip, mx, my);
        }

        /** "8 Oak Planks", for one time. */
        private RowTip.Rows needs(Way way) {
            RowTip.Rows rows = new RowTip.Rows();
            if (!way.title().getString().equals(machine(way).getString())) rows.note(way.title());
            for (Way.Part p : way.in()) {
                Thing part = MyTrees.trees.pick(p, thing);
                rows.fact(picture(part), part.name(), count(part, p.count(), false));
            }
            double makes = way.makes(thing);
            rows.note(Component.translatable("vexi.tree.gives", thing.isFluid() ? count(thing, (long) makes, false) : Component.literal(makes == Math.rint(makes) ? number(makes) : String.format(Locale.ROOT, "%.2f", makes))));
            return rows;
        }

        private void take(String id) {
            MyTrees.trees.choose(all ? null : tree, thing, id);
            popup = null;
            sound();
            changed(all ? null : tree);
        }

        @Override
        void click(double mx, double my) {
            int i = Math.floorDiv((int) my - waysAt(), LINE);
            if (!any.isEmpty() && over(mx, my, x + 8, y + 27, w - 16, 18)) {
                int a = firstAny + ((int) mx - x - 8) / 18;
                if (a >= any.size()) return;
                MyTrees.trees.pick(any.get(a));
                popup = null;
                sound();
                changed(null);
            } else if (i >= 0 && i < Math.min(lines, ways.size())) take(ways.get(first + i).id());
            else if (!top && over(mx, my, x + 7, noneAt(), w - 14, 18)) take(Trees.NONE);
            else if (tree != null && my >= y + h - 20) {   // the recipe stays, only for whom changes
                Way now = current();
                all = !all;
                sound();
                MyTrees.trees.choose(all ? null : tree, thing, now == null ? Trees.NONE : now.id());
                changed(null);
            }
        }

        @Override
        void wheel(double mx, double my, int way) {
            if (!any.isEmpty() && my < waysAt()) firstAny = Math.clamp(firstAny + way, 0, Math.max(0, any.size() - perRow()));
            else first = Math.clamp(first + way, 0, Math.max(0, ways.size() - lines));
        }
    }

    // ---- changing the list ----

    private void sound() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    /** A text field over a place. */
    void edit(int x, int y, int w, String text, Consumer<String> done) {
        finish(true);
        edit = new EditBox(font, x, y, w, 16, Component.empty());
        edit.setMaxLength(64);
        edit.setValue(text);
        edit.moveCursorToEnd(false);
        edit.setHighlightPos(0);
        edited = done;
        addWidget(edit);
        setFocused(edit);
    }

    private void finish(boolean keep) {
        EditBox old = edit;
        if (old == null) return;
        edit = null;
        picked = null;
        removeWidget(old);
        setFocused(null);
        if (keep) edited.accept(old.getValue().strip());
    }

    private @Nullable Row rowOf(Object of) {
        for (Row r : rows) if (r.tree == of || r.tree == null && r.group == of) return r;
        return null;
    }

    private void rename(Trees.Tree tree) {
        Row r = rowOf(tree);
        if (r != null) edit(33, r.y - scrolled + 1, listWidth() - 36, tree.title(), name -> {
            tree.name = name.equals(tree.thing.name().getString()) ? "" : name;
            changed(tree);
        });
    }

    private void rename(Trees.Group group) {
        Row r = rowOf(group);
        if (r == null) return;
        if (r.y - scrolled + 16 > listBottom()) scroll(listed);
        edit(20, r.y - scrolled - 4, listWidth() - 22, group.name, name -> {
            if (!name.isEmpty()) group.name = name;
            changed(null);
        });
    }

    private Trees.Group newGroup() {
        Trees.Group g = new Trees.Group(Component.translatable("vexi.tree.group").getString());
        MyTrees.trees.groups.add(g);
        return g;
    }

    private void copy(Trees.Tree tree) {
        MyTrees.shown = tree;
        show(added(tree.copy()));
    }

    private void notice(String text) {
        notice = Component.translatable("vexi.share." + text);
        noticed = Util.getMillis();
    }

    private void share(List<Trees.Tree> which) {
        try {
            minecraft.keyboardHandler.setClipboard(MyTrees.share(which));
            notice("copied");
        } catch (RuntimeException | LinkageError e) {   // another mod's recipe
            Viewer.LOG.error("The recipe tree could not be shared", e);
        }
    }

    private void paste() {
        Share.Sent sent = MyTrees.shared(minecraft.keyboardHandler.getClipboard());
        if (sent == null) {
            notice("none");
            return;
        }
        boolean less = sent.less();
        try {
            less = Share.isLess(sent, MyTrees.ways());
            Share.settle(sent.trees(), MyTrees.trees, MyTrees.ways());
        } catch (RuntimeException | LinkageError e) {   // another mod's recipe
            Viewer.LOG.error("The recipe tree that was sent could not be looked through", e);
        }
        List<Trees.Tree> all = sent.trees().all();
        if (all.size() == 1) show(added(all.getFirst()));
        else if (!all.isEmpty()) {
            for (Trees.Group g : sent.trees().groups) {
                if (g.name.isEmpty()) g.name = Component.translatable("vexi.share.group").getString();
                MyTrees.trees.groups.add(g);
            }
            changed(null);
            show(all.getFirst());
        }
        notice(less ? "less" : "pasted");
    }

    /** With the blocks of its multiblock, or the controller alone. */
    private void alone(Trees.Tree tree) {
        tree.alone = !tree.alone;
        changed(tree);
        home();
    }

    private void delete(Trees.Tree tree) {
        Trees.Group group = MyTrees.trees.groupOf(tree);
        if (group == null) return;
        gone = new Tree(tree, group);
        if (MyTrees.trees.isPinned(tree)) MyTrees.trees.pin(null, false);
        int at = MyTrees.trees.all().indexOf(tree);
        group.trees.remove(tree);
        MyTrees.save();
        List<Trees.Tree> rest = MyTrees.trees.all();
        show(MyTrees.shown != tree ? MyTrees.shown : rest.isEmpty() ? null : rest.get(Math.min(at, rest.size() - 1)));
    }

    private void bringBack() {
        if (gone == null) return;
        Trees.Group group = MyTrees.trees.groups.contains(gone.group) ? gone.group : MyTrees.trees.groups.getFirst();
        group.trees.add(gone.tree);
        MyTrees.save();
        show(gone.tree);
        gone = null;
    }

    private void menu(Row r, double mx, double my) {
        Menu m = new Menu();
        Trees.Tree t = r.tree;
        if (t != null) {
            m.add("rename", () -> rename(t)).add("copy", () -> copy(t)).add("new_group", () -> {
                Trees.Group g = newGroup();
                MyTrees.trees.move(t, g, null);
                changed(null);
                rename(g);
            }).add(t.aside ? "take_up" : "set_aside", () -> {
                t.aside = !t.aside;
                changed(t);
            });
            if (!MyTrees.ways().build(t.thing).isEmpty()) m.add(t.alone ? "with_build" : "without_build", () -> alone(t));
            m.add("delete", () -> delete(t));
        } else {
            Trees.Group g = r.group;
            m.add("rename", () -> rename(g)).add(g.aside ? "take_up" : "set_aside", () -> {
                g.aside = !g.aside;
                changed(null);
            }).add("ungroup", () -> {
                MyTrees.trees.ungroup(g);
                changed(null);
            });
        }
        m.at(mx, my);
        popup = m;
    }

    private void amount(long count) {
        if (MyTrees.shown == null || count < 1) return;
        MyTrees.shown.count = Math.min(Sum.MOST, count);
        changed(MyTrees.shown);
    }

    /** start: what the number is of; null for how many come out. */
    private void rate(Factory.@Nullable Start start, double n) {
        if (MyTrees.shown == null || !(n > 0)) return;
        n = Math.clamp(n, 0.0001, Sum.MOST);
        if (start == null) {
            MyTrees.shown.start = null;
            MyTrees.shown.rate = n;
        } else MyTrees.shown.start = start.with(n);
        changed(MyTrees.shown);
    }

    private static String buildName() {
        return Component.translatable("vexi.factory.of", MyTrees.shown == null ? Component.translatable("vexi.tree.all") : Component.literal(MyTrees.shown.title())).getString();
    }

    /** The factory's machines in a group of their own, so that Materials tells what they cost. Those of one tree are ticked off from then on. */
    private void build() {
        Trees.Tree tree = MyTrees.shown;
        boolean whole = boardBottom() * scale() <= openBottom() - openTop() && (boardRight() - boardLeft()) * scale() <= openWidth();
        if (tree != null) tree.building = !tree.building;
        if (tree == null || tree.building) MyTrees.trees.build(factory.factory, buildName(), tree == null ? Map.of() : tree.built);
        changed(null);
        if (tree == null) scroll(listed);
        else if (whole && factory != null) home();
    }

    /** One or ten more or less of a line's machines stand, or all or none. */
    private void tick(Factory.Line line, boolean more, boolean all, int n) {
        Map<String, Integer> built = MyTrees.shown.built;
        long now = Math.min(line.count(), built.getOrDefault(line.built(), 0)), next = Math.clamp(all ? more ? line.count() : 0 : now + (more ? n : -n), 0, line.count());
        if (next > 0) built.put(line.built(), (int) Math.min(Integer.MAX_VALUE, next));
        else built.remove(line.built());
        sound();
        changed(null);
    }

    // ---- listening ----

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        double mx = e.x(), my = e.y();
        if (edit != null) {
            if (edit.isMouseOver(mx, my)) return super.mouseClicked(e, twice);
            boolean open = popup != null;
            finish(true);
            if (open && popup == null) return true;   // it closed the popup: the click is not for what lies below
        }
        if (popup != null) {
            shift = e.hasShiftDown();
            control = e.hasControlDown();
            if (popup.on(mx, my)) popup.click(mx, my);
            else popup = null;
            return true;
        }
        if (e.button() > InputConstants.MOUSE_BUTTON_RIGHT) return super.mouseClicked(e, twice);
        pressed = e.button();
        pressX = mx;
        pressY = my;
        far = false;
        held = pressed == InputConstants.MOUSE_BUTTON_LEFT ? row(mx, my) : null;
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (edit != null) return super.mouseDragged(e, dx, dy);
        if (pressed < 0) return false;
        if (!far && Math.hypot(e.x() - pressX, e.y() - pressY) > 4) {
            far = true;
            dx = e.x() - pressX;
            dy = e.y() - pressY;
        }
        if (far && held == null && inOpen(pressX, pressY)) {
            offX += dx / scale();
            offY += dy / scale();
            hold();
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (pressed != e.button()) return super.mouseReleased(e);
        int button = pressed;
        Row dropped = held;
        boolean moved = far;
        pressed = -1;
        held = null;
        far = false;
        if (!moved) click(e.x(), e.y(), button, e.hasShiftDown(), e.hasControlDown());
        else if (dropped != null && dropped.tree != null) drop(dropped.tree, e.x(), e.y());
        return true;
    }

    /** Before the tree it is dropped on, first in a group on whose name it is, last of all below. */
    private void drop(Trees.Tree tree, double mx, double my) {
        if (mx >= left() || my < LIST + 1 || my >= listBottom()) return;
        Row at = row(mx, my);
        if (at == null && my < listed - scrolled) return;   // between two
        Trees.Group to = at == null ? MyTrees.trees.groups.getLast() : at.group;
        MyTrees.trees.move(tree, to, at == null ? null : at.tree != null ? at.tree : to.trees.isEmpty() ? null : to.trees.getFirst());
        changed(tree);
    }

    private void click(double mx, double my, int button, boolean shift, boolean control) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT && button != InputConstants.MOUSE_BUTTON_RIGHT) return;
        if (onMaterials(mx, my)) {
            sound();
            show(null);
            return;
        }
        if (onShare(mx, my)) {
            sound();
            popup = new Sharing();
            return;
        }
        if (onNewGroup(mx, my)) {
            sound();
            Trees.Group g = newGroup();
            changed(null);
            scroll(listed);
            rename(g);
            return;
        }
        int tab = left() + 10;
        for (View v : views()) {
            int w = font.width(word(v)) + 14;
            if (over(mx, my, tab, 35, w, 15)) {
                sound();
                view = v;
                work();
                home();
                return;
            }
            tab += w + 3;
        }
        if (onPin(mx, my) || onGuide(mx, my)) {
            Trees trees = MyTrees.trees;
            if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                sound();
                boolean guide = onGuide(mx, my), on = !trees.isPinned(MyTrees.shown) || trees.isGuiding() != guide;
                if (guide) trees.guide(MyTrees.shown, on);
                else trees.pin(MyTrees.shown, on);
                Pinned.show();
                MyTrees.save();
            } else {
                popup = new Menu().add(trees.pinRight ? "pin_left" : "pin_right", () -> {
                    trees.pinRight = !trees.pinRight;
                    MyTrees.save();
                });
                popup.at(mx, my);
            }
            return;
        }
        if (factory != null && factory.onBuild(mx, my)) {
            sound();
            build();
            return;
        }
        if (factory != null && factory.footAt(mx, my) != null) {
            sound();
            popup = new Choose(factory.footAt(mx, my), null, MyTrees.shown);
            popup.at(mx, my);
            return;
        }
        if (onStart(mx, my)) {
            sound();
            popup = factory.new Starts(right() - 10, 32);
            return;
        }
        if (onAmount(mx, my) && factory != null) {
            if (!factory.factory.goals.isEmpty()) editRate();
            return;
        }
        if (onAmount(mx, my)) {
            edit(right() - 10 - Math.max(70, amountWidth()), 13, Math.max(70, amountWidth()), String.valueOf(MyTrees.shown.count), text -> amount(Sum.of(text)));
            return;
        }
        Row r = row(mx, my);
        if (r != null) {
            if (button == InputConstants.MOUSE_BUTTON_RIGHT) menu(r, mx, my);
            else if (r.tree != null) {
                sound();
                show(r.tree);
            } else {
                r.group.folded = !r.group.folded;
                MyTrees.save();
                list();
            }
            return;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && onCraft(mx, my)) {
            craft();
            return;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && onChests(mx, my)) {
            sound();
            MyTrees.trees.chests = !MyTrees.trees.chests;
            owned = MyTrees.owned(parent);
            changed(null);
            return;
        }
        Spot s = spot(mx, my);
        if (s == null || s.box == null && s.cost == null && s.make == null && s.line == null) return;
        if (s.line != null && s.raw < 0 && s.line.work != null && factory.built != null) {
            tick(s.line, button == InputConstants.MOUSE_BUTTON_LEFT, shift, control ? 10 : 1);
            return;
        }
        if (s.line != null && s.raw < 0 && (button == InputConstants.MOUSE_BUTTON_LEFT && s.line.work != null || s.line.thing == null)) {
            sound();
            popup = factory.new Machines(s.line, MyTrees.shown);
            popup.at(mx, my);
            return;
        }
        if (onPlus(s, mx, my)) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT) fill(s.make, shift);
            return;
        }
        Plan.Node n = s.box == null ? null : s.box.of;
        if (button == InputConstants.MOUSE_BUTTON_RIGHT && n != null && n.isBuild) {
            Trees.Tree tree = MyTrees.shown;
            popup = new Menu().add("without_build", () -> alone(tree));
            popup.at(mx, my);
            return;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT && n != null && !kids(n).isEmpty()) {
            sound();
            turn(n);
            return;
        }
        if (n != null && n.isKept()) return;   // a tool is not broken down; its recipe is behind R
        sound();
        popup = new Choose(s.thing, n, MyTrees.shown);
        popup.at(mx, my);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (dy == 0) return false;
        int way = dy > 0 ? -1 : 1;
        if (popup != null) {
            popup.wheel(mx, my, way);
            return true;
        }
        if (onAmount(mx, my)) {
            finish(false);
            long n = MyTrees.shown.count;
            boolean shift = minecraft.hasShiftDown(), control = minecraft.hasControlDown();
            if (factory != null) {
                if (factory.factory.goals.isEmpty()) return true;
                Factory.Start start = factory.start();
                double rate = start == null ? MyTrees.trees.per.of(factory.factory.full.goals.getFirst().rate()) : FactoryView.shown(start), step = shift ? 16 : 1;
                rate(start, minute(start, control ? way < 0 ? rate * 2 : rate / 2 : way < 0 ? rate + step : rate > step ? rate - step : rate));
                return true;
            }
            amount(control ? way < 0 ? n * 2 : Math.max(1, n / 2) : shift ? way < 0 ? n == 1 ? 16 : n + 16 : Math.max(1, n - 16) : Math.max(1, n - way));
            return true;
        }
        if (mx < left()) {
            finish(true);
            scroll(way * 20);
            return true;
        }
        if (!inOpen(mx, my)) return true;
        if (!isBoard()) {
            offY -= way * 2 * ROW;
            hold();
            return true;
        }
        double x = inX(mx), y = inY(my);
        int least = Math.max(1, gui() / 4), next = Math.clamp(zoom - way, least, gui() * 2);
        if (next == zoom) return true;
        zoom = next;
        offX += inX(mx) - x;   // what is under the mouse stays there
        offY += inY(my) - y;
        hold();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (edit != null) {
            if (e.isEscape()) finish(false);
            else if (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER) finish(true);
            else edit.keyPressed(e);
            return true;
        }
        if (popup != null && (e.isEscape() || e.key() == InputConstants.KEY_BACKSPACE)) {
            popup = null;
            return true;
        }
        if (e.key() == InputConstants.KEY_BACKSPACE) {
            if (from != null) minecraft.gui.setScreen(from);
            else onClose();
            return true;
        }
        InputConstants.Key key = InputConstants.getKey(e);
        Trees.Tree tree = MyTrees.shown;
        if (popup == null && e.hasControlDown() && e.key() == InputConstants.KEY_Z) bringBack();
        else if (popup == null && tree != null && e.hasControlDown() && e.key() == InputConstants.KEY_D) copy(tree);
        else if (popup == null && e.hasControlDown() && e.key() == InputConstants.KEY_C) {
            if (!MyTrees.trees.all().isEmpty()) share(tree == null ? MyTrees.trees.all() : List.of(tree));
        } else if (popup == null && e.hasControlDown() && e.key() == InputConstants.KEY_V) paste();
        else if (popup == null && tree != null && e.key() == InputConstants.KEY_F2) rename(tree);
        else if (popup == null && tree != null && e.key() == InputConstants.KEY_DELETE) delete(tree);
        else if (Keys.is(minecraft.options.keyInventory, key)) onClose();
        else {
            boolean recipes = Keys.is(ViewerClient.RECIPES, key), uses = Keys.is(ViewerClient.USES, key), own = Keys.is(ViewerClient.TREE, key);
            Thing thing = recipes || uses || own ? under() : null;
            if (thing == null) return super.keyPressed(e);
            if (own) open(thing);
            else RecipeScreen.open(thing.ask(), uses);
        }
        return true;
    }

    /** The thing the mouse is on. */
    private @Nullable Thing under() {
        double mx = minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()), my = minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
        if (popup != null) return popup instanceof Choose c && c.on(mx, my) ? c.thing : null;
        Spot s = spot(mx, my);
        if (s != null) return s.thing;
        if (factory != null && factory.footAt(mx, my) != null) return factory.footAt(mx, my);
        Row r = row(mx, my);
        return r != null && r.tree != null ? r.tree.thing : null;
    }

    @Override
    public void tick() {
        var player = minecraft.player;
        if (player == null || !player.isAlive()) minecraft.gui.setScreen(null);
        else if (parent instanceof AbstractContainerScreen<?> c && c.getMenu() != player.containerMenu) minecraft.gui.setScreen(null);   // the server closed the chest
        else if (++ticks % 10 == 0 && popup == null && pressed < 0) {
            if (ticks % 20 == 0) offers.clear();   // a mod's + may know of more than the player carries
            Pool now = MyTrees.owned(parent);
            if (now.equals(owned) && MyTrees.stored() == stored) return;
            owned = now;
            ready.clear();
            work();
        }
    }

    @Override
    public void removed() {
        finish(true);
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
        return CommonComponents.joinForNarration(getTitle(), MyTrees.shown == null ? Component.translatable("vexi.tree.materials") : Component.literal(MyTrees.shown.title()));
    }
}
