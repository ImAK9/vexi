package com.ak.vexi.tree;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.List;

/**
 * Where the boxes of a tree go: each over the middle of what is below it, as close together as they fit. What has nothing below it is piled up
 * in columns, if asked for. Only numbers, tested without a screen. x is a box's middle, the top one's is 0; y its top.
 */
public final class Spread<T> {
    /** Pixels between two rows, beside each other, on a pile, and what a pile's line needs left of it. */
    public static final int DOWN = 20, GAP = 6, PILE = 4, LINE = 7;

    public static final class Box<T> {
        public final T of;
        public final @Nullable Box<T> up;
        public final int width, height, depth;
        public int x, y;
        public final List<Box<T>> kids = new ArrayList<>();
        /** On a pile: its number from the top, else -1. */
        public int pile = -1;

        private Box(T of, @Nullable Box<T> up, int width, int height, int depth) {
            this.of = of;
            this.up = up;
            this.width = width;
            this.height = height;
            this.depth = depth;
        }

        public int left() {
            return x - width / 2;
        }

        public int right() {
            return left() + width;
        }

        /** Where the line from above comes down: to its middle, or beside the pile. */
        public int line() {
            return pile < 0 ? x : left() - LINE + 2;
        }
    }

    /** What moves together: one below the parent with all it has, or a pile. */
    private record Part<T>(List<Box<T>> tops, List<Box<T>> all) {
        int left() {
            return tops.get(0).pile < 0 ? tops.get(0).left() : tops.get(0).left() - LINE;
        }

        int right() {
            return tops.stream().mapToInt(Box::right).max().orElse(0);
        }

        void move(int by) {
            for (Box<T> b : all) b.x += by;
        }
    }

    /** All of them, a parent before what is below it. */
    public final List<Box<T>> boxes = new ArrayList<>();
    public final int left, right, bottom;

    private final int high;

    /** high: how many of those with nothing below them are piled up at most; 1 puts all beside each other. */
    public Spread(T top, int high, Function<T, List<T>> kids, ToIntFunction<T> width, ToIntFunction<T> height) {
        this.high = high;
        Box<T> first = box(top, null, kids, width, height);
        List<Integer> rows = new ArrayList<>();
        for (Box<T> b : boxes) {
            while (rows.size() <= b.depth) rows.add(0);
            if (b.pile <= 0) rows.set(b.depth, Math.max(rows.get(b.depth), b.height));   // a pile reaches down beside the next rows
        }
        int[] y = new int[rows.size() + 1];
        for (int i = 0; i < rows.size(); i++) y[i + 1] = y[i] + rows.get(i) + DOWN;
        for (Box<T> b : boxes) {
            if (b.pile >= 0) continue;
            b.y = y[b.depth];
            int next = 0;
            for (Box<T> k : b.kids) if (k.pile >= 0) {
                k.y = k.pile == 0 ? y[k.depth] : next;
                next = k.y + k.height + PILE;
            }
        }
        place(first);
        int middle = first.x, l = 0, r = 0, d = 0;
        for (Box<T> b : boxes) {
            b.x -= middle;
            l = Math.min(l, b.pile < 0 ? b.left() : b.left() - LINE);
            r = Math.max(r, b.right());
            d = Math.max(d, b.y + b.height);
        }
        left = l;
        right = r;
        bottom = d;
    }

    /** How far all boxes have to move right and down so that at least a bit of one of them, the nearest, is within these edges. 0 if one is. */
    public static <B> double[] intoSight(List<B> boxes, ToIntFunction<B> x, ToIntFunction<B> y, ToIntFunction<B> width, ToIntFunction<B> height, double left, double top, double right, double bottom, int bit) {
        double[] best = {0, 0};
        double least = Double.MAX_VALUE;
        for (B b : boxes) {
            double dx = into(x.applyAsInt(b), width.applyAsInt(b), left, right, bit), dy = into(y.applyAsInt(b), height.applyAsInt(b), top, bottom, bit);
            double far = Math.hypot(dx, dy);
            if (far == 0) return new double[2];
            if (far < least) {
                least = far;
                best = new double[] {dx, dy};
            }
        }
        return best;
    }

    private static double into(int at, int size, double from, double to, int bit) {
        double see = Math.min(Math.min(bit, size), to - from);
        return at + size < from + see ? from + see - at - size : at > to - see ? to - see - at : 0;
    }

    private Box<T> box(T of, @Nullable Box<T> up, Function<T, List<T>> kids, ToIntFunction<T> width, ToIntFunction<T> height) {
        Box<T> b = new Box<>(of, up, width.applyAsInt(of), height.applyAsInt(of), up == null ? 0 : up.depth + 1);
        boxes.add(b);
        List<Box<T>> ends = new ArrayList<>();
        for (T kid : kids.apply(of)) {
            Box<T> k = box(kid, b, kids, width, height);
            (high > 1 && k.kids.isEmpty() ? ends : b.kids).add(k);
        }
        if (ends.size() > 1) for (int i = 0; i < ends.size(); i++) ends.get(i).pile = i % high;
        b.kids.addAll(ends);
        return b;
    }

    /** Puts everything below a box beside each other and the box over their middle. */
    private Part<T> place(Box<T> b) {
        List<Box<T>> all = new ArrayList<>(List.of(b));
        List<Part<T>> parts = new ArrayList<>();
        List<Box<T>> pile = List.of();
        for (Box<T> k : b.kids) {
            if (k.pile < 0) parts.add(place(k));
            else {
                if (k.pile == 0) parts.add(new Part<>(pile = new ArrayList<>(), pile));
                k.x = k.width / 2;
                pile.add(k);
            }
        }
        for (Part<T> p : parts) {
            int by = Integer.MIN_VALUE;
            for (Box<T> k : p.all) {
                int from = k.pile < 0 ? k.y : k.up.kids.stream().filter(s -> s.pile == 0).findFirst().orElse(k).y - DOWN / 2;   // a pile's line comes down from its first
                for (Box<T> o : all)
                    if (o != b && o.y < k.y + k.height + PILE && from < o.y + o.height + PILE) by = Math.max(by, o.right() + GAP - (k.pile < 0 ? k.left() : k.left() - LINE));
            }
            if (by != Integer.MIN_VALUE) p.move(by);
            all.addAll(p.all);
        }
        if (!parts.isEmpty()) b.x = Math.floorDiv(parts.get(0).left() + parts.get(0).right() + parts.get(parts.size() - 1).left() + parts.get(parts.size() - 1).right(), 4);
        return new Part<>(List.of(b), all);
    }
}
