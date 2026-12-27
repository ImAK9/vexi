package com.ak.vexi.book;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the cells of a list go: rows of 18 pixel cells in an area, none on top of anything that is there already. Only numbers, so it is
 * worked out when the window or what is in the way changes, not every frame, and tested without a screen.
 */
public record Places(int x, int y, int columns, int rows, int[] xs, int[] ys) {
    public static final int CELL = 18, TOP = 24, BOTTOM = 30, MOST_COLUMNS = 11, FEWEST = 3;
    public static final Places NONE = new Places(0, 0, 0, 0, new int[0], new int[0]);

    /** A rectangle something else has. */
    public record Taken(int x, int y, int w, int h) {
        boolean hits(int cx, int cy) {
            return cx < x + w && cx + CELL > x && cy < y + h && cy + CELL > y;
        }

        public boolean has(double px, double py) {
            return px >= x && py >= y && px < x + w && py < y + h;
        }
    }

    /** The item list: against the right edge, right of from. */
    public static Places list(int from, int width, int height, List<Taken> taken) {
        int columns = Math.min(MOST_COLUMNS, (width - from - 9) / CELL), rows = (height - TOP - BOTTOM) / CELL;
        return columns < FEWEST || rows < 1 ? NONE : of(width - 6 - columns * CELL, TOP, columns, rows, taken);
    }

    /** The favourites: against the left edge, left of to. */
    public static Places favourites(int to, int height, List<Taken> taken) {
        int columns = Math.min(4, (to - 12) / CELL), rows = (height - TOP - BOTTOM) / CELL;
        return columns < 1 || rows < 1 ? NONE : of(8, TOP, columns, rows, taken);
    }

    private static Places of(int x, int y, int columns, int rows, List<Taken> taken) {
        List<int[]> free = new ArrayList<>(columns * rows);
        for (int r = 0; r < rows; r++)
            for (int c = 0; c < columns; c++) {
                int cx = x + c * CELL, cy = y + r * CELL;
                if (taken.stream().noneMatch(t -> t.hits(cx, cy))) free.add(new int[]{cx, cy});
            }
        return new Places(x, y, columns, rows, free.stream().mapToInt(p -> p[0]).toArray(), free.stream().mapToInt(p -> p[1]).toArray());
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
