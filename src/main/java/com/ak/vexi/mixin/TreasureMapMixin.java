package com.ak.vexi.mixin;

import com.ak.vexi.find.TradeReader;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** While trades are read a map to a far place is an empty one with the same name and price, without looking for that place. */
@Mixin(VillagerTrades.TreasureMapForEmeralds.class)
abstract class TreasureMapMixin {
    /** By its name in the code and by the one players' games have. */
    @Inject(method = {"getOffer", "m_213663_"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void vexi$plain(CallbackInfoReturnable<MerchantOffer> offer) {
        if (!TradeReader.reading()) return;
        var of = (VillagerTrades.TreasureMapForEmeralds) (Object) this;
        ItemStack map = new ItemStack(Items.FILLED_MAP);
        map.setHoverName(Component.translatable(of.displayName));
        offer.setReturnValue(new MerchantOffer(new ItemStack(Items.EMERALD, of.emeraldCost), new ItemStack(Items.COMPASS), map, of.maxUses, of.villagerXp, 0.2F));
    }
}
