package com.ak.vexi.tree;

import com.ak.vexi.book.Stuffs;
import com.ak.vexi.Nums;
import com.ak.vexi.api.Upgrade;
import com.ak.vexi.api.Work;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/** The trees a player keeps, in groups, and the recipes they chose. What can not be read, as its mod is gone, stays in the file as it is. */
public final class Trees {
    /** name: empty for the thing's own. aside: not counted. alone: a multiblock's controller without the other blocks. ways: recipes chosen for this tree only.
     *  pinned: it shows while one plays, one at most.
     *  rate: how many the factory is to make each minute, 0 if nobody said. have: how many machines there are of what the factory would take more of, by {@link Factory.Line#key()}.
     *  machines, power, upgrades: as {@link Trees#machines}, for this tree only: it was sent by somebody else.
     *  start: what the rate comes from instead. building: its machines are ticked off. built: how many of them stand, by {@link Factory.Line#built()}. */
    public static final class Tree {
        public final Thing thing;
        public String name = "";
        public long count = 1;
        public boolean aside, alone;
        private boolean pinned;
        public final Map<Thing, String> ways = new LinkedHashMap<>();
        public final Map<String, String> machines = new LinkedHashMap<>(), power = new LinkedHashMap<>();
        public final Map<String, Map<String, Integer>> upgrades = new LinkedHashMap<>();
        public double rate;
        public final Map<String, Integer> have = new LinkedHashMap<>();
        public Factory.@Nullable Start start;
        public boolean building;
        public final Map<String, Integer> built = new LinkedHashMap<>();
        private final List<JsonElement> unread = new ArrayList<>();

        public Tree(Thing thing) {
            this.thing = thing;
        }

        public Tree copy() {
            Tree t = new Tree(thing);
            t.name = name;
            t.count = count;
            t.aside = aside;
            t.alone = alone;
            t.ways.putAll(ways);
            t.machines.putAll(machines);
            t.power.putAll(power);
            t.upgrades.putAll(upgrades);
            t.rate = rate;
            t.have.putAll(have);
            t.start = start;
            t.unread.addAll(unread);
            return t;
        }

        public String title() {
            return name.isEmpty() ? thing.name().getString() : name;
        }

        public Plan.Goal goal() {
            return new Plan.Goal(thing, count);
        }
    }

    public static final class Group {
        public String name;
        public boolean aside, folded;
        public final List<Tree> trees = new ArrayList<>();
        private final List<JsonElement> unread = new ArrayList<>();

        public Group(String name) {
            this.name = name;
        }
    }

    /** Chosen in place of a recipe: it is not broken down. */
    public static final String NONE = "";
    /** Chosen for a tree in place of a recipe or machine: the usual one, whatever is chosen for all trees. */
    public static final String USUAL = "*";

    /** The first has no name and is always there. */
    public final List<Group> groups = new ArrayList<>(List.of(new Group("")));
    /** Recipes chosen for all trees. */
    public final Map<Thing, String> ways = new LinkedHashMap<>();
    /** Things chosen where several do, the newest last. */
    public final List<Thing> picks = new ArrayList<>();
    /** The machine chosen for a kind ({@link com.ak.vexi.api.Work#id()}), and what makes the energy of a unit. */
    public final Map<String, String> machines = new LinkedHashMap<>(), power = new LinkedHashMap<>();
    /** How many of which upgrade are in each machine of a kind, by the upgrade's item. The maps inside are never changed. */
    public final Map<String, Map<String, Integer>> upgrades = new LinkedHashMap<>();
    /** What is missing for all trees shows while one plays. */
    private boolean pinnedAll;
    /** What is pinned shows its next step, not all that is missing. */
    private boolean guiding;
    /** What lies in the chests the player opened counts too. */
    public boolean chests = true;
    /** On the right of the screen, not on the left. */
    public boolean pinRight;
    /** What the planner's numbers are for. */
    public Factory.Per per = Factory.Per.MINUTE;
    private final List<JsonElement> unreadWays = new ArrayList<>(), unreadPicks = new ArrayList<>();

    public List<Tree> all() {
        return groups.stream().flatMap(g -> g.trees.stream()).toList();
    }

