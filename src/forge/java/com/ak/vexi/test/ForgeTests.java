package com.ak.vexi.test;

import com.ak.vexi.find.Finds;
import com.ak.vexi.loader.Loader;
import com.ak.vexi.loader.Parts;
import com.ak.vexi.test.example.PressRecipe;
import cpw.mods.modlauncher.Launcher;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.fml.loading.RuntimeDistCleaner;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.RegisterEvent;

import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

import static com.ak.vexi.test.BookTests.check;
import static com.ak.vexi.test.BookTests.same;

/** Tells Forge the game tests. */
public final class ForgeTests {
    private ForgeTests() {}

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
        if (Launcher.INSTANCE.environment().findLaunchPlugin("runtimedistcleaner").orElseThrow() instanceof RuntimeDistCleaner guard) guard.getExtension().accept(Dist.CLIENT);
        Tests.add("craft_steps_with_a_worn_tool", CraftTests::hammer);
        Tests.add("finds_in_parts", ForgeTests::parts);
        Tests.add("loot_changes_of_mods", h -> check(h, Loader.changes() != null, "Forge keeps what mods add to loot somewhere else"));
        bus.addListener((RegisterEvent event) -> {
            event.register(Registries.ITEM, CraftTests.HAMMER, () -> new Hammer(new Item.Properties().durability(20)));
            event.register(Registries.RECIPE_TYPE, new ResourceLocation("example:press"), PressRecipe.TYPE::get);
            event.register(Registries.RECIPE_SERIALIZER, new ResourceLocation("example:press"), () -> PressRecipe.SERIALIZER);
        });
        bus.addListener((FMLLoadCompleteEvent event) -> EarlyTests.load(ModList.get().getAllScanData().stream().flatMap(d -> d.getClasses().stream()).map(c -> c.clazz().getClassName()).toList()));
        bus.addListener((RegisterGameTestsEvent event) -> event.register(ForgeTests.class));
    }

    /** What is too much for one packet comes out as it went in, also after another server's that never ended. */
    private static void parts(GameTestHelper h) {
        Finds finds = new Finds(List.of(), Stream.of(Items.STICK, Items.APPLE, Items.DIAMOND).map(i -> new Finds.Source(Finds.Where.CHEST, BuiltInRegistries.ITEM.getKey(i),
                List.of(new Finds.Loot(new ItemStack(i), List.of(new Finds.Level(0.5F, 1, 3)), 0.5F, 0, List.of(new ResourceLocation("desert")))))).toList(),
                List.of(new Finds.Trade(Finds.Trade.WANDERER, 0, List.of(new ItemStack(Items.EMERALD, 3)), 3, 5, new ItemStack(Items.APPLE), 0.5F, 1, 8, 0, List.of())));
        Parts.Whole whole = new Parts.Whole();
        for (int size : new int[]{1, 7, 1 << 19}) {
            List<Parts> parts = Parts.cut(finds, size);
            check(h, size > 7 ? parts.size() == 1 : parts.size() > 5, parts.size() + " parts of " + size);
            for (Parts part : parts) {
                Finds got = whole.add(part);
                same(h, got == null, part.left() > 0, "done with " + part.left() + " left");
                if (got != null) same(h, told(got), told(finds), "what came");
            }
            whole.add(Parts.cut(finds, 7).get(0));
        }
    }

    private static List<String> told(Finds finds) {
        return Stream.concat(finds.sources().stream().map(s -> s.id() + " " + s.loot().get(0).levels() + s.loot().get(0).biomes()),
                finds.trades().stream().map(t -> t.who() + " " + t.wants() + t.gives() + t.low() + "-" + t.high() + " " + t.from() + "-" + t.to() + " " + t.uses())).toList();
    }

    @GameTestGenerator
    public static Collection<TestFunction> all() {
        return Tests.ALL.entrySet().stream().map(t -> new TestFunction("vexi", t.getKey(), "vexi:test/floor", 100, 0, true, t.getValue())).toList();
    }
}
