package com.ak.vexi.tree;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * Places boxes in columns, so that everything goes from left to right, what it is all for on the right, and leads the lines between them round the boxes.
 * Only numbers, so it is tested without a screen.
 */
public final class Flow<N, E> {
    /** What the boxes are like. */
    public interface Look<N> {
        /** All in a column are as wide as its widest. */
        int width(N n);

        int height(N n);

        /** Room left of it, for what comes from outside. */
        int before(N n);

        /** The column it is at least in; 0 is on the right. */
        int column(N n);

        /** Those of a higher band stand below the others. */
        int band(N n);

        /** How high the words are that stand right of it, where no line goes on. No box may lie there. */
        default int words(N n) {
            return 0;
        }
    }

    public static final class Box<N> {
        public final N of;
        public int x, y, w, h, column;

        private Box(N of) {
            this.of = of;
        }
    }

    /** x and y in turn, corner after corner. */
    public record Wire<E>(E of, int[] points) {}

    /** A box in its column, or a line that passes through it. */
    private static final class Cell<N> {
        final @Nullable Box<N> box;
        /** Where the line comes from. */
        final Box<N> from;
        final int column, h;
        int band;
        double y, wish;
        final List<Cell<N>> right = new ArrayList<>(), left = new ArrayList<>();
        int track;

        Cell(@Nullable Box<N> box, Box<N> from, int column, int h, int band) {
            this.box = box;
            this.from = from;
            this.column = column;
            this.h = h;
            this.band = band;
        }
    }

    private static final int BETWEEN = 16, PASSING = 8, BAND = 20, TRACK = 4;

    public final List<Box<N>> boxes = new ArrayList<>();
    public final List<Wire<E>> wires = new ArrayList<>();
    /** Those that would go from right to left: not drawn as lines. */
    public final List<E> back = new ArrayList<>();
    public int right, bottom;

    /** Edges may only join nodes there are. */
    public Flow(List<N> nodes, List<E> edges, Function<E, N> from, Function<E, N> to, Look<N> look) {
        Map<N, Box<N>> box = new IdentityHashMap<>();
        for (N n : nodes) {
            Box<N> b = new Box<>(n);
            b.h = look.height(n);
            boxes.add(b);
            box.put(n, b);
        }
        Map<Box<N>, List<E>> out = new IdentityHashMap<>();
        for (E e : edges) out.computeIfAbsent(box.get(from.apply(e)), b -> new ArrayList<>()).add(e);
        Map<Box<N>, Integer> state = new IdentityHashMap<>();
        List<E> kept = new ArrayList<>();
        for (Box<N> b : boxes) column(b, out, e -> box.get(to.apply(e)), look, state, kept);
        if (boxes.isEmpty()) return;

        // a line that goes further than the next column passes through those between
        int many = boxes.stream().mapToInt(b -> b.column).max().orElse(0) + 1;
        List<List<Cell<N>>> columns = new ArrayList<>();
        for (int i = 0; i < many; i++) columns.add(new ArrayList<>());
        Map<Box<N>, Cell<N>> cell = new IdentityHashMap<>();
        for (Box<N> b : boxes) {
            Cell<N> c = new Cell<>(b, b, b.column, b.h, look.band(b.of));
            cell.put(b, c);
            columns.get(b.column).add(c);
        }
        Map<Box<N>, Cell<N>[]> through = new IdentityHashMap<>();
        for (E e : kept) {
            Box<N> a = box.get(from.apply(e)), b = box.get(to.apply(e));
            @SuppressWarnings("unchecked") Cell<N>[] of = through.computeIfAbsent(a, x -> new Cell[x.column]);
            Cell<N> before = cell.get(a);
            for (int i = a.column - 1; i > b.column; i--) {
                if (of[i] == null) {
                    of[i] = new Cell<>(null, a, i, 2, look.band(b.of));
                    columns.get(i).add(of[i]);
                    join(before, of[i]);
                }
                of[i].band = Math.min(of[i].band, look.band(b.of));
                before = of[i];
            }
            join(before, cell.get(b));
        }
        sort(columns);
        height(columns);
        words(columns, look);
        double top = Double.MAX_VALUE;
        for (var column : columns) for (Cell<N> c : column) top = Math.min(top, c.y - c.h / 2.0);
        for (var column : columns) for (Cell<N> c : column) {
            c.y = Math.round(c.y - top);
            if (c.box != null) {
                c.box.y = (int) c.y - c.h / 2;
                bottom = Math.max(bottom, c.box.y + c.h);
            } else bottom = Math.max(bottom, (int) c.y + 1);
        }

        // from the left: a column, the lines that go up and down behind it, what comes from outside into the next
        int x = columns.get(many - 1).stream().mapToInt(c -> c.box == null ? 0 : look.before(c.box.of)).max().orElse(0);
        for (int i = many - 1; i >= 0; i--) {
            int width = columns.get(i).stream().mapToInt(c -> c.box == null ? 0 : look.width(c.box.of)).max().orElse(0);
            for (Cell<N> c : columns.get(i)) if (c.box != null) {
                c.box.x = x;
                c.box.w = width;
            }
            x += width;
            if (i > 0) x += 3 + tracks(columns.get(i), x + 3) * TRACK + Math.max(6, 1 + columns.get(i - 1).stream().mapToInt(c -> c.box == null ? 0 : look.before(c.box.of)).max().orElse(0));
        }
        right = x;
        for (E e : kept) {
            Box<N> a = box.get(from.apply(e)), b = box.get(to.apply(e));
            Cell<N> c = cell.get(a);
            int[] points = new int[2 + 4 * (a.column - b.column)];
            points[0] = a.x + a.w;
            points[1] = (int) c.y;
            int n = 2;
            for (int i = a.column - 1; i >= b.column; i--) {
                Cell<N> next = i > b.column ? through.get(a)[i] : cell.get(b);
                int y = next.box == null ? (int) next.y : port(next, c);
                points[n++] = c.track;
                points[n++] = (int) c.y;
                points[n++] = c.track;
                points[n++] = y;
                c = next;
            }
            points = Arrays.copyOf(points, n + 2);
            points[n] = b.x;
            points[n + 1] = points[n - 1];
            wires.add(new Wire<>(e, points));
        }
    }

