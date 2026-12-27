package com.ak.vexi.tree;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * Where the boxes of a tree go: each over the middle of what is below it, as close together as they fit. What has nothing below it is piled up
 * in a column, and in a large tree all from some depth on stands in lists, each thing's parts under it and further in, as it would be far too wide. Only numbers, tested without a screen. x is a box's middle, the top one's is 0; y its top.
 */
public final class Spread<T> {
    /** Pixels between two rows, beside each other, on a pile, and what a pile's line needs left of it. */
    public static final int DOWN = 20, GAP = 6, PILE = 4, LINE = 7, INDENT = 14;

    public static final class Box<T> {
        public final T of;
        public final @Nullable Box<T> up;
        public final int width, height, depth;
        public int x, y;
        public final List<Box<T>> kids = new ArrayList<>();
        /** On a pile or in a list: its number among its parent's, else -1. */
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
            return pile < 0 ? x : isInner() ? up.left() + 5 : left() - LINE + 2;
        }

        /** Whether it stands under another of its list. */
        public boolean isInner() {
            return up != null && up.pile >= 0;
        }
    }

    /** What moves together: one below the parent with all it has, or a pile. */
    private record Part<T>(List<Box<T>> tops, List<Box<T>> all) {
        int left() {
            return tops.getFirst().pile < 0 ? tops.getFirst().left() : tops.getFirst().left() - LINE;
        }

        int right() {
            return (tops.getFirst().pile < 0 ? tops : all).stream().mapToInt(Box::right).max().orElse(0);
        }

        void move(int by) {
            for (Box<T> b : all) b.x += by;
        }
    }

    /** All of them, a parent before what is below it. */
    public final List<Box<T>> boxes = new ArrayList<>();
    public final int left, right, bottom;

    /** lists: the depth from which on there are lists, the top is 0. If this is 0, there is neither list nor pile, all of a row stand beside each other. */
    private final int lists;

    public Spread(T top, int lists, Function<T, List<T>> kids, ToIntFunction<T> width, ToIntFunction<T> height) {
        this.lists = lists;
        Box<T> first = box(top, null, kids, width, height);
        List<Integer> high = new ArrayList<>();
        for (Box<T> b : boxes) {
            while (high.size() <= b.depth) high.add(0);
            if (b.pile <= 0 && !b.isInner()) high.set(b.depth, Math.max(high.get(b.depth), b.height));   // a pile reaches down beside the next rows
        }
        int[] y = new int[high.size() + 1];
        for (int i = 0; i < high.size(); i++) y[i + 1] = y[i] + high.get(i) + DOWN;
        for (Box<T> b : boxes) {
            if (b.pile >= 0) continue;
            b.y = y[b.depth];
            int next = b.y + b.height;
            for (Box<T> k : b.kids) if (k.pile >= 0) next = pile(k, k.pile == 0 ? y[k.depth] : next);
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

    private Box<T> box(T of, @Nullable Box<T> up, Function<T, List<T>> kids, ToIntFunction<T> width, ToIntFunction<T> height) {
        Box<T> b = new Box<>(of, up, width.applyAsInt(of), height.applyAsInt(of), up == null ? 0 : up.depth + 1);
        boxes.add(b);
        List<Box<T>> ends = new ArrayList<>();
        for (T kid : kids.apply(of)) {
            Box<T> k = box(kid, b, kids, width, height);
            (lists > 0 && (k.kids.isEmpty() || k.depth >= lists) ? ends : b.kids).add(k);
        }
        if (lists > 0 && (ends.size() > 1 || b.depth + 1 >= lists)) for (int i = 0; i < ends.size(); i++) ends.get(i).pile = i;
        b.kids.addAll(ends);
        return b;
    }

    /** Puts one of a list and all under it at this height. Returns where the next goes. */
    private int pile(Box<T> b, int y) {
        b.y = y;
        y += b.height + PILE;
        for (Box<T> k : b.kids) y = pile(k, y);
        return y;
    }

    private void list(Box<T> b, int left, List<Box<T>> to) {
        b.x = left + b.width / 2;
        to.add(b);
        for (Box<T> k : b.kids) list(k, left + INDENT, to);
    }

    /** Puts everything below a box beside each other and the box over their middle. */
    private Part<T> place(Box<T> b) {
        List<Box<T>> all = new ArrayList<>(List.of(b));
        List<Part<T>> parts = new ArrayList<>();
        List<Box<T>> pile = new ArrayList<>(), under = new ArrayList<>();
        for (Box<T> k : b.kids) {
            if (k.pile < 0) parts.add(place(k));
            else {
                list(k, 0, under);
                pile.add(k);
            }
        }
        if (!pile.isEmpty()) parts.add(new Part<>(pile, under));
        for (Part<T> p : parts) {
            int by = Integer.MIN_VALUE;
            for (Box<T> k : p.all) {
                int from = k.pile < 0 ? k.y : k.up.kids.stream().filter(s -> s.pile == 0).findFirst().orElse(k).y - DOWN / 2;   // a list's line comes down from its first
                for (Box<T> o : all)
                    if (o != b && o.y < k.y + k.height + PILE && from < o.y + o.height + PILE) by = Math.max(by, o.right() + GAP - (k.pile < 0 ? k.left() : k.left() - LINE));
            }
            if (by != Integer.MIN_VALUE) p.move(by);
            all.addAll(p.all);
        }
        if (!parts.isEmpty()) b.x = Math.floorDiv(parts.getFirst().left() + parts.getFirst().right() + parts.getLast().left() + parts.getLast().right(), 4);
        return new Part<>(List.of(b), all);
    }
}
