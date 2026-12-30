package com.ak.vexi.tree;

import com.ak.vexi.Nums;
import com.ak.vexi.api.Upgrade;
import com.ak.vexi.api.Work;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A factory that makes so many of some things each minute: which machines, how many of each, what goes between them, what goes in and what is left over,
 * and what makes the power they run on. Every number is for one minute and an average: it runs without a pause, everything warmed up.
 */
public final class Factory {
    /** Ticks in a minute. */
    public static final double MINUTE = 1200;
    private static final double LITTLE = 1e-7;

    /** What the numbers a player sees and types are for. Here inside everything is for a minute. */
    public enum Per {
        SECOND(1 / 60.0), MINUTE(1), HOUR(60);

        private final double minutes;

        Per(double minutes) {
            this.minutes = minutes;
        }

        /** So many of what is each minute. */
        public double of(double minute) {
            return minute * minutes;
        }

        public double minute(double shown) {
            return shown / minutes;
        }
    }

    /** rate: each minute. */
    public record Goal(Thing thing, double rate) {}

    public interface Choices {
        /** null: it comes from outside. */
        @Nullable Way way(Thing thing);

        Thing pick(Way.Part part, Thing made);

        /** The machine chosen for this ({@link Work#id()}), or null. */
        @Nullable String machine(Way way);

        /** What the same machine makes it of as well, if there is some left over: another fuel. */
        List<Way> beside(Way way, Thing thing);

        /** What is in a machine that does this. */
        default Map<Upgrade, Integer> upgrades(Way way, Work work) {
            return Map.of();
        }

        /** What makes energy of this unit, or null. */
        @Nullable Way power(String unit);
    }

    /** One way a line works. */
    private static final class Run {
        final Way way;
        final @Nullable Work work;
        /** What goes in and comes out of one time, by thing, or by unit for energy; from: the thing a slot of it stands for. */
        final Map<Object, Double> in = new LinkedHashMap<>(), out = new LinkedHashMap<>();
        /** What of it the machine runs on. */
        final Set<Object> fuel = new HashSet<>();
        /** What goes in that must come from outside, as it is made of this itself. */
        final Map<Thing, Double> cut = new LinkedHashMap<>();
        /** How often each minute. */
        double times;

        Run(Way way, @Nullable Work work) {
            this.way = way;
            this.work = work;
        }
    }

    /** All machines that make one thing. */
    public static final class Line {
        public final Way way;
        /** What it is there for; null for energy. */
        public final @Nullable Thing thing;
        /** The energy it is there for. */
        public final @Nullable String unit;
        /** What is in each machine. */
        public final Map<Upgrade, Integer> upgrades;
        /** The machine with its upgrades, or null if nobody knows how long it takes: by hand. */
        public final @Nullable Work work;
        /** Only there because machines run on what it makes. */
        public final boolean support;
        /** How many come out each minute of what it is there for. */
        public double made;
        /** How many work while all the others run at once, of what makes their power and the like; else as {@link #machines()}. */
        private double most;
        private final List<Run> runs = new ArrayList<>();
        /** What it must make enough of. */
        private final Set<Object> mains = Collections.newSetFromMap(new LinkedHashMap<>());

        private Line(Way way, Object main, @Nullable Work work, Map<Upgrade, Integer> upgrades, boolean support) {
            this.way = way;
            this.work = work == null ? null : Machines.with(work, upgrades);
            this.upgrades = upgrades;
            this.support = support;
            thing = main instanceof Thing t ? t : null;
            unit = main instanceof String u ? u : null;
            mains.add(main);
        }

        /** How many machines work without a pause, 2.5; 0 if nobody knows. */
        public double machines() {
            double n = 0;
            for (Run r : runs) if (r.work != null) n += r.times * r.work.ticks() / MINUTE;
            return n;
        }

        /** Whole machines. What makes power is enough for all to run at once. */
        public long count() {
            return work == null ? 0 : whole(most);
        }

        /** How much of the time they work, up to 1. */
        public double load() {
            return work == null ? 0 : Math.min(1, machines() / count());
        }

