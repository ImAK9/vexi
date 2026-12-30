package com.ak.vexi.loader;

import com.ak.vexi.Viewer;
import com.ak.vexi.find.Finds;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The ores, drops and chests of a big pack are too much for one packet, and Fabric does not cut them up here. left: how many parts come after this one. */
public record Parts(byte[] bytes, int left) implements CustomPacketPayload {
    /** The number is that of {@link Finds#TYPE}. */
    public static final Type<Parts> TYPE = new Type<>(Viewer.id("parts_2"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Parts> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.BYTE_ARRAY, Parts::bytes, ByteBufCodecs.VAR_INT, Parts::left, Parts::new);
    private static final int SIZE = 1 << 19;

    static void send(ServerPlayer player, Finds finds) {
        for (Parts part : cut(finds, player.registryAccess(), SIZE)) ServerPlayNetworking.send(player, part);
    }

    public static List<Parts> cut(Finds finds, RegistryAccess registries, int size) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
        try {
            Finds.STREAM_CODEC.encode(buf, finds);
            byte[] all = new byte[buf.readableBytes()];
            buf.readBytes(all);
            List<Parts> parts = new ArrayList<>();
            int count = Math.max(1, (all.length + size - 1) / size);
            for (int i = 0; i < count; i++) parts.add(new Parts(Arrays.copyOfRange(all, i * size, Math.min(all.length, (i + 1) * size)), count - 1 - i));
            return parts;
        } finally {
            buf.release();
        }
    }

    /** Puts them together again. */
    public static final class Whole {
        private final ByteArrayOutputStream come = new ByteArrayOutputStream();

        /** Another server's parts do not belong to these. */
        public void clear() {
            come.reset();
        }

        /** null: more are to come. */
        public @Nullable Finds add(Parts part, RegistryAccess registries) {
            come.writeBytes(part.bytes);
            if (part.left > 0) return null;
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(come.toByteArray()), registries);
            come.reset();
            return Finds.STREAM_CODEC.decode(buf);
        }
    }

    @Override
    public Type<Parts> type() {
        return TYPE;
    }
}
