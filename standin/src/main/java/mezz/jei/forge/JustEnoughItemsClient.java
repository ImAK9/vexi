package mezz.jei.forge;

import com.ak.vexi.standin.Keys;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.constants.ModIds;
import mezz.jei.common.Internal;
import mezz.jei.common.config.IServerConfig;
import mezz.jei.common.gui.IngredientTooltipComponent;
import mezz.jei.common.gui.IngredientsTooltipComponent;
import mezz.jei.common.gui.JeiGuiColors;
import mezz.jei.common.gui.RecipeSlotOptionsTooltipComponent;
import mezz.jei.common.network.ClientPacketRouter;
import mezz.jei.library.config.JeiConfigData;
import mezz.jei.library.config.JeiConfigRegistration;
import mezz.jei.library.gui.ingredients.TagContentTooltipComponent;
import mezz.jei.library.plugins.vanilla.cooking.JeiSmeltingRecipe;
import mezz.jei.library.plugins.vanilla.crafting.JeiShapedRecipe;
import mezz.jei.library.recipes.RecipeSerializers;
import mezz.jei.library.startup.JeiStarter;
import mezz.jei.library.startup.StartData;
import mezz.jei.forge.chat.JeiChatEventHandler;
import mezz.jei.forge.chat.JeiInternalShowCommand;
import mezz.jei.forge.events.PermanentEventSubscriptions;
import mezz.jei.forge.network.ConnectionToServer;
import mezz.jei.forge.network.NetworkHandler;
import mezz.jei.forge.startup.ForgePluginFinder;
import mezz.jei.forge.startup.StartEventObserver;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.client.event.RecipesUpdatedEvent;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/** In the place of JEI's class of this name, after which it is made (MIT, mezz): it starts JEI's core the same way, but has no keys and no screens of its own. */
public class JustEnoughItemsClient {
    private final PermanentEventSubscriptions events;
    private final JeiStarter starter;

    public JustEnoughItemsClient(NetworkHandler network, PermanentEventSubscriptions events, IServerConfig rights) {
        this.events = events;
        JeiConfigData settings = JeiConfigRegistration.register();
        ConnectionToServer server = new ConnectionToServer(network);
        Internal.setServerConnection(server);
        network.registerClientPacketHandler(new ClientPacketRouter(server, rights));
        List<IModPlugin> plugins = ForgePluginFinder.getModPlugins();
        starter = new JeiStarter(new StartData(plugins, server, settings));
        StartEventObserver observer = new StartEventObserver(server, starter::start, starter::stop);
        Internal.setRestartJeiRunnable(observer::restart);
        observer.register(events);
    }

    public void register() {
        Internal.setKeyMappings(Keys.make());
        events.register(RegisterClientReloadListenersEvent.class, e -> {
            e.registerReloadListener(Internal.getTextures().getSpriteUploader());
            e.registerReloadListener((ResourceManagerReloadListener) JeiGuiColors::onResourceManagerReload);
        });
        events.register(RegisterClientTooltipComponentFactoriesEvent.class, e -> {
            e.register(IngredientTooltipComponent.class, Function.identity());
            e.register(IngredientsTooltipComponent.class, Function.identity());
            e.register(RecipeSlotOptionsTooltipComponent.class, Function.identity());
            e.register(TagContentTooltipComponent.class, Function.identity());
        });
        events.register(RecipesUpdatedEvent.class, e -> Internal.setClientSyncedRecipes(List.copyOf(e.getRecipeManager().getRecipes())));
        events.register(GameShuttingDownEvent.class, e -> {
            starter.stop();
            Internal.onClientStopping();
        });
        JeiChatEventHandler.register(events);
        JeiInternalShowCommand.register(events);

        DeferredRegister<RecipeSerializer<?>> serializers = DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, ModIds.JEI_ID);
        serializers.register(events.getModEventBus());
        Supplier<RecipeSerializer<?>> shaped = serializers.register("jei_shaped", JeiShapedRecipe.Serializer::new);
        Supplier<RecipeSerializer<?>> smelting = serializers.register("jei_smelting", () -> JeiSmeltingRecipe.SERIALIZER);
        RecipeSerializers.register(shaped, smelting);
    }
}
