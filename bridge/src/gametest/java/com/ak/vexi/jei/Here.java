package com.ak.vexi.jei;

import mezz.jei.api.IModPlugin;
import mezz.jei.neoforge.platform.FluidHelper;
import mezz.jei.neoforge.startup.ForgePluginFinder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.function.Supplier;

/** What the tests need of the loader. There is one class of this name for each, with the same methods. */
@Mod(Bridge.ID)
public final class Here {
    static final FluidHelper LIQUIDS = new FluidHelper();
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, "testmod");
    static final Supplier<RecipeType<Core.Squash>> SQUASHING = TYPES.register("squash", RecipeType::simple);

    public Here(IEventBus bus) {
        TYPES.register(bus);
        if (PackRun.isAsked()) NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> PackRun.run(e.getServer().overworld()));
        bus.addListener((RegisterGameTestsEvent event) -> event.register(BridgeTests.class));
    }

    static ServerPlayer nobody(ServerLevel level) {
        return FakePlayerFactory.getMinecraft(level);
    }

    static List<IModPlugin> plugins() {
        return ForgePluginFinder.getModPlugins();
    }
}
