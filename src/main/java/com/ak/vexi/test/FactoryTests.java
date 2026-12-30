package com.ak.vexi.test;

import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.Upgrade;
import com.ak.vexi.api.Work;
import com.ak.vexi.compat.Create;
import com.ak.vexi.compat.ModernIndustrialization;
import com.ak.vexi.tree.Factory;
import com.ak.vexi.tree.Flow;
import com.ak.vexi.tree.Machines;
import com.ak.vexi.tree.Pace;
import com.ak.vexi.tree.Share;
import com.ak.vexi.tree.Sum;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.tree.Trees;
import com.ak.vexi.tree.Way;
import com.ak.vexi.tree.Ways;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.ak.vexi.test.BookTests.check;
import static com.ak.vexi.test.BookTests.same;

/** The factory planner's numbers and places. The machines are made up, of things the game has no recipe for. */
final class FactoryTests {
    private static final String EU = "EU";
    private static final Item ELYTRA = Items.ELYTRA, TRIDENT = Items.TRIDENT, SHELL = Items.NAUTILUS_SHELL, SHARD = Items.ECHO_SHARD;

    private FactoryTests() {}

    private static Thing t(Item i) {
        return Thing.of(new ItemStack(i));
    }

    private static Kind<Integer> kind(String id, Item station, Page... pages) {
        return new Kind<>(ResourceLocation.parse(id), Component.literal(id), List.of(new ItemStack(station)), IntStream.range(0, pages.length).boxed().toList(), i -> pages[i], i -> null);
    }

    private static Slot in(Item i, int n) {
        return Slot.item(Slot.Role.IN, new ItemStack(i, n));
    }

    private static Slot out(Item i, int n) {
        return Slot.item(Slot.Role.OUT, new ItemStack(i, n));
    }

    private static Slot lava(Slot.Role role, int mb) {
        return Slot.fluid(role, new FluidStack(Fluids.LAVA, mb));
    }

    private static Page page(int ticks, List<Slot> in, Slot... out) {
        return Page.flow(in, List.of(out), ticks, List.of());
    }

    private static Work work(Item machine, int tier, double ticks, double eu, int lava) {
        return new Work(new ItemStack(machine), null, tier, ticks, eu, eu == 0 ? "" : EU, lava == 0 ? FluidStack.EMPTY : new FluidStack(Fluids.LAVA, lava), List.of());
    }

    /**
     * An elytra of 2 tridents and a rabbit hide, only by power. A trident of a shell, on lava or power, and now and then an echo shard. Power from lava (one a mB),
     * lava from coal or twice as much from a shard.
     */
    private static Ways ways(GameTestHelper h, String shard) {
        Kind<?> loom = kind("t:loom", Items.LOOM, page(100, List.of(in(TRIDENT, 2), in(Items.RABBIT_HIDE, 1)), out(ELYTRA, 1)));
        Kind<?> forge = kind("t:forge", Items.ANVIL, page(40, List.of(in(SHELL, 1)), out(TRIDENT, 1), out(SHARD, 1).marked(Component.literal(shard), null)));
        Kind<?> turbine = kind("t:turbine", Items.OBSERVER, page(0, List.of(lava(Slot.Role.IN, 32))));
        Kind<?> boiler = kind("t:boiler", Items.CAULDRON, page(0, List.of(in(Items.COAL, 1)), lava(Slot.Role.OUT, 1000)), page(0, List.of(in(SHARD, 1)), lava(Slot.Role.OUT, 2000)));
        Map<ResourceLocation, Work.Worker> works = Map.of(
                ResourceLocation.parse("t:loom"), (r, p) -> List.of(work(Items.LOOM, 3, 25, 200, 0), work(Items.CARTOGRAPHY_TABLE, 4, 12.5, 200, 0)),
                ResourceLocation.parse("t:forge"), (r, p) -> List.of(work(Items.DAMAGED_ANVIL, 3, 10, 20, 0), work(Items.ANVIL, 1, 40, 0, 80)),
                ResourceLocation.parse("t:turbine"), (r, p) -> List.of(work(Items.OBSERVER, 3, 1, -32, 0)),
                ResourceLocation.parse("t:boiler"), (r, p) -> List.of(work(Items.CAULDRON, 1, (int) r == 0 ? 100 : 200, 0, 0)));
        return new Ways(BookTests.make(h, e -> {
            e.add(loom);
            e.add(forge);
        }), (thing, to) -> java.util.Set.of()).working(works, List.of(turbine, boiler));
    }

    private static Trees trees(Item goal, double rate) {
        Trees trees = new Trees();
        Trees.Tree t = new Trees.Tree(t(goal));
        t.rate = rate;
        trees.groups.getFirst().trees.add(t);
        return trees;
    }

    private static Factory factory(Trees trees, Ways ways) {
        return trees.factory(trees.active(), ways, true);
    }

    private static String n(double n) {
        return String.format(Locale.ROOT, "%.3f", n).replaceAll("\\.?0+$", "");
    }

    /** "2 anvil 1.25": two of them, as it takes one and a quarter. */
    private static String lines(Factory f) {
        return f.lines.stream().map(l -> l.work == null ? "- " + l.thing.id().getPath() : l.count() + " " + BuiltInRegistries.ITEM.getKey(l.work.machine().getItem()).getPath() + " " + n(l.machines())).collect(Collectors.joining(", "));
    }

    private static String all(Map<Thing, Double> of) {
        return of.entrySet().stream().map(e -> e.getKey().id().getPath() + " " + n(e.getValue())).collect(Collectors.joining(", "));
    }

    static void machines(GameTestHelper h) {
        // 240 elytras: 240 x 25 of 1,200 ticks. 480 tridents x 10. Power 240 x 200 + 480 x 20 = 57,600, as much lava; coal gives 1,000
        Factory f = factory(trees(ELYTRA, 240), ways(h, ""));
        same(h, lines(f), "5 loom 5, 4 damaged_anvil 4, 2 observer 1.5, 5 cauldron 4.8", "the machines");
        same(h, all(f.in), "nautilus_shell 480, rabbit_hide 240", "what goes in");   // a shard comes with every trident: no coal
        same(h, all(f.over), "echo_shard 451.2", "what is left over");
        same(h, f.links.stream().filter(l -> l.fuel()).count(), 2L, "what runs on power");
        // 5 in 100 come with a shard: 24 shards for 48,000 lava, the rest from coal
        f = factory(trees(ELYTRA, 240), ways(h, "5%"));
        same(h, all(f.in), "nautilus_shell 480, rabbit_hide 240, coal 9.6", "what goes in with few shards");
        same(h, all(f.over), "", "what is left over of few shards");
        Factory.Line boiler = f.of(Thing.of(Fluids.LAVA));
        check(h, boiler.support && Math.abs(boiler.made - 57600) < 1e-3, "lava " + boiler.made);
        same(h, f.links.stream().filter(l -> l.to() == boiler && l.from() != null).map(l -> l.what() + " " + n(l.rate())).toList(), List.of("minecraft:echo_shard 24"), "shards into the boiler");
        // with no machine that needs power the simplest are taken: on lava
        f = factory(trees(TRIDENT, 60), ways(h, ""));
        same(h, lines(f), "2 anvil 2, 1 cauldron 0.4", "machines on lava");
        // the game's own: a furnace takes ten seconds
        f = factory(trees(Items.GLASS, 9), ways(h, ""));
        same(h, lines(f), "2 furnace 1.5", "furnaces for glass");
        check(h, f.lines.getFirst().work.unit() == null, "it is known what a furnace runs on");
    }

