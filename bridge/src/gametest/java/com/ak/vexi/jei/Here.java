package com.ak.vexi.jei;

import com.ak.vexi.Viewer;
import mezz.jei.api.IModPlugin;
import mezz.jei.neoforge.platform.FluidHelper;
import mezz.jei.neoforge.startup.ForgePluginFinder;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** What the tests need of the loader. There is one class of this name for each, with the same methods. */
@Mod(Bridge.ID)
public final class Here {
    static final FluidHelper LIQUIDS = new FluidHelper();
    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, Bridge.ID);
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, "testmod");
    static final Supplier<RecipeType<Core.Squash>> SQUASHING = TYPES.register("squash", RecipeType::simple);

    public Here(IEventBus bus) {
        BridgeTests.ALL.forEach((name, test) -> FUNCTIONS.register(name, () -> test));
        FUNCTIONS.register(bus);
        TYPES.register(bus);
        if (PackRun.isAsked()) NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> PackRun.run(e.getServer().overworld()));
        bus.addListener((RegisterGameTestsEvent event) -> {
            Holder<TestEnvironmentDefinition<?>> plain = event.registerEnvironment(Identifier.fromNamespaceAndPath(Bridge.ID, "plain"), new TestEnvironmentDefinition.AllOf(List.of()));
            for (var f : FUNCTIONS.getEntries()) event.registerTest(f.getId(), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, f.getId()),
                    new TestData<>(plain, net.minecraft.world.level.Level.OVERWORLD, Viewer.id("test/floor"), 400, 0, true, Rotation.NONE, false, 1, 1, false, 0)));
        });
    }

    static ServerPlayer nobody(ServerLevel level) {
        return FakePlayerFactory.getMinecraft(level);
    }

    static List<IModPlugin> plugins() {
        return ForgePluginFinder.getModPlugins();
    }
}
