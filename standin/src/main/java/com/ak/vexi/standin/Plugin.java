package com.ak.vexi.standin;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.registration.ISlotDisplayInterpreterRegistration;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.NeoForgeMod;

/** What JEI's plugin for its own screens did besides them: how NeoForge's slots for liquids are read. */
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
}
