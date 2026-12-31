package com.ak.vexi.tree;

import com.ak.vexi.api.Ask;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.Upgrade;
import com.ak.vexi.api.Work;
import com.ak.vexi.book.Book;
import com.ak.vexi.Viewer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Every way to make a thing, and which one a tree takes if nobody chose. Kept as long as the book is the same. Asked on the game's thread,
 * as other mods may add to it.
 */
public final class Ways {
    /** Ways the book does not have. Returns the recipes of the book that are not to be shown. */
    public interface More {
        Set<ResourceLocation> add(Thing thing, Taker to);
    }

    /** Where a way of the book stands in it. */
    public record Place(Book book, int recipe) {}

    /** Takes a page, if it makes the thing. from: what {@link #from} answers for it. */
    public interface Taker {
        /** recipe: the one the page shows, or null if nobody knows. */
        void take(ResourceLocation kind, Component title, ItemStack station, @Nullable ResourceLocation key, Page page, @Nullable Object recipe, Object from);
    }

    /** More of one kind for one thing nobody chooses from. */
    private static final int MOST = 300;
    /** Liquids looked at to tell how far one is, and what stands for too far. */
    private static final int MOST_LIQUIDS = 200, FAR = 1000;
    /** So many things are looked at to see whether a way leads back. */
    private static final int MOST_ROUND = 12;
    /** What comes from the world or stands for it: a tree ends there, unless the player goes on. Few pack makers would want more, and a click changes it. */
    private static final List<TagKey<Item>> GATHERED = Stream.of("forge:ingots", "forge:gems", "forge:raw_materials", "forge:ores", "forge:cobblestone", "forge:stone", "forge:sand", "forge:gravel", "forge:netherrack", "forge:end_stones", "forge:obsidian",
            "forge:leather", "forge:string", "forge:feathers", "forge:bones", "forge:slimeballs", "forge:gunpowder", "forge:ender_pearls", "forge:nether_stars", "forge:rods/blaze", "forge:dusts/redstone", "forge:dusts/glowstone", "forge:crops", "forge:seeds", "forge:eggs",
            "forge:mushrooms", "minecraft:logs", "minecraft:coals", "minecraft:wool", "minecraft:flowers", "minecraft:dirt").map(id -> TagKey.create(Registries.ITEM, new ResourceLocation(id))).toList();

    /** What is gathered in a tree, but does not lie around. */
    private static final TagKey<Item> INGOTS = TagKey.create(Registries.ITEM, new ResourceLocation("forge:ingots")), STONES = TagKey.create(Registries.ITEM, new ResourceLocation("forge:stone")), RAW = TagKey.create(Registries.ITEM, new ResourceLocation("forge:raw_materials"));

    /** Tabs of other viewers that tell something else than how to make a thing: texts, what is mended or enchanted, where it is found or bought. */
    private static final Set<String> NONE = Set.of("jei", "jeresources", "jei_biome", "minecraft:anvil", "vexi:about",
            "industrialforegoing:machine_produce", "industrialforegoing:fluid_extractor");   // the machine stays, and a log gives latex many times
    /** Machines nobody means unless they say so, as they make what the world gives as well, or take finished things apart. */
    private static final Set<String> SELDOM = Set.of("minecraft:compostable", "hostilenetworks:loot_fabricator", "hostilenetworks:sim_chamber", "twilightforest:uncrafting", "apotheosis:salvaging",
            "occultism:miner", "mekanism:nucleosynthesizing");
    /** Recipes few mean, though what goes in is only gathered: most have wood, not bamboo. */
    private static final Set<String> RARE = Set.of("minecraft:crafting|minecraft:stick_from_bamboo_item");

