package com.ak.vexi.test.example;

import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;

/** How the example starts on Fabric. */
final class ExampleStart {
    private ExampleStart() {}

    /** Never called: only shows how. */
    static void onInitialize() {
        // <wiki send_fabric>
        // in your mod's onInitialize, on both sides
        RecipeSynchronization.synchronizeRecipeSerializer(PressRecipe.SERIALIZER);
        // </wiki>
    }
}
