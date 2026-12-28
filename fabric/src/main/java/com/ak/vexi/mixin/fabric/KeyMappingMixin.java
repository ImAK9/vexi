package com.ak.vexi.mixin.fabric;

import com.ak.vexi.loader.Keys;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Our keys work in windows only, so the game's own list must not turn them and walking red. */
@Mixin(KeyMapping.class)
abstract class KeyMappingMixin {
    @Inject(method = "same", at = @At("HEAD"), cancellable = true)
    private void vexi$same(KeyMapping other, CallbackInfoReturnable<Boolean> info) {
        if (other instanceof Keys.Ours && !((Object) this instanceof Keys.Ours)) info.setReturnValue(other.same((KeyMapping) (Object) this));
    }
}