    private final Book book;
    private final More more;
    private final Map<Thing, List<Way>> found = new HashMap<>();
    /** Kinds only another mod's viewer pages have: what the book has comes first, as more is known about it. */
    private final Set<ResourceLocation> foreign = new HashSet<>();
    private final Map<Way, Object> from = new IdentityHashMap<>();
    private final Map<Thing, String> usual = new HashMap<>();
    private final Map<Thing, String> machine = new HashMap<>();
    private final Map<Thing, String> further = new HashMap<>(), apart = new HashMap<>();
    private final Map<Thing, Integer> far = new HashMap<>();
    private Map<Item, List<ItemStack>> builds = Map.of();
    /** Kinds whose machines failed to say it, told once. */
    private static final Set<ResourceLocation> SILENT = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private Map<ResourceLocation, Work.Worker> workers = Map.of();
    private Map<Item, Upgrade.Slots> upgrades = Map.of();
    private Map<ResourceLocation, Set<Item>> keeps = Map.of();
    /** What only the planner knows, read. */
    private List<Way> planned = List.of();
    /** Of the game's, how many a machine does at once. */
    private static final Map<String, Integer> AT_ONCE = Map.of("minecraft:brewing", 3, "minecraft:campfire_cooking", 4);

    public Ways(Book book, More more) {
        this.book = book;
        this.more = more;
    }

    /** What multiblocks take besides their controller, by it. */
    public Ways building(Map<Item, List<ItemStack>> builds) {
        this.builds = builds;
        return this;
    }

    /** How fast machines are, by the kind they do, and ways only the factory planner knows. */
    public Ways working(Map<ResourceLocation, Work.Worker> workers, List<Kind<?>> planned) {
        this.workers = workers;
        List<Way> all = new ArrayList<>();
        for (Kind<?> k : planned) plan(k, all);
        this.planned = all;
        return this;
    }

    private <R> void plan(Kind<R> k, List<Way> to) {
        ItemStack station = k.stations().isEmpty() ? k.icon() : k.stations().get(0);
        int n = 0;
        for (R recipe : k.recipes()) {
            try {
                Page p = k.page().apply(recipe);
                Way w = Way.readAny(k.id(), k.title(), station, null, p, works(k.id(), station, recipe, p));
                if (w != null) to.add(w.named("plan:" + k.id() + "|" + n));
            } catch (RuntimeException | LinkageError e) {
                Viewer.LOG.warn("A way of {} can not be planned with", k.id(), e);
            }
            n++;
        }
    }

    private List<Work> works(ResourceLocation kind, ItemStack station, Object recipe, Page page) {
        Work.Worker worker = workers.get(kind);
        return worker == null ? plain(kind, station, page) : ask(worker, kind, recipe, page);
    }

    /** Where nobody says how fast its machines are: the time on the page. */
    static List<Work> plain(ResourceLocation kind, ItemStack station, Page page) {
        return page.ticks() <= 0 || station.isEmpty() ? List.of() : List.of(Work.timed(station, page.ticks() / (double) AT_ONCE.getOrDefault(kind.toString(), 1)));
    }

    /** What goes into machines, by the machine. */
    public Ways upgrading(Map<Item, Upgrade.Slots> upgrades) {
        this.upgrades = upgrades;
        return this;
    }

    /** What the machines of a kind do not use up. */
    public Ways keeping(Map<ResourceLocation, Set<Item>> keeps) {
        this.keeps = keeps;
        return this;
    }

    private Page kept(ResourceLocation kind, Page page) {
        Set<Item> items = keeps.get(kind);
        if (items == null || page.slots().stream().noneMatch(s -> isKept(s, items))) return page;
        List<Slot> slots = page.slots().stream().map(s -> !isKept(s, items) ? s : new Slot(s.x(), s.y(), Slot.Role.KEPT, s.items(), s.fluid(), s.stuff(), s.amount(), s.big(), s.mark(), s.note(), s.instead(), s.bare())).toList();
        return new Page(page.width(), page.height(), slots, -1, 0, page.ticks(), null, List.of());
    }

    private static boolean isKept(Slot s, Set<Item> items) {
        return s.role() == Slot.Role.IN && !s.items().isEmpty() && s.items().stream().allMatch(i -> items.contains(i.getItem()));
    }

    /** What goes into a machine, or null. */
    public Upgrade.@Nullable Slots upgrades(Work work) {
        return upgrades.get(work.machine().getItem());
    }

    /** What a mod says about its machines, the first a player has first; none if it can not say. */
    public static List<Work> ask(Work.Worker worker, ResourceLocation kind, Object recipe, Page page) {
        try {
            List<Work> all = worker.of(recipe, page);
            return all == null ? List.of() : all.stream().filter(w -> Double.isFinite(w.ticks()) && Double.isFinite(w.energy())).sorted(Comparator.comparingInt(Work::tier)).toList();
        } catch (RuntimeException | LinkageError e) {
            if (SILENT.add(kind)) Viewer.LOG.warn("The machines of {} can not say how fast they are", kind, e);
            return List.of();
        }
    }