    static void choices(GameTestHelper h) {
        Ways ways = ways(h, "");
        Trees trees = trees(ELYTRA, 0);
        Trees.Tree tree = trees.all().getFirst();
        Factory f = factory(trees, ways);
        same(h, n(f.goals.getFirst().rate()), "48", "elytras of one loom");
        same(h, lines(f), "1 loom 1, 1 damaged_anvil 0.8, 1 observer 0.3, 1 cauldron 0.96", "machines for one loom");
        // another machine: twice as fast, so twice as many; it takes the same power for each
        trees.machines.put("t:loom", "minecraft:cartography_table|4");
        same(h, n(factory(trees, ways).goals.getFirst().rate()), "96", "elytras of one better loom");
        tree.rate = 100;
        f = factory(trees, ways);
        Factory.Line loom = f.of(t(ELYTRA));
        same(h, loom.count() + " or " + loom.count(loom.way.works().getFirst()), "2 or 3", "looms for 100");
        // only one forge: 120 tridents, 60 elytras
        tree.have.put(f.of(t(TRIDENT)).key(), 1);
        f = factory(trees, ways);
        same(h, n(f.goals.getFirst().rate()) + " " + f.held.thing + " " + f.held.count() + " of " + f.full.of(t(TRIDENT)).count(), "60 minecraft:trident 1 of 2", "held back");
        tree.have.put(f.held.key(), 5);
        check(h, factory(trees, ways).held == null, "five forges hold it back");
        // two trees share what they need
        Trees.Tree second = new Trees.Tree(t(TRIDENT));
        second.rate = 40;
        trees.groups.getFirst().trees.add(second);
        f = factory(trees, ways);
        same(h, lines(f), "2 cartography_table 1.042, 2 damaged_anvil 2, 2 observer 0.646, 4 cauldron 2.067", "two trees together");
        // the machines as trees
        Trees.Group group = trees.build(f, "Factory");
        same(h, group.trees.stream().map(t -> t.thing.id().getPath() + " " + t.count).toList(), List.of("cartography_table 2", "damaged_anvil 2", "observer 2", "cauldron 4"), "the machines as trees");
        check(h, group.folded && trees.build(f, "Factory") == group && group.trees.size() == 4 && trees.groups.size() == 2, "the same factory twice");
        trees.groups.remove(group);
        // nothing is broken down that is gathered
        trees.choose(null, t(TRIDENT), Trees.NONE);
        same(h, all(factory(trees, ways).in), "nautilus_shell 240, rabbit_hide 100", "a trident is what a tree is for, so it is made");
        trees.groups.getFirst().trees.remove(second);
        same(h, all(factory(trees, ways).in), "trident 200, rabbit_hide 100, coal 20", "tridents from outside");
    }

    private static String said(Factory f) {
        Factory.Power p = f.power().get(EU);
        return n(f.goals.getFirst().rate()) + ": " + n(p.average()) + " to " + n(p.most());
    }

    /** From so many machines, so much power or so much that goes in. */
    static void starts(GameTestHelper h) {
        Ways ways = ways(h, "");
        Trees trees = trees(ELYTRA, 100);
        Trees.Tree tree = trees.all().getFirst();
        Factory f = factory(trees, ways);
        // 100 x 25 / 1,200 = 2.08 looms at 8 EU, 200 x 10 / 1,200 = 1.67 forges at 2: 20 on average, 3 x 8 + 2 x 2 at once
        same(h, said(f) + " " + lines(f), "100: 20 to 28 3 loom 2.083, 2 damaged_anvil 1.667, 1 observer 0.625, 3 cauldron 2", "the power of 100");
        String loom = f.of(t(ELYTRA)).key(), forge = f.of(t(TRIDENT)).key();
        tree.start = new Factory.Start(loom, null, null, 3);
        same(h, said(factory(trees, ways)), "144: 28.8 to 30", "three looms kept busy");
        tree.start = new Factory.Start(forge, null, null, 1);
        same(h, said(factory(trees, ways)), "60: 12 to 18", "one forge kept busy");
        tree.start = new Factory.Start(null, null, t(SHELL), 30);
        same(h, said(factory(trees, ways)), "15: 3 to 10", "30 shells each minute");
        for (var e : Map.of(28, "120: 24 to 28", 10, "48: 9.6 to 10", 18, "60: 12 to 18", 5, "25: 5 to 10").entrySet()) {
            tree.start = new Factory.Start(null, EU, null, e.getKey());
            f = factory(trees, ways);
            same(h, said(f), e.getValue(), "from " + e.getKey() + " EU");
            // any more would take more
            if (e.getKey() >= 10) check(h, new Factory(List.of(new Factory.Goal(t(ELYTRA), f.goals.getFirst().rate() * 1.001)), trees.factory(trees.active(), ways)).power().get(EU).most() > e.getKey() + 1e-3, "more than " + said(f) + " goes from " + e.getKey());
        }
        // more power never makes less
        double before = 0;
        for (int n = 1; n <= 60; n++) {
            tree.start = new Factory.Start(null, EU, null, n);
            double rate = factory(trees, ways).goals.getFirst().rate();
            check(h, rate >= before - 1e-3, n + " EU make " + n(rate) + ", one less " + n(before));
            before = rate;
        }
        // it stays what the player knows when the machine is another
        tree.start = new Factory.Start(loom, null, null, 1);
        trees.machines.put("t:loom", "minecraft:cartography_table|4");
        same(h, n(factory(trees, ways).goals.getFirst().rate()), "96", "one better loom kept busy");
        tree.start = new Factory.Start("gone>gone", null, null, 7);
        same(h, n(factory(trees, ways).goals.getFirst().rate()), "100", "from a machine that is not there");
    }

    private static String told(Factory f, Map<String, Integer> built) {
        Factory.Built b = f.built(built);
        return b.built() + " of " + b.all() + ", " + n(b.rate() * f.goals.getFirst().rate()) + (b.next() == null ? "" : ", " + b.more() + " " + BuiltInRegistries.ITEM.getKey(b.next().work.machine().getItem()).getPath() + ", " + n(b.then() * f.goals.getFirst().rate()));
    }

    /** What stands, what that makes, and what to build next. */
    static void built(GameTestHelper h) {
        Ways ways = ways(h, "");
        Trees trees = trees(ELYTRA, 100);
        Factory f = factory(trees, ways);
        Map<String, Integer> built = new HashMap<>();
        String loom = f.of(t(ELYTRA)).built(), forge = f.of(t(TRIDENT)).built(), turbine = f.of(EU).built(), boiler = f.of(Thing.of(Fluids.LAVA)).built();
        same(h, told(f, built), "0 of 9, 0, 1 cauldron, 0", "nothing");
        built.putAll(Map.of(boiler, 3, turbine, 1, forge, 1));
        same(h, told(f, built), "5 of 9, 0, 2 loom, 60", "no loom");
        built.put(loom, 1);
        same(h, told(f, built), "6 of 9, 48, 1 loom, 60", "one loom, then the forge is the slowest");
        built.put(loom, 2);
        same(h, told(f, built), "7 of 9, 60, 1 damaged_anvil, 96", "two looms");
        built.put(forge, 5);
        same(h, told(f, built), "8 of 9, 96, 1 loom, 100", "more forges than it takes");
        built.putAll(Map.of(loom, 3, boiler, 2));
        same(h, told(f, built), "8 of 9, 100, 1 cauldron, 100", "a boiler for when all run at once");
        built.put(boiler, 3);
        same(h, told(f, built), "9 of 9, 100", "all");
        // the machines of the group are those that are missing
        Trees.Group group = trees.build(f, "Factory", Map.of(loom, 1, forge, 2));
        List<Trees.Tree> before = List.copyOf(group.trees);
        same(h, before.stream().map(t -> t.thing.id().getPath() + " " + t.count).toList(), List.of("loom 2", "observer 1", "cauldron 3"), "what is still to be built");
        check(h, trees.build(f, "Factory", Map.of(loom, 1, forge, 2)).trees.equals(before), "the same trees were made anew");
        // a better machine is not built yet
        trees.groups.remove(group);
        trees.machines.put("t:loom", "minecraft:cartography_table|4");
        f = factory(trees, ways);
        check(h, f.built(Map.of(loom, 3)).built() == 0, "a loom counts as a better one");
    }

