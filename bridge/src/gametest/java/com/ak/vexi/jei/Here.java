package com.ak.vexi.jei;

import cpw.mods.modlauncher.Launcher;
import mezz.jei.api.IModPlugin;
import mezz.jei.forge.platform.FluidHelper;
import mezz.jei.forge.startup.ForgePluginFinder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.RuntimeDistCleaner;
import net.minecraftforge.registries.DeferredRegister;

import java.util.function.Supplier;
import java.util.List;

/** What the tests need of the loader. There is one class of this name for each, with the same methods. */
@Mod(Bridge.ID)
public final class Here {
    static final FluidHelper LIQUIDS = new FluidHelper();
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, "testmod");
    static final Supplier<RecipeType<Core.Squash>> SQUASHING = TYPES.register("squash", () -> RecipeType.simple(new ResourceLocation("testmod", "squash")));

    public Here() {
        // a server may not load the client's classes, but some tests look at them
        if (Launcher.INSTANCE.environment().findLaunchPlugin("runtimedistcleaner").orElseThrow() instanceof RuntimeDistCleaner guard) guard.getExtension().accept(Dist.CLIENT);
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        TYPES.register(bus);
        if (PackRun.isAsked()) MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent e) -> PackRun.run(e.getServer().overworld()));
        bus.addListener((RegisterGameTestsEvent event) -> event.register(BridgeTests.class));
    }

    static ServerPlayer nobody(ServerLevel level) {
        return FakePlayerFactory.getMinecraft(level);
    }

    static List<IModPlugin> plugins() {
        return ForgePluginFinder.getModPlugins();
    }
}
