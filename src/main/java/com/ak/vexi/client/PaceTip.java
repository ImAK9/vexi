package com.ak.vexi.client;

import com.ak.vexi.tree.Pace;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

import java.util.List;
import java.util.function.Function;

/** The part of a tooltip that says how fast each machine is: its name on the left, the time and what it takes in columns, both ending under each other. */
record PaceTip(List<Pace.Row> rows) implements ClientTooltipComponent {
    private static final int LINE = 11, BETWEEN = 12;

    /** What the game is told to show; it makes the part above of it. */
    record Of(List<Pace.Row> rows) implements TooltipComponent {}

    @Override
    public int getHeight(Font font) {
        return rows.size() * LINE;
    }

    @Override
    public int getWidth(Font font) {
        int takes = wide(font, Pace.Row::takes);
        return wide(font, Pace.Row::name) + BETWEEN + wide(font, Pace.Row::time) + (takes == 0 ? 0 : BETWEEN + takes);
    }

    private int wide(Font font, Function<Pace.Row, Component> column) {
        int wide = 0;
        for (Pace.Row r : rows) wide = Math.max(wide, font.width(column.apply(r)));
        return wide;
    }

    @Override
    public void extractText(GuiGraphicsExtractor g, Font font, int x, int y) {
        int time = x + wide(font, Pace.Row::name) + BETWEEN + wide(font, Pace.Row::time), takes = x + getWidth(font);
        for (int i = 0; i < rows.size(); i++) {
            Pace.Row r = rows.get(i);
            g.text(font, r.name(), x, y + i * LINE, 0xFFFFFFFF, true);
            g.text(font, r.time(), time - font.width(r.time()), y + i * LINE, 0xFFFFFFFF, true);
            g.text(font, r.takes(), takes - font.width(r.takes()), y + i * LINE, 0xFFAAAAAA, true);
        }
    }
}