    /** Those that are not set aside. */
    public List<Tree> active() {
        return groups.stream().filter(g -> !g.aside).flatMap(g -> g.trees.stream()).filter(t -> !t.aside).toList();
    }

    /** null: all trees together. */
    public boolean isPinned(@Nullable Tree tree) {
        return tree == null ? pinnedAll : tree.pinned;
    }

    /** Takes the place of what was pinned. */
    public void pin(@Nullable Tree tree, boolean on) {
        for (Tree t : all()) t.pinned = on && t == tree;
        pinnedAll = on && tree == null;
        guiding = false;
    }

    /** Pins it, and leads through it step by step. */
    public void guide(@Nullable Tree tree, boolean on) {
        pin(tree, on);
        guiding = on;
    }

    public boolean isGuiding() {
        return guiding;
    }

    /** The trees that show while one plays, together; none if nothing is pinned. */
    public List<Tree> pinned() {
        return pinnedAll ? active() : all().stream().filter(t -> t.pinned).toList();
    }

    public @Nullable Group groupOf(Tree tree) {
        for (Group g : groups) if (g.trees.contains(tree)) return g;
        return null;
    }

    /** Moves a tree before another, or to the end of the group. */
    public void move(Tree tree, Group to, @Nullable Tree before) {
        if (tree == before) return;
        for (Group g : groups) g.trees.remove(tree);
        int at = before == null ? -1 : to.trees.indexOf(before);
        to.trees.add(at < 0 ? to.trees.size() : at, tree);
    }

    /** Its trees stay, without a group. */
    public void ungroup(Group group) {
        if (group == groups.get(0) || !groups.remove(group)) return;
        if (group.aside) group.trees.forEach(t -> t.aside = true);
        groups.get(0).trees.addAll(group.trees);
        groups.get(0).unread.addAll(group.unread);
    }

    // ---- choosing ----

    /** The way for a thing in a tree: chosen for the tree, else for all, else the usual one. null: not broken down. */
    public @Nullable Way way(@Nullable Tree tree, Thing thing, Ways ways) {
        String id = tree == null ? null : tree.ways.get(thing);
        if (id == null) id = this.ways.get(thing);
        if (id == null || id.equals(USUAL)) return ways.usual(thing);
        if (id.equals(NONE)) return null;
        Way way = ways.byId(thing, id);
        return way != null ? way : ways.usual(thing);   // the recipe is gone
    }

    /** tree: only there; null for all trees, which then forget what they had of their own for it. */
    public void choose(@Nullable Tree tree, Thing thing, String id) {
        if (tree != null) tree.ways.put(thing, id);
        else {
            for (Tree t : all()) t.ways.remove(thing);
            ways.put(thing, id);
        }
    }

    /** For all trees. */
    public void machine(String kind, String id) {
        for (Tree t : all()) t.machines.remove(kind);
        machines.put(kind, id);
    }

    /** What makes the energy of a unit, for all trees. */
    public void power(String unit, String id) {
        for (Tree t : all()) t.power.remove(unit);
        power.put(unit, id);
    }

    /** What is in the machines of a kind, for all trees. */
    public void upgrade(String kind, Map<String, Integer> all) {
        for (Tree t : all()) t.upgrades.remove(kind);
        if (all.isEmpty()) upgrades.remove(kind);
        else upgrades.put(kind, Map.copyOf(all));
    }

    /** What is in the machines of a kind in some trees together. */
    public Map<String, Integer> upgrades(List<Tree> trees, String kind) {
        for (Tree t : trees) {
            Map<String, Integer> own = t.upgrades.get(kind);
            if (own != null) return own;
        }
        return upgrades.getOrDefault(kind, Map.of());
    }

    private static @Nullable String first(List<Tree> trees, Function<Tree, Map<String, String>> of, String key, Map<String, String> all) {
        for (Tree t : trees) {
            String id = of.apply(t).get(key);
            if (id != null) return id;
        }
        return all.get(key);
    }

    /** Whether there is something of a mod that is not here. */
    public boolean hasUnread() {
        return groups.stream().anyMatch(g -> !g.unread.isEmpty() || g.trees.stream().anyMatch(t -> !t.unread.isEmpty()));
    }

