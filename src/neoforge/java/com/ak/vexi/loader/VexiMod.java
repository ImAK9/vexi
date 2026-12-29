package com.ak.vexi.loader;

import com.ak.vexi.Viewer;
import com.ak.vexi.find.Finds;
import com.ak.vexi.net.CraftSteps;
import com.ak.vexi.net.FillGrid;
import com.ak.vexi.net.FillSlots;
import com.ak.vexi.net.TakeItem;
import com.ak.vexi.test.NeoTests;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadHandler;

import java.util.function.BiConsumer;

/** Where NeoForge starts the viewer. */
@Mod(Viewer.ID)
public final class VexiMod {
    public VexiMod(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent e) -> e.sendRecipes(Viewer.SENT));
        // optional: a client may join a server without the viewer, and the other way round
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").optional().playToServer(FillGrid.TYPE, FillGrid.STREAM_CODEC, from(FillGrid::receive))
                .playToServer(FillSlots.TYPE, FillSlots.STREAM_CODEC, from(FillSlots::receive))
                .playToServer(TakeItem.TYPE, TakeItem.STREAM_CODEC, from(TakeItem::receive))
                .playToServer(CraftSteps.TYPE, CraftSteps.STREAM_CODEC, from(CraftSteps::receive))
                .playToClient(CraftSteps.Crafted.TYPE, CraftSteps.Crafted.STREAM_CODEC, (crafted, context) -> CraftSteps.Crafted.listener.accept(crafted))
                .playToClient(Finds.TYPE, Finds.STREAM_CODEC, (finds, context) -> Finds.listener.accept(finds)));
        Viewer.start();
        if (!FMLEnvironment.isProduction() && Viewer.class.getResource("/data/vexi/structure/test/floor.nbt") != null) NeoTests.register(modBus);   // not in the jar, which other mods' dev runs load
    }

    private static <T extends CustomPacketPayload> IPayloadHandler<T> from(BiConsumer<T, ServerPlayer> what) {
        return (sent, context) -> {
            if (context.player() instanceof ServerPlayer player) what.accept(sent, player);
        };
    }
}
