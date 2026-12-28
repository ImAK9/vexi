package com.ak.vexi.standin;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.helpers.IJeiHelpers;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.library.plugins.vanilla.anvil.AnvilHelper;
import mezz.jei.library.plugins.vanilla.anvil.AnvilRecipeMaker;
import net.minecraft.resources.ResourceLocation;

/** The anvil's recipes, worked out when they are asked for. */
@JeiPlugin
public final class Plugin implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath("jei", "vexi_standin");
    }

    @Override
    public void registerAdvanced(IAdvancedRegistration to) {
        IJeiHelpers jei = to.getJeiHelpers();
        to.addTypedRecipeManagerPlugin(RecipeTypes.ANVIL, AnvilRecipeMaker.asked(jei.getVanillaRecipeFactory(), jei.getIngredientManager(), AnvilHelper::getFakeAnvilMenu));
    }
}
