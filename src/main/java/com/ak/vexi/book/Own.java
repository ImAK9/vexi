package com.ak.vexi.book;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.TreeSet;

/**
 * The groups of the item list as the player wants them. VEXI's own ({@link Groups}) are only a preset: each can be changed or turned off, and so can those of
 * the pack or a mod. An item is in the player's groups before the pack's, in those before VEXI's, and in the one made or changed last.
 */
public final class Own {
    /**
     * A group.
     *
     * @param name    text or the key of a translation; null if it goes by its first item
     * @param things  what is in it
     * @param base    the group this one is a change of, whose things are in it too; or null
     * @param without what is not in it, though it is in the one before
     */
    public record Group(String id, @Nullable String name, Hidden things, @Nullable String base, Hidden without) {}

    /** The player's; the later ones come first. A change of another group has that one's id. */
    private final List<Group> made = new ArrayList<>();
    private List<Group> told = List.of();
    /** Those the player and the pack turned off, and those of the pack's the player turned on again. */
    private final Set<String> off = new TreeSet<>(), on = new TreeSet<>();
    private Set<String> toldOff = Set.of();
    private @Nullable Group editing;
    private int changes, then, picks, pickedThen = -1;
    private BitSet picked = new BitSet();
    private @Nullable Shelf pickedOf;
    private @Nullable Shelf shelf;
    private boolean withPreset, withOff;
    private Groups in = new Groups(new int[0], List.of());

    /** Goes up with each change, but not while things are picked: the list stays as it is, so that nothing moves away from under the mouse. */
    public int changes() {
        return changes;
    }

    /** The groups of the pack and of mods, and which ones it turns off. */
    public void tell(List<Group> all, Set<String> off) {
        told = List.copyOf(all);
        toldOff = Set.copyOf(off);
        changes++;
    }

    public void read(JsonObject from, DynamicOps<JsonElement> ops) {
        made.clear();
        off.clear();
        on.clear();
        editing = null;
        if (from.size() > 0) for (Group g : read(from, "own", ops)) made.add(g.base == null ? g : new Group(g.base, g.name, g.things, g.base, g.without));
        off.addAll(names(from, "off"));
        on.addAll(names(from, "on"));
        changes++;
    }

    /** The groups a file turns "off", or "on". */
    public static Set<String> names(JsonObject file, String key) {
        Set<String> all = new HashSet<>();
        if (file.get(key) instanceof JsonArray names) for (JsonElement e : names) all.add(e.getAsString());
        return all;
    }

    /**
     * The groups in a file.
     *
     * @param id what tells them from those of other files
     */
    public static List<Group> read(JsonObject file, String id, DynamicOps<JsonElement> ops) {
        List<Group> all = new ArrayList<>();
        if (!(file.get("groups") instanceof JsonArray groups)) {
            if (file.has("off")) return all;
            throw new IllegalArgumentException("no \"groups\"");
        }
        for (JsonElement e : groups) {
            JsonObject g = e.getAsJsonObject();
            String base = g.has("preset") ? g.get("preset").getAsString() : null;
            Hidden things = new Hidden(), without = new Hidden();
            if (base == null || g.has("items")) things.read(g.getAsJsonArray("items"), ops);
            if (g.has("without")) without.read(g.getAsJsonArray("without"), ops);
            String name = g.has("name") ? g.get("name").getAsString() : null;
            all.add(new Group(id + ":" + (name == null ? all.size() : name), name, things, base, without));
        }
        return all;
    }

    /** The player's own. */
    public JsonObject write(DynamicOps<JsonElement> ops) {
        JsonArray all = new JsonArray();
        for (Group g : made) {
            JsonObject o = new JsonObject();
            if (g.name != null) o.addProperty("name", g.name);
            if (g.base != null) o.addProperty("preset", g.base);
            if (g.base == null || !g.things.isEmpty()) o.add("items", g.things.write(ops));
            if (!g.without.isEmpty()) o.add("without", g.without.write(ops));
            all.add(o);
        }
        JsonObject file = new JsonObject();
        file.add("groups", all);
        if (!off.isEmpty()) file.add("off", names(off));
        if (!on.isEmpty()) file.add("on", names(on));
        return file;
    }

    private static JsonArray names(Set<String> of) {
        JsonArray all = new JsonArray();
        of.forEach(all::add);
        return all;
    }

    private @Nullable Group made(@Nullable String id) {
        for (int i = made.size() - 1; i >= 0; i--) if (made.get(i).id.equals(id)) return made.get(i);
        return null;
    }

    private @Nullable Group told(@Nullable String id) {
        for (Group g : told) if (g.id.equals(id)) return g;
        return null;
    }

    /** The group of this name, or null if it is VEXI's as it came. */
    public @Nullable Group get(@Nullable String id) {
        Group mine = made(id);
        return mine != null ? mine : told(id);
    }

    /** Whether the player made this group, not only changed one. */
    public boolean isOwn(String id) {
        Group g = made(id);
        return g != null && g.base == null;
    }

    /** Whether the player changed this group of VEXI's or the pack's. */
    public boolean isChanged(String id) {
        Group g = made(id);
        return g != null && g.base != null;
    }

    public boolean isOff(String id) {
        return made(id) == null && !on.contains(id) && (off.contains(id) || toldOff.contains(id));
    }

    /** Turns a group of VEXI's or the pack's off, or on again. */
    public void flip(String id) {
        if (isOff(id)) {
            off.remove(id);
            if (toldOff.contains(id)) on.add(id);
        } else {
            on.remove(id);
            if (!toldOff.contains(id)) off.add(id);
        }
        changes++;
    }

