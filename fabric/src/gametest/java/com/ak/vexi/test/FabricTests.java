package com.ak.vexi.test;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.FluidStack;
import com.ak.vexi.find.Finds;
import com.ak.vexi.loader.Loader;
import com.ak.vexi.loader.Parts;
import com.ak.vexi.test.example.PressRecipe;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.material.Fluids;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static com.ak.vexi.test.BookTests.check;
import static com.ak.vexi.test.BookTests.same;

/** Tells Fabric the game tests. */
public final class FabricTests implements ModInitializer {
    static {   // Fabric asks for the tests before it starts this
        Tests.add("fabric_liquids", FabricTests::liquids);
        Tests.add("fabric_parts", FabricTests::parts);
    }

    @Override
    public void onInitialize() {
        allowClientClasses();
        Registry.register(BuiltInRegistries.RECIPE_TYPE, ResourceLocation.parse("example:press"), PressRecipe.TYPE.get());
        Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, ResourceLocation.parse("example:press"), PressRecipe.SERIALIZER);
        List<String> classes = new ArrayList<>();
        for (Path root : FabricLoader.getInstance().getModContainer(Viewer.ID).orElseThrow().getRootPaths()) try (Stream<Path> files = Files.walk(root)) {
            // Mod Menu, which that one is for, is not there
            files.map(f -> root.relativize(f).toString().replace('\\', '/')).filter(f -> f.endsWith(".class") && !f.endsWith("/VexiMenu.class")).forEach(f -> classes.add(f.substring(0, f.length() - 6).replace('/', '.')));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        EarlyTests.load(classes);
    }

    /** In a dev setup Fabric refuses the client's classes on a server, but some tests look at the drawing. */
    private static void allowClientClasses() {
        try {
            Object loader = FabricTests.class.getClassLoader();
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

    /** Fabric counts 81000 for a bucket, and a bottle as water. */
    private static void liquids(GameTestHelper h) {
        same(h, Loader.held(new ItemStack(Items.LAVA_BUCKET)), new FluidStack(Fluids.LAVA, 1000), "in a bucket");
        check(h, Loader.held(new ItemStack(Items.BUCKET)).isEmpty() && Loader.held(PotionContents.createItemStack(Items.POTION, Potions.WATER)).isEmpty(), "something in an empty bucket or a bottle");
        same(h, FluidStack.ofDroplets(Fluids.WATER, 81), new FluidStack(Fluids.WATER, 1), "81 droplets");
        same(h, FluidStack.ofDroplets(Fluids.WATER, 1), new FluidStack(Fluids.WATER, 1), "one droplet");
        check(h, FluidStack.ofDroplets(Fluids.WATER, 0).isEmpty() && new FluidStack(Fluids.WATER, 0).equals(FluidStack.EMPTY), "nothing is something");
        same(h, Loader.name(Fluids.WATER).getString(), "Water", "name");
    }

    /** What is too much for one packet comes out as it went in. */
    private static void parts(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        Finds finds = new Finds(List.of(), Stream.of(Items.STICK, Items.APPLE, Items.DIAMOND).map(i -> new Finds.Source(Finds.Where.CHEST, BuiltInRegistries.ITEM.getKey(i),
                List.of(new Finds.Loot(new ItemStack(i), List.of(new Finds.Level(0.5F, 1, 3)), 0.5F, 0, List.of())))).toList(),
                List.of(new Finds.Trade(Finds.Trade.WANDERER, 0, List.of(new ItemStack(Items.EMERALD, 2)), 2, 5, new ItemStack(Items.FERN), 0.5F, 0.5F, 12, 0, List.of())));
        for (int size : new int[]{1, 7, 1 << 19}) {
            List<Parts> parts = Parts.cut(finds, registries, size);
            check(h, size > 7 ? parts.size() == 1 : parts.size() > 5, parts.size() + " parts of " + size);
            Parts.Whole whole = new Parts.Whole();
            for (Parts part : parts) {
                Finds got = whole.add(part, registries);
                same(h, got == null, part.left() > 0, "done with " + part.left() + " left");
                if (got != null) same(h, got.sources().stream().map(s -> s.id() + " " + s.loot().getFirst().levels()).toList(), finds.sources().stream().map(s -> s.id() + " " + s.loot().getFirst().levels()).toList(), "what came");
                if (got != null) same(h, got.trades().size() + " " + got.trades().getFirst().gives(), "1 1 minecraft:fern", "the trade that came");
            }
        }
    }

    @GameTestGenerator
    public static Collection<TestFunction> all() {
        return Tests.ALL.entrySet().stream().map(t -> new TestFunction("vexi", t.getKey(), "vexi:test/floor", 100, 0, true, t.getValue())).toList();
    }
}
