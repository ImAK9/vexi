package com.ak.vexi.mixin.fabric;

import com.ak.vexi.client.Click;
import com.ak.vexi.loader.ClientLoader;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The mouse on any screen, before the screen itself. Fabric's own events do not tell of dragging. The numbers are the game's nameless methods inside onPress and handleAccumulatedMovement. */
@Mixin(value = MouseHandler.class, priority = 1500)
abstract class MouseMixin {
    @WrapOperation(method = "method_1611", remap = false, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseClicked(DDI)Z", remap = true))
    private static boolean vexi$pressed(Screen screen, double x, double y, int button, Operation<Boolean> rest) {
        return ClientLoader.took(l -> l.pressed(screen, new Click(x, y, button))) || rest.call(screen, x, y, button);
    }

    @WrapOperation(method = "method_1605", remap = false, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseReleased(DDI)Z", remap = true))
    private static boolean vexi$released(Screen screen, double x, double y, int button, Operation<Boolean> rest) {
        return ClientLoader.took(l -> l.released(screen, new Click(x, y, button))) || rest.call(screen, x, y, button);
    }

    @WrapOperation(method = "method_55795", remap = false, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseDragged(DDIDD)Z", remap = true))
    private boolean vexi$dragged(Screen screen, double x, double y, int button, double dx, double dy, Operation<Boolean> rest) {
        return ClientLoader.took(l -> l.dragged(screen, new Click(x, y, button), dx, dy)) || rest.call(screen, x, y, button, dx, dy);
    }

    @WrapOperation(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseScrolled(DDDD)Z"))
    private boolean vexi$scrolled(Screen screen, double mx, double my, double sideways, double by, Operation<Boolean> rest) {
        return ClientLoader.took(l -> l.scrolled(screen, mx, my, by)) || rest.call(screen, mx, my, sideways, by);
    }
}
