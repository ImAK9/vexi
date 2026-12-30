package com.ak.vexi.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.Util;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** The part of a tooltip with one fact a row: what it is on the left, how much on the right, all numbers ending under each other. */
record RowTip(List<Row> rows, int least) implements ClientTooltipComponent {
    private static final int LINE = 11, BETWEEN = 14, GAP = 4, ICON = 12, IN = 4;
    private static final int LABEL = 0xFFAAAAAA, WHITE = 0xFFFFFFFF, NAME = 0xFFDDDDDD, HINT = 0xFF8A8A8A, RULE = 0x38FFFFFF;

    /** What the game is told to show; it makes the part above of it. least: how wide the tooltip is anyway, as the game does not say it when this is drawn. */
    record Of(List<Row> rows, int least) implements TooltipComponent {}

    interface Picture {
        void draw(GuiGraphics g, int x, int y, long now);
    }

    private enum Kind { FACT, HEAD, PART, NOTE, HINT }

    record Row(Kind kind, @Nullable Picture picture, Component name, Component value) {}

    /** Collects the rows of a tooltip, and apart from them what a click does. */
    static final class Rows {
        final List<Row> facts = new ArrayList<>(), hints = new ArrayList<>();

        private Rows add(Kind kind, @Nullable Picture picture, Component name, Component value) {
            (kind == Kind.HINT ? hints : facts).add(new Row(kind, picture, name, value));
            return this;
        }

        Rows fact(Component name, Component value) {
            return add(Kind.FACT, null, name, value);
        }

        Rows fact(Picture picture, Component name, Component value) {
            return add(Kind.FACT, picture, name, value);
        }

        /** Above parts. */
        Rows head(String key) {
            return add(Kind.HEAD, null, Component.translatable(key), Component.empty());
        }

        Rows part(@Nullable Picture picture, Component name, Component value) {
            return add(Kind.PART, picture, name, value);
        }

        Rows note(Component text) {
            return add(Kind.NOTE, null, text, Component.empty());
        }

        /** by: click, right, ctrl or shift; does: what it does, both among the texts "vexi.tip". */
        Rows hint(String by, String does) {
            return add(Kind.HINT, null, Component.translatable("vexi.tip." + by), Component.translatable("vexi.tip." + does));
        }
    }

    /** What comes above a row. */
    private int above(int i) {
        Kind kind = rows.get(i).kind;
        if (kind == Kind.HINT) return i == 0 ? GAP + 1 : 0;
        return i > 0 && (kind == Kind.HEAD || kind != Kind.PART && rows.get(i - 1).kind == Kind.PART) ? GAP : 0;
    }

    private static int before(Row r) {
        return (r.kind == Kind.PART ? IN : 0) + (r.picture != null || r.kind == Kind.PART ? ICON : 0);
    }

    /** Where what a click does starts, behind the longest key. */
    private int does(Font font) {
        return rows.stream().filter(r -> r.kind == Kind.HINT).mapToInt(r -> font.width(r.name)).max().orElse(0) + 8;
    }

    @Override
    public int getHeight() {
        int high = rows.size() * LINE;
        for (int i = 0; i < rows.size(); i++) high += above(i);
        return high;
    }

    @Override
    public int getWidth(Font font) {
        int wide = least;
        for (Row r : rows) {
            int value = font.width(r.value);
            wide = Math.max(wide, r.kind == Kind.HINT ? does(font) + value : before(r) + font.width(r.name) + (value == 0 ? 0 : BETWEEN + value));
        }
        return wide;
    }

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics g) {
        int w = getWidth(font);
        long now = Util.getMillis();
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            y += above(i);
            if (r.kind == Kind.HINT) {
                if (i == 0) g.fill(x, y - 3, x + w, y - 2, RULE);
                g.drawString(font, r.name, x, y, HINT, true);
                g.drawString(font, r.value, x + does(font), y, LABEL, true);
            } else {
                int from = x + before(r);
                if (r.picture != null) {
                    g.pose().pushPose();
                    g.pose().translate(from - ICON, y - 0.5F, 0);
                    g.pose().scale(9 / 16F, 9 / 16F, 1);
                    r.picture.draw(g, 0, 0, now);
                    g.pose().popPose();
                }
                g.drawString(font, r.name, from, y, r.kind == Kind.PART || r.picture != null ? NAME : LABEL, true);
                g.drawString(font, r.value, x + w - font.width(r.value), y, WHITE, true);
            }
            y += LINE;
        }
    }
}
