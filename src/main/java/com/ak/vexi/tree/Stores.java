package com.ak.vexi.tree;

import net.minecraft.resources.RegistryOps;
import com.ak.vexi.Nums;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.FurnaceFuelSlot;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What lay in the chests a player opened, as they last saw it. One that was never opened is not known, nor what others did since. */
public final class Stores {
    /** Where one is. Those that are the same everywhere have no dimension. */
    public record Where(String dimension, BlockPos pos) {
        public static final Where ENDER = new Where("", BlockPos.ZERO);
        /** A storage terminal: of all there are only the last one seen, as nobody can tell whether two show the same storage. */
        public static final Where TERMINAL = new Where("", new BlockPos(1, 0, 0));

        public boolean isPlace() {
            return !dimension.isEmpty();
        }
    }

    /** seen: when, in milliseconds. */
    public record Store(Where where, String name, long seen, Map<Thing, Long> things) {
        public Store {
            things = Map.copyOf(things);
        }
    }

    /** So much of a thing lies there. */
    public record Lies(Store store, long count) {}

    /** Fewer slots than this is a hopper or a machine. */
    private static final int LEAST = 9;
    /** The ones seen longest ago are forgotten first. */
    static final int MOST = 1000;

    private final Map<Where, Store> all = new HashMap<>(), machines = new HashMap<>();
    /** The furnaces, tables and machines the player opened, by the block, the last one used last. */
    private final Map<ResourceLocation, List<Where>> used = new HashMap<>();
    /** Of one block. */
    private static final int MOST_USED = 50;
    /** Goes up when anything changes. */
    public int changes;
    private @Nullable Pool pool;

    public void put(Store store) {
        if (store.things.isEmpty()) {
            forget(store.where);
            return;
        }
        changes++;
        Store old = all.put(store.where, store);
        if (old == null || !old.things.equals(store.things)) pool = null;
        if (all.size() > MOST) forget(all.values().stream().min(Comparator.comparingLong(Store::seen)).orElseThrow().where);
    }

    public void forget(Where where) {
        if (all.remove(where) == null) return;
        pool = null;
        changes++;
    }

    // ---- what is no chest ----

    /** What lay in a machine when it was closed; it may be done with it by now. */
    public void putMachine(Store store) {
        changes++;
        if (store.things.isEmpty()) machines.remove(store.where);
        else machines.put(store.where, store);
        if (machines.size() > MOST) machines.remove(machines.values().stream().min(Comparator.comparingLong(Store::seen)).orElseThrow().where);
    }

    public Collection<Store> machines() {
        return List.copyOf(machines.values());
    }

    /** The player opened such a block there. */
    public void use(ResourceLocation block, Where where) {
        List<Where> all = used.computeIfAbsent(block, b -> new ArrayList<>());
        if (!all.isEmpty() && all.get(all.size() - 1).equals(where)) return;
        all.remove(where);
        all.add(where);
        if (all.size() > MOST_USED) all.remove(0);
        changes++;
    }

    public List<Where> used(ResourceLocation block) {
        return List.copyOf(used.getOrDefault(block, List.of()));
    }

    /** That block is gone, with what was in it. */
    public void lose(ResourceLocation block, Where where) {
        machines.remove(where);
        List<Where> all = used.get(block);
        if (all != null && all.remove(where)) changes++;
    }

    /** For writing it beside the game. */
    public Stores copy() {
        Stores s = new Stores();
        s.all.putAll(all);
        s.machines.putAll(machines);
        used.forEach((b, w) -> s.used.put(b, new ArrayList<>(w)));
        return s;
    }

    public Collection<Store> all() {
        return List.copyOf(all.values());
    }

    public boolean isEmpty() {
        return all.isEmpty();
    }

    /** All of it together: the same object until something changes. Not to be changed. */
    public Pool pool() {
        if (pool == null) {
            pool = new Pool();
            for (Store s : all.values()) s.things.forEach(pool::add);
        }
        return pool;
    }

    public List<Lies> of(Thing thing) {
        List<Lies> found = new ArrayList<>();
        for (Store s : all.values()) {
            long n = 0;
            for (var e : s.things.entrySet()) if (thing.takes(e.getKey())) n = Plan.plus(n, e.getValue());
            if (n > 0) found.add(new Lies(s, n));
        }
        return found;
    }

    // ---- which one it is ----

    /** null for a block that holds nothing. A double chest is one, whichever half was clicked. */
    public static @Nullable Where where(Level level, BlockPos pos) {
        var holds = level.getBlockEntity(pos);
        if (holds == null) return null;
        if (holds instanceof EnderChestBlockEntity) return Where.ENDER;
        BlockPos other = half(pos, level.getBlockState(pos));
        return new Where(level.dimension().location().toString(), (other != null && other.compareTo(pos) < 0 ? other : pos).immutable());
    }

