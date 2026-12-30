package com.ak.vexi.standin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.SessionSearchTrees;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import org.apache.logging.log4j.LogManager;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;

/** Builds the creative tabs the way the creative screen asks for them, so that nobody has to build them a second time. */
public final class Tabs {
    private Tabs() {}

    /** Tells the search of the creative screen what is in the tabs, which differs between the loaders. */
    public interface Search {
        void fill(SessionSearchTrees trees, HolderLookup.Provider registries);
    }

    public static Search search = (trees, registries) -> {};
    private static WeakReference<SessionSearchTrees> seen = new WeakReference<>(null);

    /** What the creative screen would ask for now, or null if there is no player yet. */
    public static CreativeModeTab.@Nullable ItemDisplayParameters asked() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return null;
        return new CreativeModeTab.ItemDisplayParameters(player.connection.enabledFeatures(), player.canUseGameMasterBlocks() && mc.options.operatorItemsTab().get(), player.level().registryAccess());
    }

    public static void build(CreativeModeTab.ItemDisplayParameters asked) {
        SessionSearchTrees trees = Minecraft.getInstance().player.connection.searchTrees();
        boolean again = seen.get() == trees, built;
        seen = new WeakReference<>(trees);
        try {
            built = CreativeModeTabs.tryRebuildTabContents(asked.enabledFeatures(), asked.hasPermissions(), asked.holders());
            if (!built && again) {   // JEI starts anew as something was reloaded, which the game does not notice
                fill(asked);
                built = true;
            }
        } catch (RuntimeException | LinkageError e) {
            fill(asked);
            built = true;
        }
        // the creative screen only does this when it built the tabs itself
        if (built) search.fill(trees, asked.holders());
    }

    /** Each tab by itself, so a broken one costs only its own items. The search takes from the others and comes last. */
    private static void fill(CreativeModeTab.ItemDisplayParameters asked) {
        for (boolean plain : new boolean[] {true, false}) for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
            if ((tab.getType() == CreativeModeTab.Type.CATEGORY) != plain) continue;
            try {
                tab.buildContents(asked);
            } catch (RuntimeException | LinkageError e) {
                LogManager.getLogger().error("The creative tab \"{}\" could not be read, its items will be missing", tab.getDisplayName().getString(), e);
            }
        }
    }
}