    /** Takes this wherever it is one of several. */
    public void pick(Thing thing) {
        picks.remove(thing);
        picks.add(thing);
    }

    public Thing pick(Way.Part part, Thing made) {
        if (part.any().size() > 1) for (int i = picks.size() - 1; i >= 0; i--) if (part.any().contains(picks.get(i))) return picks.get(i);
        return Ways.first(part, made);
    }

    public Plan.Choices choices(List<Tree> trees, Ways ways) {
        return new Plan.Choices() {
            @Override
            public @Nullable Way way(int goal, Thing thing) {
                return Trees.this.way(trees.get(goal), thing, ways);
            }

            @Override
            public Thing pick(Way.Part part, Thing made) {
                return Trees.this.pick(part, made);
            }

            @Override
            public List<Plan.Goal> build(int goal, Thing thing) {
                return trees.get(goal).alone ? List.of() : ways.build(thing);
            }
        };
    }

    /** The same for the {@link Guide}: it goes on where a tree ends, as an ingot can not be found. A goal after those of the trees is a tool. */
    Plan.Choices guided(List<Tree> trees, Ways ways) {
        Plan.Choices plain = choices(trees, ways);
        return new Plan.Choices() {
            @Override
            public @Nullable Way way(int goal, Thing thing) {
                Tree tree = goal < trees.size() ? trees.get(goal) : null;
                if (thing.isFluid() && (tree == null || !tree.thing.equals(thing))) return null;
                Way way = Trees.this.way(tree, thing, ways);
                String id = tree == null ? null : tree.ways.get(thing);
                if (id == null) id = Trees.this.ways.get(thing);
                if (way != null) return id == null ? ways.apart(thing) : way;
                return NONE.equals(id) ? null : ways.further(thing);
            }

            @Override
            public Thing pick(Way.Part part, Thing made) {
                return plain.pick(part, made);
            }

            @Override
            public List<Plan.Goal> build(int goal, Thing thing) {
                return goal < trees.size() ? plain.build(goal, thing) : List.of();
            }

            @Override
            public boolean isBefore(int goal) {
                return goal >= trees.size();   // a tool: a bowl that comes back from the last step is no help for the first
            }
        };
    }

    // ---- the factory ----

    /** With the recipes of the trees: of the first that has its own for a thing. What the planner alone knows comes before what is usual. */
    private @Nullable Way planned(List<Tree> trees, Thing thing, Ways ways) {
        String id = null;
        for (Tree t : trees) if (id == null) id = t.ways.get(thing);
        if (id == null) id = this.ways.get(thing);
        if (NONE.equals(id)) {
            if (trees.stream().noneMatch(t -> t.thing.equals(thing))) return null;
            id = null;   // what a tree is for is made
        }
        if (USUAL.equals(id)) id = null;
        List<Way> planned = ways.planned(thing);
        Way way = id == null ? null : ways.byId(thing, id);
        if (way != null) return planned.stream().filter(p -> p.kind().equals(way.kind())).findFirst().orElse(way);
        return planned.isEmpty() ? ways.machine(thing) : planned.get(0);
    }

    public Factory.Choices factory(List<Tree> trees, Ways ways) {
        return new Factory.Choices() {
            @Override
            public @Nullable Way way(Thing thing) {
                return planned(trees, thing, ways);
            }

            @Override
            public Thing pick(Way.Part part, Thing made) {
                return Trees.this.pick(part, made);
            }

            @Override
            public @Nullable String machine(Way way) {
                return first(trees, t -> t.machines, way.kind().toString(), machines);
            }

            @Override
            public Map<Upgrade, Integer> upgrades(Way way, Work work) {
                return Machines.in(Trees.this.upgrades(trees, way.kind().toString()), ways.upgrades(work));
            }

            @Override
            public List<Way> beside(Way way, Thing thing) {
                return ways.planned(thing).stream().filter(w -> w != way && w.kind().equals(way.kind())).toList();
            }

            @Override
            public @Nullable Way power(String unit) {
                List<Way> all = ways.power(unit);
                String id = first(trees, t -> t.power, unit, power);
                return all.stream().filter(w -> w.id().equals(id)).findFirst().orElse(all.isEmpty() ? null : all.get(0));
            }
        };
    }