        /** How many it would take of another machine. */
        public long count(Work other) {
            return Math.max(1, (long) Math.ceil(most * other.ticks() / work.ticks() - 1e-6));
        }

        /** What it gives each tick of the energy it is there for while all run at once. */
        public double gives() {
            return work == null ? 0 : -work.energy() * most / work.ticks();
        }

        /** How often each minute, all ways. */
        public double times() {
            return runs.stream().mapToDouble(r -> r.times).sum();
        }

        /** Whether this comes out of it, also beside what it is there for. */
        public boolean makes(Thing t) {
            return runs.stream().anyMatch(r -> r.times >= LITTLE && r.out.containsKey(t));
        }

        /** Tells it from the others of a factory, also after the game starts again. */
        public String key() {
            return way.kind() + ">" + (thing == null ? unit : thing);
        }

        /** Its machines as they are kept once built: another machine in their place is not built yet. */
        public String built() {
            return key() + "|" + (work == null ? "" : work.id());
        }
    }

    /** What the player knows and the rate comes from: so many machines of a line ({@link Line#key()}), so much energy a tick while all run at once, or so many of a thing each minute. One of the three is there. */
    public record Start(@Nullable String line, @Nullable String unit, @Nullable Thing thing, double n) {
        public Start with(double n) {
            return new Start(line, unit, thing, n);
        }

        public boolean isLike(@Nullable Start o) {
            return o != null && Objects.equals(line, o.line) && Objects.equals(unit, o.unit) && Objects.equals(thing, o.thing);
        }
    }

    /** What the machines take of a unit each tick, on average and while all run at once. */
    public record Power(double average, double most) {}

    /** How far it is built. rate: how much of the factory works with what stands, up to 1. next: what holds it back the most, and so many more of it until something else does; then: how much works after that. */
    public record Built(long built, long all, double rate, @Nullable Line next, long more, double then) {}

    /** So much goes from one line to another each minute. from: null if it comes from outside; to: null for what the factory is for. fuel: the machine runs on it. what: a Thing, or a unit of energy. */
    public record Link(@Nullable Line from, @Nullable Line to, Object what, double rate, boolean fuel) {}

    public final List<Goal> goals;
    /** What a thing is made in stands before the thing's maker. */
    public final List<Line> lines = new ArrayList<>();
    public final List<Link> links = new ArrayList<>();
    /** What comes from outside, and what is left over, the most first. */
    public final Map<Thing, Double> in, over;
    /** Energy that nothing here makes, by unit, each minute. */
    public final Map<String, Double> wanted = new LinkedHashMap<>();
    /** What there are too few machines of, if that holds it back. */
    public @Nullable Line held;
    /** The rate if nothing held it back, and how many machines it would take then. */
    public Factory full = this;

    private final Choices choices;
    private final Map<Object, Line> makers = new HashMap<>();
    private record Cut(Object made, Thing part) {}

    private final Set<Cut> cuts = new HashSet<>();
    private final int tier;

    public Factory(List<Goal> goals, Choices choices) {
        this(goals, choices, true);
    }

    /** power: whether what the machines run on is made here. */
    private Factory(List<Goal> goals, Choices choices, boolean power) {
        this.goals = List.copyOf(goals);
        this.choices = choices;
        List<Need> found = new ArrayList<>();
        for (Goal g : goals) find(g.thing, found);
        tier = found.stream().filter(n -> !n.way.works().isEmpty()).mapToInt(n -> n.way.works().get(0).tier()).max().orElse(0);
        place(found, false);
        if (power) for (int i = 0; i < lines.size(); i++) for (Run r : lines.get(i).runs) for (Object f : r.fuel) {   // more come behind while it looks
            if (makers.containsKey(f)) continue;
            List<Need> more = new ArrayList<>();
            if (f instanceof Thing t) find(t, more);
            else {
                Way w = choices.power((String) f);
                if (w == null) continue;
                more.add(new Need(f, w));
                for (Way.Part p : w.in()) if (!p.kept()) find(choices.pick(p, Thing.of(w.station())), more);
            }
            place(more, true);
        }
        Map<Thing, Double> ins = new HashMap<>(), overs = new HashMap<>();
        if (!solve()) {
            if (power) {   // making the power takes more power than it makes
                Factory without = new Factory(goals, choices, false);
                lines.clear();
                lines.addAll(without.lines);
                links.addAll(without.links);
                makers.clear();
                makers.putAll(without.makers);
                wanted.putAll(without.wanted);
                in = without.in;
                over = without.over;
                return;
            }
            lines.clear();
        }
        lines.removeIf(l -> l.times() < LITTLE);
        link(ins, overs);
        in = sorted(ins);
        over = sorted(overs);
        Map<Line, Double> most = most(1);
        for (Line l : lines) l.most = most.get(l);
    }

