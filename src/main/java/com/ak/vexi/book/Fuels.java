package com.ak.vexi.book;

import com.google.gson.JsonElement;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.providers.number.floats.ResolvableFloat;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/** How long things burn in a furnace. Only the server knows, so it is sent with where things are found; from a server without the viewer the game's own numbers count. */
public final class Fuels {
    /** ticks: how long one burns. speed: how much faster than usual the furnace is meanwhile. */
    public record Burn(int ticks, float speed) {
        public static final StreamCodec<ByteBuf, Burn> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Burn::ticks, ByteBufCodecs.FLOAT, Burn::speed, Burn::new);
    }

    private Fuels() {}

    /** Everything that burns. */
    static List<Item> all() {
        return BuiltInRegistries.ITEM.stream().filter(i -> new ItemStack(i).has(DataComponents.COOKING_FUEL)).toList();
    }

    /** On the server, on the game's thread: what a plain furnace makes of each. */
    public static Map<Item, Burn> read(ServerLevel level) {
        LootContext furnace = new LootContext.Builder(new LootParams(level, ContextMap.builder()
                .set(LootContextParams.BLOCK_STATE, Blocks.FURNACE.defaultBlockState()).build(), Map.of(), 0)).create(Optional.empty());
        Map<Item, Burn> burns = new HashMap<>();
        for (Item item : all()) try {
            ItemStack one = new ItemStack(item);
            int ticks = ResolvableInt.getFromItem(one, DataComponents.COOKING_FUEL, CookingFuel::burnTime, furnace, 0);
            if (ticks > 0) burns.put(item, new Burn(ticks, ResolvableFloat.getFromItem(one, DataComponents.COOKING_FUEL, CookingFuel::speedMultiplier, furnace, 1)));
        } catch (RuntimeException | LinkageError e) {
            // a mod's number that hangs on more than the furnace: shown without a time
        }
        return burns;
    }

    /** The game's own number for a plain furnace, out of its files. file: the text of one under data/, null if there is none. */
    public static @Nullable Burn usual(Item item, Function<Identifier, @Nullable JsonElement> file) {
        CookingFuel fuel = new ItemStack(item).get(DataComponents.COOKING_FUEL);
        if (fuel == null) return null;
        if (fuel.burnTime() instanceof ResolvableInt.Constant(int ticks)) return new Burn(ticks, 1);
        if (!(fuel.burnTime() instanceof ResolvableInt.Reference(var key))) return null;
        JsonElement time = file.apply(key.identifier().withPath(p -> "context_int_provider/" + p + ".json"));
        // so many ticks, halved in the faster furnaces
        if (time != null && time.isJsonObject() && time.getAsJsonObject().has("left")) time = time.getAsJsonObject().get("left");
        return time != null && time.isJsonPrimitive() ? new Burn(time.getAsInt(), 1) : null;
    }
}
