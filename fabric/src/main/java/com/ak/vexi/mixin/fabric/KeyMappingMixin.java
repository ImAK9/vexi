package com.ak.vexi.mixin.fabric;

import com.ak.vexi.loader.Keys;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/** Our keys work in windows only, so they must not take the walking keys, nor turn them red in the game's own list. */
@Mixin(KeyMapping.class)
abstract class KeyMappingMixin {
    @Inject(method = "same", at = @At("HEAD"), cancellable = true)
    private void vexi$same(KeyMapping other, CallbackInfoReturnable<Boolean> info) {
        if (other instanceof Keys.Ours && !((Object) this instanceof Keys.Ours)) info.setReturnValue(other.same((KeyMapping) (Object) this));
    }

    /** The game keeps one thing to do for each key, for while no window is open. */
    @WrapOperation(method = "resetMapping", at = @At(value = "INVOKE", target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private static Object vexi$put(Map<Object, Object> keys, Object key, Object mapping, Operation<Object> rest) {
        return mapping instanceof KeyMapping m && Keys.onlyInWindows(m) ? null : rest.call(keys, key, mapping);
    }
}
