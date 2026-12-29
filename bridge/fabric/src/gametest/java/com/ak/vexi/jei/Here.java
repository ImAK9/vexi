package com.ak.vexi.jei;

import mezz.jei.api.IModPlugin;
import mezz.jei.fabric.platform.FluidHelper;
import mezz.jei.fabric.startup.FabricPluginFinder;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** What the tests need of the loader. There is one class of this name for each, with the same methods. */
public final class Here implements ModInitializer {
    static {   // Fabric asks for the tests before it starts this
        allowClientClasses();
    }

    static final FluidHelper LIQUIDS = new FluidHelper();
    private static final RecipeType<Core.Squash> SQUASH = new RecipeType<>() {};
    static final Supplier<RecipeType<Core.Squash>> SQUASHING = () -> SQUASH;

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.RECIPE_TYPE, ResourceLocation.parse("testmod:squash"), SQUASH);
        if (PackRun.isAsked()) ServerLifecycleEvents.SERVER_STARTED.register(server -> PackRun.run(server.overworld()));
    }

    @GameTestGenerator
    public static Collection<TestFunction> all() {
        return BridgeTests.all();
    }

    /** In a dev setup Fabric refuses the client's classes on a server, but JEI's core looks at the client. */
    private static void allowClientClasses() {
        try {
            Object loader = Here.class.getClassLoader();
            var parts = loader.getClass().getDeclaredField("delegate");
            parts.setAccessible(true);
            Object steps = parts.get(loader);
            for (var part : Map.of("isDevelopment", false, "envType", EnvType.CLIENT).entrySet()) {
                var field = steps.getClass().getDeclaredField(part.getKey());
                field.setAccessible(true);
                field.set(steps, part.getValue());
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static ServerPlayer nobody(ServerLevel level) {
        return FakePlayer.get(level);
    }

    static List<IModPlugin> plugins() {
        return new ArrayList<>(FabricPluginFinder.getModPlugins());
    }
}
