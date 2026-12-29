package com.ak.vexi.loader;

import com.ak.vexi.Viewer;
import com.ak.vexi.client.ViewerClient;
import com.ak.vexi.find.Finds;
import com.ak.vexi.net.CraftSteps;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/** Where Fabric starts the viewer's client side. */
public final class VexiClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        for (KeyMapping k : ViewerClient.keys()) KeyBindingHelper.registerKeyBinding(k);
        KeyMapping.resetMapping();
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() {
                return Viewer.id("book");
            }

            @Override
            public void onResourceManagerReload(ResourceManager manager) {
                ViewerClient.refresh();
            }
        });
        Map<Class<?>, Function<TooltipComponent, ClientTooltipComponent>> pictures = new HashMap<>();
        ViewerClient.tooltips(new ViewerClient.Tooltips() {
            @Override
            public <T extends TooltipComponent> void add(Class<T> of, Function<? super T, ? extends ClientTooltipComponent> picture) {
                pictures.put(of, t -> picture.apply(of.cast(t)));
            }
        });
        TooltipComponentCallback.EVENT.register(t -> pictures.containsKey(t.getClass()) ? pictures.get(t.getClass()).apply(t) : null);
        ClientPlayNetworking.registerGlobalReceiver(CraftSteps.Crafted.TYPE, (crafted, context) -> CraftSteps.Crafted.listener.accept(crafted));
        ClientPlayNetworking.registerGlobalReceiver(Finds.TYPE, (finds, context) -> Finds.listener.accept(finds));
        Parts.Whole whole = new Parts.Whole();
        ClientPlayConnectionEvents.INIT.register((connection, client) -> whole.clear());
        ClientPlayNetworking.registerGlobalReceiver(Parts.TYPE, (part, context) -> {
            Finds finds = whole.add(part, context.player().registryAccess());
            if (finds != null) Finds.listener.accept(finds);
        });
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> ViewerClient.ready());
        ViewerClient.start();
    }
}
