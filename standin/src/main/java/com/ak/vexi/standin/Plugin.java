package com.ak.vexi.standin;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.helpers.IJeiHelpers;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.registration.ISlotDisplayInterpreterRegistration;
import mezz.jei.library.plugins.vanilla.anvil.AnvilHelper;
import mezz.jei.library.plugins.vanilla.anvil.AnvilRecipeMaker;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.neoforged.neoforge.common.NeoForgeMod;

import java.util.Objects;

/** What JEI's plugin for its own screens did besides them, how NeoForge's slots for liquids are read; and the anvil's recipes, worked out when they are asked for. */
@JeiPlugin
public final class Plugin implements IModPlugin {
    @Override
    public Identifier getPluginUid() {
        return Identifier.fromNamespaceAndPath("jei", "vexi_standin");
    }

    @Override
    public void registerSlotDisplayInterpreters(ISlotDisplayInterpreterRegistration to) {
        to.register(NeoForgeMod.FLUID_SLOT_DISPLAY.get(), NeoForgeTypes.FLUID_STACK, (slot, context, says) -> says.setWildcardForSubtypes(true));
        to.register(NeoForgeMod.FLUID_TAG_SLOT_DISPLAY.get(), NeoForgeTypes.FLUID_STACK, (slot, context, says) -> says.setTagKey(slot.tag()).setWildcardForSubtypes(true));
    }

    @Override
    public void registerAdvanced(IAdvancedRegistration to) {
        IJeiHelpers jei = to.getJeiHelpers();
        to.addSimpleRecipeManagerPlugin(RecipeTypes.ANVIL, AnvilRecipeMaker.asked(jei.getVanillaRecipeFactory(), jei.getIngredientManager(), SlotDisplayContext.fromLevel(Objects.requireNonNull(Minecraft.getInstance().level)), AnvilHelper::getFakeAnvilMenu));
    }
}
