package com.ak.vexi.mixin.fabric;

import com.ak.vexi.loader.ClientLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Over a window with slots, under what the mouse carries and the tooltips. All of them draw what is carried with this, also those with a recipe book. */
@Mixin(AbstractContainerScreen.class)
abstract class ContainerScreenMixin {
    @Inject(method = "extractCarriedItem", at = @At("HEAD"))
    private void vexi$draw(GuiGraphicsExtractor g, CallbackInfo info) {
        ClientLoader.tell(l -> l.draw((AbstractContainerScreen<?>) (Object) this, g, g.mouseX(), g.mouseY()));
    }
}
