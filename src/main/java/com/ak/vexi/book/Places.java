package com.ak.vexi.book;

import com.ak.vexi.api.Area;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;

import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

/**
 * Where the cells of a list go: rows of 18 pixel cells in an area, none on top of anything that is there already. Only numbers, so it is
 * worked out when the window or what is in the way changes, not every frame, and tested without a screen.
 */
public record Places(int x, int y, int columns, int rows, int[] xs, int[] ys) {
    public static final int CELL = 18, TOP = 24, BESIDE = 34, BOTTOM = 30, MOST_COLUMNS = 11, FEWEST = 3;
    public static final Places NONE = new Places(0, 0, 0, 0, new int[0], new int[0]);

    /** The item list as it is until the player moves it: against the right edge, right of from. */
    public static Places list(int from, int width, int height, List<Area> taken) {
        return list(true, from, width, height, MOST_COLUMNS, TOP, BOTTOM, 4, taken);
    }

    /**
     * The item list, against the right edge or the left.
     *
     * @param edge  where the window ends on that side
     * @param most  no more columns than these
     * @param above how much stays free above it, and below
     * @param part  how many quarters of the height it takes
     */
    public static Places list(boolean right, int edge, int width, int height, int most, int above, int below, int part, List<Area> taken) {
        int columns = Math.min(most, ((right ? width - edge : edge) - 9) / CELL), rows = (height - above - below) / CELL * part / 4;
        return columns < FEWEST || rows < 1 ? NONE : of(right ? width - 6 - columns * CELL : 6, above, columns, rows, taken);
    }

    /** The favourites as they are until the player moves them: against the left edge, left of to. */
    public static Places favourites(int to, int height, List<Area> taken) {
        return favourites(false, to, 0, height, 4, taken);
    }

    /** The favourites, against the right edge or the left. */
    public static Places favourites(boolean right, int edge, int width, int height, int most, List<Area> taken) {
        int columns = Math.min(most, ((right ? width - edge : edge) - 12) / CELL), rows = (height - BESIDE - BOTTOM) / CELL;   // below the row of small buttons some mods have in that corner
        return columns < 1 || rows < 1 ? NONE : of(right ? width - 8 - columns * CELL : 8, BESIDE, columns, rows, taken);
    }

    /** As many rows as these things need, one empty, then so many rows for something of their own; without those if there is no room. */
    public Places[] split(int things, int more) {
        int first = 0;
        while (first < rows && part(y, first, y, y + first * CELL).size() < things) first++;
        int from = first == 0 ? 0 : first + 1;
        int free = from;
        while (free < rows && part(y, 1, y + free * CELL, y + (free + 1) * CELL).size() == 0) free++;   // other mods' buttons take the whole row
        if (free > from) from = free + 1;   // room for the word over them
        if (from + more > rows) return new Places[]{this, NONE};
        return new Places[]{part(y, first, y, y + first * CELL), part(y + from * CELL, more, y + from * CELL, y + (from + more) * CELL)};
    }

    private Places part(int top, int high, int from, int to) {
        int[] inX = new int[xs.length], inY = new int[ys.length];
        int n = 0;
        for (int i = 0; i < ys.length; i++) if (ys[i] >= from && ys[i] < to) {
            inX[n] = xs[i];
            inY[n++] = ys[i];
        }
        return new Places(x, top, columns, high, Arrays.copyOf(inX, n), Arrays.copyOf(inY, n));
    }

    /** Whether a button of another mod is worth making room for: outside the window, and no invisible one over half the screen. */
    public static boolean aside(Area button, Area window, int width, int height) {
        if (button.w() <= 0 || button.h() <= 0 || button.w() * button.h() > width * height / 4) return false;
        return button.x() < window.x() || button.y() < window.y() || button.x() + button.w() > window.x() + window.w() || button.y() + button.h() > window.y() + window.h();
    }

    private static Places of(int x, int y, int columns, int rows, List<Area> taken) {
        int[] freeX = new int[columns * rows], freeY = new int[columns * rows];
        int n = 0;
        for (int r = 0; r < rows; r++)
            for (int c = 0; c < columns; c++) {
                int cx = x + c * CELL, cy = y + r * CELL;
                if (meets(taken, cx, cy)) continue;
                freeX[n] = cx;
                freeY[n++] = cy;
            }
        return new Places(x, y, columns, rows, Arrays.copyOf(freeX, n), Arrays.copyOf(freeY, n));
    }

    private static boolean meets(List<Area> taken, int cx, int cy) {
        for (Area t : taken) if (t.meets(cx, cy, CELL)) return true;
        return false;
    }

    /**
     * A panel at the left of a window for so many things, one below the other, then in a second column. The last cell is for "+3" if they do not all fit.
     *
     * @param shown how many of them have a cell
     */
    public record Side(int columns, int rows, int shown) {
        public static final Side NONE = new Side(0, 0, 0);
        private static final int MOST = 4;

