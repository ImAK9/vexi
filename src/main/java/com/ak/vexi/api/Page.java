package com.ak.vexi.api;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * What one recipe looks like: slots, an arrow, the time and some lines of text. It's only data, so you can create and test it without a screen. Use {@link
 * #flow} if you can, it places everything for you and all mods look the same. For your own layout use {@link #canvas}.
 *
 * @param width     width of the slots. The window is 190 wide and grows if the page is wider than 174, or 153 if it has a +
 * @param arrowX    position of the arrow, -1 for no arrow
 * @param ticks     how long it takes, shown under the arrow. 0 for no time
 * @param arrowNote the arrow's tooltip, or null
 * @param lines     text below the recipe, long lines wrap
 */
public record Page(int width, int height, List<Slot> slots, int arrowX, int arrowY, int ticks, @Nullable Component arrowNote, List<Component> lines, Extra extra) {
    /**
     * Things only some pages have.
     *
     * @param unseen things it's also found by, without a slot on the page
     * @param from   where the item comes from if it's not a machine, shown under its name
     * @param chart  how much there is at each height
     * @param rows   a small table under the slots. Without slots, the page is one line in a long list
     * @param parts  extra things to draw, in this order, under the slots and the arrow
     */
    public record Extra(List<Slot> unseen, @Nullable From from, @Nullable Chart chart, List<Row> rows, List<Part> parts) {
        public static final Extra NONE = new Extra(List.of(), null, null, List.of());

        public Extra(List<Slot> unseen, @Nullable From from, @Nullable Chart chart, List<Row> rows) {
            this(unseen, from, chart, rows, List.of());
        }
    }

    /** Something drawn on a page that isn't a slot. Positions are in pixels from the page's top left corner. */
    public sealed interface Part {
        /**
         * A line of text.
         *
         * @param align 0 starts at x, 0.5 is centered on x, 1 ends at x
         * @param small uses the small text size, like the time under an arrow
         */
        record Words(int x, int y, Component text, int colour, float align, boolean small) implements Part {}

        /** A filled rectangle. The color is 0xAARRGGBB. */
        record Box(int x, int y, int w, int h, int colour) implements Part {}

        /**
         * Part of a texture, not scaled.
         *
         * @param texture the file, like "mymod:textures/gui/press.png"
         * @param u       where to start in the texture, left edge
         * @param v       where to start in the texture, top edge
         * @param fileW   width of the whole texture
         * @param fileH   height of the whole texture
         */
        record Image(int x, int y, int w, int h, ResourceLocation texture, int u, int v, int fileW, int fileH) implements Part {}

        /** An image that fills up over this many ticks and then starts over, like a flame or progress bar. */
        record Filling(Image image, int ticks, Way way) implements Part {}

        /** An empty slot, 18 pixels wide. For slots the machine has but this recipe doesn't use. */
        record Cell(int x, int y) implements Part {}

        /** An item without a slot, scaled to this size. Only a picture: use a slot if players should be able to click it. */
        record Item(int x, int y, ItemStack item, int size) implements Part {}

        /** An area with a tooltip. */
        record Hover(Area area, List<Component> tip) implements Part {}

        /** The direction an image fills up in. */
        enum Way {RIGHT, LEFT, UP, DOWN}
    }

    /** Where something comes from, for example title "Dropped by Blaze" and name "Blaze". */
    public record From(Component title, Component name) {}

    /**
     * amounts: one value per height, starting at from, the highest is 1. bottom and top: the heights the chart covers. caption: text below it. tip: its
     * tooltip.
     */
    public record Chart(int bottom, int top, int from, float[] amounts, Component caption, List<Component> tip) {}

    /** name is on the left, value on the right and count before it. tip is the tooltip. */
    public record Row(Component name, @Nullable Component count, Component value, List<Component> tip) {}

    /** Size of a chart with its frame, height of a row under slots and in a list, width of a list. */
    public static final int CHART_W = 156, CHART_H = 54, ROW = 12, LIST_ROW = 15, LIST_W = 174;

    public Page(int width, int height, List<Slot> slots, int arrowX, int arrowY, int ticks, @Nullable Component arrowNote, List<Component> lines) {
        this(width, height, slots, arrowX, arrowY, ticks, arrowNote, lines, Extra.NONE);
    }

    /** One line in a list. */
    public static Page listed(Row row, From from, List<Slot> unseen) {
        return new Page(LIST_W, LIST_ROW, List.of(), -1, 0, 0, null, List.of(), new Extra(unseen, from, null, List.of(row)));
    }

    public static Page charted(Chart chart, From from, List<Slot> unseen, List<Component> lines) {
        return new Page(CHART_W, CHART_H + 21, List.of(), -1, 0, 0, null, lines, new Extra(unseen, from, chart, List.of()));
    }

