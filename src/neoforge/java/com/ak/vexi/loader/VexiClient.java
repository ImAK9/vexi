package com.ak.vexi.loader;

import com.ak.vexi.Viewer;
import com.ak.vexi.client.ViewerClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** Where NeoForge starts the viewer's client side. */
@Mod(value = Viewer.ID, dist = Dist.CLIENT)
public final class VexiClient {
    public VexiClient(IEventBus modBus, ModContainer mod) {
        mod.registerExtensionPoint(IConfigScreenFactory.class, (of, parent) -> ViewerClient.settings(parent));
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.registerCategory(ViewerClient.KEYS);
            for (KeyMapping k : ViewerClient.keys()) e.register(k);
        });
        modBus.addListener((AddClientReloadListenersEvent e) -> e.addListener(Viewer.id("book"), (ResourceManagerReloadListener) manager -> ViewerClient.refresh()));
        modBus.addListener((RegisterClientTooltipComponentFactoriesEvent e) -> ViewerClient.tooltips(e::register));
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerAbove(VanillaGuiLayers.AFTER_CAMERA_DECORATIONS, Viewer.id("pinned"), (g, time) -> ViewerClient.pinned(g)));
        modBus.addListener((FMLLoadCompleteEvent e) -> e.enqueueWork(ViewerClient::ready));
        ViewerClient.start();
    }
}
