package com.ak.vexi.tree;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The trees a player keeps, in groups, and the recipes they chose. What can not be read, as its mod is gone, stays in the file as it is. */
public final class Trees {
    /** name: empty for the thing's own. aside: not counted. alone: a multiblock's controller without the other blocks. ways: recipes chosen for this tree only. */
    public static final class Tree {
        public final Thing thing;
        public String name = "";
        public long count = 1;
        public boolean aside, alone;
        public final Map<Thing, String> ways = new LinkedHashMap<>();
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

    /** The first has no name and is always there. */
    public final List<Group> groups = new ArrayList<>(List.of(new Group("")));
    /** Recipes chosen for all trees. */
    public final Map<Thing, String> ways = new LinkedHashMap<>();
    /** Things chosen where several do, the newest last. */
    public final List<Thing> picks = new ArrayList<>();
    private final List<JsonElement> unreadWays = new ArrayList<>(), unreadPicks = new ArrayList<>();

    public List<Tree> all() {
        return groups.stream().flatMap(g -> g.trees.stream()).toList();
    }

    /** Those that are not set aside. */
    public List<Tree> active() {
        return groups.stream().filter(g -> !g.aside).flatMap(g -> g.trees.stream()).filter(t -> !t.aside).toList();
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
        if (group == groups.getFirst() || !groups.remove(group)) return;
        if (group.aside) group.trees.forEach(t -> t.aside = true);
        groups.getFirst().trees.addAll(group.trees);
        groups.getFirst().unread.addAll(group.unread);
    }

    // ---- choosing ----

    /** The way for a thing in a tree: chosen for the tree, else for all, else the usual one. null: not broken down. */
    public @Nullable Way way(@Nullable Tree tree, Thing thing, Ways ways) {
        String id = tree == null ? null : tree.ways.get(thing);
        if (id == null) id = this.ways.get(thing);
        if (id == null) return ways.usual(thing);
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

    // ---- the file ----

    private static JsonElement write(Thing t, DynamicOps<JsonElement> ops) {
        if (!t.isFluid()) return ItemStack.CODEC.encodeStart(ops, t.stack).result().orElseGet(() -> new JsonPrimitive(t.id().toString()));
        JsonObject j = new JsonObject();
        j.addProperty("fluid", t.id().toString());
        return j;
    }

    private static @Nullable Thing readThing(@Nullable JsonElement e, DynamicOps<JsonElement> ops) {
        if (e == null) return null;
        if (e.isJsonObject() && e.getAsJsonObject().has("fluid")) {
            Identifier id = Identifier.tryParse(e.getAsJsonObject().get("fluid").getAsString());
            Fluid f = id == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.getValue(id);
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

    public JsonObject write(HolderLookup.Provider registries) {
        var ops = registries.createSerializationContext(JsonOps.INSTANCE);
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
                if (!t.ways.isEmpty() || !t.unread.isEmpty()) tj.add("recipes", write(t.ways, t.unread, ops));
                ts.add(tj);
            }
            g.unread.forEach(ts::add);
            gj.add("trees", ts);
            gs.add(gj);
        }
        j.add("groups", gs);
        j.add("recipes", write(ways, unreadWays, ops));
        JsonArray ps = new JsonArray();
        for (Thing t : picks) ps.add(write(t, ops));
        unreadPicks.forEach(ps::add);
        j.add("picks", ps);
        return j;
    }

    /** Throws if the file is not one of ours. */
    public static Trees read(JsonObject j, HolderLookup.Provider registries) {
        var ops = registries.createSerializationContext(JsonOps.INSTANCE);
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
                    t.count = Math.clamp(tj.has("count") ? tj.get("count").getAsLong() : 1, 1, Sum.MOST);
                    if (tj.has("name")) t.name = tj.get("name").getAsString();
                    t.aside = tj.has("aside") && tj.get("aside").getAsBoolean();
                    t.alone = tj.has("alone") && tj.get("alone").getAsBoolean();
                    read(tj.get("recipes"), t.ways, t.unread, ops);
                    g.trees.add(t);
                }
                all.groups.add(g);
            }
            if (all.groups.isEmpty() || !all.groups.getFirst().name.isEmpty()) all.groups.addFirst(new Group(""));
        }
        read(j.get("recipes"), all.ways, all.unreadWays, ops);
        if (j.has("picks")) for (JsonElement e : j.getAsJsonArray("picks")) {
            Thing t = readThing(e, ops);
            if (t == null) all.unreadPicks.add(e);
            else all.picks.add(t);
        }
        return all;
    }
}
