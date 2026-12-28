package com.ak.vexi.test;

import com.ak.vexi.Viewer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.function.Consumer;

/** The game tests, run by gradlew.bat runGameTestServer; only there in a dev setup, and left out of the jar's data. */
public final class Tests {
    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, Viewer.ID);

    private static void add(String name, Consumer<GameTestHelper> test) {
        FUNCTIONS.register(name, () -> helper -> {
            test.accept(helper);
            helper.succeed();
        });
    }

    static {
        add("loads_before_a_world", EarlyTests::classes);
        add("long_lines_fit", FitTests::fits);
        add("text_apart", FitTests::apart);
        add("long_lines_are_caught", FitTests::caught);
        add("every_recipe_has_a_page", BookTests::everyPage);
        add("recipes_of_an_item", BookTests::recipes);
        add("uses_of_an_item", BookTests::uses);
        add("potions_are_told_apart", BookTests::potions);
        add("buckets_stand_for_their_liquid", BookTests::buckets);
        add("a_station_shows_what_it_makes", BookTests::stations);
        add("another_mods_kind", BookTests::otherKind);
        add("a_broken_recipe_is_left_out", BookTests::broken);
        add("hidden_recipes_beside_nameless_ones", BookTests::without);
        add("search_ranks", ShelfTests::ranks);
        add("search_words", ShelfTests::words);
        add("families_share_a_cell", ShelfTests::groups);
        add("looks_of_a_block_share_a_cell", ShelfTests::looks);
        add("looks_from_chisels_files", ShelfTests::chisel);
        add("open_groups", ShelfTests::open);
        add("own_groups", ShelfTests::own);
        add("preset_groups", ShelfTests::preset);
        add("border_of_a_group", ShelfTests::border);
        add("list_places", ShelfTests::places);
        add("machines_at_the_side", ShelfTests::side);
        add("what_can_be_made_now", ShelfTests::makeable);
        add("hide_from_the_list", ShelfTests::hidden);
        add("broken_creative_tab", ShelfTests::broken);
        add("take_in_creative", FillTests::creative);
        add("languages", LangTests::same);
        add("quick_on_big_lists", ShelfTests::quick);
        add("chests_as_rolled", FindTests::chests);
        add("blocks_as_rolled", FindTests::blocks);
        add("mobs_as_rolled", FindTests::mobs);
        add("what_loot_needs", FindTests::words);
        add("where_ores_are", FindTests::ores);
        add("ore_heights", FindTests::heights);
        add("ore_veins", FindTests::veins);
        add("find_pages", FindTests::pages);
        add("finds_are_sent", FindTests::sent);
        add("fill_the_grid", FillTests::fills);
        add("fill_as_many_as_fit", FillTests::fillsAll);
        add("fill_as_many_as_fit_other", FillTests::fillsOther);
        add("fill_so_many", FillTests::fillsSome);
        add("fill_refuses", FillTests::refuses);
        add("fill_never_loses_items", FillTests::losesNothing);
        add("tree_costs", TreeTests::costs);
        add("tree_with_what_is_there", TreeTests::have);
        add("tree_steps_find_their_recipe", TreeTests::steps);
        add("trees_share", TreeTests::shared);
        add("tree_multiblock", TreeTests::multiblock);
        add("tree_costs_say_what_for", TreeTests::into);
        add("multiblock_pages", TreeTests::builds);
        add("tree_usual_recipes", TreeTests::usual);
        add("usual_recipe_first", TreeTests::usualFirst);
        add("tree_of_everything", TreeTests::every);
        add("tree_choices", TreeTests::chosen);
        add("tree_of_machines", TreeTests::machines);
        add("trees_are_saved", TreeTests::saved);
        add("tree_amounts", TreeTests::sums);
        add("tree_places", TreeTests::spread);
        add("pin_says_what_is_missing", TreeTests::pin);
        add("pin_with_liquids", TreeTests::pinLiquids);
        add("pins_are_saved", TreeTests::pinned);
        add("chests_are_looked_into", StoreTests::look);
        add("a_double_chest_is_one", StoreTests::where);
        add("chests_are_kept", StoreTests::kept);
        add("chests_count", StoreTests::count);
        add("factory_machines", FactoryTests::machines);
        add("factory_pace", FactoryTests::pace);
        add("factory_choices", FactoryTests::choices);
        add("factory_circles", FactoryTests::circles);
        add("factory_of_everything", FactoryTests::everything);
        add("factory_places", FactoryTests::places);
        add("factory_is_saved", FactoryTests::saved);
        add("plugin_recipes", ApiTests::recipes);
        add("plugin_chances", ApiTests::chances);
        add("plugin_changes_others", ApiTests::changed);
        add("plugin_texts", ApiTests::abouts);
        add("plugin_items", ApiTests::items);
        add("plugin_variants", ApiTests::variants);
        add("plugin_stuff", ApiTests::stuff);
        add("plugin_planner", ApiTests::planner);
        add("plugin_that_fails", ApiTests::failing);
        add("plugin_pages", ApiTests::pages);
        add("plugin_screens", ApiTests::screens);
        add("fill_a_machine", ApiTests::fillsMachine);
        add("fill_a_machine_refuses", ApiTests::machineRefuses);
        add("fill_a_machine_loses_nothing", ApiTests::machineLosesNothing);
    }

    private Tests() {}

    public static void register(IEventBus bus) {
        FUNCTIONS.register(bus);
        com.ak.vexi.test.example.PressRecipe.TYPES.register(bus);
        bus.addListener((net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent event) -> EarlyTests.load());
        bus.addListener((RegisterGameTestsEvent event) -> {
            Holder<TestEnvironmentDefinition<?>> plain = event.registerEnvironment(Viewer.id("plain"), new TestEnvironmentDefinition.AllOf(List.of()));
            for (var f : FUNCTIONS.getEntries()) event.registerTest(f.getId(), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, f.getId()),
                    new TestData<>(plain, Viewer.id("test/floor"), 100, 0, true, Rotation.NONE, false, 1, 1, false, 0)));
        });
    }
}
