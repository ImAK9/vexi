package com.ak.vexi.loader;

import com.ak.vexi.client.ViewerClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.fml.ModLoadingContext;

/** Where Forge starts the viewer's client side. */
final class VexiClient {
    private VexiClient() {}

    static void start(IEventBus modBus) {
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class, () -> new ConfigScreenHandler.ConfigScreenFactory((game, parent) -> ViewerClient.settings(parent)));
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            for (KeyMapping k : ViewerClient.keys()) e.register(k);
        });
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) manager -> ViewerClient.refresh()));
        modBus.addListener((RegisterClientTooltipComponentFactoriesEvent e) -> ViewerClient.tooltips(e::register));
        modBus.addListener((RegisterGuiOverlaysEvent e) -> e.registerBelowAll("pinned", (gui, g, time, wide, high) -> ViewerClient.pinned(g)));
        modBus.addListener((FMLLoadCompleteEvent e) -> e.enqueueWork(ViewerClient::ready));
        ViewerClient.start();
    }
}
