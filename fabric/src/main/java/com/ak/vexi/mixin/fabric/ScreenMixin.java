package com.ak.vexi.mixin.fabric;

import com.ak.vexi.loader.ClientLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Over a screen without slots, under its tooltips. */
@Mixin(Screen.class)
abstract class ScreenMixin {
    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;extractDeferredElements()V"))
    private void vexi$draw(GuiGraphicsExtractor g, CallbackInfo info) {
        Screen screen = (Screen) (Object) this;
        if (!(screen instanceof AbstractContainerScreen<?>)) ClientLoader.tell(l -> l.draw(screen, g, g.mouseX(), g.mouseY()));
    }
}
