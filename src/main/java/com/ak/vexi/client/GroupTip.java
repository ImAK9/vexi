package com.ak.vexi.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

import java.util.List;

/** The part of a closed group's tooltip that shows the first things in it. */
record GroupTip(List<Draw.Icon> icons) implements ClientTooltipComponent {
    static final int COLUMNS = 9, MOST = 2 * COLUMNS;

    /** What the game is told to show; it makes the part above of it. */
    record Of(List<Draw.Icon> icons) implements TooltipComponent {}

    @Override
    public int getHeight(Font font) {
        return (icons.size() + COLUMNS - 1) / COLUMNS * 18 + 1;
    }

    @Override
    public int getWidth(Font font) {
        return Math.min(COLUMNS, icons.size()) * 18 - 2;
    }

    @Override
    public void extractImage(Font font, int x, int y, int w, int h, GuiGraphicsExtractor g) {
        long now = net.minecraft.util.Util.getMillis();
        for (int i = 0; i < icons.size(); i++) icons.get(i).draw(g, x + i % COLUMNS * 18, y + i / COLUMNS * 18, now);
    }
}