    /** What only the planner knows that makes this, the usual one first. */
    public List<Way> planned(Thing thing) {
        return planned.stream().filter(w -> w.average(thing) > 0).toList();
    }

    /** What makes energy of this unit, the usual one first. */
    public List<Way> power(String unit) {
        return planned.stream().filter(w -> w.works().stream().anyMatch(k -> k.energy() < 0 && unit.equals(k.unit()))).toList();
    }

    /** The blocks one multiblock takes besides this, its controller; none if it is no controller. */
    public List<Plan.Goal> build(Thing thing) {
        if (thing.isFluid()) return List.of();
        return builds.getOrDefault(thing.stack.getItem(), List.of()).stream().map(s -> new Plan.Goal(Thing.of(s), s.getCount())).toList();
    }

    /** All of them, those of the book first. */
    public List<Way> of(Thing thing) {
        List<Way> all = found.get(thing);
        if (all == null) found.put(thing, all = List.copyOf(find(thing)));   // not computeIfAbsent: another mod's code may ask again
        return all;
    }

    private List<Way> find(Thing thing) {
        List<Way> all = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        Taker to = (kind, title, station, key, said, recipe, origin) -> {
            Page page = kept(kind, said);
            Way w = Way.read(kind, title, station, key, page, works(kind, station, recipe == null ? page : recipe, page));
            if (w == null || w.makes(thing) <= 0 || w.in().stream().anyMatch(p -> !p.kept() && p.any().stream().allMatch(t -> thing.takes(t) || t.equals(thing)))) return;   // more of it from itself, or mended: no way to have one
            String id = w.id();
            for (int n = 2; !ids.add(id); n++) id = w.id() + "|" + n;   // one recipe may show itself in several ways
            if (!id.equals(w.id())) w = w.named(id);
            all.add(w);
            from.put(w, origin);
        };
        Set<ResourceLocation> hidden = Set.of();
        List<Way> others = new ArrayList<>();
        try {
            hidden = more.add(thing, to);
        } catch (RuntimeException | LinkageError e) {
            Viewer.LOG.error("Other mods' ways to make {} could not be looked up", thing, e);
        }
        others.addAll(all);
        others.stream().map(Way::kind).filter(k -> book.kinds().stream().noneMatch(b -> b.id().equals(k))).forEach(foreign::add);
        all.clear();
        for (Book.Tab t : book.recipes(thing.ask())) {
            Kind<?> k = t.kind();
            ItemStack station = k.stations().isEmpty() ? k.icon() : k.stations().get(0);
            int n = 0;
            for (int r : t.recipes()) {
                if (n++ >= MOST) break;
                Page p = book.page(r);
                ResourceLocation key = book.key(r);
                if (p != null && !book.isGone(r, hidden)) to.take(k.id(), k.title(), station, key == null ? null : key, p, book.recipe(r), new Place(book, r));
            }
        }
        all.addAll(others);
        return all;
    }

    public @Nullable Way byId(Thing thing, String id) {
        String shown = book.shown(id);
        for (Way w : of(thing)) if (w.id().equals(shown)) return w;
        return null;
    }

    /** Where a way of {@link #of} was found: a {@link Place}, or what gave it said. Null for one of older {@link Ways}. */
    public @Nullable Object from(Way way) {
        return from.get(way);
    }

    /** Whether only another mod's viewer pages have it. */
    public boolean isForeign(ResourceLocation kind) {
        return foreign.contains(kind);
    }

    public static boolean isNone(ResourceLocation kind) {
        return NONE.contains(kind.getNamespace()) || NONE.contains(kind.toString());
    }

    public static boolean isGathered(Thing thing) {
        if (thing.isFluid()) return thing.fluid.isSame(Fluids.WATER) || thing.fluid.isSame(Fluids.LAVA);
        for (TagKey<Item> t : GATHERED) if (thing.stack.is(t)) return true;
        return false;
    }

