package com.ak.vexi.tree;

import com.ak.vexi.Nums;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Trees worked out, twice: from nothing, which is what they cost and every step there is, and with what the player has, which is what is still
 * missing. All trees are walked one after another with one pool, so nothing is counted twice and what one recipe makes too much of goes into the next.
 */
public final class Plan {
    /** What a tree is for. */
    public record Goal(Thing thing, long count) {}

    public interface Choices {
        /** null: not broken down. */
        @Nullable Way way(int goal, Thing thing);

        Thing pick(Way.Part part, Thing made);

        /** What else each one of a goal takes: the blocks of a multiblock besides its controller. */
        default List<Goal> build(int goal, Thing thing) {
            return List.of();
        }

        /** Whether a goal is needed before the others, so nothing they leave over counts for it. */
        default boolean isBefore(int goal) {
            return false;
        }
    }

    /** One place in a tree. */
    public static final class Node {
        public final Thing thing;
        public final @Nullable Node up;
        /** What of its parent's recipe it is; null at the top. */
        public final Way.@Nullable Part part;
        /** What does for it, itself first. */
        private final List<Thing> any;
        /** How it is made, or null if it is gathered. */
        public final @Nullable Way way;
        /** need: how many from nothing. left: how many are still missing. runs, runsLeft: how often its recipe is made. */
        public long need, left, runs, runsLeft;
        /** How many of them are left over from another recipe. */
        public long spare;
        /** How many of them must be fetched from a chest. */
        public long fetched;
        public final List<Node> kids = new ArrayList<>();
        /** Stands for the blocks of the multiblock its parent controls, which are below it. need is 1, left is 0 when all are there. */
        public boolean isBuild;

        private Node(Thing thing, @Nullable Node up, Way.@Nullable Part part, List<Thing> any, @Nullable Way way) {
            this.thing = thing;
            this.up = up;
            this.part = part;
            this.any = any;
            this.way = way;
        }

        public boolean isKept() {
            return part != null && part.kept();
        }

        /** Nobody has to do anything for it, as what it goes into is there. */
        public boolean isCovered() {
            return up != null && up.left == 0 && !isBuild && !up.isBuild;
        }
    }

    /** Something to gather. kept: a tool, not used up. by: how many each goal needs. carried: how many would be missing without the chests. */
    public static final class Cost {
        public final Thing thing;
        public final boolean kept;
        public long need, left, carried;
        /** Not to gather: the tree was too large to go on with it. */
        public boolean isCut;
        public final Map<Integer, Long> by = new LinkedHashMap<>();
        /** How many go into what is made of it, from nothing. */
        public final Map<Thing, Long> into = new LinkedHashMap<>();

        private Cost(Thing thing, boolean kept) {
            this.thing = thing;
            this.kept = kept;
        }

        /** Whether less is missing thanks to the chests. */
        public boolean isFetched() {
            return left < carried;
        }
    }

    /** Something to make. count: how many come out from nothing, which may be more than are needed. left: how many come out of what must still be made. */
    public static final class Make {
        public final Thing thing;
        public final Way way;
        public long count, left, runsLeft;
        /** How many each goal needs. */
        public final Map<Integer, Long> by = new LinkedHashMap<>();

        private Make(Thing thing, Way way) {
            this.thing = thing;
            this.way = way;
        }

        /** What is not carried even to make it once, and how many are missing for all of it. Liquids do not count. */
        public Map<Way.Part, Long> missing(Pool carried) {
            Pool once = new Pool(carried), whole = new Pool(carried);
            Map<Way.Part, Long> all = new LinkedHashMap<>();
            for (Way.Part p : way.in()) {
                if (p.any().get(0).isFluid()) continue;
                long need = p.kept() ? p.count() : p.times(runsLeft), lack = need - whole.take(p.any(), need);
                if (once.take(p.any(), p.count()) < p.count()) all.put(p, lack);
            }
            return all;
        }
    }

    private record Key(Thing thing, Object what) {}

    /** A tree with more places than this ends early: what is left is gathered. */
    static final int MOST = 4000;
    private static final int DEEPEST = 60;
    private static final long LIMIT = 1_000_000_000_000_000L;

    public final List<Node> roots = new ArrayList<>();
    /** What is missing first, the most of it first; then what lies in chests. */
    public final List<Cost> costs;
    /** In an order in which it can be made. */
    public final List<Make> makes;
    /** What the recipes make too much of, from nothing. */
    public final Map<Thing, Long> over;
    /** What to take out of the chests, of all that lies there: to gather or made already. */
    public final Map<Thing, Long> fetch = new LinkedHashMap<>();

