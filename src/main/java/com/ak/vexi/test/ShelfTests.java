package com.ak.vexi.test;

import com.ak.vexi.api.Area;
import com.ak.vexi.Viewer;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.Ask;
import com.ak.vexi.book.Book;
import com.ak.vexi.book.Groups;
import com.ak.vexi.book.Hidden;
import com.ak.vexi.book.Looks;
import com.ak.vexi.book.Makeable;
import com.ak.vexi.book.Own;
import com.ak.vexi.book.Places;
import com.ak.vexi.book.Shelf;
import com.ak.vexi.book.Tabs;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeMap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static com.ak.vexi.test.BookTests.check;
import static com.ak.vexi.test.BookTests.same;

/** The item list: search, families, places, and how long it all takes. */
final class ShelfTests {
    private ShelfTests() {}

    private static List<String> names(Shelf shelf, String typed) {
        return Arrays.stream(shelf.find(typed)).mapToObj(i -> shelf.item(i).getHoverName().getString()).toList();
    }

    /** One the game does not know is broken: it can not be filled. */
    static void broken(GameTestHelper h) {
        CreativeModeTab broken = CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0).title(Component.literal("Broken")).icon(() -> new ItemStack(Items.STONE)).build();
        CreativeModeTab good = BuiltInRegistries.CREATIVE_MODE_TAB.getValue(CreativeModeTabs.REDSTONE_BLOCKS), search = CreativeModeTabs.searchTab();
        Tabs.fill(List.of(search, broken, good), new CreativeModeTab.ItemDisplayParameters(h.getLevel().enabledFeatures(), false, h.getLevel().registryAccess()));
        check(h, good.contains(new ItemStack(Items.REPEATER)), "a tab after a broken one is empty");
        check(h, search.getDisplayItems().stream().anyMatch(s -> s.is(Items.REPEATER)), "the search lacks a good tab's items");
    }

    static void ranks(GameTestHelper h) {
        Shelf shelf = BookTests.game(h).shelf;
        List<String> iron = names(shelf, "Iron");
        check(h, iron.getFirst().startsWith("Iron"), "the first for iron is " + iron.getFirst());
        int lastStart = -1, firstRaw = iron.indexOf("Raw Iron"), firstInside = iron.indexOf("Chiseled Quartz Block");
        for (int i = 0; i < iron.size(); i++) if (iron.get(i).startsWith("Iron")) lastStart = i;
        check(h, firstRaw > lastStart, "Raw Iron stands before what begins with iron");
        same(h, firstInside, -1, "quartz for iron");
        check(h, names(shelf, "cb").contains("Crying Obsidian") == false && names(shelf, "ct").contains("Crafting Table"), "the first letters do not find a crafting table");
        same(h, names(shelf, "").size(), shelf.size(), "everything for nothing typed");
        same(h, names(shelf, "   ").size(), shelf.size(), "everything for spaces");
        same(h, names(shelf, "zzzzqq").size(), 0, "nothing");
    }

    static void words(GameTestHelper h) {
        Shelf shelf = BookTests.game(h).shelf;
        check(h, names(shelf, "pick dia").contains("Diamond Pickaxe"), "words in any order");
        check(h, names(shelf, "pickaxe -diamond").contains("Iron Pickaxe") && !names(shelf, "pickaxe -diamond").contains("Diamond Pickaxe"), "- leaves nothing out");
        same(h, names(shelf, "@minecraft").size(), shelf.size() - names(shelf, "-@minecraft").size(), "@ and -@");
        check(h, names(shelf, "#planks").contains("Oak Planks") && !names(shelf, "#planks").contains("Oak Log"), "# finds no tag");
        check(h, names(shelf, "sharpness").contains("Enchanted Book"), "a book is not found by its enchantment");
        for (String odd : List.of("-", "@", "#", "-@", "--", "[", "\\", "ß", "İ")) names(shelf, odd);   // nothing typed may throw
    }

    static void groups(GameTestHelper h) {
        Shelf shelf = BookTests.game(h).shelf;
        List<Shelf.Cell> cells = shelf.cells(shelf.find(""), true);
        same(h, cells.stream().mapToInt(c -> c.members().length).sum(), shelf.size(), "items in all cells");
        same(h, Arrays.stream(shelf.find("")).distinct().toArray().length, shelf.size(), "items once each");
        check(h, cells.size() < shelf.size() * 6 / 10, cells.size() + " cells of " + shelf.size() + " items");
        for (Item[] pair : new Item[][]{{Items.OAK_PLANKS, Items.CHERRY_PLANKS}, {Items.IRON_PICKAXE, Items.DIAMOND_PICKAXE}, {Items.ZOMBIE_SPAWN_EGG, Items.COW_SPAWN_EGG}})
            check(h, cell(shelf, cells, pair[0]) == cell(shelf, cells, pair[1]), pair[0] + " and " + pair[1] + " are apart");
        for (Item[] pair : new Item[][]{{Items.IRON_INGOT, Items.GOLD_INGOT}, {Items.RED_SAND, Items.SAND}, {Items.IRON_PICKAXE, Items.IRON_AXE}, {Items.STICK, Items.OAK_PLANKS}})
            check(h, cell(shelf, cells, pair[0]) != cell(shelf, cells, pair[1]), pair[0] + " and " + pair[1] + " share a cell");
        same(h, cell(shelf, cells, Items.IRON_INGOT).members().length, 1, "iron ingots in a cell");
        same(h, shelf.cells(shelf.find(""), false).size(), shelf.size(), "cells one by one");
    }

    private static Shelf.Cell cell(Shelf shelf, List<Shelf.Cell> cells, Item item) {
        for (Shelf.Cell c : cells) for (int m : c.members()) if (shelf.item(m).is(item)) return c;
        throw new IllegalStateException("no " + item);
    }

    /** A chisel's blocks have a tag for each block they look like. */
    static void looks(GameTestHelper h) {
        List<Identifier> planks = List.of(Identifier.parse("minecraft:planks"), Identifier.parse("chisel:oak_planks")), few = List.of(Identifier.parse("chisel:stone")), other = List.of(Identifier.parse("chisel:tools")), both = List.of(Identifier.parse("chisel:oak_planks"), Identifier.parse("chisel:glass"));
        String[] mods = {"chisel", "chisel", "chisel", "other", "chisel", "chisel", "chisel", "chisel", "chisel", "chisel", "chisel", "chisel"};
        List<List<Identifier>> tags = List.of(planks, planks, planks, planks, few, few, few, other, both, both, both, both);
        String o = "chisel:oak_planks", g = "chisel:glass";
        same(h, Arrays.toString(Groups.looks(mods, tags, Set.of("oak_planks", "stone", "glass"))), Arrays.toString(new String[]{o, o, o, null, null, null, null, null, g, g, g, g}), "looks");
        same(h, Arrays.toString(Groups.looks(mods, tags, Set.of("stone"))), Arrays.toString(new String[12]), "tags not named like an item");
    }

    static void chisel(GameTestHelper h) {
        java.util.Map<String, String> all = new java.util.TreeMap<>();
        Looks.read(JsonParser.parseString("{'family_name': 'obsidian', 'tag': 'c:chisel/obsidian', 'variants': [{'block': 'minecraft:obsidian', 'name': 'a'}, {'block': 'chisel:obsidian_raw'}, {'block': 'chisel:obsidian_braid', 'name': 'b'}]}").getAsJsonObject(), all);
        same(h, all.toString(), "{chisel:obsidian_braid=chisel:obsidian, chisel:obsidian_raw=chisel:obsidian}", "looks in Chisel's file");
    }

    private static String parts(Shelf shelf, List<Shelf.Cell> cells) {
        return cells.stream().map(c -> shelf.item(c.first()).getItem().toString().substring(10) + (c.part() == Shelf.Part.ONE ? "" : c.part() == Shelf.Part.CLOSED ? "+" + c.members().length : c.part() == Shelf.Part.HEAD ? "-" + c.members().length : ".")).collect(java.util.stream.Collectors.joining(" "));
    }

    private static int[] numbers(Shelf shelf, Item... items) {
        return Arrays.stream(items).mapToInt(i -> number(shelf, new ItemStack(i))).toArray();
    }

    /** What an open group holds follows its first cell, each with its name; what was found of it, not all. */
    static void open(GameTestHelper h) {
        Shelf shelf = BookTests.game(h).shelf;
        int[] found = numbers(shelf, Items.STICK, Items.OAK_PLANKS, Items.IRON_PICKAXE, Items.CHERRY_PLANKS, Items.APPLE, Items.DIAMOND_PICKAXE, Items.CHERRY_LOG);
        String planks = "#minecraft:planks";
        same(h, parts(shelf, shelf.cells(found, true)), "stick oak_planks+2 iron_pickaxe+2 apple cherry_log", "closed");
        List<Shelf.Cell> cells = shelf.cells(found, shelf.groups(), Set.of(planks, "gone:group"));
        same(h, parts(shelf, cells), "stick oak_planks-2 oak_planks. cherry_planks. iron_pickaxe+2 apple cherry_log", "planks open");
        same(h, cells.stream().map(Shelf.Cell::group).toList(), Arrays.asList(null, planks, planks, planks, "#minecraft:pickaxes", null, null), "names of groups");
        same(h, parts(shelf, shelf.cells(found, null, Set.of(planks))), "stick oak_planks iron_pickaxe cherry_planks apple diamond_pickaxe cherry_log", "one by one");
        List<Shelf.Cell> all = shelf.cells(shelf.find(""), true);
        check(h, all.stream().filter(c -> c.part() == Shelf.Part.CLOSED).allMatch(c -> c.group() != null && c.members().length > 1), "a group without a name");
        same(h, all.stream().filter(c -> c.group() != null).map(Shelf.Cell::group).distinct().count(), all.stream().filter(c -> c.group() != null).count(), "a name for each group");
        Set<String> every = all.stream().filter(c -> c.group() != null).map(Shelf.Cell::group).collect(java.util.stream.Collectors.toSet());
        same(h, (long) shelf.cells(shelf.find(""), shelf.groups(), every).stream().filter(c -> c.part() != Shelf.Part.HEAD).count(), (long) shelf.size(), "everything once with all open");
    }

    /** Groups the player makes and those of a pack. */
    static void own(GameTestHelper h) {
        Shelf shelf = BookTests.game(h).shelf;
        var ops = h.getLevel().registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        int[] found = numbers(shelf, Items.STICK, Items.OAK_PLANKS, Items.APPLE, Items.CHERRY_PLANKS, Items.BIRCH_PLANKS, Items.IRON_INGOT, Items.GOLD_INGOT);
        Own own = new Own();
        same(h, parts(shelf, shelf.cells(found, own.in(shelf, true, false), Set.of())), "stick oak_planks+3 apple iron_ingot gold_ingot", "no own groups");
        own.edit(null);
        Own.Group one = own.editing();
        own.pick(shelf, numbers(shelf, Items.STICK, Items.CHERRY_PLANKS));
        same(h, parts(shelf, shelf.cells(found, own.in(shelf, false, true), Set.of())), "stick oak_planks apple cherry_planks birch_planks iron_ingot gold_ingot", "while picking");
        own.edit(null);
        Own.Group two = own.editing();
        check(h, !two.id().equals(one.id()), "two groups of one name");
        same(h, parts(shelf, shelf.cells(found, own.in(shelf, false, true), Set.of())), "stick+2 oak_planks apple birch_planks iron_ingot gold_ingot", "the first while picking the second");
        own.pick(shelf, numbers(shelf, Items.APPLE));
        own.stop();   // one thing makes no group
        check(h, own.get(two.id()) == null && own.get(one.id()) == one, "a group of one thing is kept");
        same(h, parts(shelf, shelf.cells(found, own.in(shelf, true, false), Set.of(one.id()))), "stick-2 stick. cherry_planks. oak_planks+2 apple iron_ingot gold_ingot", "an own group open");

        // a pack's file: rules, a name, and what is not there any more
        JsonObject file = JsonParser.parseString("""
                {"groups": [
                    {"name": "Metal", "items": ["minecraft:*_ingot", "gone:cake"]},
                    {"items": ["#minecraft:planks", "minecraft:apple"]}
                ]}""").getAsJsonObject();
        own.tell(Own.read(file, "pack:a.json", ops), Set.of());
        same(h, parts(shelf, shelf.cells(found, own.in(shelf, true, false), Set.of())), "stick+2 oak_planks+3 iron_ingot+2", "with a pack's groups, after the player's");
        same(h, own.get("pack:a.json:Metal").name(), "Metal", "a name");
        Own again = new Own();
        again.read(file, ops);
        same(h, again.write(ops), file, "a file read and written");
        again.edit("own:1");
        again.pick(shelf, numbers(shelf, Items.OAK_PLANKS));   // one of a rule taken out: the others stay
        again.stop();
        same(h, parts(shelf, shelf.cells(found, again.in(shelf, false, false), Set.of())), "stick oak_planks apple+3 iron_ingot+2", "a rule taken apart");
        check(h, again.write(ops).toString().contains("gone:cake"), "what is gone was lost");
        for (String bad : List.of("{}", "{\"groups\": [1]}", "{\"groups\": [{}]}")) {
            boolean thrown = false;
            try {
                Own.read(JsonParser.parseString(bad).getAsJsonObject(), "bad", ops);
            } catch (RuntimeException e) {
                thrown = true;
            }
            check(h, thrown, "read: " + bad);
        }
    }

    /** VEXI's groups are a preset: each can be changed and turned off, for good. */
    static void preset(GameTestHelper h) {
        Shelf shelf = BookTests.game(h).shelf;
        var ops = h.getLevel().registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        int[] found = numbers(shelf, Items.STICK, Items.OAK_PLANKS, Items.APPLE, Items.CHERRY_PLANKS, Items.BIRCH_PLANKS, Items.IRON_PICKAXE, Items.DIAMOND_PICKAXE);
        String planks = "#minecraft:planks", picks = "#minecraft:pickaxes", all = "stick oak_planks+3 apple iron_pickaxe+2";
        Own own = new Own();
        java.util.function.Function<Own, String> list = o -> parts(shelf, shelf.cells(found, o.in(shelf, true, false), Set.of()));
        java.util.function.Supplier<Own> again = () -> {
            Own o = new Own();
            o.read(own.write(ops), ops);
            return o;
        };
        own.flip(picks);
        same(h, list.apply(own), "stick oak_planks+3 apple iron_pickaxe diamond_pickaxe", "pickaxes off");
        same(h, list.apply(again.get()), list.apply(own), "off after a restart");
        check(h, own.isOff(picks) && !own.isOff(planks), "which one is off");
        same(h, parts(shelf, shelf.cells(found, own.in(shelf, true, true), Set.of())), all, "one that is off, while picking");

        own.edit(planks);
        own.stop();
        check(h, !own.isChanged(planks) && own.get(planks) == null, "changed by looking at it");
        own.edit(null);
        String before = parts(shelf, shelf.cells(found, own.in(shelf, true, true), Set.of(planks)));
        own.pick(shelf, numbers(shelf, Items.OAK_PLANKS, Items.APPLE));
        same(h, parts(shelf, shelf.cells(found, own.in(shelf, true, true), Set.of(planks))), before, "nothing moves while things are picked");
        same(h, own.picked(shelf).cardinality(), 2, "what is picked");
        own.pick(shelf, numbers(shelf, Items.OAK_PLANKS));
        own.stop();
        own.edit(planks);
        same(h, own.picked(shelf).cardinality(), shelf.alike(number(shelf, new ItemStack(Items.OAK_PLANKS))).length, "all planks are in it");
        own.pick(shelf, numbers(shelf, Items.CHERRY_PLANKS));
        own.pick(shelf, numbers(shelf, Items.BIRCH_PLANKS));
        own.pick(shelf, numbers(shelf, Items.STICK));
        same(h, parts(shelf, shelf.cells(found, own.in(shelf, true, true), Set.of())), "stick oak_planks apple cherry_planks birch_planks iron_pickaxe+2", "while changing it");
        own.stop();
        String changed = "stick+2 apple cherry_planks birch_planks iron_pickaxe diamond_pickaxe";
        same(h, list.apply(own), changed, "two out, which stay apart, and one in");
        same(h, list.apply(again.get()), changed, "changed after a restart");
        same(h, own.write(ops).toString(), "{\"groups\":[{\"preset\":\"#minecraft:planks\",\"items\":[\"minecraft:stick\"],\"without\":[\"minecraft:cherry_planks\",\"minecraft:birch_planks\"]}],\"off\":[\"#minecraft:pickaxes\"]}", "only the changes are kept, so new planks come in");
        same(h, parts(shelf, shelf.cells(found, own.in(shelf, false, false), Set.of())), changed, "without the preset the player's are there");
        own.edit(planks);
        own.pick(shelf, numbers(shelf, Items.CHERRY_PLANKS));   // and in again
        own.pick(shelf, numbers(shelf, Items.STICK));
        own.stop();
        same(h, list.apply(own), "stick oak_planks+2 apple birch_planks iron_pickaxe diamond_pickaxe", "in and out again");
        own.reset(planks);
        own.flip(picks);
        same(h, list.apply(own), all, "as it came");
        same(h, own.write(ops).toString(), "{\"groups\":[]}", "nothing is left of it in the file");
        own.edit(planks);
        own.pick(shelf, "minecraft");
        own.pick(shelf, "minecraft");   // all in, all out
        own.in(shelf, true, true);
        own.stop();
        check(h, own.isOff(planks) && !own.isChanged(planks), "one with nothing left is off");
        own.edit(planks);
        check(h, !own.isOff(planks), "a click on one that is off");
        own.stop();
        same(h, list.apply(own), all, "on again by a click");

        // a pack changes one of ours, turns one off, and has one of its own, which the player changes
        JsonObject file = JsonParser.parseString("""
                {"groups": [
                    {"preset": "#minecraft:planks", "without": ["minecraft:oak_planks"]},
                    {"name": "Food", "items": ["minecraft:apple", "minecraft:stick"]}
                ], "off": ["#minecraft:pickaxes"]}""").getAsJsonObject();
        List<Own.Group> pack = Own.read(file, "pack:a.json", ops);
        own.tell(pack, Own.names(file, "off"));
        String packs = "stick+2 oak_planks cherry_planks+2 iron_pickaxe diamond_pickaxe";
        same(h, list.apply(own), packs, "a pack's changes");
        own.flip(picks);
        own.edit("pack:a.json:Food");
        own.pick(shelf, numbers(shelf, Items.OAK_PLANKS));
        own.stop();
        same(h, list.apply(own), "stick+3 cherry_planks+2 iron_pickaxe+2", "the player's changes of a pack's");
        same(h, own.get("pack:a.json:Food").name(), "Food", "its name");
        Own fresh = again.get();
        fresh.tell(pack, Own.names(file, "off"));
        same(h, list.apply(fresh), list.apply(own), "a pack's after a restart");
        own.reset("pack:a.json:Food");
        own.flip(picks);
        same(h, list.apply(own), packs, "the pack's own is as it was");
        own.flip("pack:a.json:Food");
        own.flip("pack:a.json:0");
        same(h, list.apply(own), "stick oak_planks apple cherry_planks birch_planks iron_pickaxe diamond_pickaxe", "a pack's groups off");
        same(h, Own.read(JsonParser.parseString("{\"off\": [\"a\"]}").getAsJsonObject(), "b", ops).size(), 0, "a file that only turns off");
        own.tell(Own.read(JsonParser.parseString("{\"groups\": [{\"name\": \"a\", \"preset\": \"c:a\"}]}").getAsJsonObject(), "c", ops), Set.of());
        own.in(shelf, true, false);   // one that is a change of itself
    }

    /** All around a group, also over the end of a page and beside cells that are not there. */
    static void border(GameTestHelper h) {
        Places p = Places.list(true, 0, 6 + 9 + 4 * 18, 24 + 30 + 3 * 18, 4, 24, 30, 4, List.of());
        same(h, p.columns() + "x" + p.rows(), "4x3", "cells");
        String a = "a", b = "b";
        // . a a a
        // a a b b
        // b b b .
        int U = Places.UP, R = Places.RIGHT, D = Places.DOWN, L = Places.LEFT;
        same(h, Arrays.toString(p.edges(new String[]{null, a, a, a, a, a, b, b, b, b, b, null}, null, null)), Arrays.toString(new int[]{0, U | L | Places.DOWN_RIGHT, U | D, U | R | D, U | L | D, R | D | Places.UP_LEFT, U | L | Places.DOWN_RIGHT, U | R | D,
                U | L | D, U | D, R | D | Places.UP_LEFT, 0}), "borders");
        int[] whole = p.edges(new String[]{a, a, a, a, a, a, a, a, a, a, a, a}, a, a);
        same(h, Arrays.toString(whole), Arrays.toString(new int[]{L, 0, 0, R, L, 0, 0, R, L, 0, 0, R}), "a group that began before and goes on");
        same(h, p.edges(new String[]{a}, b, b)[0], U | R | D | L, "one cell");
        same(h, Places.NONE.edges(new String[0], null, null).length, 0, "no list");
    }

    static void places(GameTestHelper h) {
        // 640 by 360 with an inventory in the middle
        Places p = Places.list(408, 640, 360, List.of());
        same(h, p.columns() + "x" + p.rows() + " at " + p.x() + "," + p.y(), "11x17 at 436,24", "the list");
        for (int gui = 176; gui <= 256; gui += 20) for (int w = 320; w <= 1920; w += 37) for (int height = 240; height <= 1080; height += 41) {
            int left = (w - gui) / 2;
            var potions = new Area(left + gui + 2, (height - 166) / 2, 34, 99);
            Places list = Places.list(left + gui, w, height, List.of(potions)), fav = Places.favourites(left, height, List.of());
            for (int above : new int[]{24, 43}) for (int part = 2; part <= 4; part++) {   // moved by the player: to the left, the search bar on top, less high
                Places other = Places.list(false, left, w, height, 11, above, 67 - above, part, List.of(potions)), favs = Places.favourites(true, left + gui, w, height, 9, List.of(potions));
                for (int i = 0; i < other.size(); i++) check(h, other.xs()[i] >= 6 && other.xs()[i] + 18 <= left && other.ys()[i] >= above && other.ys()[i] + 18 <= height - 67 + above, "the list on the left sticks out in " + w + "x" + height);
                for (int i = 0; i < favs.size(); i++) check(h, favs.xs()[i] >= left + gui && favs.xs()[i] + 18 <= w && !potions.meets(favs.xs()[i], favs.ys()[i], 18), "the favourites on the right stick out in " + w + "x" + height);
            }
            for (int i = 0; i < list.size(); i++) {
                int x = list.xs()[i], y = list.ys()[i];
                check(h, x >= left + gui && x + 18 <= w && y >= 20 && y + 18 <= height - 24, "a cell at " + x + "," + y + " in " + w + "x" + height);
                check(h, x >= potions.x() + potions.w() || y >= potions.y() + potions.h() || y + 18 <= potions.y(), "a cell on the potion effects");
                check(h, list.at(x, y) == i && list.at(x + 17.9, y + 17.9) == i, "the cell under the mouse is another");
            }
            for (int kept : new int[]{0, 1, 9, fav.size()}) {   // what was looked up last, below the favourites with a row between
                Places[] parts = fav.split(kept, 2);
                int rows = fav.columns() == 0 ? 0 : (kept + fav.columns() - 1) / fav.columns(), from = rows == 0 ? 0 : rows + 1;
                check(h, from + 2 > fav.rows() ? parts[0] == fav && parts[1] == Places.NONE : parts[0].size() == rows * fav.columns() && parts[1].size() == 2 * fav.columns() && parts[1].ys()[0] == fav.y() + from * 18, "split after " + kept + " in " + w + "x" + height);
                for (int i = 0; i < parts[1].size(); i++) check(h, fav.at(parts[1].xs()[i], parts[1].ys()[i]) >= 0 && parts[1].at(parts[1].xs()[i] + 1, parts[1].ys()[i] + 1) == i && parts[0].at(parts[1].xs()[i], parts[1].ys()[i]) < 0, "a recent one is not where it should be");
            }
            for (int i = 0; i < fav.size(); i++) check(h, fav.xs()[i] >= 0 && fav.xs()[i] + 18 <= left, "a favourite on the window");
            same(h, list.at(left, 100), -1, "a cell on the window");
        }
        // other mods' buttons in the corner: whole rows are gone, a row stays empty, then all of the recent ones
        for (int buttons : new int[]{0, 1, 2, 3, 6}) for (int kept : new int[]{0, 1, 5}) {
            Area corner = new Area(0, 0, 69, buttons * 17 + 1);
            Places fav = Places.favourites(232, 343, List.of(corner));
            Places[] parts = fav.split(kept, 2);
            String at = buttons + " rows of buttons and " + kept + " favourites";
            int blocked = Math.max(0, (corner.h() - fav.y() + 17) / 18), rows = (kept + 3) / 4;
            check(h, parts[0].size() >= kept && parts[1].size() == 8, at + ": " + parts[0].size() + ", " + parts[1].size());
            same(h, parts[1].ys()[0], fav.y() + 18 * (blocked + rows + (blocked + rows == 0 ? 0 : 1)), "where the recent ones are below " + at);
            for (int i = 0; i < 8; i++) check(h, !corner.meets(parts[1].xs()[i], parts[1].ys()[i], 18), "a recent one is under " + at);
        }
        Area window = new Area(232, 88, 176, 166);
        check(h, Places.aside(new Area(0, 0, 69, 52), window, 640, 343) && Places.aside(new Area(400, 90, 20, 20), window, 640, 343), "buttons beside the window do not count");
        check(h, !Places.aside(new Area(300, 100, 20, 18), window, 640, 343) && !Places.aside(new Area(0, 0, 640, 343), window, 640, 343) && !Places.aside(new Area(5, 5, 0, 16), window, 640, 343), "too much counts as a button");
        same(h, Places.pages(0, 10) + " " + Places.pages(10, 10) + " " + Places.pages(11, 10) + " " + Places.pages(5, 0), "1 1 2 1", "pages");
        int[] nine = new int[42], gap = new int[42];
        java.util.Arrays.fill(nine, 54);
        java.util.Arrays.fill(gap, 10);
        same(h, Places.starts(nine, gap, 182).length + " " + Places.starts(nine, gap, 181).length, "14 21", "pages of crafting recipes");
        same(h, java.util.Arrays.toString(Places.starts(new int[]{26, 200, 26, 26, 54}, new int[]{10, 10, 10, 10, 10}, 100)), "[0, 1, 2, 4]", "pages of recipes of different heights");
        same(h, java.util.Arrays.toString(Places.starts(new int[0], new int[0], 100)), "[0]", "no recipes");
        same(h, Places.together(new int[]{54, 26, 26}, new int[]{15, 15, 1}, 200) + " " + Places.together(nine, gap, 182) + " " + Places.together(new int[0], new int[0], 100), "122 182 0", "how high recipes are together");
    }

    /** What the list shows with the button for what can be made now. */
    static void makeable(GameTestHelper h) {
        Book book = BookTests.game(h);
        var menu = new net.minecraft.world.inventory.CraftingMenu(1, FillTests.player(h).getInventory());
        same(h, made(h, book, menu), "", "of nothing");
        String planks = made(h, book, menu, new ItemStack(Items.OAK_PLANKS, 4));
        check(h, planks.contains("stick ") && planks.contains("crafting_table ") && planks.contains("oak_slab "), "of four planks: " + planks);
        check(h, !planks.contains("chest ") && !planks.contains("oak_sign ") && !planks.contains("wooden_pickaxe "), "too much of four planks: " + planks);
        check(h, made(h, book, menu, new ItemStack(Items.OAK_PLANKS, 4), new ItemStack(Items.STICK, 2)).contains("wooden_pickaxe "), "no pickaxe");
        String iron = made(h, book, menu, new ItemStack(Items.RAW_IRON, 9), new ItemStack(Items.COAL));
        check(h, iron.contains("raw_iron_block ") && !iron.contains("iron_ingot "), "smelted by hand: " + iron);
        var furnace = new net.minecraft.world.inventory.FurnaceMenu(2, FillTests.player(h).getInventory());
        same(h, made(h, book, furnace, new ItemStack(Items.RAW_IRON, 9)), "iron_ingot ", "in a furnace");
        // a machine: so many of each, what is kept too, one pile not counted twice, liquids and what stands for the one before left out
        Page page = Page.flow(List.of(Slot.item(Slot.Role.IN, Items.IRON_INGOT, 3), Slot.items(Slot.Role.IN, List.of(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.GOLD_INGOT, 2))), Slot.item(Slot.Role.KEPT, Items.STICK, 1),
                Slot.item(Slot.Role.IN, Items.DIAMOND, 1).orThis(), Slot.fluid(Slot.Role.IN, new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1000))), List.of(Slot.item(Slot.Role.OUT, Items.BUCKET, 1)), 20, List.of());
        ItemStack stick = new ItemStack(Items.STICK);
        check(h, Makeable.covers(page, List.of(new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.IRON_INGOT, 3), stick)), "five iron in two piles");
        check(h, Makeable.covers(page, List.of(new ItemStack(Items.GOLD_INGOT, 2), new ItemStack(Items.IRON_INGOT, 3), stick)), "gold for the second");
        check(h, !Makeable.covers(page, List.of(new ItemStack(Items.IRON_INGOT, 4), stick)), "four iron do for five");
        check(h, !Makeable.covers(page, List.of(new ItemStack(Items.IRON_INGOT, 9))), "without the stick");
    }

    /** Single things, all that are alike, whole mods, and one of a hidden mod shown again. */
    static void hidden(GameTestHelper h) {
        Shelf shelf = BookTests.game(h).shelf;
        Hidden hidden = new Hidden();
        int stone = number(shelf, new ItemStack(Items.STONE)), planks = number(shelf, new ItemStack(Items.OAK_PLANKS));
        same(h, hidden.of(shelf).cardinality(), 0, "nothing hidden");
        hidden.toggle(shelf, stone);
        same(h, hidden.of(shelf).toString(), "{" + stone + "}", "stone hidden");
        hidden.toggle(shelf, stone);
        same(h, hidden.of(shelf).cardinality(), 0, "stone back");
        int[] alike = shelf.alike(planks);
        check(h, alike.length > 5 && Arrays.stream(alike).anyMatch(i -> i == planks), "planks alike: " + alike.length);
        hidden.toggle(shelf, planks);
        hidden.toggle(shelf, alike);   // one is hidden already: all of them now
        same(h, hidden.of(shelf).cardinality(), alike.length, "all planks hidden");
        hidden.toggle(shelf, alike);
        same(h, hidden.of(shelf).cardinality(), 0, "all planks back");
        int potion = Arrays.stream(shelf.find("potion of")).filter(i -> shelf.item(i).is(Items.POTION)).findFirst().orElseThrow();
        hidden.toggle(shelf, potion);
        same(h, hidden.of(shelf).toString(), "{" + potion + "}", "one potion of many");
        long game = java.util.stream.IntStream.range(0, shelf.size()).filter(i -> Hidden.mod(shelf.item(i)).equals("minecraft")).count();
        hidden.toggle(shelf, "minecraft");
        same(h, (long) hidden.of(shelf).cardinality(), game, "a whole mod");
        same(h, hidden.mods() + " " + hidden.plain().size() + " " + hidden.special().size(), "[minecraft] 0 0", "the mod stands for its things");
        hidden.toggle(shelf, stone);
        same(h, (long) hidden.of(shelf).cardinality(), game - 1, "stone alone back");
        check(h, !hidden.of(shelf).get(stone) && hidden.mods().isEmpty(), "stone is still hidden");
        hidden.toggle(shelf, "minecraft");
        same(h, (long) hidden.of(shelf).cardinality(), game, "all of it again");
        hidden.toggle(shelf, "minecraft");
        same(h, hidden.of(shelf).cardinality(), 0, "all of it back");
    }

    private static int number(Shelf shelf, ItemStack stack) {
        return java.util.stream.IntStream.range(0, shelf.size()).filter(i -> ItemStack.isSameItemSameComponents(shelf.item(i), stack)).findFirst().orElseThrow();
    }

    private static String made(GameTestHelper h, Book book, net.minecraft.world.inventory.AbstractContainerMenu menu, ItemStack... carried) {
        var have = new net.minecraft.world.entity.player.StackedItemContents();
        java.util.Set<Item> items = new java.util.HashSet<>();
        for (ItemStack s : carried) {
            have.accountStack(s);
            items.add(s.getItem());
        }
        StringBuilder all = new StringBuilder();
        Makeable.of(book, RecipeMap.create(h.getLevel().getServer().reloadableRegistries().lookup().lookupOrThrow(net.minecraft.core.registries.Registries.RECIPE)), items, have, menu).stream().forEach(i -> all.append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(book.shelf.item(i).getItem()).getPath()).append(' '));
        return all.toString();
    }

    static void side(GameTestHelper h) {
        same(h, Places.Side.of(3, 118, 166), new Places.Side(1, 3, 3), "three machines");
        same(h, Places.Side.of(11, 118, 124), new Places.Side(2, 6, 11), "eleven beside a crafting recipe");
        same(h, Places.Side.of(40, 118, 100), new Places.Side(4, 4, 15), "too many");
        same(h, Places.Side.of(5, 20, 100), Places.Side.NONE, "no room");
        for (int things = 2; things < 60; things++) for (int left = 0; left < 300; left += 7) for (int high = 100; high <= 246; high += 11) {
            Places.Side s = Places.Side.of(things, left, high);
            if (s.columns() == 0) continue;
            check(h, s.width() <= left && s.height() + 4 <= high, s + " sticks out: " + left + " " + high);
            check(h, s.shown() == things || s.shown() == s.columns() * s.rows() - 1, s + " leaves room for " + things);
            for (int i = 0; i < s.columns() * s.rows(); i++) same(h, s.at(5 + i / s.rows() * 18 + 8, 5 + i % s.rows() * 18 + 8), i, "the cell under the mouse in " + s);
            same(h, s.at(1, 10) + " " + s.at(s.width() + 1, 10) + " " + s.at(10, s.height() - 1), "-1 -1 -1", "beside the cells of " + s);
        }
    }

    /** Three times as much as a big pack has. The limits only catch something gone badly wrong; the numbers are in the log. */
    static void quick(GameTestHelper h) {
        List<ItemStack> game = BookTests.items(h), many = new ArrayList<>();
        for (int i = 0; many.size() < 60_000; i++) {
            ItemStack s = game.get(i % game.size()).copy();
            if (i >= game.size()) s.set(DataComponents.CUSTOM_NAME, Component.literal(s.getItem().getName(s).getString() + " " + i));
            many.add(s);
        }
        List<Integer> recipes = java.util.stream.IntStream.range(0, 120_000).boxed().toList();
        Kind<Integer> kind = new Kind<>(Identifier.parse("other:many"), Component.literal("Many"), List.of(new ItemStack(Items.DIRT)), recipes, i -> {
            List<Slot> in = new ArrayList<>();
            for (int k = 1; k <= 6; k++) in.add(Slot.item(Slot.Role.IN, game.get((i * 31 + k * 977) % game.size())));
            return Page.flow(in, List.of(Slot.item(Slot.Role.OUT, game.get(i % game.size()))), 20, List.of());
        }, i -> null);
        long t = System.nanoTime();
        Book book = Book.make(many, List.of(kind), id -> id);
        double made = ms(t);
        String[] typed = {"i", "ir", "iron", "@mine", "#ingots", "pick dia", "e -a"};
        double worst = 0;
        for (int warm = 0; warm < 3; warm++) for (String s : typed) {
            t = System.nanoTime();
            book.shelf.cells(book.shelf.find(s), true);
            if (warm == 2) worst = Math.max(worst, ms(t));
        }
        t = System.nanoTime();
        for (int i = 0; i < 1000; i++) {
            Ask ask = Ask.of(game.get(i % game.size()));
            book.recipes(ask);
            book.uses(ask);
        }
        double look = ms(t) / 1000;
        java.util.Set<Item> carried = new java.util.HashSet<>();
        for (int i = 0; carried.size() < 41; i += 37) carried.add(game.get(i % game.size()).getItem());
        double now = 0;
        for (int warm = 0; warm < 3; warm++) {
            t = System.nanoTime();
            Makeable.of(book, carried, r -> true);
            now = ms(t);
        }
        Viewer.LOG.info("QUICK: what can be made of 41 things in {} ms", now);
        check(h, now < 1000, "too slow at what can be made: " + now);
        Viewer.LOG.info("QUICK: {} items and {} recipes read in {} ms, slowest search {} ms, one item's recipes and uses {} ms", many.size(), book.size(), made, worst, look);
        check(h, made < 20_000 && worst < 500 && look < 50, "too slow: " + made + " " + worst + " " + look);
    }

    private static double ms(long from) {
        return Math.round((System.nanoTime() - from) / 10_000.0) / 100.0;
    }
}