    /** The way taken if nobody chose, or null to stop there. */
    public @Nullable Way usual(Thing thing) {
        String id = usual.get(thing);
        if (id == null) {
            Way w = isGathered(thing) ? null : best(thing, false);
            usual.put(thing, id = w == null ? "" : w.id());
        }
        return id.isEmpty() ? null : byId(thing, id);
    }

    /** How a player comes to an ingot or a stone, where a tree ends: from the raw metal if there is any. null for what the world has itself. */
    public @Nullable Way further(Thing thing) {
        if (thing.isFluid() || !thing.stack.is(INGOTS) && !thing.stack.is(STONES)) return null;
        String id = further.get(thing);
        if (id == null) {
            Way way = null;
            for (Way w : of(thing)) {
                if (!fits(thing, w, false) || w.in().stream().anyMatch(p -> !p.kept() && p.any().stream().noneMatch(t -> !t.isFluid() && t.stack.is(RAW)))) continue;
                if (way == null || w.kind().getPath().equals("smelting") && !way.kind().getPath().equals("smelting")) way = w;
            }
            if (way == null) way = best(thing, false);
            if (way != null && !thing.stack.is(INGOTS) && way.in().stream().filter(p -> !p.kept()).count() != 1) way = null;   // andesite is dug up, not mixed
            further.put(thing, id = way == null ? "" : way.id());
        }
        return id.isEmpty() ? null : byId(thing, id);
    }

    /** The usual way where ingots are made too: not from an ingot that is itself made of this, as a dust and its ingot are. */
    public @Nullable Way apart(Thing thing) {
        String id = apart.get(thing);
        if (id == null) {
            Way way = usual(thing);
            if (way != null && leadsBack(thing, way)) {
                Set<Way> not = new HashSet<>(Set.of(way));
                way = best(thing, false, not);
                while (way != null && (not.contains(way) || leadsBack(thing, way))) way = not.add(way) ? best(thing, false, not) : null;
            }
            apart.put(thing, id = way == null ? "" : way.id());
        }
        return id.isEmpty() ? null : byId(thing, id);
    }

    /** Whether making what goes in takes the thing itself. */
    private boolean leadsBack(Thing thing, Way w) {
        Set<Thing> seen = new HashSet<>();
        ArrayDeque<Way> todo = new ArrayDeque<>(List.of(w));
        while (!todo.isEmpty() && seen.size() < MOST_ROUND) {
            Way next = todo.poll();
            for (Way.Part p : next.in()) {
                if (p.kept()) continue;
                if (next != w && goesIn(thing, p)) return true;
                Thing from = first(p, thing);
                if (from.isFluid() || !seen.add(from)) continue;
                Way its = isGathered(from) ? further(from) : usual(from);
                if (its != null) todo.add(its);
            }
        }
        return false;
    }

    /** The same for a factory: a machine comes before the hand, if one makes it as well. */
    public @Nullable Way machine(Thing thing) {
        Way usual = usual(thing);
        if (usual == null || !usual.works().isEmpty()) return usual;
        String id = machine.get(thing);
        if (id == null) {
            Way w = best(thing, true);
            machine.put(thing, id = w == null ? usual.id() : w.id());
        }
        return byId(thing, id);
    }

    /** New before dyed over, of the book before other mods' pages, from what is gathered before what is made first, without a tool before with one, from few things before many, from a liquid that is near before one that takes many steps; else the first. timed: only a machine of the book that is there to make it. */
    private @Nullable Way best(Thing thing, boolean timed) {
        Set<Way> round = new HashSet<>();
        Way best = best(thing, timed, round);
        while (best != null && round.size() < MOST_ROUND && rounds(thing, best) && round.add(best)) best = best(thing, timed, round);
        return best;
    }