    /** One machine of the last step, kept busy; if nobody knows how long it takes, ten, or a bucket. */
    public static double usual(Thing thing, Choices choices) {
        Factory one = new Factory(List.of(new Goal(thing, 1)), choices, false);
        for (Line l : one.lines) if (l.mains.contains(thing) && l.work != null) {
            double rate = 1 / l.machines(), step = Math.pow(10, Math.floor(Math.log10(rate)) - 2);
            return Math.max(LITTLE, Math.min(Sum.MOST, Math.floor(rate / step + 1e-6) * step));   // three digits, and never more than it can
        }
        return thing.isFluid() ? 1000 : 10;
    }

    /** With no more than so many machines of some lines. */
    public Factory with(Map<String, Integer> have) {
        double part = 1;
        Line least = null;
        for (Line l : lines) {
            Integer n = have.get(l.key());
            if (n == null || l.work == null || n >= l.machines() * part - 1e-6) continue;
            part = n / l.machines();
            least = l;
        }
        if (least == null) return this;
        double p = part;
        Factory f = new Factory(goals.stream().map(g -> new Goal(g.thing, g.rate * p)).toList(), choices);
        f.full = this;
        String key = least.key();
        f.held = f.lines.stream().filter(l -> l.key().equals(key)).findFirst().orElse(null);
        return f;
    }

    private static long whole(double machines) {
        return Math.max(1, (long) Math.ceil(machines - 1e-6));
    }

    // ---- all at once ----

    /** How many machines of each line work at once at so many times the rate: all there are, and of what makes their power as many as that takes. */
    private Map<Line, Double> most(double times) {
        Map<Line, Double> all = new IdentityHashMap<>();
        for (Line l : lines) most(l, times, all);
        return all;
    }

    private double most(Line l, double times, Map<Line, Double> all) {
        Double known = all.get(l);
        if (known != null) return known;
        double n = l.machines() * times;
        all.put(l, n);   // what runs on what it makes itself
        if (!l.support || l.work == null) return n;
        Run main = l.runs.get(0);
        for (Object m : l.mains) {
            double each = main.out.getOrDefault(m, 0.0) / l.work.ticks(), want = 0;
            if (each <= 0) continue;
            for (Line c : lines) {
                double steady = 0, most = 0;
                for (Run r : c.runs) {
                    double in = r.in.getOrDefault(m, 0.0);
                    if (c == l || in > 0 && r.work != null && (c.support || r.fuel.contains(m))) most = Math.max(most, in / (r.work == null ? 1 : r.work.ticks()));
                    else steady += in * r.times * times / MINUTE;
                    if (c != l) steady -= r.out.getOrDefault(m, 0.0) * r.times * times / MINUTE;
                }
                want += steady;
                if (most > 0) want += most * (c == l ? n : c.support ? most(c, times, all) : whole(c.machines() * times));
            }
            n = Math.max(n, want / each);
        }
        all.put(l, n);
        return n;
    }

    /** What the machines take, by unit. */
    public Map<String, Power> power() {
        Map<String, Power> all = new LinkedHashMap<>();
        for (Line l : lines) if (l.work != null && l.work.unit() != null && l.work.energy() > 0) {
            double each = l.work.energy() / l.work.ticks();
            all.merge(l.work.unit(), new Power(each * l.machines(), each * (l.support ? l.most : l.count())), (a, b) -> new Power(a.average + b.average, a.most + b.most));
        }
        return all;
    }

