package com.ak.vexi;

import com.ak.vexi.find.Finder;
import com.ak.vexi.loader.Loader;
import com.ak.vexi.net.CraftSteps;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

/**
 * The recipe viewer. This side runs on the server too: it tells the players where things are found and
 * fills the crafting grid when somebody presses the + on a recipe. Everything on screen is in client/.
 */
public final class Viewer {
    /** The only place the id is written in the code; gradle.properties and the assets and data folders hold it too. */
    public static final String ID = "vexi";
    public static final Logger LOG = LogUtils.getLogger();

    private Viewer() {}

    /** Called by the loader's own class. */
    public static void start() {
        Finder.register();
        Loader.ticks(CraftSteps::tick);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }
}
