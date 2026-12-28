package com.ak.vexi.mixin.fabric;

import com.ak.vexi.loader.ClientLoader;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The mouse on any screen, before the screen itself. Fabric's own events do not tell a double click. */
@Mixin(value = MouseHandler.class, priority = 1500)
abstract class MouseMixin {
    @WrapOperation(method = "onButton", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z"))
    private boolean vexi$pressed(Screen screen, MouseButtonEvent e, boolean twice, Operation<Boolean> rest) {
        return ClientLoader.took(l -> l.pressed(screen, e, twice)) || rest.call(screen, e, twice);
    }

    @WrapOperation(method = "onButton", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseReleased(Lnet/minecraft/client/input/MouseButtonEvent;)Z"))
    private boolean vexi$released(Screen screen, MouseButtonEvent e, Operation<Boolean> rest) {
        return ClientLoader.took(l -> l.released(screen, e)) || rest.call(screen, e);
    }

    @WrapOperation(method = "handleAccumulatedMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseDragged(Lnet/minecraft/client/input/MouseButtonEvent;DD)Z"))
    private boolean vexi$dragged(Screen screen, MouseButtonEvent e, double dx, double dy, Operation<Boolean> rest) {
        return ClientLoader.took(l -> l.dragged(screen, e, dx, dy)) || rest.call(screen, e, dx, dy);
    }

    @WrapOperation(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseScrolled(DDDD)Z"))
    private boolean vexi$scrolled(Screen screen, double mx, double my, double sideways, double by, Operation<Boolean> rest) {
        return ClientLoader.took(l -> l.scrolled(screen, mx, my, by)) || rest.call(screen, mx, my, sideways, by);
    }
}