    /** round: ways that lead back to the thing, only taken if there is no other. */
    private @Nullable Way best(Thing thing, boolean timed, Set<Way> round) {
        Way best = null;
        int least = timed ? 1000 : Integer.MAX_VALUE, near = -1;
        for (Way w : of(thing)) {
            if (!fits(thing, w, timed)) continue;
            int parts = 0, made = 0, kept = 0;
            for (Way.Part p : w.in()) {
                if (p.kept()) kept = 1;
                else if (!p.any().get(0).isFluid()) {   // what a machine runs on should not make one use a hammer
                    parts++;
                    if (!isGathered(first(p, thing))) made = 1;
                }
            }
            int cost = (turns(thing, w) || round.contains(w) ? 2000 : 0) + (foreign.contains(w.kind()) ? 400 : 0) + (thing.stuff != null || thing.madeAs(w.out().get(0).thing()) ? 0 : 1000)   // a gas split off is no by-product
                     + made * 500 + (RARE.contains(w.id()) ? 600 : 0) + kept * 100 + Math.min(parts, 99);
            if (cost < least) {
                least = cost;
                best = w;
                near = -1;
            } else if (best != null && cost == least) {
                if (near < 0) near = far(best, thing);
                int now = near == 0 ? 0 : far(w, thing);
                if (now > near || now == near && !(thing.isFluid() && each(w, thing) > each(best, thing))) continue;
                near = now;
                best = w;
            }
        }
        return best == null || !thing.isFluid() ? best : richer(best, thing, timed);
    }

    /** Whether it may be picked by itself. */
    private boolean fits(Thing thing, Way w, boolean timed) {
        return !(!w.isSure(thing) || SELDOM.contains(w.kind().toString()) || timed && (w.works().isEmpty() || foreign.contains(w.kind()) && !workers.containsKey(w.kind())) || circles(thing, w));
    }

    /** A liquid or gas of the same item, but made into something first that gives more of it, as Mekanism's enriched redstone does. */
    private Way richer(Way best, Thing made, boolean timed) {
        Way.Part from = only(best);
        if (from == null) return best;
        double most = each(best, made);
        Way rich = best;
        for (Way w : of(made)) {
            Way.Part between = w == best || !fits(made, w, timed) ? null : only(w);
            if (between == null) continue;
            Thing step = first(between, made);
            for (Way u : of(step)) {
                Way.Part again = !u.isSure(step) || SELDOM.contains(u.kind().toString()) ? null : only(u);
                if (again == null || !goesIn(first(from, made), again)) continue;
                double now = each(w, made) * u.makes(step) / again.average();
                if (now <= most) continue;
                most = now;
                rich = w;
            }
        }
        return rich;
    }

    /** The one item that goes in, null if more goes in than that. */
    private static Way.@Nullable Part only(Way w) {
        Way.Part one = null;
        for (Way.Part p : w.in()) {
            if (p.kept()) continue;
            if (one != null || p.any().get(0).isFluid()) return null;
            one = p;
        }
        return one;
    }

    /** How much of a liquid or gas an item gives: a way that gives more wastes less. */
    private static double each(Way w, Thing made) {
        double items = 0;
        for (Way.Part p : w.in()) if (!p.kept() && !p.any().get(0).isFluid()) items += p.average();
        return items == 0 ? 0 : w.makes(made) / items;
    }

    /** How many steps the liquids take that go in, the longest of them. */
    private int far(Way w, Thing made) {
        int most = 0;
        for (Thing t : liquids(w, made)) most = Math.max(most, far(t));
        return most;
    }

    private static List<Thing> liquids(Way w, Thing made) {
        List<Thing> all = new ArrayList<>();
        for (Way.Part p : w.in()) if (!p.kept() && p.any().get(0).isFluid()) all.add(first(p, made));
        return all;
    }

    /** How many steps it takes at least to make a liquid of things that are none. All that lead to it are worked out together, as they may go round in circles. */
    private int far(Thing liquid) {
        Integer known = far.get(liquid);
        if (known != null) return known;
        Map<Thing, List<List<Thing>>> all = new LinkedHashMap<>();
        ArrayDeque<Thing> todo = new ArrayDeque<>(List.of(liquid));
        while (!todo.isEmpty()) {
            Thing t = todo.poll();
            if (far.containsKey(t) || all.containsKey(t)) continue;
            if (all.size() >= MOST_LIQUIDS) {
                far.put(t, FAR);
                continue;
            }
            List<List<Thing>> from = new ArrayList<>();
            if (!isGathered(t)) for (Way w : of(t)) {
                if (!w.isSure(t) || SELDOM.contains(w.kind().toString()) || w.in().stream().anyMatch(p -> !p.kept() && p.any().stream().anyMatch(i -> holds(i, t)))) continue;
                List<Thing> in = liquids(w, t);
                from.add(in);
                todo.addAll(in);
            }
            all.put(t, from);
        }
        all.forEach((t, from) -> far.put(t, from.isEmpty() ? 0 : FAR));
        for (boolean again = true; again; ) {
            again = false;
            for (var e : all.entrySet()) for (List<Thing> in : e.getValue()) {
                int steps = 1;
                for (Thing t : in) steps = Math.max(steps, 1 + far.get(t));
                if (steps < far.get(e.getKey())) {
                    far.put(e.getKey(), steps);
                    again = true;
                }
            }
        }
        return far.get(liquid);
    }

