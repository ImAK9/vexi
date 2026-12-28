package com.ak.vexi.api;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * One recipe as it is drawn: slots, an arrow, the time under the arrow and short lines of text below. Only data, so it is made
 * and tested without a screen. Pages of every mod look alike: use {@link #flow}, which places everything, unless the places
 * themselves say something, as a crafting grid's do. For a page all your own use {@link #canvas}.
 *
 * @param width     how much room the slots take. The window is 190 pixels wide and grows for a page over 174, or over 153 when it has a +
 * @param arrowX    where the arrow is, -1 for none
 * @param ticks     how long it takes, written under the arrow; 0 for not said
 * @param arrowNote the arrow's tooltip, or null
 * @param lines     short lines below, broken where they are too long
 */
public record Page(int width, int height, List<Slot> slots, int arrowX, int arrowY, int ticks, @Nullable Component arrowNote, List<Component> lines, Extra extra) {
    /**
     * What only some pages have.
     *
     * @param unseen what it is also found by, without a slot on the page
     * @param from   where the thing comes from, if not from a machine; then this stands under its name
     * @param chart  how much there is at each height
     * @param rows   a small table: under the slots, or the whole page if there are none, one line in a long list
     * @param parts  what else is drawn, in this order, under the slots and the arrow
     */
    public record Extra(List<Slot> unseen, @Nullable From from, @Nullable Chart chart, List<Row> rows, List<Part> parts) {
        public static final Extra NONE = new Extra(List.of(), null, null, List.of());

        public Extra(List<Slot> unseen, @Nullable From from, @Nullable Chart chart, List<Row> rows) {
            this(unseen, from, chart, rows, List.of());
        }
    }

    /** Something drawn on a page that is no slot. All places are pixels from the page's upper left corner. */
    public sealed interface Part {
        /**
         * A line of text.
         *
         * @param align 0: it begins at x. 0.5: x is its middle. 1: it ends at x
         * @param small in the small size of the time under an arrow
         */
        record Words(int x, int y, Component text, int colour, float align, boolean small) implements Part {}

        /** A filled rectangle; colour is 0xAARRGGBB. */
        record Box(int x, int y, int w, int h, int colour) implements Part {}

        /**
         * A piece of a picture, at its own size.
         *
         * @param texture the file, as "mymod:textures/gui/press.png"
         * @param u       where the piece begins in the file, with v
         * @param fileW   how large the whole file is, with fileH
         */
        record Image(int x, int y, int w, int h, ResourceLocation texture, int u, int v, int fileW, int fileH) implements Part {}

        /** A picture that fills up over so many ticks, again and again: a flame, a bar, an arrow. */
        record Filling(Image image, int ticks, Way way) implements Part {}

        /** An empty slot of 18 pixels: one the machine has and this recipe leaves free. */
        record Cell(int x, int y) implements Part {}

        /** Where the mouse finds a tooltip. */
        record Hover(Area area, List<Component> tip) implements Part {}

        /** To which side a picture fills. */
        enum Way {RIGHT, LEFT, UP, DOWN}
    }

    /** title: "Dropped by Blaze". name: "Blaze". */
    public record From(Component title, Component name) {}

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
        return new Page(width, height + (rows.isEmpty() ? 0 : 7 + rows.size() * ROW), slots, arrowX, arrowY, ticks, arrowNote, lines, new Extra(unseen, from, null, rows, extra.parts));
    }

    /** One line of a list, close to the next. */
    public boolean isListed() {
        return slots.isEmpty() && !extra.rows.isEmpty();
    }

    /** Where the arrow and the result stand, right of up to three columns of slots. */
    public static final int ARROW = 61, RESULT = 92, BIG = 26, ARROW_W = 23, ARROW_H = 15;

    /**
     * What goes in on the left, the arrow, what comes out on the right. ticks: how long it takes, 0 for not said.
     * All pages of a kind made with this get the same slots in the recipe window, as many as its recipes need; the unused ones stay empty.
     */
    public static Page flow(List<Slot> in, List<Slot> out, int ticks, List<Component> lines) {
        int n = in.size(), columns = n <= 1 ? 1 : n <= 4 ? 2 : 3, rows = (n + columns - 1) / columns;
        int m = out.size(), outRows = Math.min(m, 3), outColumns = m == 0 ? 0 : (m + outRows - 1) / outRows;
        int height = Math.max(rows * 18, m == 1 ? BIG : Math.max(BIG, outRows * 18));
        List<Slot> slots = new ArrayList<>(n + m);
        for (int i = 0; i < n; i++) slots.add(in.get(i).at((m == 0 ? 0 : 54 - 18 * columns) + i % columns * 18, (height - rows * 18) / 2 + i / columns * 18, false));
        if (m == 0) return new Page(18 * columns, height, List.copyOf(slots), -1, 0, 0, null, List.copyOf(lines));   // nothing made: no arrow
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

    /** The same, taking so long. */
    public Page taking(int ticks) {
        return new Page(width, height, slots, arrowX, arrowY, ticks, arrowNote, lines, extra);
    }

    /** The same with more lines below. */
    public Page plus(Component... more) {
        List<Component> all = new ArrayList<>(lines);
        all.addAll(List.of(more));
        return new Page(width, height, slots, arrowX, arrowY, ticks, arrowNote, List.copyOf(all), extra);
    }

    /** The same with this tooltip on its arrow. */
    public Page arrowNoted(Component note) {
        return new Page(width, height, slots, arrowX, arrowY, ticks, note, lines, extra);
    }

    /** The same, also found by looking up these, which have no slot on it. */
    public Page alsoFoundBy(Slot... unseen) {
        List<Slot> all = new ArrayList<>(extra.unseen);
        all.addAll(List.of(unseen));
        return new Page(width, height, slots, arrowX, arrowY, ticks, arrowNote, lines, new Extra(List.copyOf(all), extra.from, extra.chart, extra.rows, extra.parts));
    }

    /** The same with these drawn on it too. */
    public Page drawn(Part... parts) {
        List<Part> all = new ArrayList<>(extra.parts);
        all.addAll(List.of(parts));
        return new Page(width, height, slots, arrowX, arrowY, ticks, arrowNote, lines, new Extra(extra.unseen, extra.from, extra.chart, extra.rows, List.copyOf(all)));
    }

    /** Only text, broken where it is too long: what a thing is good for. unseen: what it is found by. */
    public static Page text(List<Component> lines, Slot... unseen) {
        return new Page(0, 0, List.of(), -1, 0, 0, null, List.copyOf(lines), new Extra(List.of(unseen), null, null, List.of()));
    }

    /** An empty page of this size where everything stands where you put it. */
    public static Canvas canvas(int width, int height) {
        return new Canvas(width, height);
    }

    /** What makes a page piece by piece. Parts are drawn in the order they were added, then the arrow and the slots over them. */
    public static final class Canvas {
        private final int width, height;
        private final List<Slot> slots = new ArrayList<>();
        private final List<Part> parts = new ArrayList<>();
        private final List<Component> lines = new ArrayList<>();
        private int arrowX = -1, arrowY, ticks;
        private @Nullable Component arrowNote;

        private Canvas(int width, int height) {
            this.width = width;
            this.height = height;
        }

        /** A slot; x and y are the corner of its frame, 18 pixels wide. */
        public Canvas slot(Slot slot, int x, int y) {
            slots.add(slot.at(x, y, false));
            return this;
        }

        /** A large slot of 26 pixels, for the result. */
        public Canvas big(Slot slot, int x, int y) {
            slots.add(slot.at(x, y, true));
            return this;
        }

        /** VEXI's arrow, 23 by 15 pixels, with the time under it; ticks: 0 for not said. */
        public Canvas arrow(int x, int y, int ticks) {
            arrowX = x;
            arrowY = y;
            this.ticks = ticks;
            return this;
        }

        /** The arrow's tooltip. */
        public Canvas arrowNote(Component note) {
            arrowNote = note;
            return this;
        }

        /** Text in the window's dark grey. */
        public Canvas text(Component text, int x, int y) {
            return add(new Part.Words(x, y, text, 0xFF404040, 0, false));
        }

        /** A whole picture file of this size. */
        public Canvas image(ResourceLocation texture, int x, int y, int w, int h) {
            return add(new Part.Image(x, y, w, h, texture, 0, 0, w, h));
        }

        /** Where the mouse finds a tooltip. */
        public Canvas tip(int x, int y, int w, int h, Component... tip) {
            return add(new Part.Hover(new Area(x, y, w, h), List.of(tip)));
        }

        /** Any part. */
        public Canvas add(Part part) {
            parts.add(part);
            return this;
        }

        /** A line below the page. */
        public Canvas line(Component line) {
            lines.add(line);
            return this;
        }

        public Page build() {
            return new Page(width, height, List.copyOf(slots), arrowX, arrowY, ticks, arrowNote, List.copyOf(lines), new Extra(List.of(), null, null, List.of(), List.copyOf(parts)));
        }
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
