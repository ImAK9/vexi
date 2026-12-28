package com.ak.vexi.mixin.fabric;

import com.ak.vexi.client.Press;
import com.ak.vexi.loader.ClientLoader;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The keys on any screen. Fabric's own events do not tell whether the screen had a use for one. The numbers are the game's nameless methods inside keyPress and charTyped. */
@Mixin(value = KeyboardHandler.class, priority = 1500)
abstract class KeyboardMixin {
    @WrapOperation(method = "method_1454", remap = false, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;keyPressed(III)Z", remap = true))
    private static boolean vexi$key(Screen screen, int key, int scan, int modifiers, Operation<Boolean> rest) {
        Press e = new Press(key, scan, modifiers);
        if (ClientLoader.took(l -> l.keyBefore(screen, e))) return true;
        ClientLoader.unused = false;
        boolean used = rest.call(screen, key, scan, modifiers);
        return used && !ClientLoader.unused || ClientLoader.took(l -> l.keyAfter(screen, e)) || used;
    }

    @WrapOperation(method = {"method_1458", "method_1473"}, remap = false, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/events/GuiEventListener;charTyped(CI)Z", remap = true))
    private static boolean vexi$typed(GuiEventListener to, char c, int modifiers, Operation<Boolean> rest) {
        return to instanceof Screen screen && ClientLoader.took(l -> l.typed(screen, c, modifiers)) || rest.call(to, c, modifiers);
    }
}
