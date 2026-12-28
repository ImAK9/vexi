package com.ak.vexi.test;

import com.ak.vexi.api.Area;
import com.ak.vexi.Viewer;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.Ask;
import com.ak.vexi.book.Book;
import com.ak.vexi.book.Hidden;
import com.ak.vexi.book.Makeable;
import com.ak.vexi.book.Places;
import com.ak.vexi.book.Shelf;
import com.ak.vexi.book.Tabs;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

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
        CreativeModeTab broken = CreativeModeTab.builder().title(Component.literal("Broken")).icon(() -> new ItemStack(Items.STONE)).build();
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
        Makeable.of(book, h.getLevel().recipeAccess().recipeMap(), items, have, menu).stream().forEach(i -> all.append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(book.shelf.item(i).getItem()).getPath()).append(' '));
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