        /** left: where the window starts. high: how high it is. */
        public static Side of(int things, int left, int high) {
            int rows = Math.min(things, (high - 16) / CELL), columns = Math.min(MOST, (left - 10) / CELL);
            if (rows < 1 || columns < 1) return NONE;
            return new Side(Math.min(columns, (things + rows - 1) / rows), rows, things <= rows * columns ? things : rows * columns - 1);
        }

        /** How far it stands out of the window. */
        public int width() {
            return columns == 0 ? 0 : columns * CELL + 8;
        }

        public int height() {
            return rows * CELL + 8;
        }

        /** The cell under this point, measured from the panel's corner, or -1. */
        public int at(double x, double y) {
            int c = (int) Math.floor((x - 4) / CELL), r = (int) Math.floor((y - 4) / CELL);
            return c < 0 || r < 0 || c >= columns || r >= rows ? -1 : c * rows + r;
        }
    }

    /**
     * Where pages of things of different heights start: as many on each as fit, one at least.
     *
     * @param gap what is between a thing and the one before it
     */
    public static int[] starts(int[] high, int[] gap, int room) {
        int[] starts = new int[Math.max(1, high.length)];
        int n = 1, used = 0;
        for (int i = 0; i < high.length; i++) {
            if (i > starts[n - 1] && used + gap[i] + high[i] > room) {
                starts[n++] = i;
                used = 0;
            }
            used += high[i] + (i > starts[n - 1] ? gap[i] : 0);
        }
        return java.util.Arrays.copyOf(starts, n);
    }

    /** How high things of these heights are together, no more than the room, which they fill if they take several pages. */
    public static int together(int[] high, int[] gap, int room) {
        long used = 0;
        for (int i = 0; i < high.length; i++) used += high[i] + (i > 0 ? gap[i] : 0);
        return (int) Math.min(room, used);
    }

    /** The room a page leaves at its left, as one input takes less than the three columns kept for them. 0 where something else than slots may stand there. */
    public static int empty(Page p) {
        if (p.slots().isEmpty() || p.extra().chart() != null) return 0;
        int from = p.arrowX() >= 0 ? p.arrowX() : p.width();
        for (Slot s : p.slots()) from = Math.min(from, s.x());
        for (Page.Part part : p.extra().parts()) {
            if (!(part instanceof Page.Part.Cell c)) return 0;
            from = Math.min(from, c.x());
        }
        return Math.max(0, from);
    }

    /** On which side of a cell the border of its group is, and where only a corner of it is, as the group goes around another cell there. */
    public static final int UP = 1, RIGHT = 2, DOWN = 4, LEFT = 8, UP_LEFT = 16, UP_RIGHT = 32, DOWN_LEFT = 64, DOWN_RIGHT = 128;

    /**
     * Where the borders of open groups go: around all cells of a group that touch.
     *
     * @param groups what each cell is in, null for none
     * @param before the group the page before ended with, which has no border on top if it goes on here
     * @param after  the same for the next page
     */
    public int[] edges(@Nullable String[] groups, @Nullable String before, @Nullable String after) {
        int[] edges = new int[groups.length];
        for (int i = 0; i < groups.length; i++) {
            String g = groups[i];
            if (g == null) continue;
            int cx = xs[i], cy = ys[i];
            boolean first = cy == y && g.equals(before), last = cy == y + (rows - 1) * CELL && g.equals(after);
            boolean up = first || g.equals(in(groups, cx, cy - CELL)), down = last || g.equals(in(groups, cx, cy + CELL));
            boolean left = g.equals(in(groups, cx - CELL, cy)), right = g.equals(in(groups, cx + CELL, cy));
            int e = (up ? 0 : UP) | (right ? 0 : RIGHT) | (down ? 0 : DOWN) | (left ? 0 : LEFT);
            if (!first && up && left && !g.equals(in(groups, cx - CELL, cy - CELL))) e |= UP_LEFT;
            if (!first && up && right && !g.equals(in(groups, cx + CELL, cy - CELL))) e |= UP_RIGHT;
            if (!last && down && left && !g.equals(in(groups, cx - CELL, cy + CELL))) e |= DOWN_LEFT;
            if (!last && down && right && !g.equals(in(groups, cx + CELL, cy + CELL))) e |= DOWN_RIGHT;
            edges[i] = e;
        }
        return edges;
    }

    private @Nullable String in(@Nullable String[] groups, int cx, int cy) {
        int i = at(cx, cy);
        return i < 0 || i >= groups.length ? null : groups[i];
    }

    /** How many cells there are. */
    public int size() {
        return xs.length;
    }

    public int width() {
        return columns * CELL;
    }

    /** The cell under this point, or -1. */
    public int at(double mx, double my) {
        if (mx < x || my < y || mx >= x + width() || my >= y + rows * CELL) return -1;
        int cx = x + (int) ((mx - x) / CELL) * CELL, cy = y + (int) ((my - y) / CELL) * CELL;
        for (int i = 0; i < xs.length; i++) if (xs[i] == cx && ys[i] == cy) return i;
        return -1;
    }

    public static int pages(int things, int cells) {
        return cells == 0 ? 1 : Math.max(1, (things + cells - 1) / cells);
    }
}