    /** A changed group is again as it was. */
    public void reset(String id) {
        made.removeIf(g -> g != editing && g.base != null && g.id.equals(id));
        changes++;
    }

    /** The one the player picks things for. */
    public @Nullable Group editing() {
        return editing;
    }

    /** Starts to pick things for this group, null for a new one. It then comes before the others. */
    public void edit(@Nullable String id) {
        stop();
        int n = 0;
        while (made("own:" + n) != null) n++;
        Group group = made(id);
        if (id == null) group = new Group("own:" + n, null, new Hidden(), null, new Hidden());
        else if (group == null) {
            if (isOff(id)) flip(id);
            Group t = told(id);
            group = new Group(id, t != null ? t.name : null, new Hidden(), id, new Hidden());
        }
        made.remove(group);
        made.add(group);
        editing = group;
        changes++;
    }

    /** Which things of the list are in the group the player picks for. Not to be changed. */
    public BitSet picked(Shelf list) {
        if (editing == null) return new BitSet();
        if (pickedOf == list && pickedThen == changes + picks) return picked;
        pickedOf = list;
        pickedThen = changes + picks;
        return picked = members(editing, list, 0);
    }

    /** Puts these into the group the player picks for, or takes them out if all of them are in. */
    public void pick(Shelf list, int... items) {
        if (editing == null) return;
        picks++;
        if (editing.base == null) {
            editing.things.toggle(list, items);
            return;
        }
        BitSet has = members(editing, list, 0), base = base(editing.base, list, 0);
        boolean out = Arrays.stream(items).allMatch(has::get);
        for (int i : items) {
            ItemStack s = list.item(i);
            if (out) {
                if (editing.things.has(s)) editing.things.toggle(list, i);
                if (base.get(i)) editing.without.hide(s);
            } else if (!has.get(i)) {
                if (editing.without.has(s)) editing.without.toggle(list, i);
                if (!base.get(i)) editing.things.hide(s);
            }
        }
    }

    /** The same for all of a mod. */
    public void pick(Shelf list, String mod) {
        if (editing == null) return;
        if (editing.base != null) pick(list, IntStream.range(0, list.size()).filter(i -> Hidden.mod(list.item(i)).equals(mod)).toArray());
        else editing.things.toggle(list, mod);
        picks++;
    }

    /** Ends it. The player's groups that hold nothing, or one thing alone, are gone; a preset with so little left is off. */
    public void stop() {
        Group last = editing;
        editing = null;
        made.removeIf(g -> g.base == null ? g.things.isAlone() : g.things.isEmpty() && g.without.isEmpty());
        if (last != null && last.base != null && shelf != null && made.contains(last) && members(last, shelf, 0).cardinality() < 2) {
            made.remove(last);
            if (!isOff(last.base)) flip(last.base);
        }
        changes++;
    }

    /** depth: a file may name groups in a circle. */
    private BitSet members(Group g, Shelf list, int depth) {
        if (g.base == null || depth > 4) return g.things.of(list);
        BitSet all = base(g.base, list, depth + 1);
        all.andNot(g.without.of(list));
        all.or(g.things.of(list));
        return all;
    }

    /** What is in a group of VEXI's or the pack's before the player changed it. */
    private BitSet base(String id, Shelf list, int depth) {
        BitSet all = new BitSet();
        Group g = told(id);
        if (g != null) all.or(members(g, list, depth));
        else {
            int n = list.groups().ids().indexOf(id);
            if (n >= 0) for (int i = 0; i < list.size(); i++) if (list.groups().of()[i] == n) all.set(i);
        }
        return all;
    }

    /**
     * Which group each item of the list is in. What was in the group the player picks for when they began stands on its own.
     *
     * @param preset  whether VEXI's groups are there
     * @param withOff whether those that are turned off are there too, so that they can be turned on
     */
    public Groups in(Shelf list, boolean preset, boolean withOff) {
        if (shelf == list && then == changes && withPreset == preset && this.withOff == withOff) return in;
        int[] of = new int[list.size()];
        Arrays.fill(of, -1);
        List<String> ids = new ArrayList<>();
        Set<String> changed = new HashSet<>();
        for (List<Group> some : List.of(told, made)) for (Group g : some) if (g.base != null) changed.add(g.base);
        if (preset) {
            Groups ours = list.groups();
            int[] number = new int[ours.ids().size()];
            for (int g = 0; g < number.length; g++) {
                String id = ours.ids().get(g);
                number[g] = changed.contains(id) || !withOff && isOff(id) ? -1 : ids.size();
                if (number[g] >= 0) ids.add(id);
            }
            for (int i = 0; i < of.length; i++) if (ours.of()[i] >= 0) of[i] = number[ours.of()[i]];
        }
        List<Group> all = new ArrayList<>();
        for (Group g : com.google.common.collect.Lists.reverse(told)) if (!changed.contains(g.id) && (withOff || !isOff(g.id))) all.add(g);
        all.addAll(made);
        for (Group g : all) {   // a later one takes it from those before
            BitSet has = members(g, list, 0);
            for (int i = has.nextSetBit(0); i >= 0; i = has.nextSetBit(i + 1)) of[i] = g == editing ? -1 : ids.size();
            if (g != editing) ids.add(g.id);
        }
        shelf = list;
        then = changes;
        withPreset = preset;
        this.withOff = withOff;
        return in = new Groups(of, ids);
    }
}
