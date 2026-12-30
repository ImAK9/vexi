package com.ak.vexi.api.client;

import com.ak.vexi.api.Stuff;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/** {@link Stuff} that draws its own icon, for when an item, a block or a texture isn't enough. If it throws an error it's drawn as nothing. */
public interface DrawnStuff extends Stuff {
    /** Draws the 16x16 icon with its top left corner at x and y. */
    void draw(GuiGraphicsExtractor g, int x, int y);

    /** Not used, it draws itself. */
    @Override
    default Icon icon() {
        return new Icon.OfItem(ItemStack.EMPTY);
    }
}
