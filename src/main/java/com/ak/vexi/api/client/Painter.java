package com.ak.vexi.api.client;

import com.ak.vexi.api.Page;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Draws on the pages of a kind with code, for what {@link Page.Part} can not say: a turning mob, a bar that follows the mouse. Added with
 * {@link AddScreens#paint}. The page still says what the recipe takes and makes. One that throws is not asked again.
 */
public interface Painter {
    /**
     * A page on screen.
     *
     * @param recipe as its kind knows it
     * @param x      the page's upper left corner in the window, with y
     */
    record Shown(Object recipe, Page page, int x, int y, int mouseX, int mouseY) {
        /** Whether the mouse is in this rectangle of the page. */
        public boolean over(int px, int py, int w, int h) {
            return mouseX >= x + px && mouseY >= y + py && mouseX < x + px + w && mouseY < y + py + h;
        }
    }

    /** Before anything else of the page. */
    default void behind(GuiGraphicsExtractor g, Shown page) {}

    /** After everything else of the page. */
    default void over(GuiGraphicsExtractor g, Shown page) {}

    /** A click on the page that hit no slot: whether it did something. button: 0 left, 1 right. */
    default boolean click(Shown page, int button) {
        return false;
    }
}
