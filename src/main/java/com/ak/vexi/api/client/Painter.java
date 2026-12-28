package com.ak.vexi.api.client;

import com.ak.vexi.api.Page;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Draws on pages with your own code, for things {@link Page.Part} can't do, like a spinning mob. Register it with {@link AddScreens#paint}. The page still
 * says what goes in and out. If it throws an error it's turned off until the game restarts.
 */
public interface Painter {
    /**
     * The page that's on screen.
     *
     * @param recipe the object the tab was made with
     * @param x      left edge of the page in the window
     * @param y      top edge of the page in the window
     */
    record Shown(Object recipe, Page page, int x, int y, int mouseX, int mouseY) {
        /** Is the mouse inside this rectangle on the page? */
        public boolean over(int px, int py, int w, int h) {
            return mouseX >= x + px && mouseY >= y + py && mouseX < x + px + w && mouseY < y + py + h;
        }
    }

    /** Draws under everything else on the page. */
    default void behind(GuiGraphicsExtractor g, Shown page) {}

    /** Draws on top of everything else on the page. */
    default void over(GuiGraphicsExtractor g, Shown page) {}

    /** A click on the page that didn't hit a slot. Return true if you used it. button is 0 for left and 1 for right. */
    default boolean click(Shown page, int button) {
        return false;
    }
}
