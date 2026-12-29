package com.ak.vexi.loader;

import com.ak.vexi.Viewer;
import com.ak.vexi.client.ViewerClient;
import com.ak.vexi.find.Finds;
import com.ak.vexi.net.CraftSteps;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ClientTooltipComponentCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/** Where Fabric starts the viewer's client side. */
public final class VexiClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        KeyMapping.Category.register(ViewerClient.KEYS.id());
        for (KeyMapping k : ViewerClient.keys()) KeyMappingHelper.registerKeyMapping(k);
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(Viewer.id("book"), (ResourceManagerReloadListener) manager -> ViewerClient.refresh());
        Map<Class<?>, Function<TooltipComponent, ClientTooltipComponent>> pictures = new HashMap<>();
        ViewerClient.tooltips(new ViewerClient.Tooltips() {
            @Override
            public <T extends TooltipComponent> void add(Class<T> of, Function<? super T, ? extends ClientTooltipComponent> picture) {
                pictures.put(of, t -> picture.apply(of.cast(t)));
            }
        });
        ClientTooltipComponentCallback.EVENT.register(t -> pictures.containsKey(t.getClass()) ? pictures.get(t.getClass()).apply(t) : null);
        HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, Viewer.id("pinned"), (g, time) -> ViewerClient.pinned(g));
        ClientPlayNetworking.registerGlobalReceiver(CraftSteps.Crafted.TYPE, (crafted, context) -> CraftSteps.Crafted.listener.accept(crafted));
        ClientPlayNetworking.registerGlobalReceiver(Finds.TYPE, (finds, context) -> Finds.listener.accept(finds));
        // Only a server knows which forms of recipes it will send, but it asks first which ones we take: all. Our own world's server said it already.
        ClientConfigurationConnectionEvents.INIT.register((connection, client) -> {
            if (!client.hasSingleplayerServer()) BuiltInRegistries.RECIPE_SERIALIZER.stream().filter(s -> s.streamCodec() != null).forEach(RecipeSynchronization::synchronizeRecipeSerializer);
        });
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> ViewerClient.ready());
        ViewerClient.start();
    }
}
