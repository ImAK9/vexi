package com.ak.vexi.tree;

import com.ak.vexi.Nums;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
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

    private final Map<Where, Store> all = new HashMap<>();
    private @Nullable Pool pool;

    public void put(Store store) {
        if (store.things.isEmpty()) {
            forget(store.where);
            return;
        }
        Store old = all.put(store.where, store);
        if (old == null || !old.things.equals(store.things)) pool = null;
        if (all.size() > MOST) forget(all.values().stream().min(Comparator.comparingLong(Store::seen)).orElseThrow().where);
    }

    public void forget(Where where) {
        if (all.remove(where) != null) pool = null;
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

    // ---- keeping them ----

    public static JsonObject write(Collection<Store> stores, HolderLookup.Provider registries) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        JsonArray list = new JsonArray();
        for (Store s : stores) {
            JsonObject j = new JsonObject();
            if (s.where.isPlace()) j.addProperty("dimension", s.where.dimension);
            j.addProperty("x", s.where.pos.getX());
            j.addProperty("y", s.where.pos.getY());
            j.addProperty("z", s.where.pos.getZ());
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
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        Stores all = new Stores();
        for (JsonElement e : from.getAsJsonArray("chests")) {
            JsonObject j = e.getAsJsonObject();
            Map<Thing, Long> things = new LinkedHashMap<>();
            for (JsonElement o : j.getAsJsonArray("things")) {
                Thing t = Trees.readThing(o.getAsJsonObject().get("thing"), ops);
                if (t != null) things.put(t, Nums.clamp(o.getAsJsonObject().get("count").getAsLong(), 1, Long.MAX_VALUE));
            }
            Where where = new Where(j.has("dimension") ? j.get("dimension").getAsString() : "", new BlockPos(j.get("x").getAsInt(), j.get("y").getAsInt(), j.get("z").getAsInt()));
            all.put(new Store(where, j.get("name").getAsString(), j.get("seen").getAsLong(), things));
        }
        return all;
    }
}