    private double power(String unit, double times) {
        Map<Line, Double> most = most(times);
        double n = 0;
        for (Line l : lines) if (l.work != null && unit.equals(l.work.unit()) && l.work.energy() > 0) n += l.work.energy() / l.work.ticks() * (l.support ? most.get(l) : whole(most.get(l)));
        return n;
    }

    // ---- from what the player knows ----

    /** How many times this rate it would be, or 0 if there is no such thing here. */
    public double times(Start start) {
        double n = 0;
        if (start.line != null) {
            for (Line l : lines) if (l.work != null && l.key().equals(start.line)) n = l.machines();
        } else if (start.thing != null) n = in.getOrDefault(start.thing, 0.0);
        else {
            Power all = power().get(start.unit);
            if (all == null || all.average <= 0) return 0;
            double turns = start.n / all.average, one = power(start.unit, 0), most = Math.max(start.n, one);   // with less than for one of each they take turns
            double least = 0, not = most / all.average * (1 + 1e-9);
            for (int i = 0; i < 60; i++) {
                double half = (least + not) / 2;
                if (power(start.unit, half) <= most + 1e-6) least = half;
                else not = half;
            }
            return Math.min(turns, least * (1 - 1e-6));   // not a hair more than the last machine can
        }
        return n <= 0 ? 0 : start.n / n;
    }

    // ---- building it ----

    /** built: how many stand, by {@link Line#built()}. */
    public Built built(Map<String, Integer> built) {
        long stand = 0, all = 0, more;
        double least = 1, second = 1;
        Line next = null;
        for (int i = lines.size() - 1; i >= 0; i--) {   // of two alike the one that others wait for
            Line l = lines.get(i);
            if (l.work == null) continue;
            long n = Math.min(l.count(), built.getOrDefault(l.built(), 0));
            stand += n;
            all += l.count();
            double part = Math.min(1, n / l.machines());
            if (n < l.count() && (next == null || part < least - 1e-9)) {
                second = next == null ? second : least;
                least = part;
                next = l;
            } else second = Math.min(second, part);
        }
        if (next == null) return new Built(stand, all, 1, null, 0, 1);
        long n = built.getOrDefault(next.built(), 0);
        if (least < 1) more = Nums.clamp((long) Math.ceil(second * next.machines() - 1e-6) - n, 1, next.count() - n);
        else more = next.count() - n;   // it is only missing while all run at once
        return new Built(stand, all, least, next, more, Math.min(second, Math.min(1, (n + more) / next.machines())));
    }

    /** The line that makes a thing, or energy of a unit. */
    public @Nullable Line of(Object what) {
        Line l = makers.get(what);
        return lines.contains(l) ? l : null;
    }

    // ---- which machines ----

    private record Need(Object main, Way way) {}

    /** What is needed for it, each thing once and after all it goes into. */
    private void find(Thing thing, List<Need> to) {
        List<Need> after = new ArrayList<>();
        walk(thing, null, new HashSet<>(), new HashSet<>(), after);
        Collections.reverse(after);
        for (Need n : after) to.removeIf(o -> o.main.equals(n.main));   // what one before needs too comes after both
        to.addAll(after);
    }

    private void walk(Thing thing, @Nullable Thing up, Set<Thing> path, Set<Thing> seen, List<Need> to) {
        if (path.contains(thing)) {
            cuts.add(new Cut(up, thing));
            return;
        }
        if (makers.containsKey(thing) || path.size() > 80 || !seen.add(thing)) return;
        Way way = choices.way(thing);
        if (way == null || way.average(thing) <= 0) return;
        path.add(thing);
        for (Way.Part p : way.in()) if (!p.kept()) walk(choices.pick(p, thing), thing, path, seen, to);
        path.remove(thing);
        to.add(new Need(thing, way));
    }

    private void place(List<Need> needs, boolean support) {
        for (Need n : needs) {
            if (makers.containsKey(n.main)) continue;
            Line line = lines.stream().filter(l -> l.way.id().equals(n.way.id())).findFirst().orElse(null);
            if (line != null) line.mains.add(n.main);   // one recipe that makes both
            else {
                Work work = machine(n.way);
                lines.add(line = new Line(n.way, n.main, work, work == null ? Map.of() : choices.upgrades(n.way, work), support));
                line.runs.add(run(n.way, line.work, n.main));
                if (line.work != null && n.main instanceof Thing t) for (Way w : choices.beside(n.way, t))
                    for (Work k : w.works()) if (k.id().equals(line.work.id())) line.runs.add(run(w, upgraded(w, k), t));
            }
            makers.put(n.main, line);
        }
    }

