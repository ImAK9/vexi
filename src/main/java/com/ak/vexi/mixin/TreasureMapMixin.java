package com.ak.vexi.mixin;

import com.ak.vexi.find.TradeReader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/** While trades are read a map to a far place is an empty one with the same name and price, without looking for that place. */
@Mixin(targets = "net.minecraft.world.entity.npc.VillagerTrades$TreasureMapForEmeralds")
abstract class TreasureMapMixin {
    @Shadow
    @Final
    private int emeraldCost;
    @Shadow
    @Final
    private String displayName;
    @Shadow
    @Final
    private int maxUses;
    @Shadow
    @Final
    private int villagerXp;

    @Inject(method = "getOffer", at = @At("HEAD"), cancellable = true)
    private void vexi$plain(CallbackInfoReturnable<MerchantOffer> offer) {
        if (!TradeReader.reading()) return;
        ItemStack map = new ItemStack(Items.FILLED_MAP);
        map.set(DataComponents.ITEM_NAME, Component.translatable(displayName));
        offer.setReturnValue(new MerchantOffer(new ItemCost(Items.EMERALD, emeraldCost), Optional.of(new ItemCost(Items.COMPASS)), map, maxUses, villagerXp, 0.2F));
    }
}
