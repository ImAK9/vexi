package mezz.jei.neoforge;

import com.ak.vexi.standin.Keys;
import com.ak.vexi.standin.Tabs;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.constants.ModIds;
import mezz.jei.common.Internal;
import mezz.jei.common.gui.IngredientTooltipComponent;
import mezz.jei.common.gui.IngredientsTooltipComponent;
import mezz.jei.common.gui.JeiGuiColors;
import mezz.jei.common.gui.RecipeSlotOptionsTooltipComponent;
import mezz.jei.common.network.IConnectionToServer;
import mezz.jei.library.config.JeiConfigData;
import mezz.jei.library.config.JeiConfigRegistration;
import mezz.jei.library.gui.ingredients.TagContentTooltipComponent;
import mezz.jei.library.plugins.vanilla.cooking.JeiSmeltingRecipe;
import mezz.jei.library.plugins.vanilla.crafting.JeiShapedRecipe;
import mezz.jei.library.recipes.RecipeSerializers;
import mezz.jei.library.startup.JeiStarter;
import mezz.jei.library.startup.StartData;
import mezz.jei.neoforge.chat.JeiChatEventHandler;
import mezz.jei.neoforge.chat.JeiInternalShowCommand;
import mezz.jei.neoforge.events.PermanentEventSubscriptions;
import mezz.jei.neoforge.network.NetworkHandler;
import mezz.jei.neoforge.startup.ForgePluginFinder;
import mezz.jei.neoforge.startup.StartEventObserver;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.neoforged.neoforge.client.CreativeModeTabSearchRegistry;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.lifecycle.ClientStoppingEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/** In the place of JEI's class of this name, after which it is made (MIT, mezz): it starts JEI's core the same way, but has no keys and no screens of its own. */
public class JustEnoughItemsClient {
    private final PermanentEventSubscriptions events;
    private final JeiStarter starter;

    public JustEnoughItemsClient(NetworkHandler network, PermanentEventSubscriptions events) {
        this.events = events;
        JeiConfigData settings = JeiConfigRegistration.register();
        IConnectionToServer server = network.getConnectionToServer();
        List<IModPlugin> plugins = ForgePluginFinder.getModPlugins();
        starter = new JeiStarter(new StartData(plugins, server, settings));
        StartEventObserver observer = new StartEventObserver(server, starter::start, starter::stop);
        Internal.setRestartJeiRunnable(observer::restart);
        observer.register(events);
    }

    public void register() {
        Internal.setKeyMappings(Keys.make());
        Tabs.search = (trees, registries) -> {
            for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
                if (!tab.hasSearchBar()) continue;
                List<ItemStack> in = List.copyOf(tab.getDisplayItems());
                trees.updateCreativeTooltips(registries, in, CreativeModeTabSearchRegistry.getNameSearchKey(tab));
                trees.updateCreativeTags(in, CreativeModeTabSearchRegistry.getTagSearchKey(tab));
            }
        };
        events.register(AddClientReloadListenersEvent.class, e -> e.addListener(Identifier.fromNamespaceAndPath(ModIds.JEI_ID, "jei_client"), (ResourceManagerReloadListener) JeiGuiColors::onResourceManagerReload));
        events.register(RegisterClientTooltipComponentFactoriesEvent.class, e -> {
            e.register(IngredientTooltipComponent.class, Function.identity());
            e.register(IngredientsTooltipComponent.class, Function.identity());
            e.register(RecipeSlotOptionsTooltipComponent.class, Function.identity());
            e.register(TagContentTooltipComponent.class, Function.identity());
        });
        events.register(ClientStoppingEvent.class, e -> {
            starter.stop();
            Internal.onClientStopping();
        });
        JeiChatEventHandler.register(events);
        JeiInternalShowCommand.register(events);

        DeferredRegister<RecipeSerializer<?>> serializers = DeferredRegister.create(BuiltInRegistries.RECIPE_SERIALIZER, ModIds.JEI_ID);
        serializers.register(events.getModEventBus());
        Supplier<RecipeSerializer<? extends CraftingRecipe>> shaped = serializers.register("jei_shaped", () -> JeiShapedRecipe.SERIALIZER);
        Supplier<RecipeSerializer<? extends SmeltingRecipe>> smelting = serializers.register("jei_smelting", () -> JeiSmeltingRecipe.SERIALIZER);
        RecipeSerializers.register(shaped, smelting);
    }
}