    /** What a page says of its machines. */
    static void pace(GameTestHelper h) {
        Page page = Page.flow(List.of(), List.of(Slot.item(Slot.Role.OUT, new ItemStack(Items.STICK))), 200, List.of());
        ItemStack piston = new ItemStack(Items.PISTON), sticky = new ItemStack(Items.STICKY_PISTON);
        Work slow = new Work(piston, null, 1, 50, 1600, "EU", FluidStack.EMPTY, List.of()), fast = new Work(sticky, null, 2, 25, 1600, "EU", FluidStack.EMPTY, List.of());
        Work steam = new Work(piston, null, 1, 200, 0, "", new FluidStack(Fluids.WATER, 3200), List.of());
        same(h, said(page, slow, fast), "8 EU/t [Piston|2.5 s|32 EU/t, Sticky Piston|1.3 s|64 EU/t]", "two machines on power");
        same(h, said(page, steam, fast), "- [Piston|10 s|16 water/t, Sticky Piston|1.3 s|64 EU/t]", "one on steam, one on power");
        same(h, said(page, new Work(piston, null, 1, 200, 500, "FE", FluidStack.EMPTY, List.of())), "2.5 FE/t []", "a machine as fast as the page says");
        same(h, said(page, new Work(piston, null, 1, 7, 108, "EU", FluidStack.EMPTY, List.of())), "0.5 EU/t [Piston|0.4 s|15 EU/t]", "a part of one a tick, and rounded");
        same(h, said(page, Work.timed(piston, 200)) + said(page) + said(page.taking(0), slow), "- []- []- []", "nothing more to say");
        same(h, said(page, Work.timed(piston, 200), Work.free(sticky, 1, 6000)), "- [Piston|10 s|, Sticky Piston|5 min|]", "machines without power");
        Pace two = Pace.of(page, List.of(slow, fast));
        same(h, two.of(sticky).time().getString() + " " + two.of(new ItemStack(Items.LEVER)) + " " + Pace.of(page, List.of(slow, slow)).of(piston), "1.3 s null null", "one machine's own, none, one of two");
        same(h, java.util.stream.LongStream.of(-5, 0, 2499, 5000, 9999, 10_000).mapToObj(t -> "" + Pace.fill(t, 200, 23)).toList().toString(), "[0, 0, 5, 12, 23, 0]", "the arrow of 10 s");
        same(h, Pace.fill(500, 2, 23) + " " + Pace.fill(999, 2, 23) + " " + Pace.fill(5000, 72_000, 23) + " " + Pace.fill(9999, 72_000, 23), "12 23 12 23", "one too fast to see, one of an hour");
    }

    private static String said(Page page, Work... works) {
        Pace p = Pace.of(page, List.of(works));
        return (p.power() == null ? "-" : p.power().getString()) + " " + p.rows().stream().map(r -> r.name().getString() + "|" + r.time().getString() + "|" + r.takes().getString()).toList();
    }

    /** It never hangs and never tells nonsense, whatever goes round in a circle. */
    static void circles(GameTestHelper h) {
        // it takes power to make the lava that power is made of: half of it, all of it, twice as much
        Ways ways = ways(h, "");
        Kind<?> boiler = kind("t:boiler", Items.CAULDRON, page(0, List.of(in(Items.COAL, 1)), lava(Slot.Role.OUT, 1000)));
        Kind<?> turbine = kind("t:turbine", Items.OBSERVER, page(0, List.of(lava(Slot.Role.IN, 32))));
        for (int eu : new int[]{500, 1000, 2000}) {
            Ways round = new Ways(BookTests.make(h, e -> e.add(kind("t:loom", Items.LOOM, page(100, List.of(in(Items.RABBIT_HIDE, 1)), out(ELYTRA, 1))))), (thing, to) -> java.util.Set.of()).working(Map.of(
                    ResourceLocation.parse("t:loom"), (r, p) -> List.of(work(Items.LOOM, 3, 25, 100, 0)),
                    ResourceLocation.parse("t:turbine"), (r, p) -> List.of(work(Items.OBSERVER, 3, 1, -32, 0)),
                    ResourceLocation.parse("t:boiler"), (r, p) -> List.of(work(Items.CAULDRON, 1, 100, eu, 0))), List.of(turbine, boiler));
            Factory f = factory(trees(ELYTRA, 10), round);
            if (eu == 500) same(h, all(f.in) + " " + f.wanted, "rabbit_hide 10, coal 2 {}", "half the power goes into making it");
            else same(h, all(f.in) + " " + f.wanted, "rabbit_hide 10 {EU=1000.0}", "power that can not pay for itself");
        }
        // iron from its block and the block from iron, as the player said
        Trees trees = trees(Items.IRON_INGOT, 9);
        for (Item i : List.of(Items.IRON_INGOT, Items.IRON_BLOCK)) {
            Item from = i == Items.IRON_INGOT ? Items.IRON_BLOCK : Items.IRON_INGOT;
            trees.choose(null, t(i), ways.of(t(i)).stream().filter(w -> w.in().size() == 1 && w.in().getFirst().any().contains(t(from))).findFirst().orElseThrow().id());
        }
        same(h, all(factory(trees, ways).in), "iron_ingot 9", "iron from iron");
    }

    /** Everything in the game: what goes in and is made is what is used and left over, and the lines find their way. */
    static void everything(GameTestHelper h) {
        Ways ways = ways(h, "5%");
        long from = System.nanoTime(), slowest = 0;
        int n = 0;
        for (Item i : BuiltInRegistries.ITEM) {
            if (i == Items.AIR) continue;
            long now = System.nanoTime();
            Factory f = factory(trees(i, 0), ways);
            balanced(h, f, i.toString());
            placed(h, f, i.toString());
            slowest = Math.max(slowest, System.nanoTime() - now);
            n++;
        }
        com.ak.vexi.Viewer.LOG.info("{} factories in {} ms, the slowest {} ms", n, (System.nanoTime() - from) / 1_000_000, slowest / 1_000_000);
    }

    private static void balanced(GameTestHelper h, Factory f, String what) {
        Map<Object, Double> all = new HashMap<>();
        for (Factory.Link l : f.links) {
            check(h, l.rate() >= 0 && Double.isFinite(l.rate()), what + " takes " + l.rate() + " of " + l.what());
            if (l.from() == null) all.merge(l.what(), l.rate(), Double::sum);
        }
        f.in.forEach((t, n) -> check(h, Math.abs(all.getOrDefault(t, 0.0) - n) < 1e-6 * (1 + n), what + ": " + n + " of " + t + " go in, " + all.get(t) + " are taken"));
        f.in.keySet().forEach(t -> check(h, f.goals.stream().anyMatch(g -> g.thing().equals(t)) || f.lines.stream().anyMatch(l -> f.takes(l, t)), what + ": no line takes " + t));
        f.over.keySet().forEach(t -> check(h, f.lines.stream().anyMatch(l -> l.makes(t)), what + ": no line makes " + t));
        for (Factory.Goal g : f.goals) {
            double n = f.links.stream().filter(l -> l.to() == null && l.what().equals(g.thing())).mapToDouble(Factory.Link::rate).sum();
            check(h, Math.abs(n - g.rate()) < 1e-6 * (1 + n), what + ": " + n + " come out, not " + g.rate());
        }
    }

    private static Flow<Factory.Line, Factory.Link> flow(Factory f) {
        return new Flow<>(f.lines, f.links.stream().filter(l -> l.from() != null && l.to() != null && !l.fuel()).toList(), Factory.Link::from, Factory.Link::to, new Flow.Look<>() {
            @Override
            public int width(Factory.Line l) {
                return 80 + l.key().length() % 7 * 10;
            }

            @Override
            public int height(Factory.Line l) {
                return 24;
            }

            @Override
            public int before(Factory.Line l) {
                return 16;
            }

            @Override
            public int column(Factory.Line l) {
                return l.support ? 1 : 0;
            }

            @Override
            public int band(Factory.Line l) {
                return l.support ? 1 : 0;
            }
        });
    }

    private static void placed(GameTestHelper h, Factory f, String what) {
        clear(h, flow(f), what, f.lines.size());
    }

    private static void clear(GameTestHelper h, Flow<?, ?> flow, String what, int boxes) {
        same(h, flow.boxes.size(), boxes, what + ": boxes");
        for (var a : flow.boxes) {
            check(h, a.x >= 0 && a.y >= 0 && a.x + a.w <= flow.right && a.y + a.h <= flow.bottom, what + ": a box outside");
            for (var b : flow.boxes) if (a != b) check(h, a.x + a.w <= b.x || b.x + b.w <= a.x || a.y + a.h <= b.y || b.y + b.h <= a.y, what + ": boxes lie on each other");
        }
        for (var w : flow.wires) {
            int[] p = w.points();
            for (int i = 2; i < p.length; i += 2) {
                check(h, p[i] == p[i - 2] || p[i + 1] == p[i - 1], what + ": a line that is not straight");
                check(h, p[i] >= p[i - 2], what + ": a line that goes back");
                for (var b : flow.boxes) {
                    int x0 = Math.min(p[i], p[i - 2]), x1 = Math.max(p[i], p[i - 2]), y0 = Math.min(p[i + 1], p[i - 1]), y1 = Math.max(p[i + 1], p[i - 1]);
                    check(h, x1 <= b.x || x0 >= b.x + b.w || y1 < b.y || y0 >= b.y + b.h, what + ": a line goes through a box");
                }
            }
        }
    }

