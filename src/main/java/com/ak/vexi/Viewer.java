package com.ak.vexi;

import com.ak.vexi.find.Finder;
import com.ak.vexi.find.Finds;
import com.ak.vexi.net.FillGrid;
import com.ak.vexi.net.FillSlots;
import com.ak.vexi.net.TakeItem;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.Logger;

/**
 * The recipe viewer. This side runs on the server too: it tells the players where things are found and
 * fills the crafting grid when somebody presses the + on a recipe. Everything on screen is in client/.
 */
@Mod(Viewer.ID)
public final class Viewer {
    /** The only place the id is written in the code; gradle.properties and the assets and data folders hold it too. */
    public static final String ID = "vexi";
    public static final Logger LOG = LogUtils.getLogger();

    public Viewer(IEventBus modBus) {
        // optional: a client may join a server without the viewer, and the other way round
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").optional().playToServer(FillGrid.TYPE, FillGrid.STREAM_CODEC, FillGrid::receive)
                .playToServer(FillSlots.TYPE, FillSlots.STREAM_CODEC, FillSlots::receive)
                .playToServer(TakeItem.TYPE, TakeItem.STREAM_CODEC, TakeItem::receive)
                .playToClient(Finds.TYPE, Finds.STREAM_CODEC, (finds, context) -> Finds.listener.accept(finds)));
        Finder.register();
        if (!net.neoforged.fml.loading.FMLEnvironment.production && Viewer.class.getResource("/data/vexi/structure/test/floor.nbt") != null) com.ak.vexi.test.Tests.register(modBus);   // not in the jar, which other mods' dev runs load
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }
}
