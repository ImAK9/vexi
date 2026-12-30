package com.ak.vexi.tree;

import com.ak.vexi.tree.Stores.Store;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/** The one thing to do next for some trees while one plays. Liquids are never fetched here: a step only says which it needs. */
public final class Guide {
    public sealed interface Step permits Take, Find, Make {}

    /** Out of a chest or a machine. ready: false while the machine is likely still at it. */
    public record Take(Store from, boolean machine, boolean ready, Map<Thing, Long> things) implements Step {}

    /** Nothing the player knows of has it. others: what is missing besides, the most of it first. */
    public record Find(Thing thing, long count, List<Plan.Cost> others) implements Step {}

    /** Everything for it is carried. count: how many come out of it. */
    public record Make(Plan.Make make, long count) implements Step {}

    /** What is asked: machines are what lay in them when the player closed them, away tells how far a store is, last is what was to be found before, room whether anything still fits into the inventory. */
    public record Asked(Pool owned, Collection<Store> chests, Collection<Store> machines, ToDoubleFunction<Store> away, @Nullable Thing last, boolean room, long now) {}

    /** Tools that need tools, and parts of parts. */
    private static final int DEEPEST = 4;

    public final Plan plan;
    /** null if there is nothing to say: all is done, or only liquids are missing. */
    public final @Nullable Step step;

    private final Pool owned;
    /** What the step comes from: the plan itself, or one for a part of it. */
    private final Plan now;

    private Guide(Plan plan, Plan now, @Nullable Step step, Pool owned) {
        this.plan = plan;
        this.now = now;
        this.step = step;
        this.owned = owned;
    }

    /** What is in a machine, and what becomes of it. */
    private record Inside(Store store, Map<Thing, Long> all, boolean ready) {}

    public static Guide of(List<Trees.Tree> on, Trees trees, Ways ways, Asked ask) {
        Plan.Choices choices = trees.guided(on, ways);
        List<Plan.Goal> goals = new ArrayList<>(on.stream().map(Trees.Tree::goal).toList());
        List<Inside> machines = new ArrayList<>();
        if (!ask.machines.isEmpty()) {
            List<Plan.Make> makes = new Plan(goals, choices, ask.owned).makes;
            for (Store s : ask.machines) machines.add(inside(s, makes, ask.now));
        }
        Pool stored = new Pool();
        for (Store s : ask.chests) s.things().forEach(stored::add);
        for (Inside i : machines) i.all.forEach(stored::add);
        int own = goals.size();
        Plan plan = whole(goals, choices, ways, ask.owned, stored), now = plan;
        Step step = plan.isDone() ? null : step(plan, ask, machines, tools(goals, own));
        for (int i = 0; i < DEEPEST && step instanceof Find f && isCut(now, f.thing); i++) {   // where a large tree ended: a tree of its own
            List<Plan.Goal> part = new ArrayList<>(List.of(new Plan.Goal(f.thing, f.count + ask.owned.count(List.of(f.thing)) + stored.count(List.of(f.thing)))));   // what is there goes into the rest
            Plan its = whole(part, choices, ways, ask.owned, stored);
            Step first = its.costs.stream().anyMatch(c -> c.thing.equals(f.thing)) ? null : step(its, ask, machines, tools(part, 1));
            if (first == null) break;
            now = its;
            step = first;
        }
        return new Guide(plan, now, step, ask.owned);
    }

    private static boolean isCut(Plan plan, Thing thing) {
        return plan.costs.stream().anyMatch(c -> c.isCut && c.thing.equals(thing));
    }

    private static List<Thing> tools(List<Plan.Goal> goals, int own) {
        return goals.subList(own, goals.size()).stream().map(Plan.Goal::thing).toList();
    }

    /** With the tools that are missing, if they can be made: they become goals too. */
    private static Plan whole(List<Plan.Goal> goals, Plan.Choices choices, Ways ways, Pool owned, Pool stored) {
        Plan plan = new Plan(goals, choices, owned, stored);
        for (int i = 0; i < DEEPEST; i++) {
            int before = goals.size();
            for (Plan.Cost c : plan.costs) if (c.kept && c.left > 0 && !c.thing.isFluid() && ways.usual(c.thing) != null && goals.stream().noneMatch(g -> g.thing().equals(c.thing))) goals.add(new Plan.Goal(c.thing, c.need));
            if (goals.size() == before) break;
            plan = new Plan(goals, choices, owned, stored);
        }
        return plan;
    }