    /** What the player has of machines holds it back. In several trees each is held back by itself. */
    public Factory factory(List<Tree> trees, Ways ways, boolean held) {
        Factory.Choices choices = factory(trees, ways);
        List<Factory.Goal> goals = new ArrayList<>();
        for (Tree t : trees) {
            double rate = t.rate > 0 ? t.rate : Factory.usual(t.thing, choices);
            Factory all = new Factory(List.of(new Factory.Goal(t.thing, rate)), choices);
            if (t.start != null) {
                double times = all.times(t.start);
                if (times > 0) all = new Factory(List.of(new Factory.Goal(t.thing, rate * times)), choices);
            }
            if (held && !t.have.isEmpty()) all = all.with(t.have);
            if (trees.size() == 1) return all;
            goals.add(all.goals.get(0));
        }
        return new Factory(goals, choices);
    }

    public @Nullable Group group(String name) {
        return groups.stream().skip(1).filter(g -> g.name.equals(name)).findFirst().orElse(null);
    }

    /** The machines as a group of trees, so that Materials tells what they cost. The same factory again takes the place of the last. */
    public Group build(Factory factory, String name) {
        return build(factory, name, Map.of());
    }

    /** built: how many stand already, by {@link Factory.Line#built()}; they cost nothing more. */
    public Group build(Factory factory, String name, Map<String, Integer> built) {
        Group group = group(name);
        if (group == null) {
            groups.add(group = new Group(name));
            group.folded = true;   // a large factory has dozens of machines
        }
        Map<Thing, Long> all = new LinkedHashMap<>();
        for (Factory.Line l : factory.lines) {
            if (l.work == null) continue;
            long n = l.count() - built.getOrDefault(l.built(), 0);
            if (n <= 0) continue;
            List<ItemStack> build = l.work.build().isEmpty() ? List.of(l.work.machine()) : l.work.build();
            for (ItemStack s : build) all.merge(Thing.of(s), s.getCount() * n, Long::sum);
            l.upgrades.forEach((u, in) -> all.merge(Thing.of(u.item()), in * n, Long::sum));
        }
        Map<Thing, Long> now = new LinkedHashMap<>();
        for (Tree t : group.trees) now.put(t.thing, t.count);
        if (now.equals(all)) return group;   // what the player did with them stays
        group.trees.clear();
        for (var e : all.entrySet()) {
            Tree t = new Tree(e.getKey());
            t.count = Nums.clamp((long) e.getValue(), 1, Sum.MOST);
            group.trees.add(t);
        }
        return group;
    }

    // ---- the file ----

    static JsonElement write(Thing t, DynamicOps<JsonElement> ops) {
        if (!t.isFluid()) return ItemStack.CODEC.encodeStart(ops, t.stack).result().orElseGet(() -> new JsonPrimitive(t.id().toString()));
        JsonObject j = new JsonObject();
        j.addProperty(t.stuff != null ? "stuff" : "fluid", t.id().toString());
        return j;
    }

    static @Nullable Thing readThing(@Nullable JsonElement e, DynamicOps<JsonElement> ops) {
        if (e == null) return null;
        if (e.isJsonObject() && e.getAsJsonObject().has("stuff")) {
            ResourceLocation id = ResourceLocation.tryParse(e.getAsJsonObject().get("stuff").getAsString());
            return id == null ? null : Thing.of(Stuffs.of(id));
        }
        if (e.isJsonObject() && e.getAsJsonObject().has("fluid")) {
            ResourceLocation id = ResourceLocation.tryParse(e.getAsJsonObject().get("fluid").getAsString());
            Fluid f = id == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.get(id);
            return f.isSame(Fluids.EMPTY) ? null : Thing.of(f);
        }
        return ItemStack.CODEC.parse(ops, e).result().filter(s -> !s.isEmpty()).map(Thing::of).orElse(null);
    }

    private static JsonArray write(Map<Thing, String> ways, List<JsonElement> unread, DynamicOps<JsonElement> ops) {
        JsonArray all = new JsonArray();
        ways.forEach((t, id) -> {
            JsonObject j = new JsonObject();
            j.add("thing", write(t, ops));
            j.addProperty("recipe", id);
            all.add(j);
        });
        unread.forEach(all::add);
        return all;
    }

