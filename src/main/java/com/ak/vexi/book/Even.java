package com.ak.vexi.book;

import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;

import java.util.ArrayList;
import java.util.List;

/**
 * The slots every recipe of one machine has, so that its pages look the same: as many as its recipes need, the unused ones empty. Things fill them from
 * the front, liquids always have the last ones. Only for pages {@link Page#flow} made; what a mod placed itself stays there.
 *
 * @param in  cells for what goes in, all rows full; 0 if there is nothing to make even
 * @param out cells for what comes out
 * @param wet how many of the cells for what goes in are kept for liquids, with wetOut
 * @param beside cells for liquids in a column of their own right of the others, where there would be more than three rows; then wet is 0
 */
record Even(int in, int out, int wet, int wetOut, int beside) {
    static final Even NONE = new Even(0, 0, 0, 0, 0);
    /** More than this in one recipe keeps a page of its own, or one odd recipe would make all of them large. */
    private static final int MOST = 12;
    /** Between the others and the liquids beside them. */
    private static final int GAP = 3;

    /** Counts what the recipes of a kind need. */
    static final class Count {
        private int in, wet, allIn, out, wetOut, allOut, pages;

        /** Whether this page is one of those that are made even. */
        boolean add(Page p) {
            if (!flows(p)) return false;
            int outs = outs(p), ins = p.slots().size() - outs, liquids = wet(p, 0, ins), liquidsOut = wet(p, ins, ins + outs);
            in = Math.max(in, ins - liquids);
            wet = Math.max(wet, liquids);
            allIn = Math.max(allIn, ins);
            out = Math.max(out, outs - liquidsOut);
            wetOut = Math.max(wetOut, liquidsOut);
            allOut = Math.max(allOut, outs);
            pages++;
            return true;
        }

        Even done() {
            if (pages < 2 || allIn <= 1 && allOut == 1) return NONE;
            if (in <= 9 && wet <= 3 && in + wet > 9) return new Even(full(in), cells(out, wetOut, allOut), 0, wetOut, wet);
            return new Even(full(cells(in, wet, allIn)), cells(out, wetOut, allOut), wet, wetOut, 0);
        }

        /** One if no recipe has more; else each liquid has its own, unless that needs more than three rows. */
        private static int cells(int things, int liquids, int all) {
            return all <= 1 ? all : things + liquids <= 9 ? things + liquids : all;
        }

        /** With the last row full. */
        private static int full(int cells) {
            int columns = columns(cells);
            return (cells + columns - 1) / columns * columns;
        }
    }

    static boolean flows(Page p) {
        Page.Extra e = p.extra();
        if (p.arrowX() != Page.ARROW || p.slots().size() > 2 * MOST || e.from() != null || e.chart() != null || !e.rows().isEmpty() || !e.parts().isEmpty()) return false;
        int outs = outs(p), ins = p.slots().size() - outs;
        if (ins > MOST || outs > MOST || outs == 0) return false;
        Page as = Page.flow(p.slots().subList(0, ins), p.slots().subList(ins, ins + outs), p.ticks(), p.lines());
        if (as.width() != p.width() || as.height() != p.height() || as.arrowY() != p.arrowY()) return false;
        for (int i = 0; i < ins + outs; i++) {
            Slot a = as.slots().get(i), b = p.slots().get(i);
            if (a.x() != b.x() || a.y() != b.y() || a.big() != b.big()) return false;
        }
        return true;
    }

    private static int outs(Page p) {
        int n = p.slots().size(), outs = 0;
        while (outs < n && p.slots().get(n - 1 - outs).role() == Slot.Role.OUT) outs++;
        return outs;
    }

    private static int wet(Page p, int from, int to) {
        int n = 0;
        for (int i = from; i < to; i++) if (isWet(p.slots().get(i))) n++;
        return n;
    }

    private static boolean isWet(Slot s) {
        return s.stuff() != null || !s.fluid().isEmpty();
    }

    private static int columns(int cells) {
        return cells <= 3 ? Math.max(1, cells) : cells == 4 ? 2 : 3;
    }

    int height() {
        return Math.max(in / columns(in) * Places.CELL, out == 1 ? Page.BIG : Math.max(Page.BIG, Math.min(out, 3) * Places.CELL));
    }

    /** The room at the left of all these pages, as {@link Places#empty}. */
    int empty() {
        return in == 0 ? Page.ARROW : 54 - columns(in) * Places.CELL;
    }

    /** The page with this kind's slots. Its own keep their order. */
    Page of(Page p) {
        if (this.equals(NONE) || !flows(p)) return p;
        int outs = outs(p), ins = p.slots().size() - outs, columns = columns(in), rows = in / columns, outRows = Math.min(out, 3), outColumns = (out + outRows - 1) / outRows, height = height(), right = beside == 0 ? 0 : GAP + Places.CELL;
        if (ins > in + beside || outs > out) return p;
        List<Slot> slots = new ArrayList<>(ins + outs);
        List<Page.Part> empty = new ArrayList<>();
        int[] cells = beside == 0 ? places(p, 0, ins, in, wet) : places(p, 0, ins, in + beside, beside);
        boolean[] taken = new boolean[in + beside];
        for (int i = 0; i < ins; i++) {
            slots.add(p.slots().get(i).at(x(cells[i], columns), y(cells[i], columns, rows, height), false));
            taken[cells[i]] = true;
        }
        for (int c = 0; c < in + beside; c++) if (!taken[c]) empty.add(new Page.Part.Cell(x(c, columns), y(c, columns, rows, height)));
        if (out == 1) slots.add(p.slots().get(ins).at(right + Page.RESULT, (height - Page.BIG) / 2, true));
        else {
            cells = places(p, ins, ins + outs, out, wetOut);
            taken = new boolean[out];
            for (int i = 0; i < outs; i++) {
                slots.add(p.slots().get(ins + i).at(right + Page.RESULT + cells[i] / outRows * 18, (height - outRows * 18) / 2 + cells[i] % outRows * 18, false));
                taken[cells[i]] = true;
            }
            for (int c = 0; c < out; c++) if (!taken[c]) empty.add(new Page.Part.Cell(right + Page.RESULT + c / outRows * 18, (height - outRows * 18) / 2 + c % outRows * 18));
        }
        return new Page(right + Page.RESULT + (out == 1 ? Page.BIG : Math.max(Page.BIG, outColumns * 18)), height, List.copyOf(slots), right + Page.ARROW, (height - Page.ARROW_H) / 2, p.ticks(), p.arrowNote(), p.lines(),
                new Page.Extra(p.extra().unseen(), null, null, List.of(), List.copyOf(empty)));
    }

    private int x(int cell, int columns) {
        return cell >= in ? 54 + GAP : 54 - 18 * columns + cell % columns * 18;
    }

    private int y(int cell, int columns, int rows, int height) {
        return cell >= in ? (height + rows * 18) / 2 - 18 * (in + beside - cell) : (height - rows * 18) / 2 + cell / columns * 18;
    }

    /** Which cell each has. The first liquid is always in the same one, if there is room before it. */
    private static int[] places(Page p, int from, int to, int cells, int wet) {
        int[] at = new int[to - from];
        int liquids = wet(p, from, to), things = 0, liquid = to - from - liquids <= cells - wet ? cells - wet : cells - liquids;
        for (int i = from; i < to; i++) at[i - from] = isWet(p.slots().get(i)) ? liquid++ : things++;
        return at;
    }
}
