package com.ak.vexi.tree;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/** Things and how many there are of each. */
public final class Pool {
    private final Map<Object, Map<Thing, Long>> all = new HashMap<>();

    public void add(Thing thing, long count) {
        if (count > 0) all.computeIfAbsent(thing.base(), b -> new LinkedHashMap<>()).merge(thing, count, Plan::plus);
    }

    /** With the liquid it holds. */
    public void add(ItemStack stack) {
        if (stack.isEmpty()) return;
        add(Thing.of(stack), stack.getCount());
        try {
            FluidStack held = FluidUtil.getFluidContained(stack.copyWithCount(1)).orElse(FluidStack.EMPTY);
            if (!held.isEmpty()) add(Thing.of(held.getFluid()), (long) held.getAmount() * stack.getCount());
        } catch (RuntimeException e) {
            // another mod's container that can not say
        }
    }

    public boolean isEmpty() {
        return all.isEmpty();
    }

    /** How many do for one of these. */
    public long count(List<Thing> any) {
        return new Pool(this).take(any, Long.MAX_VALUE);
    }

    /** Takes up to so many of what does for one of these, the first of them first; returns how many. */
    long take(List<Thing> any, long most) {
        return take(any, most, (t, n) -> {});
    }

    /** As take, but it stays there. */
    long find(List<Thing> any, long most, BiConsumer<Thing, Long> found) {
        if (most <= 0) return 0;
        Map<Thing, Long> back = new HashMap<>();
        long got = take(any, most, (t, n) -> back.merge(t, n, Plan::plus));
        back.forEach((t, n) -> {
            add(t, n);
            found.accept(t, n);
        });
        return got;
    }

    /** taken: told what was taken, and how many. */
    long take(List<Thing> any, long most, BiConsumer<Thing, Long> taken) {
        long got = 0;
        for (Thing want : any) {
            if (got >= most) break;
            Map<Thing, Long> of = all.get(want.base());
            if (of == null) continue;
            got += take(of, want, most - got, taken);
            for (Thing there : List.copyOf(of.keySet())) if (got < most && want.takes(there)) got += take(of, there, most - got, taken);
        }
        return got;
    }

    private static long take(Map<Thing, Long> of, Thing what, long most, BiConsumer<Thing, Long> taken) {
        Long there = of.get(what);
        if (there == null || most <= 0) return 0;
        taken.accept(what, Math.min(there, most));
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
