package com.ak.vexi.mixin;

import com.ak.vexi.client.Fit;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringDecomposer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The two places all text goes through; NeoForge has others. Only while another mod's recipe page is drawn, see {@link Fit}. */
@Mixin(GuiGraphics.class)
abstract class GuiTextMixin {
    @Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)I", at = @At("HEAD"), cancellable = true)
    private void vexi$fit(Font font, FormattedCharSequence text, int x, int y, int colour, boolean shadow, CallbackInfoReturnable<Integer> info) {
        if (Fit.write((GuiGraphics) (Object) this, font, text, x, y, colour, shadow)) info.setReturnValue(x + font.width(text));
    }

    @Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)I", at = @At("HEAD"), cancellable = true)
    private void vexi$fit(Font font, String text, int x, int y, int colour, boolean shadow, CallbackInfoReturnable<Integer> info) {
        if (text != null && Fit.write((GuiGraphics) (Object) this, font, sink -> StringDecomposer.iterateFormatted(text, Style.EMPTY, sink), x, y, colour, shadow)) info.setReturnValue(x + font.width(text));
    }
}
