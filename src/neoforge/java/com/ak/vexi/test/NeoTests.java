package com.ak.vexi.test;

import com.ak.vexi.Viewer;
import com.ak.vexi.test.example.PressRecipe;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

import org.jspecify.annotations.Nullable;

import java.util.List;

/** Tells NeoForge the game tests. */
public final class NeoTests {
    private NeoTests() {}

    /** Wears in the crafting grid and stays there until it breaks. */
    private static final class Hammer extends Item {
        Hammer(Properties properties) {
            super(properties);
        }

        @Override
        public @Nullable ItemStackTemplate getCraftingRemainder(ItemInstance instance) {
            if (!(instance instanceof ItemStack stack) || stack.isEmpty()) return null;
            ItemStack worn = stack.copyWithCount(1);
            worn.setDamageValue(worn.getDamageValue() + 1);
            return worn.getDamageValue() >= worn.getMaxDamage() ? null : ItemStackTemplate.fromNonEmptyStack(worn);
        }
    }

    public static void register(IEventBus bus) {
        Tests.add("craft_steps_with_a_worn_tool", CraftTests::hammer);
        bus.addListener((RegisterEvent event) -> {
            event.register(Registries.TEST_FUNCTION, r -> Tests.ALL.forEach((name, test) -> r.register(Viewer.id(name), test)));
            event.register(Registries.ITEM, CraftTests.HAMMER, () -> new Hammer(new Item.Properties().setId(ResourceKey.create(Registries.ITEM, CraftTests.HAMMER)).durability(20)));
            event.register(Registries.RECIPE_TYPE, Identifier.parse("example:press"), PressRecipe.TYPE::get);
            event.register(Registries.RECIPE_SERIALIZER, Identifier.parse("example:press"), () -> PressRecipe.SERIALIZER);
        });
        bus.addListener((FMLLoadCompleteEvent event) -> EarlyTests.load(ModList.get().getAllScanData().stream().flatMap(d -> d.getClasses().stream()).map(c -> c.clazz().getClassName()).toList()));
        bus.addListener((RegisterGameTestsEvent event) -> {
            Holder<TestEnvironmentDefinition<?>> plain = event.registerEnvironment(Viewer.id("plain"), new TestEnvironmentDefinition.AllOf(List.of()));
            for (String name : Tests.ALL.keySet()) event.registerTest(Viewer.id(name), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, Viewer.id(name)),
                    new TestData<>(plain, net.minecraft.world.level.Level.OVERWORLD, Viewer.id("test/floor"), 100, 0, true, Rotation.NONE, false, 1, 1, false, 0)));
        });
    }
}
