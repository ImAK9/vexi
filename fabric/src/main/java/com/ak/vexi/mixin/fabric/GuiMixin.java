package com.ak.vexi.mixin.fabric;

import com.ak.vexi.client.ViewerClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The pinned tree lies under everything else on the screen, and goes with F1. */
@Mixin(Gui.class)
abstract class GuiMixin {
    @Inject(method = "renderCameraOverlays", at = @At("TAIL"))
    private void vexi$pinned(GuiGraphics g, DeltaTracker time, CallbackInfo info) {
        ViewerClient.pinned(g);
    }
}
