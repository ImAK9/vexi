package com.ak.vexi.tree;

import com.ak.vexi.api.Upgrade;
import com.ak.vexi.api.Work;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.HolderLookup;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/** Trees as a text that can be sent to somebody else, with the recipes and machines chosen for them. What the player has, built or pinned stays out of it. */
public final class Share {
    private static final Pattern CODE = Pattern.compile("vexi1:([A-Za-z0-9_-]+)");
    private static final int MOST = 1 << 20, TREES = 500, NAME = 60;

    private Share() {}

    /** less: something in it is of a mod that is not here. */
    public record Sent(Trees trees, boolean less) {}

    /** What a tree looks up: only this of all that is chosen has to do with it. */
    private record Used(Set<Thing> things, Set<String> kinds, Set<String> units) {
        static Used of(Trees trees, Trees.Tree tree, Ways ways) {
            Used u = new Used(new HashSet<>(), new HashSet<>(), new HashSet<>());
            Plan.Choices plan = trees.choices(List.of(tree), ways);
            new Plan(List.of(tree.goal()), new Plan.Choices() {
                @Override
                public @Nullable Way way(int goal, Thing thing) {
                    u.things.add(thing);
                    return plan.way(goal, thing);
                }

                @Override
                public Thing pick(Way.Part part, Thing made) {
                    return plan.pick(part, made);
                }

                @Override
                public List<Plan.Goal> build(int goal, Thing thing) {
                    return plan.build(goal, thing);
                }
            }, new Pool());
            Factory.Choices factory = trees.factory(List.of(tree), ways);
            new Factory(List.of(new Factory.Goal(tree.thing, 1)), new Factory.Choices() {
                @Override
                public @Nullable Way way(Thing thing) {
                    u.things.add(thing);
                    return factory.way(thing);
                }

                @Override
                public Thing pick(Way.Part part, Thing made) {
                    return factory.pick(part, made);
                }

                @Override
                public @Nullable String machine(Way way) {
                    u.kinds.add(way.kind().toString());
                    return factory.machine(way);
                }

                @Override
                public Map<Upgrade, Integer> upgrades(Way way, Work work) {
                    return factory.upgrades(way, work);
                }

                @Override
                public List<Way> beside(Way way, Thing thing) {
                    return factory.beside(way, thing);
                }

                @Override
                public @Nullable Way power(String unit) {
                    u.units.add(unit);
                    return factory.power(unit);
                }
            });
            return u;
        }
    }

    private static Trees.Tree plain(Trees.Tree of) {
        Trees.Tree t = new Trees.Tree(of.thing);
        t.name = of.name;
        t.count = of.count;
        t.aside = of.aside;
        t.alone = of.alone;
        t.rate = of.rate;
        t.start = of.start;
        return t;
    }

    /** The text for some of the trees; their groups stay as they are. */
    public static String write(Trees trees, List<Trees.Tree> which, Ways ways, HolderLookup.Provider registries) {
        Trees out = new Trees();
        out.groups.clear();
        for (Trees.Group g : trees.groups) {
            Trees.Group to = new Trees.Group(which.size() == 1 ? "" : g.name);
            to.aside = which.size() > 1 && g.aside;
            for (Trees.Tree tree : g.trees) if (which.contains(tree)) {
                Trees.Tree t = plain(tree);
                Used used = Used.of(trees, tree, ways);
                for (Thing thing : used.things) {
                    String id = tree.ways.getOrDefault(thing, trees.ways.get(thing));
                    if (id != null) t.ways.put(thing, id);
                }
                for (String kind : used.kinds) {
                    String id = tree.machines.getOrDefault(kind, trees.machines.get(kind));
                    if (id != null) t.machines.put(kind, id);
                    Map<String, Integer> in = trees.upgrades(List.of(tree), kind);
                    if (!in.isEmpty()) t.upgrades.put(kind, in);
                }
                for (String unit : used.units) {
                    String id = tree.power.getOrDefault(unit, trees.power.get(unit));
                    if (id != null) t.power.put(unit, id);
                }
                to.trees.add(t);
            }
            if (!to.trees.isEmpty()) out.groups.add(to);
        }
        JsonArray groups = out.write(registries).getAsJsonArray("groups");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Deflater small = new Deflater(Deflater.BEST_COMPRESSION);
        try (DeflaterOutputStream to = new DeflaterOutputStream(bytes, small)) {
            to.write(groups.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            small.end();
        }
        return "vexi1:" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
    }

    /** Whether there is one of ours in a text, with anything around it. */
    public static boolean isIn(String text) {
        return CODE.matcher(text).find();
    }

    /** null if there is none in it that can be read: it comes from anybody. */
    public static @Nullable Sent read(String text, HolderLookup.Provider registries) {
        Matcher m = CODE.matcher(text);
        if (!m.find()) return null;
        try (InflaterInputStream in = new InflaterInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(m.group(1))))) {
            byte[] all = in.readNBytes(MOST + 1);
            if (all.length > MOST) return null;
            JsonObject j = new JsonObject();
            j.add("groups", JsonParser.parseString(new String(all, StandardCharsets.UTF_8)).getAsJsonArray());
            Trees read = Trees.read(j, registries);
            if (read.all().size() > TREES) return null;
            Trees sent = new Trees();
            sent.groups.clear();
            for (Trees.Group g : read.groups) {
                if (g.trees.isEmpty()) continue;
                Trees.Group to = new Trees.Group(name(g.name));
                to.aside = g.aside;
                sent.groups.add(to);
                for (Trees.Tree from : g.trees) {
                    Trees.Tree t = plain(from);
                    t.name = name(t.name);
                    t.ways.putAll(from.ways);
                    t.machines.putAll(from.machines);
                    t.upgrades.putAll(from.upgrades);
                    t.power.putAll(from.power);
                    to.trees.add(t);
                }
            }
            return sent.groups.isEmpty() && !read.hasUnread() ? null : new Sent(sent, read.hasUnread());
        } catch (IOException | RuntimeException | StackOverflowError e) {
            return null;
        }
    }

    private static String name(String of) {
        String s = of.replaceAll("[\\p{Cntrl}\u00a7]", "").strip();
        return s.length() > NAME ? s.substring(0, NAME) : s;
    }

    /** What the player chose for all their own trees does not count for these: they stay as they were sent. */
    public static void settle(Trees sent, Trees own, Ways ways) {
        Trees none = new Trees();
        for (Trees.Tree t : sent.all()) {
            Used used = Used.of(none, t, ways);
            for (Thing thing : used.things) if (own.ways.containsKey(thing)) t.ways.putIfAbsent(thing, Trees.USUAL);
            for (String kind : used.kinds) if (own.machines.containsKey(kind)) t.machines.putIfAbsent(kind, Trees.USUAL);
            for (String kind : used.kinds) if (own.upgrades.containsKey(kind)) t.upgrades.putIfAbsent(kind, Map.of());
            for (String unit : used.units) if (own.power.containsKey(unit)) t.power.putIfAbsent(unit, Trees.USUAL);
        }
    }

    /** Whether a mod or a recipe is not there. */
    public static boolean isLess(Sent sent, Ways ways) {
        if (sent.less) return true;
        for (Trees.Tree t : sent.trees.all()) for (var e : t.ways.entrySet())
            if (!e.getValue().equals(Trees.NONE) && !e.getValue().equals(Trees.USUAL) && ways.byId(e.getKey(), e.getValue()) == null && ways.planned(e.getKey()).stream().noneMatch(w -> w.id().equals(e.getValue()))) return true;
        return false;
    }
}