    private static <N> void join(Cell<N> left, Cell<N> right) {
        if (left.right.contains(right)) return;
        left.right.add(right);
        right.left.add(left);
    }

    /** Left of all it goes into. */
    private void column(Box<N> b, Map<Box<N>, List<E>> out, Function<E, Box<N>> to, Look<N> look, Map<Box<N>, Integer> state, List<E> kept) {
        if (state.containsKey(b)) return;
        state.put(b, 1);
        b.column = look.column(b.of);
        for (E e : out.getOrDefault(b, List.of())) {
            Box<N> t = to.apply(e);
            if (state.getOrDefault(t, 0) == 1) {
                back.add(e);
                continue;
            }
            column(t, out, to, look, state, kept);
            b.column = Math.max(b.column, t.column + 1);
            kept.add(e);
        }
        state.put(b, 2);
    }

    // ---- which stands above which ----

    private static <N> double middle(List<Cell<N>> of, double otherwise, ToIntFunction<Cell<N>> place) {
        return of.isEmpty() ? otherwise : of.stream().mapToInt(place).average().orElse(otherwise);
    }

    private static <N> void sort(List<List<Cell<N>>> columns) {
        List<List<Cell<N>>> best = null;
        long least = Long.MAX_VALUE;
        for (int turn = 0; turn < 12; turn++) {
            for (int k = 0; k < columns.size(); k++) {
                List<Cell<N>> column = columns.get(turn % 2 == 0 ? k : columns.size() - 1 - k);
                boolean right = turn % 2 == 0;
                Map<Cell<N>, Double> want = new IdentityHashMap<>();
                for (int i = 0; i < column.size(); i++) {
                    Cell<N> c = column.get(i);
                    List<Cell<N>> next = right ? c.right : c.left;
                    want.put(c, middle(next, i, o -> columns.get(o.column).indexOf(o)));
                }
                column.sort(Comparator.<Cell<N>>comparingInt(c -> c.band).thenComparingDouble(want::get));
            }
            long n = crossings(columns);
            if (n >= least) continue;
            least = n;
            best = columns.stream().<List<Cell<N>>>map(ArrayList::new).toList();
        }
        for (int i = 0; i < columns.size(); i++) columns.set(i, best.get(i));
    }

    private static <N> long crossings(List<List<Cell<N>>> columns) {
        long n = 0;
        for (int i = 1; i < columns.size(); i++) {
            List<int[]> lines = new ArrayList<>();
            List<Cell<N>> left = columns.get(i), right = columns.get(i - 1);
            for (int a = 0; a < left.size(); a++) for (Cell<N> to : left.get(a).right) lines.add(new int[]{a, right.indexOf(to)});
            for (int a = 0; a < lines.size(); a++) for (int b = a + 1; b < lines.size(); b++)
                if ((long) (lines.get(a)[0] - lines.get(b)[0]) * (lines.get(a)[1] - lines.get(b)[1]) < 0) n++;
        }
        return n;
    }

    // ---- how high ----

    private static double apart(Cell<?> a, Cell<?> b) {
        return (a.h + b.h) / 2.0 + (a.box == null || b.box == null ? PASSING : BETWEEN) + (a.band == b.band ? 0 : BAND);
    }

