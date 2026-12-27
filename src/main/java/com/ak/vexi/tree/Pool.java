package com.ak.vexi.tree;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Things and how many there are of each. */
public final class Pool {
    private final Map<Object, Map<Thing, Long>> all = new HashMap<>();

    public void add(Thing thing, long count) {
        if (count > 0) all.computeIfAbsent(thing.base(), b -> new LinkedHashMap<>()).merge(thing, count, Plan::plus);
    }

    /** How many do for one of these. */
    long count(List<Thing> any) {
        return new Pool(this).take(any, Long.MAX_VALUE);
    }

    /** Takes up to so many of what does for one of these, the first of them first; returns how many. */
    long take(List<Thing> any, long most) {
        long got = 0;
        for (Thing want : any) {
            if (got >= most) break;
            Map<Thing, Long> of = all.get(want.base());
            if (of == null) continue;
            got += take(of, want, most - got);
            for (Thing there : List.copyOf(of.keySet())) if (got < most && want.takes(there)) got += take(of, there, most - got);
        }
        return got;
    }

    private static long take(Map<Thing, Long> of, Thing what, long most) {
        Long there = of.get(what);
        if (there == null || most <= 0) return 0;
        if (there > most) {
            of.put(what, there - most);
            return most;
        }
        of.remove(what);
        return there;
    }

    public Pool() {}

    public Pool(Pool other) {
        other.all.forEach((b, of) -> all.put(b, new LinkedHashMap<>(of)));
    }

    /** All there is. */
    public Map<Thing, Long> rest() {
        Map<Thing, Long> rest = new LinkedHashMap<>();
        all.values().forEach(rest::putAll);
        return rest;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Pool p && rest().equals(p.rest());
    }

    @Override
    public int hashCode() {
        return rest().hashCode();
    }
}
