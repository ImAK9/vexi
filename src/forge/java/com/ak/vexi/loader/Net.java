package com.ak.vexi.loader;

import com.ak.vexi.find.Finds;
import com.ak.vexi.net.codec.StreamCodec;
import com.ak.vexi.net.CraftSteps;
import com.ak.vexi.net.FillGrid;
import com.ak.vexi.net.FillSlots;
import com.ak.vexi.net.TakeItem;
import com.ak.vexi.Viewer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.Optional;

/** What client and server send each other. */
final class Net {
    private static final String VERSION = "1";
    /** A client may join a server without the viewer, and the other way round. */
    static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(Viewer.id("main"), () -> VERSION, NetworkRegistry.acceptMissingOr(VERSION), NetworkRegistry.acceptMissingOr(VERSION));

    private static int next;

    private Net() {}

    static void register() {
        toServer(FillGrid.class, FillGrid.STREAM_CODEC, FillGrid::receive);
        toServer(FillSlots.class, FillSlots.STREAM_CODEC, FillSlots::receive);
        toServer(TakeItem.class, TakeItem.STREAM_CODEC, TakeItem::receive);
        toServer(CraftSteps.class, CraftSteps.STREAM_CODEC, CraftSteps::receive);
        toClient(CraftSteps.Crafted.class, CraftSteps.Crafted.STREAM_CODEC, crafted -> CraftSteps.Crafted.listener.accept(crafted));
        Parts.Whole whole = new Parts.Whole();
        toClient(Parts.class, Parts.STREAM_CODEC, part -> {
            Finds finds = whole.add(part);
            if (finds != null) Finds.listener.accept(finds);
        });
    }

    private static <T> void toServer(Class<T> what, StreamCodec<FriendlyByteBuf, T> codec, BiConsumer<T, ServerPlayer> receive) {
        CHANNEL.registerMessage(next++, what, (t, buf) -> codec.encode(buf, t), codec::decode, (t, context) -> {
            context.get().enqueueWork(() -> {
                ServerPlayer player = context.get().getSender();
                if (player != null) receive.accept(t, player);
            });
            context.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    private static <T> void toClient(Class<T> what, StreamCodec<FriendlyByteBuf, T> codec, Consumer<T> receive) {
        CHANNEL.registerMessage(next++, what, (t, buf) -> codec.encode(buf, t), codec::decode, (t, context) -> {
            context.get().enqueueWork(() -> receive.accept(t));
            context.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
}
