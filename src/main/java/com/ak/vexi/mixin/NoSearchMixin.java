package com.ak.vexi.mixin;

import com.ak.vexi.find.TradeReader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** While trades are read no far place is looked for, as that takes seconds: a map of another mod then is an offer that can not be read. */
@Mixin(ServerLevel.class)
abstract class NoSearchMixin {
    /** By its name in the code and by the one players' games have. */
    @Inject(method = {"findNearestMapStructure", "m_215011_"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void vexi$none(CallbackInfoReturnable<BlockPos> found) {
        if (TradeReader.reading()) found.setReturnValue(null);
    }
}
