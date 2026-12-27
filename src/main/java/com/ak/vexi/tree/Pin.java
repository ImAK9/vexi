package com.ak.vexi.tree;

import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * What a tree says while one plays: what is still missing, and one thing that can be made of what is carried.
 *
 * @param missing the most of it first
 * @param fetch   what lies in chests, the most of it first
 * @param ready   from 0 to 1, as {@link Plan#ready()}
 * @param done    the player has what the tree is for
 */
public record Pin(List<Plan.Cost> missing, List<Map.Entry<Thing, Long>> fetch, float ready, boolean done, @Nullable Next next) {
    /** count: how many come out of it now. */
    public record Next(Plan.Make make, long count) {}

    /** A part of a step is only worth saying from so many times on, or it would change with every item picked up. */
    private static final int PART = 16;
    private static final Thing WATER = Thing.of(Fluids.WATER);

    public static Pin of(Plan plan, Pool owned) {
        return new Pin(plan.costs.stream().filter(c -> c.left > 0).toList(), plan.fetch.entrySet().stream().sorted(Map.Entry.<Thing, Long>comparingByValue().reversed()).toList(), plan.ready(), plan.isDone(), next(plan, owned));
    }

    /** The first step there is everything for, or else the first with enough for a good part of it. */
    private static @Nullable Next next(Plan plan, Pool owned) {
        for (Plan.Make m : plan.makes) if (m.runsLeft > 0 && can(m, m.runsLeft, owned)) return new Next(m, m.left);
        for (Plan.Make m : plan.makes) {
            if (m.runsLeft <= PART || !can(m, PART, owned)) continue;
            long runs = PART, not = m.runsLeft;
            while (not - runs > 1) {
                long half = (runs + not) / 2;
                if (can(m, half, owned)) runs = half;
                else not = half;
            }
            return new Next(m, Math.min(m.left, (long) (runs * m.way.makes(m.thing) + 1e-6)));
        }
        return null;
    }

    private static boolean can(Plan.Make m, long runs, Pool owned) {
        Pool rest = new Pool(owned);
        boolean carried = false;   // what is made of water alone is no news
        for (Way.Part p : m.way.in()) {
            long need = p.kept() ? p.count() : Plan.times(runs, p.count());
            if (rest.take(p.any(), need) >= need) {
                carried |= !p.kept();
                continue;
            }
            if (!p.any().contains(WATER)) return false;   // nobody carries it to a machine
        }
        return carried;
    }
}