    private final Choices choices;
    private Pool owned, stored = new Pool();
    private Pool spare = new Pool();
    private final Map<Key, Cost> cost = new LinkedHashMap<>();
    private final Map<Key, Make> make = new LinkedHashMap<>();
    private final Set<Thing> path = new HashSet<>();
    private int goal, places;

    public Plan(List<Goal> goals, Choices choices, Pool owned) {
        this(goals, choices, owned, new Pool());
    }

    /** stored: what lies in chests. What is carried is taken first. */
    public Plan(List<Goal> goals, Choices choices, Pool owned, Pool stored) {
        this.choices = choices;
        this.owned = new Pool(owned);
        for (Goal g : goals) {
            places = 0;
            if (choices.isBefore(goal)) spare = new Pool();
            Node root = node(g.thing, null, null, List.of(g.thing));
            roots.add(root);
            build(root, g.count);
            blocks(root, g.count);
            goal++;
        }
        over = spare.rest();
        settle(goals);
        for (Cost c : cost.values()) c.carried = c.left;
        if (!stored.isEmpty()) {   // once more with the chests
            for (Cost c : cost.values()) c.left = 0;
            for (Make m : make.values()) m.left = m.runsLeft = 0;
            this.owned = new Pool(owned);
            this.stored = new Pool(stored);
            settle(goals);
        }
        costs = new ArrayList<>(cost.values());
        for (Cost c : costs) c.need = Math.max(c.need, c.left);   // what one recipe leaves over for another is not there if the first need not be made
        costs.removeIf(c -> c.need == 0);
        costs.sort(Comparator.comparing((Cost c) -> c.left == 0).thenComparing(c -> !c.isFetched() && c.left == 0).thenComparing(c -> -c.left).thenComparing(c -> -c.need));
        makes = order();
    }

    static long plus(long a, long b) {
        return Math.min(LIMIT, a + b);   // both are far below what a long holds
    }

    static long times(long a, long b) {
        return a != 0 && b > LIMIT / a ? LIMIT : a * b;
    }

    private Node node(Thing thing, @Nullable Node up, Way.@Nullable Part part, List<Thing> any) {
        boolean ends = part != null && part.kept() || path.contains(thing), cut = !ends && (path.size() >= DEEPEST || places++ >= MOST);
        Way way = ends ? null : choices.way(goal, thing);
        if (cut && way != null) {
            cut(thing).isCut = true;
            way = null;
        }
        return new Node(thing, up, part, any, way != null && way.makes(thing) > 0 ? way : null);
    }

    /** They are needed whether the controller is there or not. */
    private void blocks(Node root, long count) {
        List<Goal> all = choices.build(goal, root.thing);
        if (all.isEmpty()) return;
        Node group = new Node(root.thing, root, null, List.of(root.thing), null);
        group.isBuild = true;
        group.need = 1;
        for (Goal g : all) {
            Node kid = node(g.thing, group, null, List.of(g.thing));
            group.kids.add(kid);
            build(kid, times(count, g.count));
        }
        root.kids.add(group);
    }

    private static long runs(Node n, long count) {
        double makes = n.way.makes(n.thing);
        return makes == Math.rint(makes) ? Nums.ceilDiv(count, (long) makes) : Math.min(LIMIT, (long) Math.ceil(count / makes - 1e-9));
    }

    private static long made(Node n, long runs) {
        return Math.min(LIMIT, (long) (runs * n.way.makes(n.thing) + 1e-6));
    }

    /** From nothing. A thing that is left over from another recipe has its branch too, with nothing to do in it. */
    private void build(Node n, long need) {
        n.need = need;
        long rest = need - spare.take(n.any, need);
        if (n.way == null) {
            Cost c = cost(n);
            c.need = plus(c.need, rest);
            if (rest > 0) {
                c.by.merge(goal, rest, Plan::plus);
                if (n.up != null) c.into.merge(n.up.thing, rest, Plan::plus);
            }
            return;
        }
        n.runs = runs(n, rest);
        path.add(n.thing);
        for (Way.Part p : n.way.in()) {
            Thing pick = choices.pick(p, n.thing);
            Node kid = node(pick, n, p, first(pick, p.any()));
            n.kids.add(kid);
            if (p.kept()) {   // needed once, for all trees together
                kid.need = p.count();
                Cost c = cost(kid);
                c.need = Math.max(c.need, p.count());
                c.by.merge(goal, p.count(), Math::max);
                c.into.merge(n.thing, p.count(), Math::max);
            } else build(kid, p.times(n.runs));
        }
        path.remove(n.thing);
        Make m = make(n);
        m.count = plus(m.count, made(n, n.runs));
        if (need > 0) m.by.merge(goal, need, Plan::plus);
        over(n, n.runs, rest);
    }

