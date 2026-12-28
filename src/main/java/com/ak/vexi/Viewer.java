package com.ak.vexi;

import com.ak.vexi.find.Finder;
import com.ak.vexi.find.Finds;
import com.ak.vexi.net.FillGrid;
import com.ak.vexi.net.FillSlots;
import com.ak.vexi.net.TakeItem;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.Logger;

/**
 * The recipe viewer. This side runs on the server too: it sends the game's recipes to the players (Minecraft itself no longer
 * does) and fills the crafting grid when a player presses the + on a recipe. Everything on screen is in client/.
 */
@Mod(Viewer.ID)
public final class Viewer {
    /** The only place the id is written in the code; gradle.properties and the assets and data folders hold it too. */
    public static final String ID = "vexi";
    public static final Logger LOG = LogUtils.getLogger();

    public Viewer(IEventBus modBus) {
        // Only the game's own types: other mods send the ones their screens need, and whatever is sent is shown.
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent e) -> e.sendRecipes(RecipeType.CRAFTING, RecipeType.SMELTING, RecipeType.BLASTING, RecipeType.SMOKING,
                RecipeType.CAMPFIRE_COOKING, RecipeType.STONECUTTING, RecipeType.SMITHING));
        // optional: a client may join a server without the viewer, and the other way round
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").optional().playToServer(FillGrid.TYPE, FillGrid.STREAM_CODEC, FillGrid::receive)
                .playToServer(FillSlots.TYPE, FillSlots.STREAM_CODEC, FillSlots::receive)
                .playToServer(TakeItem.TYPE, TakeItem.STREAM_CODEC, TakeItem::receive)
                .playToClient(Finds.TYPE, Finds.STREAM_CODEC, (finds, context) -> Finds.listener.accept(finds)));
        Finder.register();
        if (!net.neoforged.fml.loading.FMLEnvironment.isProduction() && Viewer.class.getResource("/data/vexi/structure/test/floor.nbt") != null) com.ak.vexi.test.Tests.register(modBus);   // not in the jar, which other mods' dev runs load
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ID, path);
    }
}
