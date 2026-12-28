package com.ak.vexi.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

/** The part of a favourite recipe's tooltip that shows the recipe itself, as it looks in the recipe window. */
record CardTip(RecipeScreen.Card card) implements ClientTooltipComponent {
    /** What the game is told to show; it makes the part above of it. */
    record Of(RecipeScreen.Card card) implements TooltipComponent {}

    @Override
    public int getHeight(Font font) {
        return card.high + 3;
    }

    @Override
    public int getWidth(Font font) {
        return card.wide;
    }

    @Override
    public void extractImage(Font font, int x, int y, int w, int h, GuiGraphicsExtractor g) {
        card.draw(g, x, y);
    }
}
