package com.ak.vexi.mixin.fabric;

import com.ak.vexi.loader.ClientLoader;
import com.ak.vexi.loader.ScreenListener;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Over a screen without slots, and our tooltips over everything. */
@Mixin(Screen.class)
abstract class ScreenMixin {
    @Inject(method = "renderWithTooltip", at = @At("HEAD"))
    private void vexi$frame(GuiGraphics g, int mx, int my, float part, CallbackInfo info) {
        ClientLoader.tell(ScreenListener::frame);
    }

    @Inject(method = "renderWithTooltip", at = @At("TAIL"))
    private void vexi$draw(GuiGraphics g, int mx, int my, float part, CallbackInfo info) {
        Screen screen = (Screen) (Object) this;
        if (!(screen instanceof AbstractContainerScreen<?>)) ClientLoader.tell(l -> l.draw(screen, g, mx, my));
        ClientLoader.tell(l -> l.last(g));
    }
}
