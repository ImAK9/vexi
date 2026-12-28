package com.ak.vexi.mixin.fabric;

import com.ak.vexi.loader.ClientLoader;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.PreeditEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The keys on any screen. Fabric's own events do not tell whether the screen had a use for one. */
@Mixin(value = KeyboardHandler.class, priority = 1500)
abstract class KeyboardMixin {
    @WrapOperation(method = "keyPress", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;keyPressed(Lnet/minecraft/client/input/KeyEvent;)Z"))
    private boolean vexi$key(Screen screen, KeyEvent e, Operation<Boolean> rest) {
        return ClientLoader.took(l -> l.keyBefore(screen, e)) || rest.call(screen, e) || ClientLoader.took(l -> l.keyAfter(screen, e));
    }

    @WrapOperation(method = "charTyped", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;charTyped(Lnet/minecraft/client/input/CharacterEvent;)Z"))
    private boolean vexi$typed(Screen screen, CharacterEvent e, Operation<Boolean> rest) {
        return ClientLoader.took(l -> l.typed(screen, e)) || rest.call(screen, e);
    }

    @WrapOperation(method = "preeditCallback", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyboardHandler;submitPreeditEvent(Lnet/minecraft/client/gui/components/events/GuiEventListener;Lnet/minecraft/client/input/PreeditEvent;)V"))
    private void vexi$composing(GuiEventListener to, PreeditEvent e, Operation<Void> rest) {
        if (!(to instanceof Screen screen) || !ClientLoader.took(l -> l.composing(screen, e))) rest.call(to, e);
    }
}
