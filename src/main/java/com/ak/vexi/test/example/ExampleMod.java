package com.ak.vexi.test.example;

import com.ak.vexi.api.AddRecipes;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.client.Plugin;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

/** What the example does outside of its plugin. */
public final class ExampleMod {
    private ExampleMod() {}

    /** Never called: only shows how. */
    static void constructor() {
        // <wiki send>
        // in your mod's constructor, on both sides
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent e) -> e.sendRecipes(PressRecipe.TYPE.get()));
        // </wiki>
    }

    // <wiki test>
    /** From a game test: makes every page of a plugin and throws if one can not be made. */
    public static void check(ServerLevel level, Plugin plugin) {
        AddRecipes recipes = new AddRecipes(level.registryAccess(), level.recipeAccess().recipeMap());
        plugin.recipes(recipes);
        for (Kind<?> kind : recipes.finish()) check(kind);
    }

    private static <R> void check(Kind<R> kind) {
        for (R recipe : kind.recipes())
            if (kind.page().apply(recipe) == null) throw new IllegalStateException(kind.id() + " has no page for " + recipe);
    }
    // </wiki>
}
