package com.ak.vexi.mixin;

import com.ak.vexi.client.Fit;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The one place all text goes through. Only while another mod's recipe page is drawn, see {@link Fit}. */
@Mixin(GuiGraphicsExtractor.class)
abstract class GuiTextMixin {
    @Inject(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V", at = @At("HEAD"), cancellable = true)
    private void vexi$fit(Font font, FormattedCharSequence text, int x, int y, int colour, boolean shadow, CallbackInfo info) {
        if (Fit.write((GuiGraphicsExtractor) (Object) this, font, text, x, y, colour, shadow)) info.cancel();
    }
}
