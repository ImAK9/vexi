package com.ak.vexi.mixin;

import com.ak.vexi.client.Fit;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringDecomposer;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Mixin;

/** The two places all text goes through. Forge added them, so they are called the same in the game. Only while another mod's recipe page is drawn, see {@link Fit}. */
@Mixin(GuiGraphics.class)
abstract class GuiTextMixin {
    @Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;FFIZ)I", at = @At("HEAD"), cancellable = true, remap = false)
    private void vexi$fit(Font font, FormattedCharSequence text, float x, float y, int colour, boolean shadow, CallbackInfoReturnable<Integer> info) {
        if (Fit.write((GuiGraphics) (Object) this, font, text, x, y, colour, shadow)) info.setReturnValue((int) x + font.width(text));
    }

    @Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;FFIZ)I", at = @At("HEAD"), cancellable = true, remap = false)
    private void vexi$fit(Font font, String text, float x, float y, int colour, boolean shadow, CallbackInfoReturnable<Integer> info) {
        if (text != null && Fit.write((GuiGraphics) (Object) this, font, sink -> StringDecomposer.iterateFormatted(text, Style.EMPTY, sink), x, y, colour, shadow)) info.setReturnValue((int) x + font.width(text));
    }
}
