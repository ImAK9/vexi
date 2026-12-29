package com.ak.vexi.standin;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.helpers.IJeiHelpers;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.library.plugins.vanilla.anvil.AnvilHelper;
import mezz.jei.library.plugins.vanilla.anvil.AnvilRecipeMaker;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;

import java.util.Objects;

/** The anvil's recipes, worked out when they are asked for. */
@JeiPlugin
public final class Plugin implements IModPlugin {
    @Override
    public Identifier getPluginUid() {
        return Identifier.fromNamespaceAndPath("jei", "vexi_standin");
    }

    @Override
    public void registerAdvanced(IAdvancedRegistration to) {
        IJeiHelpers jei = to.getJeiHelpers();
        to.addSimpleRecipeManagerPlugin(RecipeTypes.ANVIL, AnvilRecipeMaker.asked(jei.getVanillaRecipeFactory(), jei.getIngredientManager(), SlotDisplayContext.fromLevel(Objects.requireNonNull(Minecraft.getInstance().level)), AnvilHelper::getFakeAnvilMenu));
    }
}