    /** Whether the thing must be there already: made from itself, from a block of it, from a bucket of it. */
    private boolean circles(Thing thing, Way w) {
        int used = 0;
        for (Way.Part p : w.in()) {
            if (p.kept()) {
                if (p.any().stream().allMatch(thing::takes)) return true;   // a dye that is only copied
                continue;
            }
            used++;
            for (Thing t : p.any()) if (thing.takes(t) || t.takes(thing) || thing.isFluid() && holds(t, thing)) return true;
        }
        for (Way.Part p : w.in()) {
            Thing from = first(p, thing);
            if (p.kept() || isGathered(from)) continue;
            List<Way> back = of(from);
            // unpacked: it is made from nothing but this, not from an ore as well. Or it can not be had without this, as a honey block without honey
            if (used == 1 && back.stream().anyMatch(b -> b.in().stream().allMatch(q -> q.kept() || goesIn(thing, q))) && back.stream().noneMatch(b -> isGathered(from, b) && b.in().stream().noneMatch(q -> goesIn(thing, q))) || !back.isEmpty() && back.stream().allMatch(b -> b.in().stream().anyMatch(q -> !q.kept() && goesIn(thing, q)))) return true;
        }
        return false;
    }

    /** Whether all that goes in is gathered. */
    private static boolean isGathered(Thing made, Way w) {
        return w.isSure(made) && !SELDOM.contains(w.kind().toString()) && w.in().stream().allMatch(p -> p.kept() || !p.any().get(0).isFluid() && isGathered(first(p, made)));
    }

    /** Whether it is made from something that can be made from it, as one colour from another. */
    private boolean turns(Thing thing, Way w) {
        for (Way.Part p : w.in()) {
            Thing from = first(p, thing);
            if (!p.kept() && !isGathered(from) && of(from).stream().anyMatch(b -> b.in().stream().anyMatch(q -> !q.kept() && goesIn(thing, q)))) return true;
        }
        return false;
    }

    /** The same over several steps, each from one thing only: planks laid across, packed, and laid along again. */
    private boolean rounds(Thing thing, Way w) {
        Way.Part from = only(w);
        if (from == null) return false;
        Set<Thing> seen = new HashSet<>();
        ArrayDeque<Thing> todo = new ArrayDeque<>(List.of(first(from, thing)));
        while (!todo.isEmpty() && seen.size() < MOST_ROUND) {
            Thing t = todo.poll();
            if (isGathered(t) || !seen.add(t)) continue;
            for (Way b : of(t)) {
                Way.Part p = only(b);
                if (p == null) continue;
                if (goesIn(thing, p)) return true;
                todo.add(first(p, t));
            }
        }
        return false;
    }

    private static boolean goesIn(Thing thing, Way.Part part) {
        for (Thing t : part.any()) if (thing.takes(t)) return true;
        return false;
    }

    private static boolean holds(Thing item, Thing fluid) {
        return !item.isFluid() && fluid.stuff == null && Ask.of(item.stack).fluid().isSame(fluid.fluid);
    }

    /** Which of a part's things is taken if nobody chose: the game's own, then one of the same mod as what is made, then the first. */
    static Thing first(Way.Part part, Thing made) {
        List<Thing> any = part.any();
        if (any.size() == 1) return any.get(0);
        for (String mod : List.of(ResourceLocation.DEFAULT_NAMESPACE, made.id().getNamespace())) for (Thing t : any) if (t.id().getNamespace().equals(mod)) return t;
        return any.get(0);
    }
}
