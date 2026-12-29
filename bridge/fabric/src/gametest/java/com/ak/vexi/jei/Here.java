package com.ak.vexi.jei;

import mezz.jei.api.IModPlugin;
import mezz.jei.fabric.platform.FluidHelper;
import mezz.jei.fabric.startup.FabricPluginFinder;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.impl.game.GameProvider;
import net.fabricmc.loader.impl.game.minecraft.MinecraftGameProvider;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/** What the tests need of the loader. There is one class of this name for each, with the same methods. Where and how long each test runs is in data/vexi_jei/test_instance, which the build writes. */
public final class Here implements ModInitializer {
    static final FluidHelper LIQUIDS = new FluidHelper();
    private static final RecipeType<Core.Squash> SQUASH = new RecipeType<>() {};
    static final Supplier<RecipeType<Core.Squash>> SQUASHING = () -> SQUASH;

    @Override
    public void onInitialize() {
        allowClientClasses();
        BridgeTests.ALL.forEach((name, test) -> Registry.register(BuiltInRegistries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(Bridge.ID, name), test));
        Registry.register(BuiltInRegistries.RECIPE_TYPE, Identifier.parse("testmod:squash"), SQUASH);
        if (PackRun.isAsked()) ServerLifecycleEvents.SERVER_STARTED.register(server -> PackRun.run(server.overworld()));
    }

    /** In a dev setup Fabric refuses the client's classes on a server, but JEI's core looks at the client. */
    private static void allowClientClasses() {
        try {
            var steps = MinecraftGameProvider.class.getDeclaredField("TRANSFORM_WIDENALL_STRIPENV_CLASSTWEAKS");
            steps.setAccessible(true);
            ((Set<?>) steps.get(null)).remove(GameProvider.BuiltinTransform.STRIP_ENVIRONMENT);
            Object loader = Here.class.getClassLoader();
            var parts = loader.getClass().getDeclaredField("delegate");
            parts.setAccessible(true);
            Object delegate = parts.get(loader);
            var side = delegate.getClass().getDeclaredField("envType");
            side.setAccessible(true);
            side.set(delegate, EnvType.CLIENT);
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
