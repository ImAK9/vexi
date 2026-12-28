package com.ak.vexi.mixin.fabric;

import com.ak.vexi.loader.ClientLoader;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
import net.minecraft.world.item.crafting.RecipeManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every server sends its recipes to everybody. */
@Mixin(ClientPacketListener.class)
abstract class RecipesMixin {
    @Shadow
    @Final
    private RecipeManager recipeManager;

    @Inject(method = "handleUpdateRecipes", at = @At("TAIL"))
    private void vexi$recipes(ClientboundUpdateRecipesPacket sent, CallbackInfo info) {
        ClientLoader.received(recipeManager);
    }
}
