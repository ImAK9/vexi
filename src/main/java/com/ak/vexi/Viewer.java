package com.ak.vexi;

import com.ak.vexi.find.Finder;
import com.ak.vexi.loader.Loader;
import com.ak.vexi.net.CraftSteps;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeType;
import org.slf4j.Logger;

/**
 * The recipe viewer. This side runs on the server too: it sends the game's recipes to the players (Minecraft itself no longer
 * does) and fills the crafting grid when a player presses the + on a recipe. Everything on screen is in client/.
 */
public final class Viewer {
    /** The only place the id is written in the code; gradle.properties and the assets and data folders hold it too. */
    public static final String ID = "vexi";
    public static final Logger LOG = LogUtils.getLogger();

    /** The recipes the server is to send. Only the game's own types: other mods send the ones their screens need, and whatever is sent is shown. */
    public static final RecipeType<?>[] SENT = {RecipeType.CRAFTING, RecipeType.SMELTING, RecipeType.BLASTING, RecipeType.SMOKING, RecipeType.CAMPFIRE_COOKING, RecipeType.STONECUTTING, RecipeType.SMITHING, RecipeType.BREWING};

    private Viewer() {}

    /** Called by the loader's own class. */
    public static void start() {
        Finder.register();
        Loader.ticks(CraftSteps::tick);
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ID, path);
    }
}
