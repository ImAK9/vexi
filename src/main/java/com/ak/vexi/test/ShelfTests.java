package com.ak.vexi.test;

import com.ak.vexi.api.Area;
import com.ak.vexi.Viewer;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.Ask;
import com.ak.vexi.book.Book;
import com.ak.vexi.book.Places;
import com.ak.vexi.book.Shelf;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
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
            for (int i = 0; i < list.size(); i++) {
                int x = list.xs()[i], y = list.ys()[i];
                check(h, x >= left + gui && x + 18 <= w && y >= 20 && y + 18 <= height - 24, "a cell at " + x + "," + y + " in " + w + "x" + height);
                check(h, x >= potions.x() + potions.w() || y >= potions.y() + potions.h() || y + 18 <= potions.y(), "a cell on the potion effects");
                check(h, list.at(x, y) == i && list.at(x + 17.9, y + 17.9) == i, "the cell under the mouse is another");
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
        Viewer.LOG.info("QUICK: {} items and {} recipes read in {} ms, slowest search {} ms, one item's recipes and uses {} ms", many.size(), book.size(), made, worst, look);
        check(h, made < 20_000 && worst < 500 && look < 50, "too slow: " + made + " " + worst + " " + look);
    }

    private static double ms(long from) {
        return Math.round((System.nanoTime() - from) / 10_000.0) / 100.0;
    }
}
