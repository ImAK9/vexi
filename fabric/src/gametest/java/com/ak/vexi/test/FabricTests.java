package com.ak.vexi.test;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.FluidStack;
import com.ak.vexi.loader.Loader;
import com.ak.vexi.test.example.PressRecipe;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.impl.recipe.sync.SyncedSerializerAwarePreparedRecipe;
import net.fabricmc.fabric.mixin.recipe.sync.RecipeManagerAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.impl.game.GameProvider;
import net.fabricmc.loader.impl.game.minecraft.MinecraftGameProvider;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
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
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static com.ak.vexi.test.BookTests.check;
import static com.ak.vexi.test.BookTests.same;

/** Tells Fabric the game tests. Where and how long each runs is in data/vexi/test_instance, which the build writes. */
public final class FabricTests implements ModInitializer {
    @Override
    public void onInitialize() {
        allowClientClasses();
        Tests.add("fabric_liquids", FabricTests::liquids);
        Tests.add("fabric_recipes_are_sent", FabricTests::sent);
        Tests.ALL.forEach((name, test) -> Registry.register(BuiltInRegistries.TEST_FUNCTION, Viewer.id(name), test));
        Registry.register(BuiltInRegistries.RECIPE_TYPE, Identifier.parse("example:press"), PressRecipe.TYPE.get());
        Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, Identifier.parse("example:press"), PressRecipe.SERIALIZER);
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
            var steps = MinecraftGameProvider.class.getDeclaredField("TRANSFORM_WIDENALL_STRIPENV_CLASSTWEAKS");
            steps.setAccessible(true);
            ((Set<?>) steps.get(null)).remove(GameProvider.BuiltinTransform.STRIP_ENVIRONMENT);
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

    /** Fabric sends recipes by their form, so each form that a crafting table, furnace and the like use must be named to it. */
    private static void sent(GameTestHelper h) {
        var read = (SyncedSerializerAwarePreparedRecipe) ((RecipeManagerAccessor) h.getLevel().recipeAccess()).getRecipes();
        var kinds = List.of(Viewer.SENT);
        int count = 0;
        for (var recipe : h.getLevel().recipeAccess().getRecipes()) {
            if (!kinds.contains(recipe.value().getType())) continue;
            var sent = read.fabric_getRecipesBySyncedSerializer(recipe.value().getSerializer());
            check(h, sent != null && sent.contains(recipe), recipe.id() + " is not sent");
            count++;
        }
        check(h, count > 1000, "only " + count + " recipes");
    }
}