    private static void read(@Nullable JsonElement from, Map<Thing, String> ways, List<JsonElement> unread, DynamicOps<JsonElement> ops) {
        if (from == null) return;
        for (JsonElement e : from.getAsJsonArray()) {
            Thing t = readThing(e.getAsJsonObject().get("thing"), ops);
            if (t == null) unread.add(e);
            else ways.put(t, e.getAsJsonObject().get("recipe").getAsString());
        }
    }

    private static JsonObject words(Map<String, String> of) {
        JsonObject j = new JsonObject();
        of.forEach(j::addProperty);
        return j;
    }

    private static JsonObject counts(Map<String, Map<String, Integer>> of) {
        JsonObject j = new JsonObject();
        of.forEach((kind, all) -> {
            JsonObject in = new JsonObject();
            all.forEach(in::addProperty);
            j.add(kind, in);
        });
        return j;
    }

    private static void counts(JsonObject j, Map<String, Map<String, Integer>> to) {
        if (j.has("upgrades")) for (var kind : j.getAsJsonObject("upgrades").entrySet()) {
            Map<String, Integer> all = new LinkedHashMap<>();
            for (var e : kind.getValue().getAsJsonObject().entrySet()) all.put(e.getKey(), Math.max(1, e.getValue().getAsInt()));
            to.put(kind.getKey(), Map.copyOf(all));
        }
    }

    private static void words(JsonObject j, String name, Map<String, String> to) {
        if (j.has(name)) j.getAsJsonObject(name).entrySet().forEach(e -> to.put(e.getKey(), e.getValue().getAsString()));
    }