    /** The one chosen, else the best there is of the tier that all machines here need. */
    private @Nullable Work machine(Way way) {
        String id = choices.machine(way);
        Work best = null;
        for (Work w : way.works()) {
            if (w.id().equals(id)) return w;
            if (best == null || w.tier() <= tier) best = w;
        }
        return best;
    }

    /** A machine with what the player put into those that do this. */
    public Work upgraded(Way way, Work work) {
        return Machines.with(work, choices.upgrades(way, work));
    }

    private Run run(Way way, @Nullable Work work, Object main) {
        Run r = new Run(way, work);
        for (Way.Part p : way.in()) {
            if (p.kept()) continue;
            Thing t = choices.pick(p, main instanceof Thing m ? m : Thing.of(way.station()));
            if (cuts.contains(new Cut(main, t))) r.cut.merge(t, p.average(), Double::sum);
            else r.in.merge(t, p.average(), Double::sum);
        }
        for (Way.Gives g : way.out()) r.out.merge(g.thing(), g.count() * (double) g.chance(), Double::sum);
        if (work == null) return r;
        if (!work.fluid().isEmpty()) {
            Thing f = Thing.of(work.fluid().getFluid());
            r.in.merge(f, (double) work.fluid().getAmount(), Double::sum);
            r.fuel.add(f);
        }
        if (work.unit() != null && work.energy() > 0) {
            r.in.merge(work.unit(), work.energy(), Double::sum);
            r.fuel.add(work.unit());
        } else if (work.unit() != null && work.energy() < 0) r.out.merge(work.unit(), -work.energy(), Double::sum);
        return r;
    }

    /** Whether some of it comes to this line from outside: a thing or a unit of energy. */
    public boolean takes(Line l, Object what) {
        return links.stream().anyMatch(k -> k.from() == null && k.to() == l && k.what().equals(what));
    }

    // ---- how many ----

    private record Use(Run run, double count) {}

    /** False if it never comes to rest: what makes the power takes more than it makes. */
    private boolean solve() {
        Map<Object, List<Use>> uses = new LinkedHashMap<>(), gives = new HashMap<>();
        Map<Object, Double> goal = new HashMap<>();
        for (Goal g : goals) goal.merge(g.thing, g.rate, Double::sum);
        for (Line l : lines) for (Run r : l.runs) r.in.forEach((what, n) -> uses.computeIfAbsent(what, k -> new ArrayList<>()).add(new Use(r, n)));
        goal.keySet().forEach(k -> uses.computeIfAbsent(k, x -> new ArrayList<>()));
        for (Line l : lines) for (Run r : l.runs) {   // what comes out counts as what it is wanted as
            Map<Object, Double> as = new LinkedHashMap<>();
            r.out.forEach((what, n) -> as.merge(wanted(what, uses.keySet()), n, Double::sum));
            r.out.clear();
            r.out.putAll(as);
            as.forEach((what, n) -> gives.computeIfAbsent(what, k -> new ArrayList<>()).add(new Use(r, n)));
        }
        for (int i = 0; i < 3000; i++) {
            double most = 0;
            for (Line l : lines) {
                double want = 0;
                Run main = l.runs.get(0);
                for (int k = l.runs.size() - 1; k >= 0; k--) {
                    Run r = l.runs.get(k);
                    double times = 0;
                    for (Object m : l.mains) {
                        double each = r.out.getOrDefault(m, 0.0);
                        if (each <= 0) continue;
                        double need = goal.getOrDefault(m, 0.0) + sum(uses.get(m), null) - sum(gives.get(m), r);
                        times = Math.max(times, need / each);
                    }
                    if (r != main) for (var e : r.in.entrySet()) if (!main.in.containsKey(e.getKey()))   // no more than is left over
                        times = Math.min(times, Math.max(0, sum(gives.get(e.getKey()), null) - goal.getOrDefault(e.getKey(), 0.0) - sum(uses.get(e.getKey()), r)) / e.getValue());
                    if (i > 200) times = (times + r.times) / 2;   // two that wait for each other
                    most = Math.max(most, Math.abs(times - r.times) / (1e-6 + times));
                    r.times = times;
                }
                if (main.times > 1e15) return false;
            }
            if (most < 1e-10) return true;
        }
        return false;
    }

