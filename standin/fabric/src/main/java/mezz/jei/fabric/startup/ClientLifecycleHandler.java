package mezz.jei.fabric.startup;

import com.ak.vexi.standin.Keys;
import com.ak.vexi.standin.Tabs;
import mezz.jei.common.Internal;
import mezz.jei.common.network.IConnectionToServer;
import mezz.jei.fabric.events.JeiLifecycleEvents;
import mezz.jei.fabric.network.ClientNetworkHandler;
import mezz.jei.fabric.network.ConnectionToServer;
import mezz.jei.library.config.JeiConfigData;
import mezz.jei.library.startup.JeiStarter;
import mezz.jei.library.startup.StartData;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeMap;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.List;

/** In the place of JEI's class of this name, after which it is made (MIT, mezz): it starts and stops JEI's core the same way, but has no keys and no screens of its own. */
public class ClientLifecycleHandler {
    private static final Logger LOG = LogManager.getLogger();
    private final JeiStarter starter;
    private boolean running, recipesCame;

    public ClientLifecycleHandler(JeiConfigData settings) {
        IConnectionToServer server = new ConnectionToServer();
        Internal.setServerConnection(server);
        Internal.setKeyMappings(Keys.make());
        Tabs.search = (trees, registries) -> {
            List<ItemStack> in = List.copyOf(CreativeModeTabs.searchTab().getDisplayItems());
            trees.updateCreativeTooltips(registries, in);
            trees.updateCreativeTags(in);
        };
        ClientNetworkHandler.registerClientPacketHandler(server);
        starter = new JeiStarter(new StartData(FabricPluginFinder.getModPlugins(), server, settings));
    }

    public void registerEvents() {
        JeiLifecycleEvents.AFTER_RECIPES_UPDATED.register(() -> {
            if (!recipesCame) Internal.clearClientRecipes();
            recipesCame = false;
            stop();
            start();
        });
        // a server that never sends its recipes
        ScreenEvents.AFTER_INIT.register((minecraft, screen, width, height) -> {
            if (!running && screen instanceof AbstractContainerScreen && minecraft.player != null) start();
        });
        JeiLifecycleEvents.GAME_STOP.register(() -> {
            recipesCame = false;
            stop();
        });
    }

    public void onRecipesSynchronized(RecipeMap recipes) {
        Internal.setClientSyncedRecipes(recipes);
        recipesCame = true;
    }

    public ResourceManagerReloadListener getReloadListener() {
        return manager -> {
            // a world in one's own game tells it on the server's thread too
            if (Minecraft.getInstance().isSameThread()) restartJei();
        };
    }

    public void restartJei() {
        if (!running) return;
        stop();
        start();
    }

    private void start() {
        if (running || Minecraft.getInstance().level == null) return;
        starter.start();
        running = true;
    }

    private void stop() {
        if (!running) return;
        LOG.info("Stopping JEI");
        starter.stop();
        running = false;
    }
}
