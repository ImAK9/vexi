package com.ak.vexi.book;

import com.ak.vexi.loader.Loader;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.BlockTransformer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Compostable;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/** What the game's files say about things done by hand: what tools make of blocks, and how well things fill a composter. */
public final class ByHand {
    private ByHand() {}

    /** What this tool makes of a block with nothing above it, or null. What it only takes off, wax and rust, is not told. */
    static Function<BlockState, @Nullable Block> with(Item tool) {
        Holder<BlockTransformer> does = new ItemStack(tool).get(DataComponents.BLOCK_TRANSFORMER);
        return block -> {
            if (does == null) return null;
            for (var change : Loader.changes(does)) {
                if (change.particle() != BlockTransformer.TransformParticle.NONE) continue;
                BlockState to = change.blockStateProvider().value().getOptionalState(alone(block), RandomSource.create(0), BlockPos.ZERO);
                if (to != null) return to.getBlock();
            }
            return null;
        };
    }

    /** A world of this one block, as the game's files want one to ask. */
    private static LevelAccessor alone(BlockState block) {
        return (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[]{LevelAccessor.class}, (self, method, args) -> {
            if (method.getName().equals("getBlockState")) return BlockPos.ZERO.equals(args[0]) ? block : Blocks.AIR.defaultBlockState();
            if (method.getName().equals("getFluidState")) return (BlockPos.ZERO.equals(args[0]) ? block : Blocks.AIR.defaultBlockState()).getFluidState();
            if (method.isDefault()) return InvocationHandler.invokeDefault(self, method, args);
            throw new UnsupportedOperationException(method.getName() + " wants a real world");
        });
    }

    /** How likely each makes a composter fuller, with what data packs changed. */
    public static Map<Item, Float> composts(HolderLookup.Provider registries) {
        var numbers = registries.lookupOrThrow(Registries.CONTEXT_INT_PROVIDER);
        var ops = registries.createSerializationContext(JsonOps.INSTANCE);
        Map<Item, Float> all = new HashMap<>();
        for (Item item : BuiltInRegistries.ITEM) {
            float chance = composts(item, id -> numbers.get(ResourceKey.create(Registries.CONTEXT_INT_PROVIDER, id)).flatMap(h -> ContextIntProviders.DIRECT_CODEC.encodeStart(ops, h.value()).result()).orElse(null));
            if (chance > 0) all.put(item, chance);
        }
        return all;
    }

    /** The same as something to ask. */
    public static Function<Item, Float> composts(ServerLevel level) {
        Map<Item, Float> all = composts(level.getServer().reloadableRegistries().lookup());
        return item -> all.getOrDefault(item, 0F);
    }

    /** How likely this makes a composter fuller, 0 to 1; 0 if it does not go in or nobody knows. numbers: a number that has a name, as its file says it. */
    public static float composts(Item item, Function<Identifier, @Nullable JsonElement> numbers) {
        Compostable compostable = new ItemStack(item).get(DataComponents.COMPOSTABLE);
        if (compostable == null) return 0;
        if (compostable.layers() instanceof ResolvableInt.Constant(int layers)) return layers > 0 ? 1 : 0;
        return compostable.layers() instanceof ResolvableInt.Reference(var key) ? some(numbers.apply(key.identifier()), numbers, 0) : 0;
    }

    /** How likely a number is more than nothing. Of one that hangs on how full the composter is, what counts once something is in it. */
    private static float some(@Nullable JsonElement number, Function<Identifier, @Nullable JsonElement> numbers, int depth) {
        if (number == null || depth > 8) return 0;
        if (number.isJsonPrimitive()) return number.getAsJsonPrimitive().isNumber() ? number.getAsDouble() > 0 ? 1 : 0 : some(numbers.apply(Identifier.parse(number.getAsString())), numbers, depth + 1);
        if (!(number instanceof JsonObject o) || !o.has("type")) return 0;
        return switch (Identifier.parse(o.get("type").getAsString()).getPath()) {
            case "constant" -> some(o.get("value"), numbers, depth + 1);
            case "number_dispatcher" -> some(o.get("default"), numbers, depth + 1);
            case "weighted_list" -> {
                float all = 0, good = 0;
                for (JsonElement e : o.getAsJsonArray("distribution")) {
                    float weight = e.getAsJsonObject().get("weight").getAsFloat();
                    all += weight;
                    good += weight * some(e.getAsJsonObject().get("data"), numbers, depth + 1);
                }
                yield all == 0 ? 0 : good / all;
            }
            default -> 0;
        };
    }
}
