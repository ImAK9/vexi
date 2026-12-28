package com.ak.vexi.mixin.fabric;

import com.ak.vexi.loader.ClientLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Before a screen opens or closes. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Shadow
    public @Nullable Screen screen;

    @Inject(method = "setScreen", at = @At("HEAD"))
    private void vexi$screen(@Nullable Screen next, CallbackInfo info) {
        Screen old = screen;
        if (next != null) ClientLoader.tell(l -> l.opening(next));
        if (old != null && old != next) ClientLoader.tell(l -> l.closing(old));
    }
}
