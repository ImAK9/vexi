package com.ak.vexi.mixin.fabric;

import com.ak.vexi.loader.ClientLoader;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Over a window with slots, under what the mouse carries and the tooltips. */
@Mixin(AbstractContainerScreen.class)
abstract class ContainerScreenMixin {
    @Shadow
    protected int leftPos, topPos;

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderLabels(Lnet/minecraft/client/gui/GuiGraphics;II)V", shift = At.Shift.AFTER))
    private void vexi$draw(GuiGraphics g, int mx, int my, float part, CallbackInfo info) {
        g.pose().pushPose();
        g.pose().translate(-leftPos, -topPos, 0);
        RenderSystem.enableDepthTest();
        ClientLoader.tell(l -> l.draw((AbstractContainerScreen<?>) (Object) this, g, mx, my));
        g.flush();
        RenderSystem.disableDepthTest();   // as it was
        g.pose().popPose();
    }

    @Unique
    private boolean vexi$used;

    @Inject(method = "keyPressed", at = @At("HEAD"))
    private void vexi$before(int key, int scan, int modifiers, CallbackInfoReturnable<Boolean> info) {
        vexi$used = false;
    }

    @WrapOperation(method = "keyPressed", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;checkHotbarKeyPressed(II)Z"))
    private boolean vexi$hotbar(AbstractContainerScreen<?> screen, int key, int scan, Operation<Boolean> rest) {
        return vexi$used = rest.call(screen, key, scan);
    }

    @Inject(method = "keyPressed", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ClickType;)V"))
    private void vexi$slot(int key, int scan, int modifiers, CallbackInfoReturnable<Boolean> info) {
        vexi$used = true;
    }

    /** These windows say that they had a use for every key, even if they did nothing with it. */
    @Inject(method = "keyPressed", at = @At("TAIL"))
    private void vexi$after(int key, int scan, int modifiers, CallbackInfoReturnable<Boolean> info) {
        if (!vexi$used) ClientLoader.unused = true;
    }
}
