package com.ak.viewer.api;

import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * One recipe as it is drawn: slots, an arrow, the time under the arrow and short lines of text below. Only data, so it is made
 * and tested without a screen. Pages of every mod look alike: use {@link #flow}, which places everything, unless the places
 * themselves say something, as a crafting grid's do. arrowX is -1 for no arrow.
 */
public record Page(int width, int height, List<Slot> slots, int arrowX, int arrowY, int ticks, @Nullable Component arrowNote, List<Component> lines) {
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
        return new Page(width, height, slots, arrowX, arrowY, ticks, arrowNote, lines);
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
