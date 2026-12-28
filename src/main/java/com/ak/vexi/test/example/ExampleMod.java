package com.ak.vexi.test.example;

import com.ak.vexi.api.AddRecipes;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.client.Plugin;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.RecipeMap;

/** What the example does outside of its plugin. */
public final class ExampleMod {
    private ExampleMod() {}

    // <wiki test>
    /** From a game test: makes every page of a plugin and throws if one can not be made. */
    public static void check(ServerLevel level, Plugin plugin) {
        AddRecipes recipes = new AddRecipes(level.registryAccess(), RecipeMap.create(level.getServer().reloadableRegistries().lookup().lookupOrThrow(Registries.RECIPE)));
        plugin.recipes(recipes);
        for (Kind<?> kind : recipes.finish()) check(kind);
    }

    private static <R> void check(Kind<R> kind) {
        for (R recipe : kind.recipes())
            if (kind.page().apply(recipe) == null) throw new IllegalStateException(kind.id() + " has no page for " + recipe);
    }
    // </wiki>
}
