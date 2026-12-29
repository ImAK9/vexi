package com.ak.vexi.tree;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Predicate;

/** Which steps can be crafted one after another from what is carried, and how often: what an earlier one makes goes into the next. */
public record Chain(List<Link> links) {
    /** count: how many come out of it. */
    public record Link(Plan.Make make, int runs, long count) {}

    public static final Chain NONE = new Chain(List.of());

    /** makes: in order. can: whether the open grid takes it. pick: what is used of the things that do for a part. */
    public static Chain of(List<Plan.Make> makes, Predicate<Plan.Make> can, BiFunction<Way.Part, Thing, Thing> pick, Pool carried, int most) {
        Pool have = new Pool(carried);
        List<Link> all = new ArrayList<>();
        for (Plan.Make m : makes) {
            if (all.size() == most) break;
            if (m.runsLeft <= 0 || !can.test(m)) continue;
            int runs = 0;
            for (int not = (int) Math.min(m.runsLeft, 1_000_000) + 1; not - runs > 1; ) {
                int half = (runs + not) >>> 1;
                if (take(m, half, pick, new Pool(have))) runs = half;
                else not = half;
            }
            if (runs == 0) continue;
            take(m, runs, pick, have);
            for (Way.Gives g : m.way.out()) if (g.chance() >= 1) have.add(g.thing(), Plan.times(runs, g.count()));
            all.add(new Link(m, runs, Math.min(m.left, (long) (runs * m.way.makes(m.thing) + 1e-6))));
        }
        return all.isEmpty() ? NONE : new Chain(List.copyOf(all));
    }

    private static boolean take(Plan.Make m, long runs, BiFunction<Way.Part, Thing, Thing> pick, Pool from) {
        for (Way.Part p : m.way.in()) {
            List<Thing> any = Plan.first(pick.apply(p, m.thing), p.any());
            if (p.kept() ? from.count(any) < p.count() : from.take(any, Plan.times(runs, p.count())) < Plan.times(runs, p.count())) return false;
        }
        return true;
    }
}
