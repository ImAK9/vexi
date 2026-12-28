package com.ak.vexi.book;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;

/**
 * Groups of the item list that are not VEXI's own: those the player made and those of the pack or a mod. An item is in the player's before the pack's, and in
 * the one made or changed last.
 */
public final class Own {
    /** name: text or the key of a translation; null if it goes by its first item. */
    public record Group(String id, @Nullable String name, Hidden things) {}

    /**
     * The groups as they are in one list.
     *
     * @param of  which group an item is in, by its number, or -1
     * @param ids the name of each group in {@link Shelf.Cell#group()}
     */
    public record In(int[] of, List<String> ids) {}

    /** The later ones come first. */
    private final List<Group> made = new ArrayList<>();
    private List<Group> told = List.of();
    private @Nullable Group editing;
    private int changes, then;
    private @Nullable Shelf shelf;
    private In in = new In(new int[0], List.of());

    /** Goes up with each change. */
    public int changes() {
        return changes;
    }

    /** The groups of the pack and of mods. */
    public void tell(List<Group> all) {
        told = List.copyOf(all);
        changes++;
    }

    public void read(JsonObject from, DynamicOps<JsonElement> ops) {
        made.clear();
        editing = null;
        if (from.size() > 0) made.addAll(read(from, "own", ops));
        changes++;
    }

    /**
     * The groups in a file.
     *
     * @param id what tells them from those of other files
     */
    public static List<Group> read(JsonObject file, String id, DynamicOps<JsonElement> ops) {
        List<Group> all = new ArrayList<>();
        if (!(file.get("groups") instanceof JsonArray groups)) throw new IllegalArgumentException("no \"groups\"");
        for (JsonElement e : groups) {
            JsonObject g = e.getAsJsonObject();
            Hidden things = new Hidden();
            things.read(g.getAsJsonArray("items"), ops);
            String name = g.has("name") ? g.get("name").getAsString() : null;
            all.add(new Group(id + ":" + (name == null ? all.size() : name), name, things));
        }
        return all;
    }

    /** The player's own. */
    public JsonObject write(DynamicOps<JsonElement> ops) {
        JsonArray all = new JsonArray();
        for (Group g : made) {
            JsonObject o = new JsonObject();
            if (g.name != null) o.addProperty("name", g.name);
            o.add("items", g.things.write(ops));
            all.add(o);
        }
        JsonObject file = new JsonObject();
        file.add("groups", all);
        return file;
    }

    /** The group of this name, or null if it is VEXI's. */
    public @Nullable Group get(@Nullable String id) {
        for (int i = made.size() - 1; i >= 0; i--) if (made.get(i).id.equals(id)) return made.get(i);
        for (Group g : told) if (g.id.equals(id)) return g;
        return null;
    }

    /** The one the player picks things for. */
    public @Nullable Group editing() {
        return editing;
    }

    /** Starts to pick things for this group, null for a new one. It then comes before the others. */
    public void edit(@Nullable Group group) {
        stop();
        int n = 0;
        while (get("own:" + n) != null) n++;
        editing = group == null ? new Group("own:" + n, null, new Hidden()) : group;
        made.remove(editing);
        made.add(editing);
        changes++;
    }

    /** Things were picked. */
    public void changed() {
        changes++;
    }

    /** Ends it. Groups that hold nothing, or one thing alone, are gone. */
    public void stop() {
        editing = null;
        made.removeIf(g -> g.things.isAlone());
        changes++;
    }

    /** Which group each item of the list is in. While the player picks, only the groups that can be picked instead. */
    public In in(Shelf list) {
        if (shelf == list && then == changes) return in;
        int[] of = new int[list.size()];
        Arrays.fill(of, -1);
        List<Group> all = new ArrayList<>(editing == null ? told.reversed() : List.of());
        all.addAll(made);
        for (int g = 0; g < all.size(); g++) {   // a later one takes it from those before
            BitSet has = all.get(g).things.of(list);
            for (int i = has.nextSetBit(0); i >= 0; i = has.nextSetBit(i + 1)) of[i] = all.get(g) == editing ? -1 : g;
        }
        shelf = list;
        then = changes;
        return in = new In(of, all.stream().map(Group::id).toList());
    }
}
