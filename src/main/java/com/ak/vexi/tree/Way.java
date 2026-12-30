package com.ak.vexi.tree;

import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.Work;
import com.ak.vexi.book.Stuffs;
import com.ak.vexi.loader.Loader;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * One recipe as the tree counts it.
 *
 * @param id      the same after the game starts again, to be saved by
 * @param station the machine, or empty
 * @param out     the recipe's own first, then what a bucket leaves behind
 * @param works   the machines that do it and how fast, the simplest first; none if nobody knows
 */
public record Way(String id, ResourceLocation kind, Component title, ItemStack station, List<Part> in, List<Gives> out, List<Work> works) {
    /** any: what does for it, at least one. kept: needed once, however often it is made. chance: below 1 if it is not always used up. */
    public record Part(List<Thing> any, long count, boolean kept, float chance) {
        /** How many go into so many runs. */
        public long times(long runs) {
            long n = Plan.times(runs, count);
            return chance >= 1 || runs <= 0 ? n : Math.max(count, (long) Math.ceil(n * (double) chance - 1e-6));
        }

        public double average() {
            return count * (double) chance;
        }
    }

    /** chance: below 1 if it does not always come. */
    public record Gives(Thing thing, long count, float chance) {}

    private static final ResourceLocation CRAFTING = ResourceLocation.withDefaultNamespace("crafting");

    /** null for a page that is no making: where a thing is found, what burns, or a machine that takes nothing. key: the recipe's own name, or null. */
    static @Nullable Way read(ResourceLocation kind, Component title, ItemStack station, @Nullable ResourceLocation key, Page page, List<Work> works) {
        Way w = readAny(kind, title, station, key, page, works);
        return w == null || w.out.isEmpty() || w.in.stream().allMatch(Part::kept) ? null : w;
    }

    /** The same, also what comes from nothing and what makes nothing but power. */
    public static @Nullable Way readAny(ResourceLocation kind, Component title, ItemStack station, @Nullable ResourceLocation key, Page page, List<Work> works) {
        if (page.extra().from() != null) return null;
        List<Part> in = new ArrayList<>();
        List<Gives> out = new ArrayList<>(), left = new ArrayList<>();
        for (Slot s : page.slots()) {
            if (s.isEmpty() || s.role() == Slot.Role.SHOWN || s.instead()) continue;
            List<Thing> any = things(s);
            long count = Math.max(1, s.count());
            if (s.role() == Slot.Role.OUT) {
                out.add(new Gives(any.getFirst(), count, chance(s)));
                continue;
            }
            boolean kept = s.role() == Slot.Role.KEPT;
            if (!kept && kind.equals(CRAFTING) && !any.getFirst().isFluid()) {
                kept = any.stream().allMatch(t -> {   // a hammer that only wears, of whatever it is
                    ItemStack stays = remains(t);
                    return !stays.isEmpty() && stays.is(t.stack.getItem());
                });
                if (!kept && any.size() == 1 && !remains(any.getFirst()).isEmpty()) left.add(new Gives(Thing.of(remains(any.getFirst())), count, 1));
            }
            add(in, any, count, kept, kept ? 1 : chance(s));
        }
        out.addAll(left);
        return new Way(kind + "|" + (key != null ? key : sign(in, out)), kind, title, station, List.copyOf(in), List.copyOf(out), works);
    }

    /** What is left of it in the grid. */
    private static ItemStack remains(Thing t) {
        return Loader.left(t.stack);
    }

    private static List<Thing> things(Slot s) {
        if (s.stuff() != null) {
            Stuffs.see(s.stuff());
            return List.of(Thing.of(s.stuff()));
        }
        if (!s.fluid().isEmpty()) return List.of(Thing.of(s.fluid().getFluid()));
        Set<Thing> all = new LinkedHashSet<>();
        for (ItemStack i : s.items()) all.add(Thing.of(i));
        return List.copyOf(all);
    }

    /** The same thing in several slots is one part. */
    private static void add(List<Part> in, List<Thing> any, long count, boolean kept, float chance) {
        for (int i = 0; i < in.size(); i++) {
            Part p = in.get(i);
            if (p.kept != kept || p.chance != chance || !p.any.equals(any)) continue;
            in.set(i, new Part(any, kept ? Math.max(count, p.count) : p.count + count, kept, chance));
            return;
        }
        in.add(new Part(any, count, kept, chance));
    }

    /** "25%" in the slot's corner. "+25%" is one more now and then: not counted on. */
    private static float chance(Slot s) {
        String mark = s.mark() == null ? "" : s.mark().getString().strip();
        if (!mark.endsWith("%") || mark.startsWith("+")) return 1;
        try {
            return Math.clamp(Float.parseFloat(mark.substring(0, mark.length() - 1).replace(',', '.').replaceAll("[^0-9.]", "")) / 100, 0.0001F, 1);
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    /** For a recipe without a name: what goes in and comes out. */
    private static String sign(List<Part> in, List<Gives> out) {
        StringBuilder s = new StringBuilder();
        for (Part p : in) s.append(name(p.any.getFirst())).append('*').append(p.count).append(' ');
        s.append('>');
        for (Gives g : out) s.append(' ').append(name(g.thing)).append('*').append(g.count);
        return s.toString();
    }

    private static String name(Thing t) {
        return t.isFluid() || t.stack.getComponentsPatch().isEmpty() ? t.toString() : t + "#" + Integer.toHexString(t.stack.getComponentsPatch().toString().hashCode());
    }

    Way named(String id) {
        return new Way(id, kind, title, station, in, out, works);
    }

    /** How many of it one run makes; an average if it does not always come. 0 if it makes none. */
    public double makes(Thing thing) {
        long sure = 0;
        double maybe = 0;
        for (Gives g : out) if (thing.madeAs(g.thing)) {
            if (g.chance >= 1) sure += g.count;
            else maybe += g.count * g.chance;
        }
        return sure > 0 ? sure : maybe;
    }

    /** How many of it one run makes on average, all of it. */
    double average(Thing thing) {
        double n = 0;
        for (Gives g : out) if (thing.madeAs(g.thing)) n += g.count * (double) g.chance;
        return n;
    }

    boolean isSure(Thing thing) {
        for (Gives g : out) if (g.chance >= 1 && thing.madeAs(g.thing)) return true;
        return false;
    }
}