    public JsonObject write(HolderLookup.Provider registries) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        JsonObject j = new JsonObject();
        JsonArray gs = new JsonArray();
        for (Group g : groups) {
            JsonObject gj = new JsonObject();
            gj.addProperty("name", g.name);
            if (g.aside) gj.addProperty("aside", true);
            if (g.folded) gj.addProperty("folded", true);
            JsonArray ts = new JsonArray();
            for (Tree t : g.trees) {
                JsonObject tj = new JsonObject();
                tj.add("thing", write(t.thing, ops));
                tj.addProperty("count", t.count);
                if (!t.name.isEmpty()) tj.addProperty("name", t.name);
                if (t.aside) tj.addProperty("aside", true);
                if (t.alone) tj.addProperty("alone", true);
                if (t.pinned) tj.addProperty("pinned", true);
                if (t.rate > 0) tj.addProperty("rate", t.rate);
                if (!t.have.isEmpty()) {
                    JsonObject have = new JsonObject();
                    t.have.forEach(have::addProperty);
                    tj.add("have", have);
                }
                if (!t.machines.isEmpty()) tj.add("machines", words(t.machines));
                if (!t.power.isEmpty()) tj.add("power", words(t.power));
                if (!t.upgrades.isEmpty()) tj.add("upgrades", counts(t.upgrades));
                if (t.start != null) {
                    JsonObject start = new JsonObject();
                    if (t.start.line() != null) start.addProperty("line", t.start.line());
                    else if (t.start.unit() != null) start.addProperty("unit", t.start.unit());
                    else start.add("thing", write(t.start.thing(), ops));
                    start.addProperty("n", t.start.n());
                    tj.add("start", start);
                }
                if (t.building) tj.addProperty("building", true);
                if (!t.built.isEmpty()) {
                    JsonObject built = new JsonObject();
                    t.built.forEach(built::addProperty);
                    tj.add("built", built);
                }
                if (!t.ways.isEmpty() || !t.unread.isEmpty()) tj.add("recipes", write(t.ways, t.unread, ops));
                ts.add(tj);
            }
            g.unread.forEach(ts::add);
            gj.add("trees", ts);
            gs.add(gj);
        }
        j.add("groups", gs);
        j.add("recipes", write(ways, unreadWays, ops));
        j.add("machines", words(machines));
        j.add("power", words(power));
        if (!upgrades.isEmpty()) j.add("upgrades", counts(upgrades));
        JsonArray ps = new JsonArray();
        for (Thing t : picks) ps.add(write(t, ops));
        unreadPicks.forEach(ps::add);
        j.add("picks", ps);
        if (pinnedAll) j.addProperty("pinned", true);
        if (guiding) j.addProperty("guiding", true);
        if (pinRight) j.addProperty("pin_right", true);
        if (per != Factory.Per.MINUTE) j.addProperty("per", per.name().toLowerCase(Locale.ROOT));
        if (!chests) j.addProperty("chests", false);
        return j;
    }

    /** Throws if the file is not one of ours. */
    public static Trees read(JsonObject j, HolderLookup.Provider registries) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        Trees all = new Trees();
        if (j.has("groups")) {
            all.groups.clear();
            for (JsonElement ge : j.getAsJsonArray("groups")) {
                JsonObject gj = ge.getAsJsonObject();
                Group g = new Group(gj.get("name").getAsString());
                g.aside = gj.has("aside") && gj.get("aside").getAsBoolean();
                g.folded = gj.has("folded") && gj.get("folded").getAsBoolean();
                for (JsonElement te : gj.getAsJsonArray("trees")) {
                    JsonObject tj = te.getAsJsonObject();
                    Thing thing = readThing(tj.get("thing"), ops);
                    if (thing == null) {
                        g.unread.add(te);
                        continue;
                    }
                    Tree t = new Tree(thing);
                    t.count = Nums.clamp(tj.has("count") ? tj.get("count").getAsLong() : 1, 1, Sum.MOST);
                    if (tj.has("name")) t.name = tj.get("name").getAsString();
                    t.aside = tj.has("aside") && tj.get("aside").getAsBoolean();
                    t.alone = tj.has("alone") && tj.get("alone").getAsBoolean();
                    if (tj.has("pinned")) t.pinned = tj.get("pinned").getAsBoolean();
                    if (tj.has("rate")) t.rate = Nums.clamp(tj.get("rate").getAsDouble(), 0, Sum.MOST);
                    if (tj.has("have")) tj.getAsJsonObject("have").entrySet().forEach(e -> t.have.put(e.getKey(), Math.max(1, e.getValue().getAsInt())));
                    words(tj, "machines", t.machines);
                    words(tj, "power", t.power);
                    counts(tj, t.upgrades);
                    if (tj.has("start")) {
                        JsonObject start = tj.getAsJsonObject("start");
                        Thing from = readThing(start.get("thing"), ops);
                        double n = Nums.clamp(start.get("n").getAsDouble(), 0, Sum.MOST);
                        if (n > 0 && (from != null || start.has("line") || start.has("unit")))   // else the thing's mod is gone
                            t.start = new Factory.Start(start.has("line") ? start.get("line").getAsString() : null, start.has("unit") ? start.get("unit").getAsString() : null, from, n);
                    }
                    t.building = tj.has("building") && tj.get("building").getAsBoolean();
                    if (tj.has("built")) tj.getAsJsonObject("built").entrySet().forEach(e -> t.built.put(e.getKey(), Math.max(1, e.getValue().getAsInt())));
                    read(tj.get("recipes"), t.ways, t.unread, ops);
                    g.trees.add(t);
                }
                all.groups.add(g);
            }
            if (all.groups.isEmpty() || !all.groups.get(0).name.isEmpty()) all.groups.add(0, new Group(""));
        }
        read(j.get("recipes"), all.ways, all.unreadWays, ops);
        words(j, "machines", all.machines);
        words(j, "power", all.power);
        counts(j, all.upgrades);
        if (j.has("picks")) for (JsonElement e : j.getAsJsonArray("picks")) {
            Thing t = readThing(e, ops);
            if (t == null) all.unreadPicks.add(e);
            else all.picks.add(t);
        }
        all.pinnedAll = j.has("pinned") && j.get("pinned").getAsBoolean();
        all.guiding = j.has("guiding") && j.get("guiding").getAsBoolean();
        all.chests = !j.has("chests") || j.get("chests").getAsBoolean();
        if (j.has("per")) for (Factory.Per p : Factory.Per.values()) if (p.name().equalsIgnoreCase(j.get("per").getAsString())) all.per = p;
        all.pinRight = j.has("pin_right") && j.get("pin_right").getAsBoolean();
        return all;
    }
}