    private static double sum(@Nullable List<Use> of, @Nullable Run but) {
        double n = 0;
        if (of != null) for (Use u : of) if (u.run != but) n += u.run.times * u.count;
        return n;
    }

    /** A thing that comes out as the one it does for. */
    private static Object wanted(Object made, Set<Object> all) {
        if (all.contains(made) || !(made instanceof Thing t)) return made;
        for (Object o : all) if (o instanceof Thing w && w.madeAs(t)) return w;
        return made;
    }

    // ---- what goes where ----

    private void link(Map<Thing, Double> ins, Map<Thing, Double> overs) {
        Map<Object, Map<Line, Double>> made = new LinkedHashMap<>();
        for (Line l : lines) {
            for (Run r : l.runs) r.out.forEach((what, n) -> made.computeIfAbsent(what, k -> new IdentityHashMap<>()).merge(l, n * r.times, Double::sum));
            l.made = made.getOrDefault(l.thing == null ? l.unit : l.thing, Map.of()).getOrDefault(l, 0.0);
        }
        Map<Object, Double> used = new HashMap<>();
        List<Link> wants = new ArrayList<>();
        for (Goal g : goals) wants.add(new Link(null, null, g.thing, g.rate, false));
        for (Line l : lines) {
            Map<Object, Double> all = new LinkedHashMap<>();
            Set<Object> fuel = new HashSet<>();
            for (Run r : l.runs) {
                if (r.times < LITTLE) continue;
                r.in.forEach((what, n) -> all.merge(what, n * r.times, Double::sum));
                fuel.addAll(r.fuel);
            }
            all.forEach((what, n) -> wants.add(new Link(null, l, what, n, fuel.contains(what))));
            for (Run r : l.runs) r.cut.forEach((t, n) -> {
                links.add(new Link(null, l, t, n * r.times, false));
                ins.merge(t, n * r.times, Double::sum);
            });
        }
        for (Link w : wants) used.merge(w.what, w.rate, Double::sum);
        for (Link w : wants) {
            Map<Line, Double> from = made.getOrDefault(w.what, Map.of());
            double all = from.values().stream().mapToDouble(d -> d).sum(), need = used.get(w.what), part = need <= 0 ? 0 : Math.min(1, all / need);
            for (Line l : lines) if (from.containsKey(l) && from.get(l) > LITTLE) links.add(new Link(l, w.to, w.what, w.rate * part * from.get(l) / all, w.fuel));
            double rest = w.rate * (1 - part);
            if (rest <= Math.max(LITTLE, w.rate * 1e-6)) continue;
            links.add(new Link(null, w.to, w.what, rest, w.fuel));
            if (w.what instanceof Thing t) ins.merge(t, rest, Double::sum);
            else wanted.merge((String) w.what, rest, Double::sum);
        }
        made.forEach((what, by) -> {
            double all = by.values().stream().mapToDouble(d -> d).sum(), rest = all - used.getOrDefault(what, 0.0);
            if (what instanceof Thing t && rest > Math.max(LITTLE, all * 1e-6)) overs.merge(t, rest, Double::sum);
        });
    }

    /** Items first, then liquids, the most first. */
    private static Map<Thing, Double> sorted(Map<Thing, Double> of) {
        Map<Thing, Double> all = new LinkedHashMap<>();
        of.entrySet().stream().sorted((a, b) -> a.getKey().isFluid() != b.getKey().isFluid() ? a.getKey().isFluid() ? 1 : -1 : Double.compare(b.getValue(), a.getValue())).forEach(e -> all.put(e.getKey(), e.getValue()));
        return all;
    }
}