    /** The same again with what the player has. */
    private void settle(List<Goal> goals) {
        spare = new Pool();
        for (int i = 0; i < goals.size(); i++) {
            if (choices.isBefore(i)) spare = new Pool();
            settle(roots.get(i), goals.get(i).count);
            for (Node group : roots.get(i).kids) if (group.isBuild) {
                group.left = 0;
                for (Node kid : group.kids) {
                    settle(kid, kid.need);
                    if (kid.left > 0) group.left = 1;
                }
            }
        }
    }

    private void settle(Node n, long need) {
        n.spare = spare.take(n.any, need);
        long rest = need - n.spare;
        rest -= owned.take(n.any, rest);
        n.fetched = stored.take(n.any, rest, (t, c) -> fetch.merge(t, c, Plan::plus));
        n.left = rest -= n.fetched;
        if (n.way == null) {
            Cost c = cost(n);
            c.left = plus(c.left, rest);
            return;
        }
        n.runsLeft = runs(n, rest);
        for (Node kid : n.kids) {
            if (kid.isBuild) continue;
            if (kid.isKept()) {
                kid.left = n.runsLeft == 0 ? 0 : kid.need - Math.min(kid.need, owned.count(kid.any));
                kid.fetched = stored.find(kid.any, kid.left, (t, c) -> fetch.merge(t, c, Math::max));   // once for all
                kid.left -= kid.fetched;
                Cost c = cost(kid);
                c.left = Math.max(c.left, kid.left);
            } else settle(kid, kid.part.times(n.runsLeft));
        }
        Make m = make(n);
        m.left = plus(m.left, made(n, n.runsLeft));
        m.runsLeft = plus(m.runsLeft, n.runsLeft);
        over(n, n.runsLeft, rest);
    }

    private Cost cost(Node n) {
        return cost.computeIfAbsent(new Key(n.thing, n.isKept()), k -> new Cost(n.thing, n.isKept()));
    }

    private Cost cut(Thing thing) {
        return cost.computeIfAbsent(new Key(thing, false), k -> new Cost(thing, false));
    }

    private Make make(Node n) {
        return make.computeIfAbsent(new Key(n.thing, n.way.id()), k -> new Make(n.thing, n.way));
    }

    /** What so many runs make too much of. What only comes sometimes is not counted on. */
    private void over(Node n, long runs, long needed) {
        long made = 0;
        for (Way.Gives g : n.way.out()) {
            if (g.chance() < 1) continue;
            if (n.thing.madeAs(g.thing())) made = plus(made, times(runs, g.count()));
            else spare.add(g.thing(), times(runs, g.count()));
        }
        spare.add(n.thing, made - needed);
    }

    static List<Thing> first(Thing first, List<Thing> any) {
        if (any.get(0).equals(first)) return any;
        List<Thing> all = new ArrayList<>(any);
        all.remove(first);
        all.add(0, first);
        return all;
    }

    /** What goes into another is made before it. */
    private List<Make> order() {
        List<Make> all = new ArrayList<>();
        Set<Make> seen = new HashSet<>();
        Map<Object, List<Make>> of = new HashMap<>();
        for (Make m : make.values()) of.computeIfAbsent(m.thing.base(), b -> new ArrayList<>()).add(m);
        for (Make m : make.values()) order(m, of, seen, all);
        return all;
    }

    private static void order(Make m, Map<Object, List<Make>> of, Set<Make> seen, List<Make> to) {
        if (!seen.add(m)) return;
        for (Way.Part p : m.way.in())
            for (Thing t : p.any()) for (Make before : of.getOrDefault(t.base(), List.of())) if (t.takes(before.thing)) order(before, of, seen, to);
        to.add(m);
    }

    /** How much of what must be gathered is there, from 0 to 1. At 1 it may still have to be made. */
    public float ready() {
        double sum = 0;
        for (Cost c : costs) sum += 1 - c.left / (double) c.need;
        return costs.isEmpty() || costs.get(0).left == 0 ? 1 : (float) Math.min(0.99, sum / costs.size());
    }

    /** Whether the player carries all the trees are for. */
    public boolean isDone() {
        return fetch.isEmpty() && roots.stream().allMatch(r -> r.left == 0 && r.kids.stream().noneMatch(k -> k.isBuild && k.left > 0));
    }
}
