package mezz.jei.fabric;

import mezz.jei.api.constants.ModIds;
import mezz.jei.common.Internal;
import mezz.jei.common.gui.JeiGuiColors;
import mezz.jei.common.util.MinecraftLocaleSupplier;
import mezz.jei.common.util.Translator;
import mezz.jei.fabric.chat.JeiChatEventHandler;
import mezz.jei.fabric.chat.JeiInternalShowCommand;
import mezz.jei.fabric.events.JeiLifecycleEvents;
import mezz.jei.fabric.startup.ClientLifecycleHandler;
import mezz.jei.library.config.JeiConfigRegistration;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.recipe.v1.sync.ClientRecipeSynchronizedEvent;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.crafting.RecipeMap;

/** In the place of JEI's class of this name, after which it is made (MIT, mezz): it starts JEI's core the same way, but none of its screens. */
public class JustEnoughItemsClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Translator.setLocaleSupplier(new MinecraftLocaleSupplier());
        ClientLifecycleHandler jei = new ClientLifecycleHandler(JeiConfigRegistration.register());
        ClientRecipeSynchronizedEvent.EVENT.register((minecraft, sent) -> {
            var recipes = new RegistrySetBuilder()
                    .add(Registries.RECIPE, all -> sent.recipes().forEach(recipe -> all.register(recipe.id(), recipe.value())))
                    .build(minecraft.level.registryAccess());
            jei.onRecipesSynchronized(RecipeMap.create(recipes.lookupOrThrow(Registries.RECIPE)));
        });
        Internal.setRestartJeiRunnable(jei::restartJei);
        JeiChatEventHandler.register();
        JeiInternalShowCommand.register();
        JeiLifecycleEvents.REGISTER_RESOURCE_RELOAD_LISTENER.register((resources, textures) -> {
            ClientLifecycleEvents.CLIENT_STARTED.register(started -> {
                jei.registerEvents();
                ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(Identifier.fromNamespaceAndPath(ModIds.JEI_ID, "lifecycle"), jei.getReloadListener());
                ResourceManagerReloadListener colours = JeiGuiColors::onResourceManagerReload;
                ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(Identifier.fromNamespaceAndPath(ModIds.JEI_ID, "resources_reload"), colours);
            });
            ClientLifecycleEvents.CLIENT_STOPPING.register(stopping -> Internal.onClientStopping());
        });
    }
}
