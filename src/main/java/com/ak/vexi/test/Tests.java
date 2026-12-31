package com.ak.vexi.test;

import net.minecraft.gametest.framework.GameTestHelper;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** The game tests, run by gradlew.bat runGameTestServer and :fabric:runGameTest; only there in a dev setup, and left out of the jar. Each loader has a class that registers them. */
final class Tests {
    static final Map<String, Consumer<GameTestHelper>> ALL = new LinkedHashMap<>();

    static void add(String name, Consumer<GameTestHelper> test) {
        ALL.put(name, helper -> {
            test.accept(helper);
            helper.succeed();
        });
    }

    static {
        add("loads_before_a_world", EarlyTests::classes);
        add("saves_the_newest", EarlyTests::saves);
        add("long_lines_fit", FitTests::fits);
        add("text_apart", FitTests::apart);
        add("long_lines_are_caught", FitTests::caught);
        add("every_recipe_has_a_page", BookTests::everyPage);
        add("recipes_of_an_item", BookTests::recipes);
        add("uses_of_an_item", BookTests::uses);
        add("stripping_logs", BookTests::stripping);
        add("tilling_paths_copper", BookTests::byHand);
        add("composting", BookTests::compost);
        add("feeding", BookTests::feeding);
        add("potions_are_told_apart", BookTests::potions);
        add("buckets_stand_for_their_liquid", BookTests::buckets);
        add("a_station_shows_what_it_makes", BookTests::stations);
        add("another_mods_kind", BookTests::otherKind);
        add("a_broken_recipe_is_left_out", BookTests::broken);
        add("the_same_recipe_of_two_mods_is_shown_once", BookTests::twins);
        add("hidden_recipes_beside_nameless_ones", BookTests::without);
        add("search_ranks", ShelfTests::ranks);
        add("search_words", ShelfTests::words);
        add("families_share_a_cell", ShelfTests::groups);
        add("looks_of_a_block_share_a_cell", ShelfTests::looks);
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
        add("other_loot_as_rolled", FindTests::others);
        add("what_only_code_gives", FindTests::inCode);
        add("trades_as_offered", FindTests::trades);
        add("mods_loot_changes", FindTests::changes);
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
        add("craft_steps", CraftTests::chain);
        add("craft_steps_give_back", CraftTests::givesBack);
        add("craft_steps_need_room", CraftTests::room);
        add("craft_steps_refuse", CraftTests::refuses);
        add("craft_steps_choose", CraftTests::chooses);
        add("tree_steps_that_can_be_crafted", TreeTests::chain);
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
        add("guide_says_the_next_step", TreeTests::guided);
        add("guide_ends", TreeTests::guideEnds);
        add("chests_are_looked_into", StoreTests::look);
        add("a_double_chest_is_one", StoreTests::where);
        add("chests_are_kept", StoreTests::kept);
        add("chests_count", StoreTests::count);
        add("factory_machines", FactoryTests::machines);
        add("factory_pace", FactoryTests::pace);
        add("factory_choices", FactoryTests::choices);
        add("factory_starts", FactoryTests::starts);
        add("factory_is_built", FactoryTests::built);
        add("factory_circles", FactoryTests::circles);
        add("factory_of_everything", FactoryTests::everything);
        add("factory_places", FactoryTests::places);
        add("factory_is_saved", FactoryTests::saved);
        add("factory_times", FactoryTests::times);
        add("trees_are_shared", FactoryTests::shared);
        add("factory_upgrades", FactoryTests::upgrades);
        add("machines_from_files", FactoryTests::files);
        add("machines_keep_things", FactoryTests::kept);
        add("machines_that_come_with_it", FactoryTests::ours);
        add("machines_that_changed", FactoryTests::changed);
        add("create_machines", FactoryTests::create);
        add("machines_read_the_recipe", FactoryTests::named);
        add("parts_that_last", FactoryTests::lasting);
        add("near_liquids_first", FactoryTests::near);
        add("modern_industrialization", FactoryTests::industrial);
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
}
