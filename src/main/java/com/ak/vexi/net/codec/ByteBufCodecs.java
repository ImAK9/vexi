package com.ak.vexi.net.codec;

import io.netty.handler.codec.DecoderException;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

/** How simple things are written into a packet, see {@link StreamCodec}. */
public final class ByteBufCodecs {
    public static final StreamCodec<FriendlyByteBuf, Integer> VAR_INT = StreamCodec.of(FriendlyByteBuf::writeVarInt, FriendlyByteBuf::readVarInt);
    public static final StreamCodec<FriendlyByteBuf, Float> FLOAT = StreamCodec.of(FriendlyByteBuf::writeFloat, FriendlyByteBuf::readFloat);
    public static final StreamCodec<FriendlyByteBuf, Boolean> BOOL = StreamCodec.of(FriendlyByteBuf::writeBoolean, FriendlyByteBuf::readBoolean);
    public static final StreamCodec<FriendlyByteBuf, ResourceLocation> ID = StreamCodec.of(FriendlyByteBuf::writeResourceLocation, FriendlyByteBuf::readResourceLocation);
    /** Also none. The count is written in full, the game's own way stops at 127. */
    public static final StreamCodec<FriendlyByteBuf, ItemStack> STACK = StreamCodec.of((buf, s) -> {
        buf.writeVarInt(s.isEmpty() ? 0 : s.getCount());
        if (!s.isEmpty()) buf.writeItemStack(s.copyWithCount(1), false);
    }, buf -> {
        int count = buf.readVarInt();
        if (count == 0) return ItemStack.EMPTY;
        ItemStack s = buf.readItem();
        s.setCount(count);
        return s;
    });

    private ByteBufCodecs() {}

    public static <B extends FriendlyByteBuf, T> Function<StreamCodec<B, T>, StreamCodec<B, List<T>>> list() {
        return list(Integer.MAX_VALUE);
    }

    /** At most so many. */
    public static <B extends FriendlyByteBuf, T> Function<StreamCodec<B, T>, StreamCodec<B, List<T>>> list(int most) {
        return one -> StreamCodec.of((buf, all) -> {
            buf.writeVarInt(all.size());
            for (T t : all) one.encode(buf, t);
        }, buf -> {
            int n = buf.readVarInt();
            if (n < 0 || n > most) throw new DecoderException(n + " are more than " + most);
            List<T> all = new ArrayList<>(Math.min(n, 1024));
            for (int i = 0; i < n; i++) all.add(one.decode(buf));
            return all;
        });
    }

    public static <T> StreamCodec<FriendlyByteBuf, T> idMapper(IntFunction<T> from, ToIntFunction<T> to) {
        return StreamCodec.of((buf, t) -> buf.writeVarInt(to.applyAsInt(t)), buf -> from.apply(buf.readVarInt()));
    }

    public static <T> StreamCodec<FriendlyByteBuf, T> registry(ResourceKey<? extends Registry<T>> of) {
        Registry<T> all = find(of);
        return idMapper(all::byIdOrThrow, all::getId);
    }

    public static <T> StreamCodec<FriendlyByteBuf, Holder<T>> holderRegistry(ResourceKey<? extends Registry<T>> of) {
        Registry<T> all = find(of);
        return idMapper(i -> all.wrapAsHolder(all.byIdOrThrow(i)), h -> all.getId(h.value()));
    }

    @SuppressWarnings("unchecked")
    private static <T> Registry<T> find(ResourceKey<? extends Registry<T>> of) {
        return (Registry<T>) BuiltInRegistries.REGISTRY.get(of.location());
    }
}
