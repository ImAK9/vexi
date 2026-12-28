package com.ak.vexi.mixin.fabric;

import com.ak.vexi.Viewer;
import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Fabric is not told which kinds of recipes to send but which forms of them, and every mod may have its own form of a crafting recipe.
 * It sorts them out while they are read, so it must know before that.
 */
@Mixin(value = RecipeMap.class, priority = 900)
abstract class RecipeMapMixin {
    @Inject(method = "create", at = @At("HEAD"))
    private static void vexi$send(HolderLookup<Recipe<?>> recipes, CallbackInfoReturnable<RecipeMap> info) {
        var kinds = List.of(Viewer.SENT);
        recipes.listElements().forEach(recipe -> {
            var form = recipe.value().getSerializer();
            if (kinds.contains(recipe.value().getType()) && form.streamCodec() != null) RecipeSynchronization.synchronizeRecipeSerializer(form);
        });
    }
}
