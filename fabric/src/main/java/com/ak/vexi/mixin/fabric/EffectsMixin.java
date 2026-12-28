package com.ak.vexi.mixin.fabric;

import com.ak.vexi.loader.ClientLoader;
import com.ak.vexi.loader.ScreenListener;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Effects beside the inventory are small from this width on, as the item list needs the room. */
@Mixin(EffectsInInventory.class)
abstract class EffectsMixin {
    @ModifyConstant(method = "extractRenderState", constant = @Constant(intValue = 120))
    private int vexi$small(int wide) {
        return ClientLoader.took(ScreenListener::smallEffects) ? Integer.MAX_VALUE : wide;
    }
}