    /** Lines of anything, circles too. */
    static void places(GameTestHelper h) {
        Random random = new Random(7);
        for (int k = 0; k < 150; k++) {
            int n = 1 + random.nextInt(k < 140 ? 25 : 120);
            List<Integer> nodes = IntStream.range(0, n).map(i -> 1000 + i).boxed().toList();
            List<int[]> edges = new ArrayList<>();
            for (int i = 0; i < n * 3 / 2; i++) {
                int a = random.nextInt(n), b = random.nextInt(n);
                if (a != b) edges.add(new int[]{Math.min(a, b), Math.max(a, b)});
            }
            if (k % 3 == 0 && n > 2) edges.add(new int[]{n - 1, 0});
            var told = nodes.stream().filter(i -> i % 5 == 0 && edges.stream().noneMatch(e -> nodes.get(e[0]).equals(i))).toList();   // with words behind them
            Flow<Integer, int[]> flow = new Flow<>(nodes, edges, e -> nodes.get(e[0]), e -> nodes.get(e[1]), new Flow.Look<>() {
                @Override
                public int width(Integer i) {
                    return 60 + i % 5 * 20;
                }

                @Override
                public int height(Integer i) {
                    return 20 + i % 3 * 10;
                }

                @Override
                public int before(Integer i) {
                    return i % 4 * 13;
                }

                @Override
                public int column(Integer i) {
                    return told.contains(i) ? 1 : 0;
                }

                @Override
                public int band(Integer i) {
                    return i % 5 == 0 ? 1 : 0;
                }

                @Override
                public int words(Integer i) {
                    return told.contains(i) ? 20 : 0;
                }
            });
            clear(h, flow, "random " + k, n);
            for (var a : flow.boxes) if (told.contains(a.of)) for (var b : flow.boxes)
                check(h, b.column >= a.column || b.column < a.column - 2 || b.y >= a.y + a.h / 2 + 10 || b.y + b.h <= a.y + a.h / 2 - 10, "the words behind " + a.of + " lie on " + b.of + " in " + k);
            same(h, flow.wires.size() + flow.back.size(), edges.size(), "lines of " + k);
            check(h, k % 3 == 0 || flow.back.isEmpty(), "a line back without a circle");
        }
    }

    static void saved(GameTestHelper h) {
        Trees trees = trees(ELYTRA, 2.5);
        trees.all().getFirst().have.put("t:forge>minecraft:trident", 3);
        trees.machines.put("t:loom", "minecraft:loom|3");
        trees.power.put(EU, "plan:t:turbine|0");
        Trees.Tree first = trees.all().getFirst(), second = new Trees.Tree(t(TRIDENT));
        first.start = new Factory.Start("t:loom>minecraft:elytra", null, null, 2.5);
        first.building = true;
        first.built.put("t:loom>minecraft:elytra|minecraft:loom|3", 1);
        second.start = new Factory.Start(null, null, t(SHELL), 30);
        trees.groups.getFirst().trees.add(second);
        Trees read = Trees.read(JsonParser.parseString(trees.write(h.getLevel().registryAccess()).toString()).getAsJsonObject(), h.getLevel().registryAccess());
        same(h, read.all().getFirst().rate + " " + read.all().getFirst().have + " " + read.machines + " " + read.power, "2.5 {t:forge>minecraft:trident=3} {t:loom=minecraft:loom|3} {EU=plan:t:turbine|0}", "read again");
        Trees.Tree again = read.all().getFirst();
        same(h, again.start + " " + again.building + " " + again.built, first.start + " true " + first.built, "what it starts from and what is built");
        same(h, read.all().get(1).start + " " + read.all().get(1).building, second.start + " false", "what goes in to start from");
        same(h, Sum.exact("1/4") + " " + Sum.exact("0") + " " + Sum.of("1/4"), "0.25 -1.0 1", "small amounts");
    }

    /** A second, a minute or an hour is only how a number is shown. */
    static void times(GameTestHelper h) {
        same(h, n(Factory.Per.SECOND.of(24)) + " " + n(Factory.Per.MINUTE.of(24)) + " " + n(Factory.Per.HOUR.of(24)), "0.4 24 1440", "24 a minute");
        for (Factory.Per p : Factory.Per.values()) {
            check(h, Math.abs(p.minute(p.of(24)) - 24) < 1e-9, p + " and back");
            Trees trees = trees(ELYTRA, 24);
            trees.per = p;
            Trees read = Trees.read(trees.write(h.getLevel().registryAccess()), h.getLevel().registryAccess());
            same(h, read.per + " " + n(read.all().getFirst().rate), p + " 24", "saved");
        }
    }

    /** What a friend gets is the same factory, whatever they chose themselves. */
    static void shared(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        Ways ways = ways(h, "50%");
        Trees mine = trees(ELYTRA, 24);
        Trees.Tree tree = mine.all().getFirst();
        tree.name = "Wings";
        tree.count = 3;
        tree.have.put("t:forge>minecraft:trident", 1);
        tree.building = true;
        tree.built.put("t:loom>minecraft:elytra|minecraft:loom|3", 1);
        mine.pin(tree, true);
        mine.machines.put("t:loom", "minecraft:loom|3");
        mine.machines.put("t:other", "minecraft:stick|1");
        mine.choose(null, t(Items.BOOKSHELF), Trees.NONE);
        mine.choose(null, t(SHELL), Trees.NONE);
        String text = Share.write(mine, List.of(tree), ways, registries);
        check(h, text.matches("vexi1:[A-Za-z0-9_-]+") && Share.isIn("look: " + text + " !"), "the text: " + text);
        Share.Sent sent = Share.read("look: " + text + " !", registries);
        check(h, sent != null && !sent.less() && sent.trees().all().size() == 1, "one tree is read");
        Trees.Tree got = sent.trees().all().getFirst();
        same(h, got.title() + " " + got.count + " " + n(got.rate) + " " + got.have + got.built + got.building + sent.trees().isPinned(got), "Wings 3 24 {}{}falsefalse", "what is the player's own stays out");
        same(h, got.machines + " " + got.ways, "{t:loom=minecraft:loom|3} " + Map.of(t(SHELL), Trees.NONE), "only what has to do with it");
        // the friend likes other machines and recipes: theirs stay, the tree that was sent does too
        Trees friend = trees(ELYTRA, 24);
        friend.machines.put("t:loom", "minecraft:cartography_table|4");
        friend.machines.put("t:forge", "minecraft:anvil|1");
        friend.choose(null, t(TRIDENT), Trees.NONE);
        String before = lines(friend.factory(List.of(friend.all().getFirst()), ways, true));
        Share.settle(sent.trees(), friend, ways);
        friend.groups.getFirst().trees.add(got);
        tree.have.clear();
        same(h, lines(friend.factory(List.of(got), ways, true)), lines(mine.factory(List.of(tree), ways, true)), "the same factory");
        same(h, lines(friend.factory(List.of(friend.all().getFirst()), ways, true)), before, "the friend's own");
        check(h, !Share.isLess(sent, ways), "nothing is missing");
        Trees again = Trees.read(friend.write(registries), registries);
        same(h, lines(again.factory(List.of(again.all().get(1)), ways, true)), lines(mine.factory(List.of(tree), ways, true)), "saved");
        friend.machine("t:loom", "minecraft:cartography_table|4");
        check(h, !got.machines.containsKey("t:loom"), "picked anew it is for all trees");
        // all trees, with their groups
        Trees.Group later = new Trees.Group("Later");
        later.aside = true;
        later.trees.add(new Trees.Tree(t(Items.BOOKSHELF)));
        mine.groups.add(later);
        Share.Sent all = Share.read(Share.write(mine, mine.all(), ways, registries), registries);
        same(h, all.trees().groups.stream().map(g -> g.name + g.aside + g.trees.size()).toList(), List.of("false1", "Latertrue1"), "groups");
        same(h, all.trees().all().getLast().ways, Map.of(t(Items.BOOKSHELF), Trees.NONE), "a choice for all goes along");
        // from a friend with other mods, and what is no tree at all
        got.ways.put(t(TRIDENT), "gone:recipe");
        check(h, Share.isLess(sent, ways), "a recipe that is gone");
        for (String bad : List.of("", "hello", "vexi1:", "vexi1:abc", text.substring(0, text.length() / 2), sent("{}"), sent("[]"), sent("[1]"), sent("[{\"name\":\"\",\"trees\":[]}]"), sent("[".repeat(100000)), sent(" ".repeat(3 << 20) + "[]")))
            check(h, Share.read(bad, registries) == null, "read: " + bad.substring(0, Math.min(40, bad.length())));
        Share.Sent gone = Share.read(sent("[{\"name\":\"\",\"trees\":[{\"thing\":{\"id\":\"gone:thing\"}}]}]"), registries);
        check(h, gone != null && gone.less() && gone.trees().all().isEmpty(), "a tree of a mod that is gone");
    }