    /** Copy with where it comes from, and rows below the slots. */
    public Page with(From from, List<Slot> unseen, List<Row> rows) {
        return new Page(width, height + (rows.isEmpty() ? 0 : 7 + rows.size() * ROW), slots, arrowX, arrowY, ticks, arrowNote, lines, new Extra(unseen, from, null, rows, extra.parts));
    }

    /** Is this one line in a list? */
    public boolean isListed() {
        return slots.isEmpty() && !extra.rows.isEmpty();
    }

    /** Position of the arrow and the result, to the right of up to three columns of slots, and the sizes of the big slot and the arrow. */
    public static final int ARROW = 61, RESULT = 92, BIG = 26, ARROW_W = 23, ARROW_H = 15;

    /**
     * Inputs on the left, an arrow, outputs on the right. ticks is how long it takes, 0 for no time. Every page in a tab made with this gets the same number
     * of slots, the ones it doesn't need stay empty.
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

    /** Up to three inputs in a fixed order, like a smithing table, and one result. */
    public static Page row(List<Slot> in, Slot out) {
        List<Slot> slots = new ArrayList<>();
        for (int i = 0; i < in.size(); i++) slots.add(in.get(i).at(54 - 18 * in.size() + 18 * i, (BIG - 18) / 2, false));
        slots.add(out.at(RESULT, 0, true));
        return new Page(RESULT + BIG, BIG, List.copyOf(slots), ARROW, (BIG - ARROW_H) / 2, 0, null, List.of());
    }

    /** Copy with a different time. */
    public Page taking(int ticks) {
        return new Page(width, height, slots, arrowX, arrowY, ticks, arrowNote, lines, extra);
    }

    /** Copy with more lines of text. */
    public Page plus(Component... more) {
        List<Component> all = new ArrayList<>(lines);
        all.addAll(List.of(more));
        return new Page(width, height, slots, arrowX, arrowY, ticks, arrowNote, List.copyOf(all), extra);
    }

    /** Copy with this tooltip on the arrow. */
    public Page arrowNoted(Component note) {
        return new Page(width, height, slots, arrowX, arrowY, ticks, note, lines, extra);
    }

    /** Copy that also shows up when looking up these, without a slot for them. */
    public Page alsoFoundBy(Slot... unseen) {
        List<Slot> all = new ArrayList<>(extra.unseen);
        all.addAll(List.of(unseen));
        return new Page(width, height, slots, arrowX, arrowY, ticks, arrowNote, lines, new Extra(List.copyOf(all), extra.from, extra.chart, extra.rows, extra.parts));
    }

    /** Copy with these drawn on it too. */
    public Page drawn(Part... parts) {
        List<Part> all = new ArrayList<>(extra.parts);
        all.addAll(List.of(parts));
        return new Page(width, height, slots, arrowX, arrowY, ticks, arrowNote, lines, new Extra(extra.unseen, extra.from, extra.chart, extra.rows, List.copyOf(all)));
    }

    /** A page with only text, long lines wrap. unseen is what it's found by. */
    public static Page text(List<Component> lines, Slot... unseen) {
        return new Page(0, 0, List.of(), -1, 0, 0, null, List.copyOf(lines), new Extra(List.of(unseen), null, null, List.of()));
    }

    /** An empty page of this size where you place everything yourself. */
    public static Canvas canvas(int width, int height) {
        return new Canvas(width, height);
    }

    /** Builds a page piece by piece. Parts are drawn in the order you add them, then the arrow and slots on top. */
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

        /** A slot, 18 pixels wide with its frame. x and y are its top left corner. */
        public Canvas slot(Slot slot, int x, int y) {
            slots.add(slot.at(x, y, false));
            return this;
        }

        /** A big slot, 26 pixels wide, for the result. */
        public Canvas big(Slot slot, int x, int y) {
            slots.add(slot.at(x, y, true));
            return this;
        }

        /** VEXI's arrow, 23x15 pixels, with the time under it. Use 0 ticks for no time. */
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

        /** Dark grey text, like the rest of the window. */
        public Canvas text(Component text, int x, int y) {
            return add(new Part.Words(x, y, text, 0xFF404040, 0, false));
        }

        /** A whole texture of this size. */
        public Canvas image(ResourceLocation texture, int x, int y, int w, int h) {
            return add(new Part.Image(x, y, w, h, texture, 0, 0, w, h));
        }

        /** An area with a tooltip. */
        public Canvas tip(int x, int y, int w, int h, Component... tip) {
            return add(new Part.Hover(new Area(x, y, w, h), List.of(tip)));
        }

        /** Adds any part. */
        public Canvas add(Part part) {
            parts.add(part);
            return this;
        }

        /** A line of text below the page. */
        public Canvas line(Component line) {
            lines.add(line);
            return this;
        }

        public Page build() {
            return new Page(width, height, List.copyOf(slots), arrowX, arrowY, ticks, arrowNote, List.copyOf(lines), new Extra(List.of(), null, null, List.of(), List.copyOf(parts)));
        }
    }

    /** A crafting grid, at least 3x3. cells go row by row. */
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
