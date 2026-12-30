package com.ak.vexi.test;

import com.ak.vexi.loader.Loader;
import com.ak.vexi.test.example.PressRecipe;
import cpw.mods.modlauncher.Launcher;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.asm.RuntimeDistCleaner;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.Collection;

/** Tells NeoForge the game tests. */
public final class NeoTests {
    private NeoTests() {}

    /** Wears in the crafting grid and stays there until it breaks. */
    private static final class Hammer extends Item {
        Hammer(Properties properties) {
            super(properties);
        }

        @Override
        public boolean hasCraftingRemainingItem(ItemStack stack) {
            return stack.getDamageValue() + 1 < stack.getMaxDamage();
        }

        @Override
        public ItemStack getCraftingRemainingItem(ItemStack stack) {
            if (!hasCraftingRemainingItem(stack)) return ItemStack.EMPTY;
            ItemStack worn = stack.copyWithCount(1);
            worn.setDamageValue(worn.getDamageValue() + 1);
            return worn;
        }
    }

    public static void register(IEventBus bus) {
        // a server may not load the client's classes, but some tests look at them
        if (Launcher.INSTANCE.environment().findLaunchPlugin("runtimedistcleaner").orElseThrow() instanceof RuntimeDistCleaner guard) guard.setDistribution(null);
        Tests.add("craft_steps_with_a_worn_tool", CraftTests::hammer);
        Tests.add("loot_changes_of_mods", h -> BookTests.check(h, Loader.changes() != null, "NeoForge keeps what mods add to loot somewhere else"));
        bus.addListener((RegisterEvent event) -> {
            event.register(Registries.ITEM, CraftTests.HAMMER, () -> new Hammer(new Item.Properties().durability(20)));
            event.register(Registries.RECIPE_TYPE, ResourceLocation.parse("example:press"), PressRecipe.TYPE::get);
            event.register(Registries.RECIPE_SERIALIZER, ResourceLocation.parse("example:press"), () -> PressRecipe.SERIALIZER);
        });
        bus.addListener((FMLLoadCompleteEvent event) -> EarlyTests.load(ModList.get().getAllScanData().stream().flatMap(d -> d.getClasses().stream()).map(c -> c.clazz().getClassName()).toList()));
        bus.addListener((RegisterGameTestsEvent event) -> event.register(NeoTests.class));
    }

    @GameTestGenerator
    public static Collection<TestFunction> all() {
        return Tests.ALL.entrySet().stream().map(t -> new TestFunction("vexi", t.getKey(), "vexi:test/floor", 100, 0, true, t.getValue())).toList();
    }
}
