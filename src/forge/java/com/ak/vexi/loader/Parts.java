package com.ak.vexi.loader;

import com.ak.vexi.find.Finds;
import com.ak.vexi.net.codec.StreamCodec;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The ores, drops and chests of a big pack are too much for one packet, which holds 1 MB. first: nothing came before it. left: how many parts come after this one. */
public record Parts(boolean first, byte[] bytes, int left) {
    static final StreamCodec<FriendlyByteBuf, Parts> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        buf.writeBoolean(p.first);
        buf.writeByteArray(p.bytes);
        buf.writeVarInt(p.left);
    }, buf -> new Parts(buf.readBoolean(), buf.readByteArray(), buf.readVarInt()));
    static final int SIZE = 1 << 19;

    public static List<Parts> cut(Finds finds, int size) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            Finds.STREAM_CODEC.encode(buf, finds);
            byte[] all = new byte[buf.readableBytes()];
            buf.readBytes(all);
            List<Parts> parts = new ArrayList<>();
            int count = Math.max(1, (all.length + size - 1) / size);
            for (int i = 0; i < count; i++) parts.add(new Parts(i == 0, Arrays.copyOfRange(all, i * size, Math.min(all.length, (i + 1) * size)), count - 1 - i));
            return parts;
        } finally {
            buf.release();
        }
    }

    /** Puts them together again. */
    public static final class Whole {
        private final ByteArrayOutputStream come = new ByteArrayOutputStream();

        /** null: more are to come. */
        public @Nullable Finds add(Parts part) {
            if (part.first) come.reset();   // what is left of another server's
            come.writeBytes(part.bytes);
            if (part.left > 0) return null;
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(come.toByteArray()));
            come.reset();
            return Finds.STREAM_CODEC.decode(buf);
        }
    }
}