    /** The other half of a double chest, the game's or another mod's that is built the same way; null for any other block. */
    public static @Nullable BlockPos half(BlockPos pos, BlockState state) {
        if (!state.hasProperty(BlockStateProperties.CHEST_TYPE) || !state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return null;
        ChestType type = state.getValue(BlockStateProperties.CHEST_TYPE);
        if (type == ChestType.SINGLE) return null;
        Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        return pos.relative(type == ChestType.LEFT ? facing.getClockWise() : facing.getCounterClockWise());
    }

    // ---- looking into one ----

    /** What lies in the chest of this menu, or null if it is none: a machine, a grid, or one whose content has not come yet. */
    public static @Nullable Map<Thing, Long> look(AbstractContainerMenu menu, Player player) {
        ItemStack any = new ItemStack(Items.COBBLESTONE);
        int free = 0, others = 0;
        Pool in = new Pool();
        for (Slot s : menu.slots) {
            if (s.container == player.getInventory()) continue;
            if (s.container instanceof ResultContainer) return null;   // a chest has no filters and makes nothing
            others++;
            if (s.mayPlace(any)) free++;
            if (s.hasItem() && s.mayPlace(s.getItem()) && s.mayPickup(player)) in.add(s.getItem());
        }
        return free < LEAST || free * 2 < others ? null : in.rest();
    }

    /** What lies in a machine, a result that waits too; not what it burns. */
    public static Map<Thing, Long> inside(AbstractContainerMenu menu, Player player) {
        Pool in = new Pool();
        for (Slot s : menu.slots) if (s.container != player.getInventory() && !(s.container instanceof ResultContainer) && !(s instanceof FurnaceFuelSlot) && s.hasItem() && s.mayPickup(player)) in.add(s.getItem());
        return in.rest();
    }

    // ---- keeping them ----

    public JsonObject write(HolderLookup.Provider registries) {
        JsonObject j = write(all.values(), registries);
        j.add("machines", write(machines.values(), registries).get("chests"));
        JsonArray blocks = new JsonArray();
        used.forEach((block, all) -> all.forEach(w -> {
            JsonObject one = new JsonObject();
            one.addProperty("block", block.toString());
            write(w, one);
            blocks.add(one);
        }));
        j.add("used", blocks);
        return j;
    }

    private static void write(Where where, JsonObject j) {
        if (where.isPlace()) j.addProperty("dimension", where.dimension);
        j.addProperty("x", where.pos.getX());
        j.addProperty("y", where.pos.getY());
        j.addProperty("z", where.pos.getZ());
    }

    private static Where where(JsonObject j) {
        return new Where(j.has("dimension") ? j.get("dimension").getAsString() : "", new BlockPos(j.get("x").getAsInt(), j.get("y").getAsInt(), j.get("z").getAsInt()));
    }

    public static JsonObject write(Collection<Store> stores, HolderLookup.Provider registries) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        JsonArray list = new JsonArray();
        for (Store s : stores) {
            JsonObject j = new JsonObject();
            write(s.where, j);
            j.addProperty("name", s.name);
            j.addProperty("seen", s.seen);
            JsonArray things = new JsonArray();
            s.things.forEach((t, n) -> {
                JsonObject one = new JsonObject();
                one.add("thing", Trees.write(t, ops));
                one.addProperty("count", n);
                things.add(one);
            });
            j.add("things", things);
            list.add(j);
        }
        JsonObject all = new JsonObject();
        all.add("chests", list);
        return all;
    }

    /** Things whose mod is gone are left out. Throws if the file is not one of ours. */
    public static Stores read(JsonObject from, HolderLookup.Provider registries) {
        Stores all = new Stores();
        read(from.getAsJsonArray("chests"), registries).forEach(all::put);
        if (from.has("machines")) read(from.getAsJsonArray("machines"), registries).forEach(all::putMachine);
        if (from.has("used")) for (JsonElement e : from.getAsJsonArray("used")) {
            ResourceLocation block = ResourceLocation.tryParse(e.getAsJsonObject().get("block").getAsString());
            if (block != null) all.use(block, where(e.getAsJsonObject()));
        }
        return all;
    }

    private static List<Store> read(JsonArray from, HolderLookup.Provider registries) {
        var ops = RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, registries);
        List<Store> all = new ArrayList<>();
        for (JsonElement e : from) {
            JsonObject j = e.getAsJsonObject();
            Map<Thing, Long> things = new LinkedHashMap<>();
            for (JsonElement o : j.getAsJsonArray("things")) {
                Thing t = Trees.readThing(o.getAsJsonObject().get("thing"), ops);
                if (t != null) things.put(t, Nums.clamp(o.getAsJsonObject().get("count").getAsLong(), 1, Long.MAX_VALUE));
            }
            all.add(new Store(where(j), j.get("name").getAsString(), j.get("seen").getAsLong(), things));
        }
        return all;
    }
}
