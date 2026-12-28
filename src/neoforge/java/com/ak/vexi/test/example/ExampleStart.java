package com.ak.vexi.test.example;

import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

/** How the example starts on NeoForge. */
final class ExampleStart {
    private ExampleStart() {}

    /** Never called: only shows how. */
    static void constructor() {
        // <wiki send>
        // in your mod's constructor, on both sides
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent e) -> e.sendRecipes(PressRecipe.TYPE.get()));
        // </wiki>
    }
}
