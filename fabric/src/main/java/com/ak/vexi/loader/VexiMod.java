package com.ak.vexi.loader;

import com.ak.vexi.Viewer;
import com.ak.vexi.find.Finds;
import com.ak.vexi.net.CraftSteps;
import com.ak.vexi.net.FillGrid;
import com.ak.vexi.net.FillSlots;
import com.ak.vexi.net.TakeItem;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.BiConsumer;

/** Where Fabric starts the viewer. */
public final class VexiMod implements ModInitializer {
    /** What a big pack's ores, drops and chests may take, in bytes; Fabric sends it in parts. */
    private static final int MOST = 32 << 20;

    @Override
    public void onInitialize() {
        toServer(FillGrid.TYPE, FillGrid.STREAM_CODEC, FillGrid::receive);
        toServer(FillSlots.TYPE, FillSlots.STREAM_CODEC, FillSlots::receive);
        toServer(TakeItem.TYPE, TakeItem.STREAM_CODEC, TakeItem::receive);
        toServer(CraftSteps.TYPE, CraftSteps.STREAM_CODEC, CraftSteps::receive);
        PayloadTypeRegistry.clientboundPlay().register(CraftSteps.Crafted.TYPE, CraftSteps.Crafted.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().registerLarge(Finds.TYPE, Finds.STREAM_CODEC, MOST);
        Viewer.start();
    }

    private static <T extends CustomPacketPayload> void toServer(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec, BiConsumer<T, ServerPlayer> what) {
        PayloadTypeRegistry.serverboundPlay().register(type, codec);
        ServerPlayNetworking.registerGlobalReceiver(type, (sent, context) -> what.accept(sent, context.player()));
    }
}