    private static String sent(String json) {
        var bytes = new java.io.ByteArrayOutputStream();
        try (var to = new java.util.zip.DeflaterOutputStream(bytes)) {
            to.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return "vexi1:" + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
    }

    private static Map<Item, Upgrade.Slots> fit(int slots) {
        // a sugar makes it twice as fast for four times the power, up to two; a slime ball halves the power; the third fails
        return Map.of(Items.LOOM, new Upgrade.Slots(slots, List.of(Upgrade.of(Items.SUGAR, 2, 4, 16), Upgrade.even(Items.SLIME_BALL, 2, 1, 0.5), Upgrade.of(Items.GUNPOWDER, 1, (w, n) -> {
            throw new IllegalStateException("on purpose, for the test");
        }))));
    }

    static void upgrades(GameTestHelper h) {
        Ways ways = ways(h, "").upgrading(fit(0));
        Trees trees = trees(ELYTRA, 240);
        same(h, lines(factory(trees, ways)), "5 loom 5, 4 damaged_anvil 4, 2 observer 1.5, 5 cauldron 4.8", "none in");
        trees.upgrade("t:loom", Map.of("minecraft:sugar", 2));
        // a loom works four times as fast now, for four times the power each elytra. With all running: 2 x 128 + 4 x 2 = 264 a tick, so 9 that make 32 and 27 that make 10
        Factory f = factory(trees, ways);
        same(h, lines(f), "2 loom 1.25, 4 damaged_anvil 4, 9 observer 5.25, 27 cauldron 16.8", "two sugar");
        same(h, f.lines.getFirst().work.id(), "minecraft:loom|3", "it is still the same machine");
        trees.upgrade("t:loom", Map.of("minecraft:sugar", 1));
        same(h, lines(factory(trees, ways)).split(",")[0], "3 loom 2.5", "one sugar");
        trees.upgrade("t:loom", Map.of("minecraft:sugar", 9, "minecraft:slime_ball", 2, "minecraft:gunpowder", 1, "gone:upgrade", 3));
        f = factory(trees, ways);
        same(h, said(f.lines.getFirst()), "sugar 2, slime_ball 2, gunpowder 1", "never more than fit");
        same(h, n(f.lines.getFirst().work.energy()) + " " + n(f.lines.getFirst().work.ticks()), "400 6.25", "one after the other, and one that fails does nothing");
        // three places for all
        same(h, said(factory(trees, ways(h, "").upgrading(fit(3))).lines.getFirst()), "sugar 2, slime_ball 1", "shared slots");
        // a machine nothing goes into
        trees.machine("t:loom", "minecraft:cartography_table|4");
        same(h, said(factory(trees, ways).lines.getFirst()), "", "another machine");
        // other machines beside the one that is picked are counted with it
        trees.machines.clear();
        trees.upgrade("t:loom", Map.of("minecraft:sugar", 2));
        f = factory(trees, ways);
        Factory.Line loom = f.lines.getFirst();
        same(h, n(f.upgraded(loom.way, loom.way.works().getFirst()).ticks()) + " " + n(f.upgraded(loom.way, loom.way.works().get(1)).ticks()), "6.25 12.5", "what each would do");
        // saved, sent, and what is still to build
        var registries = h.getLevel().registryAccess();
        Trees read = Trees.read(JsonParser.parseString(trees.write(registries).toString()).getAsJsonObject(), registries);
        same(h, lines(factory(read, ways)), lines(f), "saved");
        Share.Sent sent = Share.read(Share.write(trees, trees.all(), ways, registries), registries);
        Trees friend = new Trees();
        friend.upgrade("t:loom", Map.of("minecraft:slime_ball", 1));
        Share.settle(sent.trees(), friend, ways);
        same(h, lines(friend.factory(sent.trees().all(), ways, true)), lines(f), "sent");
        Trees none = trees(ELYTRA, 240);
        sent = Share.read(Share.write(none, none.all(), ways, registries), registries);
        Share.settle(sent.trees(), friend, ways);
        same(h, lines(friend.factory(sent.trees().all(), ways, true)), lines(factory(none, ways)), "sent without any");
        Trees.Group build = trees.build(f, "Factory");
        same(h, build.trees.stream().filter(t -> t.thing.equals(t(Items.SUGAR))).map(t -> t.count).toList(), List.of(4L), "two in each of two looms");
        trees.upgrade("t:loom", Map.of());
        same(h, trees.upgrades + "", "{}", "none again");
    }

    /** A file says what a machine does not use up. */
    static void kept(GameTestHelper h) {
        Machines.Files files = file("{\"machines\": [{\"item\": \"minecraft:loom\", \"tabs\": \"t:loom\", \"keeps\": [\"minecraft:rabbit_hide\", \"minecraft:nautilus_shell\", \"gone:press\"]}]}");
        same(h, all(factory(trees(ELYTRA, 60), ways(h, "")).in), "nautilus_shell 120, rabbit_hide 60", "used up");
        same(h, all(factory(trees(ELYTRA, 60), ways(h, "").keeping(Machines.keeps(files))).in), "nautilus_shell 120", "kept, but only in its own tab");
    }

    private static String said(Factory.Line l) {
        return l.upgrades.entrySet().stream().map(e -> BuiltInRegistries.ITEM.getKey(e.getKey().item().getItem()).getPath() + " " + e.getValue()).collect(Collectors.joining(", "));
    }

    private static Machines.Files file(String... json) {
        Machines.Files files = new Machines.Files();
        for (String j : json) Machines.read(JsonParser.parseString(j).getAsJsonObject(), "a test", files);
        return files;
    }

    private static String works(Map<ResourceLocation, Work.Worker> workers, String kind, int ticks) {
        return Ways.ask(workers.get(ResourceLocation.parse(kind)), ResourceLocation.parse(kind), 0, page(ticks, List.of(in(SHELL, 1)), out(TRIDENT, 1))).stream()
                .map(w -> BuiltInRegistries.ITEM.getKey(w.machine().getItem()).getPath() + "/" + w.tier() + " " + n(w.ticks()) + " " + n(w.energy()) + w.unit()).collect(Collectors.joining(", "));
    }

    static void files(GameTestHelper h) {
        Machines.Files none = new Machines.Files();
        Map<ResourceLocation, ItemStack> stations = Map.of(ResourceLocation.parse("t:press"), new ItemStack(Items.PISTON));
        Machines.Files one = file("""
                {"upgrades": {"minecraft:sugar": {"most": 2, "speed": 4, "power": 16}, "minecraft:slime_ball": {"speed": [1.5, 5], "power": [1, 2]}, "minecraft:clay_ball": {"most": 4, "speed": 3, "even": true}, "gone:upgrade": {}},
                 "machines": [
                  {"item": "minecraft:loom", "tabs": ["t:press", "t:other"], "tier": 2, "ticks": 200, "at_once": 5, "power": 10, "unit": "J", "slots": 3, "upgrades": ["minecraft:sugar", "minecraft:slime_ball", "minecraft:clay_ball", "gone:upgrade"]},
                  {"item": "minecraft:anvil", "tabs": "t:press", "speed": 2, "power": 5},
                  {"item": "minecraft:barrel", "tabs": "t:press"},
                  {"item": "gone:machine", "tabs": "t:press"},
                  {"item": "minecraft:chest", "tabs": "t:press", "ticks": 0},
                  {"item": "minecraft:chest", "tabs": "t:press", "upgrades": ["minecraft:stick"]},
                  {"tabs": "t:press"}]}""");
        var workers = Machines.workers(Map.of(), Map.of(), none, one, stations);
        same(h, works(workers, "t:press", 100), "piston/0 100 0null, barrel/0 100 0null, anvil/1 50 250FE, loom/2 40 400J", "beside the machine that is there");
        same(h, works(workers, "t:other", 0), "loom/2 40 400J", "a page without a time");
        Upgrade.Slots slots = Machines.upgrades(Map.of(), none, one).get(Items.LOOM);
        same(h, slots.slots() + " " + slots.upgrades().stream().map(u -> u.most()).toList(), "3 [2, 2, 4]", "what fits");
        Work loom = work(Items.LOOM, 2, 60, 600, 100);
        same(h, slots.upgrades().stream().map(u -> {
            Work a = u.effect().with(loom, 1), b = u.effect().with(loom, 2);
            return n(a.ticks()) + "/" + n(a.energy()) + "/" + a.fluid().getAmount() + " " + n(b.ticks()) + "/" + n(b.energy()) + "/" + b.fluid().getAmount();
        }).toList(), List.of("30/1200/200 15/2400/400", "40/400/67 12/240/40", "40/400/67 30/300/50"), "what they do");
        // ours, then a plugin, then a file of a pack: the later one knows better
        Machines.Files ours = file("{\"machines\": [{\"item\": \"minecraft:loom\", \"tabs\": \"t:press\", \"ticks\": 10}, {\"item\": \"minecraft:hopper\", \"tabs\": \"t:press\", \"ticks\": 20}]}");
        Work.Worker added = (r, p) -> List.of(work(Items.LOOM, 1, 30, 0, 0)), said = (r, p) -> List.of(work(Items.OBSERVER, 1, 5, 0, 0));
        ResourceLocation press = ResourceLocation.parse("t:press");
        same(h, works(Machines.workers(Map.of(), Map.of(), ours, none, stations), "t:press", 100), "piston/0 100 0null, loom/0 10 0null, hopper/0 20 0null", "ours alone");
        same(h, works(Machines.workers(Map.of(), Map.of(press, List.of(added)), ours, none, stations), "t:press", 100), "piston/0 100 0null, hopper/0 20 0null, loom/1 30 0", "a plugin adds");
        same(h, works(Machines.workers(Map.of(press, said), Map.of(), ours, none, stations), "t:press", 100), "loom/0 10 0null, hopper/0 20 0null, observer/1 5 0", "beside what a plugin says of the tab");
        ResourceLocation own = ResourceLocation.parse("minecraft:press");
        Machines.Files same = file("{\"machines\": [{\"item\": \"minecraft:hopper\", \"tabs\": \"minecraft:press\", \"ticks\": 20}]}");
        same(h, works(Machines.workers(Map.of(own, said), Map.of(), same, none, stations), "minecraft:press", 100), "observer/1 5 0", "a mod about its own tab");
        same(h, works(Machines.workers(Map.of(press, said), Map.of(press, List.of(added)), ours, one, stations), "t:press", 100), "hopper/0 20 0null, barrel/0 100 0null, observer/1 5 0, anvil/1 50 250FE, loom/2 40 400J", "a pack comes last");
        // the same machine in two files
        same(h, works(Machines.workers(Map.of(), Map.of(), none, file("{\"machines\": [{\"item\": \"minecraft:piston\", \"tabs\": \"t:press\", \"ticks\": 10}]}", "{\"machines\": [{\"item\": \"minecraft:piston\", \"tabs\": \"t:press\", \"ticks\": 7}]}"), stations), "t:press", 100), "piston/0 7 0null", "the later file");
    }

    /** Another mod's recipe, as its code has it. */
    private static class Pressing {
        private final int duration = 200;
        public long eu() {
            return 8;
        }
    }

    private record Pressed(Pressing recipe, int energy) {}

    /** Numbers that stand in the recipe, and upgrades that take each other's place. */
    static void named(GameTestHelper h) {
        Machines.Files file = file("""
                {"upgrades": {"minecraft:sugar": {"speed": 2, "place": "a"}, "minecraft:slime_ball": {"speed": 4, "place": "a"}, "minecraft:clay_ball": {"speed": 3}},
                 "machines": [
                  {"item": "minecraft:loom", "tabs": "t:press", "ticks": "recipe.duration", "power": "recipe.eu", "unit": "EU", "at_once": 2, "upgrades": ["minecraft:sugar", "minecraft:slime_ball", "minecraft:clay_ball"]},
                  {"item": "minecraft:anvil", "tabs": "t:press", "energy": "energy"},
                  {"item": "minecraft:barrel", "tabs": "t:press", "ticks": "recipe.nothing"},
                  {"item": "minecraft:chest", "tabs": "t:press", "energy": 5, "power": 5}]}""");
        ResourceLocation press = ResourceLocation.parse("t:press");
        Work.Worker worker = Machines.workers(Map.of(), Map.of(), new Machines.Files(), file, Map.of()).get(press);
        Page page = page(40, List.of(in(SHELL, 1)), out(TRIDENT, 1));
        same(h, Ways.ask(worker, press, new Pressed(new Pressing(), 700), page).stream().map(w -> BuiltInRegistries.ITEM.getKey(w.machine().getItem()).getPath() + " " + n(w.ticks()) + " " + n(w.energy()) + w.unit()).toList(), List.of("loom 100 800EU", "anvil 40 700FE"), "from the recipe");
        same(h, Ways.ask(worker, press, page, page).size(), 0, "a recipe that says nothing");
        Upgrade.Slots slots = Machines.upgrades(Map.of(), new Machines.Files(), file).get(Items.LOOM);
        same(h, Machines.in(Map.of("minecraft:sugar", 1, "minecraft:slime_ball", 1, "minecraft:clay_ball", 1), slots).keySet().stream().map(Machines::id).toList(), List.of("minecraft:sugar", "minecraft:clay_ball"), "one of a place");
        Work own = work(Items.LOOM, 1, 100, 800, 0).upgraded(in -> work(Items.STICK, 9, 100.0 / in.size(), 5, 0));
        Work with = Machines.with(own, Machines.in(Map.of("minecraft:sugar", 1, "minecraft:clay_ball", 1), slots));
        same(h, BuiltInRegistries.ITEM.getKey(with.machine().getItem()).getPath() + " " + with.tier() + " " + n(with.ticks()) + " " + n(with.energy()), "loom 1 50 5", "a machine that works it out itself");
        same(h, n(Machines.with(own, Map.of()).ticks()), "100", "nothing in it");
    }

    private static Slot liquid(Slot.Role role, String name) {
        return liquid(role, name, 100);
    }

    private static Slot liquid(Slot.Role role, String name, int amount) {
        return Slot.stuff(role, com.ak.vexi.api.Stuff.of(ResourceLocation.parse("t:" + name), Component.literal(name), new com.ak.vexi.api.Stuff.Icon.OfItem(ItemStack.EMPTY), "mB"), amount);
    }

    /** Of two ways that are alike the one with the liquid that is made in fewer steps, also if they go round in circles. */
    static void near(GameTestHelper h) {
        Slot.Role in = Slot.Role.IN, out = Slot.Role.OUT;
        Kind<?> mix = kind("t:mix", Items.LOOM,
                page(20, List.of(in(SHELL, 1), liquid(in, "far")), out(TRIDENT, 1)), page(20, List.of(in(SHELL, 1), liquid(in, "near")), out(TRIDENT, 1)), page(20, List.of(in(SHELL, 1), liquid(in, "round")), out(TRIDENT, 1)),
                page(20, List.of(liquid(in, "farther")), liquid(out, "far")), page(20, List.of(liquid(in, "farthest")), liquid(out, "farther")), page(20, List.of(in(Items.COAL, 1)), liquid(out, "farthest")),
                page(20, List.of(liquid(in, "farthest")), liquid(out, "near")),
                page(20, List.of(liquid(in, "round2")), liquid(out, "round")), page(20, List.of(liquid(in, "round")), liquid(out, "round2")));
        Ways ways = new Ways(BookTests.make(h, e -> e.add(mix)), (thing, to) -> java.util.Set.of());
        same(h, ways.usual(t(TRIDENT)).in().get(1).any().getFirst().id().getPath(), "near", "the liquid");
        Kind<?> split = kind("t:split", Items.LOOM, page(20, List.of(in(SHELL, 1)), liquid(out, "second")), page(20, List.of(liquid(in, "from")), liquid(out, "first"), liquid(out, "second")));
        same(h, new Ways(BookTests.make(h, e -> e.add(split)), (thing, to) -> java.util.Set.of()).usual(Thing.of(liquid(in, "second").stuff())).out().size(), 2, "split off");
        same(h, Thing.plain(Component.literal("a").withStyle(net.minecraft.ChatFormatting.RED).append("\u00a75b")).getString() + Thing.plain(Component.literal("a").withStyle(net.minecraft.ChatFormatting.RED)).toFlatList().getFirst().getStyle().getColor(), "abnull", "a name without its colours");
        Kind<?> melt = kind("t:melt", Items.LOOM, page(20, List.of(in(Items.COAL, 1)), liquid(out, "gas", 10)), page(20, List.of(in(Items.CLAY_BALL, 1)), liquid(out, "gas", 80)), page(20, List.of(in(SHELL, 1)), liquid(out, "gas", 400)),
                page(20, List.of(in(Items.COAL, 2)), out(Items.CLAY_BALL, 1)));
        Ways more = new Ways(BookTests.make(h, e -> e.add(melt)), (thing, to) -> java.util.Set.of());
        same(h, more.usual(Thing.of(liquid(in, "gas").stuff())).in().getFirst().any().getFirst().stack.getItem(), Items.CLAY_BALL, "two coal made into something first give 80, not 20, and shells are no coal");
    }

    /** What does not always get used up counts as its average. */
    static void lasting(GameTestHelper h) {
        Page dig = page(20, List.of(in(SHELL, 1).marked(Component.literal("4%"), null), in(Items.CLAY_BALL, 2)), out(TRIDENT, 1));
        Way w = Way.readAny(ResourceLocation.parse("t:dig"), Component.empty(), new ItemStack(Items.OBSERVER), null, dig, List.of());
        same(h, w.in().stream().map(p -> p.count() + " " + n(p.average()) + " " + p.times(1) + " " + p.times(100)).toList(), List.of("1 0.04 1 4", "2 2 2 200"), "what goes in");
    }

    /** Modern Industrialization, and what MI Tweaks makes of it. Worked out by hand from their code. */
    static void industrial(GameTestHelper h) {
        var bronze = new ModernIndustrialization.Machine(Items.LOOM, null, 2, 2, true, false);
        var electric = new ModernIndustrialization.Machine(Items.LOOM, null, 8, 32, false, false);
        var plain = ModernIndustrialization.Rules.NONE;
        var steady = new ModernIndustrialization.Rules(true, 0);
        List<String> all = new ArrayList<>();
        for (long add : new long[]{0, 2, 16, 999_999_999}) for (var rules : List.of(plain, steady)) all.add(n(ModernIndustrialization.work(electric, rules, 8, 200, add).ticks()));
        same(h, all, List.of("50", "200", "48", "160", "34", "67", "1", "1"), "8 EU/t for 200 ticks: warm, and always at its base, with more and more upgrades");
        same(h, n(ModernIndustrialization.work(electric, new ModernIndustrialization.Rules(false, 128), 8, 200, 0).ticks()) + " " + n(ModernIndustrialization.work(electric, new ModernIndustrialization.Rules(true, 128), 8, 200, 0).ticks()), "13 200", "with a better casing");
        same(h, ModernIndustrialization.power(electric, plain, 64, 12800, 0) + " " + ModernIndustrialization.power(electric, steady, 64, 12800, 0) + " " + ModernIndustrialization.power(electric, steady, 64, 12800, 64), "64 64 96", "more than it can take without upgrades");
        Work w = ModernIndustrialization.work(bronze, plain, 2, 200, 0), e = ModernIndustrialization.work(electric, plain, 2, 200, 0);
        same(h, w.tier() + " " + n(w.ticks()) + " " + n(w.energy()) + w.unit() + ", " + e.tier() + " " + n(e.ticks()) + " " + n(e.energy()) + e.unit(), "1 200 0, 3 13 400EU", "with steam and with power");
        // Extended Industrialization's large ones, with the numbers its real machines gave
        var array = new ModernIndustrialization.Machine(Items.LOOM, null, 8, 32, false, true, 64, 1, 13, List.of());
        var furnace = new ModernIndustrialization.Machine(Items.LOOM, null, 8, 32, false, true, 16, 0.75F, 5, List.of());
        all.clear();
        for (long add : new long[]{0, 6, 160, 999_999_999}) for (var rules : List.of(plain, steady)) {
            Work many = ModernIndustrialization.work(array, rules, 8, 200, add), smelt = ModernIndustrialization.work(furnace, rules, 2, 200, add);
            all.add(n(many.ticks() * 64) + "/" + n(smelt.ticks() * 16));
            same(h, n(many.energy()) + " " + n(smelt.energy()), "1600 300", "the power for each");
        }
        same(h, all, List.of("50/13", "200/50", "50/13", "100/29", "47/9", "50/13", "1/1", "50/13"), "many at once: warm, and always at its base, with more and more upgrades");
    }

    /** Recipes of other mods, as far as our files ask for their numbers. */
    private record Asked(long energy, int cookTime, int processingTime, long getScaledEnergy) {}

    /** What a file of ours says of one machine: its time and energy, then those with upgrades in it. In: "speed_card 4, other". */
    private static String ours(GameTestHelper h, String mod, String tab, String machine, String... in) {
        String text;
        try (var stream = FactoryTests.class.getResourceAsStream("/assets/vexi/vexi_machines/" + mod + ".json")) {
            text = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        var json = JsonParser.parseString(text).getAsJsonObject();
        // the mods are not here, so things of the game stand in for theirs
        var game = BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR).iterator();
        Map<String, String> as = new HashMap<>();
        java.util.function.UnaryOperator<String> name = id -> as.computeIfAbsent(id, k -> BuiltInRegistries.ITEM.getKey(game.next()).toString());
        var ups = new com.google.gson.JsonObject();
        if (json.has("upgrades")) json.getAsJsonObject("upgrades").entrySet().forEach(e -> ups.add(name.apply(e.getKey()), e.getValue()));
        json.add("upgrades", ups);
        for (var e : json.getAsJsonArray("machines")) {
            var m = e.getAsJsonObject();
            m.addProperty("item", name.apply(m.get("item").getAsString()));
            for (String list : List.of("upgrades", "keeps")) if (m.has(list)) {
                var all = new com.google.gson.JsonArray();
                m.getAsJsonArray(list).forEach(u -> all.add(name.apply(u.getAsString())));
                m.add(list, all);
            }
        }
        Machines.Files file = file(json.toString());
        var upgrades = Machines.upgrades(Map.of(), file, new Machines.Files());
        long some = json.getAsJsonArray("machines").asList().stream().filter(m -> m.getAsJsonObject().has("upgrades")).count();
        same(h, (long) upgrades.size(), some, "every machine of " + mod + " is read");
        ResourceLocation kind = ResourceLocation.parse(tab);
        var works = Ways.ask(Machines.workers(Map.of(), Map.of(), file, new Machines.Files(), Map.of()).get(kind), kind, new Asked(1600, 200, 200, 300000), page(0, List.of(in(SHELL, 1)), out(TRIDENT, 1)));
        String is = as.get(machine);
        Work work = works.stream().filter(w -> BuiltInRegistries.ITEM.getKey(w.machine().getItem()).toString().equals(is)).findFirst().orElseThrow(() -> new IllegalStateException(machine + " makes nothing"));
        List<String> said = new ArrayList<>(List.of(n(work.ticks()) + " " + Math.round(work.energy())));
        for (String with : in) {
            Map<String, Integer> put = new HashMap<>();
            for (String one : with.split(", ")) put.put(as.get(one.split(" ")[0]), one.contains(" ") ? Integer.parseInt(one.split(" ")[1]) : 1);
            Work w = Machines.with(work, Machines.in(put, upgrades.get(work.machine().getItem())));
            said.add(n(w.ticks()) + " " + Math.round(w.energy()));
        }
        return String.join(", ", said) + " " + work.unit();
    }

    /** The files for other mods that lie in VEXI, against what their real machines did. */
    static void ours(GameTestHelper h) {
        String speed = "mekanism:upgrade_speed 8", card = "ae2:speed_card ";
        same(h, ours(h, "mekanism", "mekanism:enriching", "mekanism:enrichment_chamber", speed, speed + ", mekanism:upgrade_energy 8"), "200 10000, 20 100000, 20 10000 J", "an enrichment chamber");
        same(h, ours(h, "mekanism", "mekanism:enriching", "mekanism:ultimate_enriching_factory"), "22.222 10000 J", "a factory");
        same(h, ours(h, "ae2", "ae2:inscriber", "ae2:inscriber", card + 1, card + 2, card + 3, card + 4).replaceAll(" \\d+(?=,| AE)", ""), "117, 83.002, 57.001, 37, 21 AE", "an inscriber");
        same(h, ours(h, "ae2", "ae2:inscriber", "extendedae:ex_inscriber").split(" ")[0], "29.25", "an extended inscriber");
        same(h, ours(h, "extendedae", "extendedae:circuit_cutter", "extendedae:circuit_cutter", card + 1, card + 2, card + 3, card + 4), "101 ENERGY, 68 ENERGY, 41 ENERGY, 21 ENERGY, 5 ENERGY AE".replace("ENERGY", "2000"), "a circuit cutter");
        same(h, ours(h, "advanced_ae", "advanced_ae:react", "advanced_ae:reaction_chamber", card + 1, card + 2, card + 3, card + 4), "100 1600, 67 1600, 40 1600, 20 1600, 4 1600 AE", "a reaction chamber");
        same(h, ours(h, "farmersdelight", "farmersdelight:cooking", "farmersdelight:cooking_pot"), "200 0 ", "a cooking pot");
        List<String> rods = new ArrayList<>();
        for (String rod : List.of("starter", "basic", "hardened", "blazing", "niotic", "spirited", "nitro")) rods.add(ours(h, "powah", "powah:energizing", "powah:energizing_rod_" + rod).split(" ")[0]);
        same(h, rods, List.of("3000", "750", "300", "75", "30", "8", "2"), "energizing rods");
        String of = "industrialforegoing:", s1 = of + "speed_addon_tier_1", s2 = of + "speed_addon_tier_2", e1 = of + "efficiency_addon_tier_1", e2 = of + "efficiency_addon_tier_2", p2 = of + "processing_addon_tier_2";
        same(h, ours(h, "industrialforegoing", of + "dummy/latex_processing", of + "latex_processing_unit", s1, s2, e1, e2, s2 + ", " + e2, s2 + ", " + e2 + ", " + p2), "100 2000, 50 1000, 34 680, 90 1800, 80 1600, 27 540, 9 180 FE", "a latex processing unit");
        same(h, ours(h, "industrialforegoing", of + "dissolution", of + "dissolution_chamber", s1, s2, e1, e2, s2 + ", " + e2, p2), "200 18000, 100 9000, 67 6030, 180 16200, 160 14400, 54 4860, 66.667 6000 FE", "a dissolution chamber");
    }

    /** Create's machines at 16 to 256 turns a minute, against what the real ones did. */
    static void create(GameTestHelper h) {
        Map<Create.Does, Integer> takes = new java.util.LinkedHashMap<>();
        takes.put(Create.Does.MILL, 50);
        takes.put(Create.Does.CRUSH, 250);
        takes.put(Create.Does.PRESS, 0);
        takes.put(Create.Does.PACK, 0);
        takes.put(Create.Does.MIX, 0);
        takes.put(Create.Does.SAW, 50);
        takes.put(Create.Does.DEPLOY, 0);
        takes.put(Create.Does.FILL, 0);
        List<String> all = new ArrayList<>();
        takes.forEach((does, duration) -> all.add(java.util.Arrays.stream(new int[]{16, 32, 64, 128, 256}).mapToObj(rpm -> Create.ticks(does, rpm, duration)).filter(n -> !Double.isNaN(n)).map(FactoryTests::n).collect(Collectors.joining(" "))));
        same(h, all, List.of("51 26 14 8 5", "13", "123 63 33 19 13", "122 62 32 18 10", "62 47 32 17", "66 50 25 13 7", "66 34 18 14 12", "25"), "ticks for one");
        same(h, n(Create.ticks(Create.Does.MILL, 64, 150)) + " " + n(Create.ticks(Create.Does.MIX, 64, 200)), "39 92", "other recipes");
        same(h, Double.isNaN(Create.ticks(Create.Does.MILL, 64, Double.NaN)) + " " + n(Create.ticks(Create.Does.MIX, 64, Double.NaN)), "true 47", "a recipe that does not say");
    }

    /** Another mod's recipe after an update: a number is called something else, is no number any more, or its method fails. */
    private static final class Changed {
        public double endless() {
            return Double.POSITIVE_INFINITY;
        }

        public String word() {
            return "40";
        }

        public int fails() {
            throw new NoSuchMethodError("on purpose, for the test");
        }

        public int time() {
            return 40;
        }
    }

    /** Whatever another mod changed: a machine without a count at worst, and all others as before. */
    static void changed(GameTestHelper h) {
        ResourceLocation press = ResourceLocation.parse("t:press");
        Page page = page(40, List.of(in(SHELL, 1)), out(TRIDENT, 1));
        for (String ticks : List.of("gone", "endless", "word", "fails", "time.deeper")) {
            for (String of : List.of("\"ticks\": \"" + ticks + "\"", "\"power\": \"" + ticks + "\"", "\"energy\": \"" + ticks + "\"", "\"whole\": true, \"ticks\": \"" + ticks + "\"")) {
                Work.Worker worker = Machines.workers(Map.of(), Map.of(), new Machines.Files(), file("{\"machines\": [{\"item\": \"minecraft:loom\", \"tabs\": \"t:press\", " + of + "}]}"), Map.of()).get(press);
                same(h, Ways.ask(worker, press, new Changed(), page).size(), 0, of);
            }
        }
        same(h, Ways.ask((r, p) -> {
            throw new NoClassDefFoundError("on purpose, for the test");
        }, press, new Changed(), page).size(), 0, "a class that is gone");
        // upgrades that fail or say nonsense do nothing, the others still count
        Work loom = work(Items.LOOM, 1, 60, 600, 0);
        Upgrade good = Upgrade.of(Items.SUGAR, 2, 4, 1);
        List<Upgrade.Effect> bad = List.of((w, n) -> {
            throw new NoSuchMethodError("on purpose, for the test");
        }, (w, n) -> {
            throw new ClassCastException("on purpose, for the test");
        }, (w, n) -> null, (w, n) -> w.with(Double.NaN, 1), (w, n) -> w.with(0, 1), (w, n) -> w.with(1, Double.POSITIVE_INFINITY), (w, n) -> w.with(-1, -1));
        for (int i = 0; i < bad.size(); i++) {
            Upgrade broken = Upgrade.of(Items.GUNPOWDER, 1, bad.get(i));
            Map<Upgrade, Integer> in = new java.util.LinkedHashMap<>();
            in.put(broken, 1);
            in.put(good, 2);
            Work w = Machines.with(loom, in);
            same(h, n(w.ticks()) + " " + n(w.energy()), "15 150", "beside broken upgrade " + i);
            Upgrade.Effect effect = bad.get(i);
            w = Machines.with(loom.upgraded(all -> effect.with(loom, 1)), in);
            same(h, n(w.ticks()) + " " + n(w.energy()), "60 600", "a machine that works it out itself, " + i);
        }
        // a file about an upgrade that is gone, or that says too little
        Machines.Files file = file("""
                {"upgrades": {"minecraft:sugar": {"speed": 2}, "minecraft:gone": {"speed": 2}, "minecraft:stick": {"most": 3, "at_once": [2, 3]}, "minecraft:clay_ball": {"at_once": [2, 3]}},
                 "machines": [
                  {"item": "minecraft:loom", "tabs": "t:press", "whole": true, "ticks": 25, "power": 10, "at_once": 2, "upgrades": ["minecraft:sugar", "minecraft:gone", "minecraft:clay_ball"]},
                  {"item": "minecraft:anvil", "tabs": "t:press", "upgrades": ["minecraft:stick"]}]}""");
        Upgrade.Slots slots = Machines.upgrades(Map.of(), new Machines.Files(), file).get(Items.LOOM);
        same(h, slots.upgrades().stream().map(Machines::id).toList(), List.of("minecraft:sugar", "minecraft:clay_ball"), "the rest is there");
        List<Work> works = Ways.ask(Machines.workers(Map.of(), Map.of(), new Machines.Files(), file, Map.of()).get(press), press, new Changed(), page);
        same(h, works.size(), 1, "the machine that says too little is left out");
        // 25 ticks, twice as fast 12.5, so 13, for two at once; then twice and three times as many
        Work w = Machines.with(works.getFirst(), Machines.in(Map.of("minecraft:sugar", 1), slots)), more = Machines.with(works.getFirst(), Machines.in(Map.of("minecraft:sugar", 1, "minecraft:clay_ball", 2), slots));
        same(h, n(w.ticks()) + " " + n(w.energy()) + ", " + n(more.ticks()) + " " + n(more.energy()), "6.5 65, 2.167 21.667", "whole ticks, then shared by all it makes");
        // and all of it in a factory
        Ways ways = ways(h, "").upgrading(Map.of(Items.LOOM, new Upgrade.Slots(0, List.of(Upgrade.of(Items.GUNPOWDER, 1, bad.getFirst())))));
        Trees trees = trees(ELYTRA, 240);
        trees.upgrade("t:loom", Map.of("minecraft:gunpowder", 1));
        same(h, lines(factory(trees, ways)), lines(factory(trees(ELYTRA, 240), ways(h, ""))), "a factory with a broken upgrade");
    }
}