    private static <N> void height(List<List<Cell<N>>> columns) {
        for (var column : columns) for (int i = 1; i < column.size(); i++) column.get(i).y = column.get(i - 1).y + apart(column.get(i - 1), column.get(i));
        for (int turn = 0; turn < 24; turn++) for (int k = 0; k < columns.size(); k++) {
            List<Cell<N>> column = columns.get(turn % 2 == 0 ? k : columns.size() - 1 - k);
            for (Cell<N> c : column) {
                double sum = 0;
                int n = 0;
                for (Cell<N> o : c.right) {
                    sum += o.y;
                    n++;
                }
                for (Cell<N> o : c.left) {
                    sum += o.y;
                    n++;
                }
                c.wish = n == 0 ? c.y : sum / n;
            }
            settle(column);
        }
    }

    /** Moves boxes down until what is written behind them is free. The words are never longer than two columns. */
    private static <N> void words(List<List<Cell<N>>> columns, Look<N> look) {
        for (int i = 1; i < columns.size(); i++) {
            List<Cell<N>> column = columns.get(i), beside = new ArrayList<>(columns.get(i - 1));
            if (i > 1) beside.addAll(columns.get(i - 2));
            beside.sort(Comparator.comparingDouble(c -> c.y - c.h / 2.0));
            for (int k = 0; k < column.size(); k++) {
                Cell<N> c = column.get(k);
                if (k > 0) c.y = Math.max(c.y, column.get(k - 1).y + apart(column.get(k - 1), c));
                int words = c.box == null ? 0 : look.words(c.box.of);
                if (words == 0) continue;
                for (Cell<N> o : beside) {
                    double free = (o.h + words) / 2.0 + PASSING;
                    if (Math.abs(o.y - c.y) < free) c.y = o.y + free;
                }
            }
        }
    }

    /** As near to their wishes as they can be without lying on each other. */
    private static <N> void settle(List<Cell<N>> column) {
        int n = column.size(), blocks = 0;
        double[] down = new double[n], sum = new double[n];
        int[] size = new int[n];
        for (int i = 0; i < n; i++) {
            down[i] = i == 0 ? 0 : down[i - 1] + apart(column.get(i - 1), column.get(i));
            sum[blocks] = column.get(i).wish - down[i];
            size[blocks++] = 1;
            while (blocks > 1 && sum[blocks - 2] / size[blocks - 2] > sum[blocks - 1] / size[blocks - 1]) {   // these push each other
                blocks--;
                sum[blocks - 1] += sum[blocks];
                size[blocks - 1] += size[blocks];
            }
        }
        for (int b = 0, i = 0; b < blocks; b++) for (int k = 0; k < size[b]; k++, i++) column.get(i).y = sum[b] / size[b] + down[i];
    }

    // ---- lines ----

    /** Gives every line that goes up or down behind this column its place, one for several if they do not meet; returns how many. */
    private static <N> int tracks(List<Cell<N>> column, int from) {
        List<Cell<N>> all = new ArrayList<>(column.stream().filter(c -> !c.right.isEmpty()).toList());
        // those that go down: the lowest first; then those that go up: the highest first
        Map<Cell<N>, Boolean> down = new IdentityHashMap<>();
        for (Cell<N> c : all) down.put(c, c.right.stream().mapToDouble(o -> o.y).average().orElse(0) > c.y);
        all.sort(Comparator.<Cell<N>>comparingInt(c -> down.get(c) ? 0 : 1).thenComparingDouble(c -> down.get(c) ? -c.y : c.y));
        List<List<double[]>> taken = new ArrayList<>();
        for (Cell<N> c : all) {
            double top = c.y, bottom = c.y;
            for (Cell<N> o : c.right) {
                int y = o.box == null ? (int) o.y : port(o, c);
                top = Math.min(top, y);
                bottom = Math.max(bottom, y);
            }
            int i = 0;
            for (; i < taken.size(); i++) {
                double t = top - 4, b = bottom + 4;
                if (taken.get(i).stream().noneMatch(r -> r[0] < b && r[1] > t)) break;
            }
            if (i == taken.size()) taken.add(new ArrayList<>());
            taken.get(i).add(new double[]{top, bottom});
            c.track = from + i * TRACK;
        }
        return taken.size();
    }

    /** How high a line comes in: spread over the box, the highest first; a single one straight if it can. */
    private static <N> int port(Cell<N> box, Cell<N> from) {
        List<Cell<N>> in = new ArrayList<>(box.left);
        in.sort(Comparator.comparingDouble(c -> c.y));
        return (int) Math.round(box.y - box.h / 2.0 + box.h * (in.indexOf(from) + 1.0) / (in.size() + 1));
    }
}
