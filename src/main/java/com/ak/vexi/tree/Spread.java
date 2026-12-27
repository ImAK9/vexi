package com.ak.vexi.tree;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * Where the boxes of a tree go: each above the middle of what it is made from, side by side as close as their widths let them at every depth. Only
 * numbers, tested without a screen. x is a box's middle, the top one's is 0; y its top, the same for all of one depth.
 */
public final class Spread<T> {
    public static final int DOWN = 20, GAP = 6;

    /** One box. up: the one above it, null at the top. */
    public static final class Box<T> {
        public final T of;
        public final int width, height, depth;
        public final @org.jspecify.annotations.Nullable Box<T> up;
        public final List<Box<T>> kids = new ArrayList<>();
        public int x, y;
        /** How far it was moved, with all below it. */
        private int moved;

        private Box(T of, int width, int height, int depth, Box<T> up) {
            this.of = of;
            this.width = width;
            this.height = height;
            this.depth = depth;
            this.up = up;
        }

        public int left() {
            return x - width / 2;
        }

        public int right() {
            return left() + width;
        }
    }

    /** The top one first. */
    public final List<Box<T>> boxes = new ArrayList<>();
    public final int left, right, bottom;

    public Spread(T top, Function<T, List<T>> kids, ToIntFunction<T> width, ToIntFunction<T> height) {
        Box<T> first = box(top, null, kids, width, height);
        place(first);
        settle(first, -first.x);
        int l = 0, r = 0;
        List<Integer> high = new ArrayList<>();
        for (Box<T> b : boxes) {
            l = Math.min(l, b.left());
            r = Math.max(r, b.right());
            while (high.size() <= b.depth) high.add(0);
            high.set(b.depth, Math.max(high.get(b.depth), b.height));
        }
        left = l;
        right = r;
        int[] y = new int[high.size() + 1];
        for (int i = 0; i < high.size(); i++) y[i + 1] = y[i] + high.get(i) + DOWN;
        for (Box<T> b : boxes) b.y = y[b.depth];
        bottom = y[high.size()] - DOWN;
    }

    private Box<T> box(T of, Box<T> up, Function<T, List<T>> kids, ToIntFunction<T> width, ToIntFunction<T> height) {
        Box<T> b = new Box<>(of, width.applyAsInt(of), height.applyAsInt(of), up == null ? 0 : up.depth + 1, up);
        boxes.add(b);
        for (T kid : kids.apply(of)) b.kids.add(box(kid, b, kids, width, height));
        return b;
    }

    /** Places what is below it, then it. Returns how far it all reaches to the left and right, a pair for each depth from its own down. */
    private List<int[]> place(Box<T> b) {
        List<int[]> reach = new ArrayList<>();
        for (Box<T> kid : b.kids) {
            List<int[]> next = place(kid);
            int by = 0;
            for (int i = 0; i < Math.min(reach.size(), next.size()); i++) {
                int need = reach.get(i)[1] + GAP - next.get(i)[0];
                by = i == 0 ? need : Math.max(by, need);
            }
            kid.moved = by;
            kid.x += by;
            for (int i = 0; i < next.size(); i++) {
                int l = next.get(i)[0] + by, r = next.get(i)[1] + by;
                if (i < reach.size()) reach.get(i)[1] = r;
                else reach.add(new int[]{l, r});
            }
        }
        if (!b.kids.isEmpty()) b.x = Math.floorDiv(b.kids.getFirst().x + b.kids.getLast().x, 2);
        reach.addFirst(new int[]{b.left(), b.right()});
        return reach;
    }

    private static void settle(Box<?> b, int by) {
        b.x += by;
        for (Box<?> kid : b.kids) settle(kid, by + b.moved);
    }
}
