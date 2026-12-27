package com.ak.vexi.api;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * One recipe as it is drawn: slots, an arrow, the time under the arrow and short lines of text below. Only data, so it is made
 * and tested without a screen. Pages of every mod look alike: use {@link #flow}, which places everything, unless the places
 * themselves say something, as a crafting grid's do. arrowX is -1 for no arrow.
 */
public record Page(int width, int height, List<Slot> slots, int arrowX, int arrowY, int ticks, @Nullable Component arrowNote, List<Component> lines, Extra extra) {
    /**
     * What only some pages have.
     *
     * @param unseen what it is also found by, without a slot on the page
     * @param from   where the thing comes from, if not from a machine; then the tab shows this and not its kind
     * @param chart  how much there is at each height
     * @param rows   a small table: under the slots, or the whole page if there are none, one line in a long list
     */
    public record Extra(List<Slot> unseen, @Nullable From from, @Nullable Chart chart, List<Row> rows) {
        public static final Extra NONE = new Extra(List.of(), null, null, List.of());
    }

    /** title: "Dropped by Blaze". name: "Blaze". */
    public record From(Component title, Component name, ItemStack icon) {}

    /** amounts: one for each height from "from" up, the most is 1. bottom and top: the heights the picture goes to. caption: stands below it. tip: over it. */
    public record Chart(int bottom, int top, int from, float[] amounts, Component caption, List<Component> tip) {}

    /** name on the left, value on the right, count before it. tip: when the mouse is over it. */
    public record Row(Component name, @Nullable Component count, Component value, List<Component> tip) {}

    /** The chart's size with its frame, a row's height under slots and in a list, and the width of a list. */
    public static final int CHART_W = 156, CHART_H = 54, ROW = 12, LIST_ROW = 15, LIST_W = 174;

    public Page(int width, int height, List<Slot> slots, int arrowX, int arrowY, int ticks, @Nullable Component arrowNote, List<Component> lines) {
        this(width, height, slots, arrowX, arrowY, ticks, arrowNote, lines, Extra.NONE);
    }

    /** One line of a list. */
    public static Page listed(Row row, From from, List<Slot> unseen) {
        return new Page(LIST_W, LIST_ROW, List.of(), -1, 0, 0, null, List.of(), new Extra(unseen, from, null, List.of(row)));
    }

    public static Page charted(Chart chart, From from, List<Slot> unseen, List<Component> lines) {
        return new Page(CHART_W, CHART_H + 21, List.of(), -1, 0, 0, null, lines, new Extra(unseen, from, chart, List.of()));
    }

    /** The same with where it comes from, and rows below the slots. */
    public Page with(From from, List<Slot> unseen, List<Row> rows) {
        return new Page(width, height + (rows.isEmpty() ? 0 : 7 + rows.size() * ROW), slots, arrowX, arrowY, ticks, arrowNote, lines, new Extra(unseen, from, null, rows));
    }

    /** One line of a list, close to the next. */
    public boolean isListed() {
        return slots.isEmpty() && !extra.rows.isEmpty();
    }

    /** Where the arrow and the result stand, right of up to three columns of slots. */
    public static final int ARROW = 61, RESULT = 92, BIG = 26, ARROW_W = 23, ARROW_H = 15;

    /** What goes in on the left, the arrow, what comes out on the right. ticks: how long it takes, 0 for not said. */
    public static Page flow(List<Slot> in, List<Slot> out, int ticks, List<Component> lines) {
        int n = in.size(), columns = n <= 1 ? 1 : n <= 4 ? 2 : 3, rows = (n + columns - 1) / columns;
        int m = out.size(), outRows = Math.min(m, 3), outColumns = m == 0 ? 0 : (m + outRows - 1) / outRows;
        int height = Math.max(rows * 18, m == 1 ? BIG : Math.max(BIG, outRows * 18));
        List<Slot> slots = new ArrayList<>(n + m);
        for (int i = 0; i < n; i++) slots.add(in.get(i).at(54 - 18 * columns + i % columns * 18, (height - rows * 18) / 2 + i / columns * 18, false));
        if (m == 0) return new Page(54, height, List.copyOf(slots), -1, 0, 0, null, List.copyOf(lines));   // nothing made: no arrow
        if (m == 1) slots.add(out.getFirst().at(RESULT, (height - BIG) / 2, true));
        else for (int i = 0; i < m; i++) slots.add(out.get(i).at(RESULT + i / outRows * 18, (height - outRows * 18) / 2 + i % outRows * 18, false));
        return new Page(RESULT + Math.max(BIG, outColumns * 18), height, List.copyOf(slots), ARROW, (height - ARROW_H) / 2, ticks, null, List.copyOf(lines));
    }

    /** Up to three things side by side in an order that matters (a smithing table's), and one result. */
    public static Page row(List<Slot> in, Slot out) {
        List<Slot> slots = new ArrayList<>();
        for (int i = 0; i < in.size(); i++) slots.add(in.get(i).at(54 - 18 * in.size() + 18 * i, (BIG - 18) / 2, false));
        slots.add(out.at(RESULT, 0, true));
        return new Page(RESULT + BIG, BIG, List.copyOf(slots), ARROW, (BIG - ARROW_H) / 2, 0, null, List.of());
    }

    public Page taking(int ticks) {
        return new Page(width, height, slots, arrowX, arrowY, ticks, arrowNote, lines, extra);
    }

    /** A crafting grid, at least 3 by 3: cells row by row, columns wide. */
    public static Page grid(List<Slot> cells, int columns, Slot result, @Nullable Component arrowNote) {
        int w = Math.max(3, columns), h = Math.max(3, (cells.size() + columns - 1) / Math.max(1, columns)), right = (w - 3) * 18;
        List<Slot> slots = new ArrayList<>(w * h + 1);
        for (int i = 0; i < w * h; i++) {
            int x = i % w, y = i / w, at = x < columns ? y * columns + x : -1;
            slots.add((at >= 0 && at < cells.size() ? cells.get(at) : Slot.items(Slot.Role.IN, List.of())).at(x * 18, y * 18, false));
        }
        slots.add(result.at(right + RESULT, (h * 18 - BIG) / 2, true));
        return new Page(right + RESULT + BIG, h * 18, List.copyOf(slots), right + ARROW, (h * 18 - ARROW_H) / 2, 0, arrowNote, List.of());
    }
}