    private static @Nullable Step step(Plan plan, Asked ask, List<Inside> machines, List<Thing> tools) {
        for (Plan.Make m : plan.makes) if (m.runsLeft > 0 && !m.thing.isFluid() && !isPoured(m) && can(m, m.runsLeft, ask.owned)) return new Make(m, m.left);
        if (!ask.room) for (Plan.Make m : plan.makes) {   // nothing more can be carried: a part of it makes room
            long runs = m.thing.isFluid() || isPoured(m) ? 0 : most(m, ask.owned);
            if (runs > 0) return new Make(m, Math.min(m.left, (long) (runs * m.way.makes(m.thing) + 1e-6)));
        }
        Take waits = null;
        if (!plan.fetch.isEmpty()) {
            for (Store s : ask.chests.stream().sorted(Comparator.comparingDouble(ask.away)).toList()) {
                Map<Thing, Long> out = out(plan.fetch, s.things());
                if (!out.isEmpty()) return new Take(s, false, true, out);
            }
            for (Inside i : machines.stream().sorted(Comparator.comparingDouble(i -> ask.away.applyAsDouble(i.store))).toList()) {
                Map<Thing, Long> out = out(plan.fetch, i.all);
                if (out.isEmpty()) continue;
                Take take = new Take(i.store, true, i.ready, out);
                if (i.ready) return take;
                if (waits == null) waits = take;
            }
        }
        List<Plan.Cost> missing = plan.costs.stream().filter(c -> c.left > 0 && !c.thing.isFluid() && !(c.kept && tools.contains(c.thing))).toList();
        if (missing.isEmpty() && waits == null) for (Plan.Make m : plan.makes) if (m.runsLeft > 0 && !m.thing.isFluid() && isPoured(m) && can(m, m.runsLeft, ask.owned)) return new Make(m, m.left);
        if (missing.isEmpty()) return waits;
        Plan.Cost first = missing.stream().filter(c -> c.thing.equals(ask.last)).findFirst().orElse(missing.getFirst());
        return new Find(first.thing, first.left, missing.stream().filter(c -> c != first).toList());
    }

    private static Map<Thing, Long> out(Map<Thing, Long> wanted, Map<Thing, Long> there) {
        Map<Thing, Long> out = new LinkedHashMap<>();
        wanted.forEach((t, n) -> {
            Long has = there.get(t);
            if (has != null && !t.isFluid()) out.put(t, Math.min(n, has));
        });
        return out;
    }

    /** Whether the player carries one. */
    public boolean has(Thing thing) {
        return owned.count(List.of(thing)) > 0;
    }

    /** What the player still takes out of a chest or machine that is open, whatever the step is. */
    public Map<Thing, Long> out(Store open) {
        return out(now.fetch, open.things());
    }

    /** Made of liquids alone: nobody can tell whether they are there, so it comes last. */
    private static boolean isPoured(Plan.Make m) {
        return m.way.in().stream().allMatch(p -> p.kept() || p.any().getFirst().isFluid());
    }

    private static boolean can(Plan.Make m, long runs, Pool owned) {
        Pool rest = new Pool(owned);
        for (Way.Part p : m.way.in()) {
            if (p.any().getFirst().isFluid()) continue;
            long need = p.kept() ? p.count() : p.times(runs);
            if (rest.take(p.any(), need) < need) return false;
        }
        return true;
    }

    /** How often it can be made of this. */
    private static long most(Plan.Make m, Pool owned) {
        if (m.runsLeft <= 0 || !can(m, 1, owned)) return 0;
        long runs = 1, not = m.runsLeft + 1;
        while (not - runs > 1) {
            long half = (runs + not) / 2;
            if (can(m, half, owned)) runs = half;
            else not = half;
        }
        return runs;
    }

    /** Things that lie in a machine become what the plan makes of them. */
    private static Inside inside(Store s, List<Plan.Make> makes, long now) {
        Pool in = new Pool();
        s.things().forEach(in::add);
        Pool out = new Pool();
        double ticks = 0;
        for (Plan.Make m : makes) {
            Plan.Make one = m;
            long runs = one.runsLeft <= 0 || m.thing.isFluid() || isPoured(m) ? 0 : most(one, in);
            if (runs == 0) continue;
            for (Way.Part p : m.way.in()) if (!p.kept() && !p.any().getFirst().isFluid()) in.take(p.any(), p.times(runs));
            out.add(m.thing, (long) (runs * m.way.makes(m.thing) + 1e-6));
            if (!m.way.works().isEmpty()) ticks += runs * m.way.works().getFirst().ticks();
        }
        in.rest().forEach(out::add);
        return new Inside(s, out.rest(), now >= s.seen() + (long) (ticks * 50));
    }
}
