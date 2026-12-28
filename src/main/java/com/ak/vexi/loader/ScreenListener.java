package com.ak.vexi.loader;

import com.ak.vexi.client.Click;
import com.ak.vexi.client.Press;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/** What happens on any screen. Whoever answers true took it: the screen itself is not told. */
public interface ScreenListener {
    /** Before it opens; null: the game goes on without one. */
    default void opening(@Nullable Screen screen) {}

    /** Its parts are in their places. */
    default void placed(Screen screen) {}

    default void closing(Screen screen) {}

    /** Over the screen, under its tooltips. */
    default void draw(Screen screen, GuiGraphics g, int mx, int my) {}

    /** Whether the effects beside the inventory shall be small. */
    default boolean smallEffects() {
        return false;
    }

    default boolean pressed(Screen screen, Click e) {
        return false;
    }

    default boolean released(Screen screen, Click e) {
        return false;
    }

    default boolean dragged(Screen screen, Click e, double dx, double dy) {
        return false;
    }

    default boolean scrolled(Screen screen, double mx, double my, double by) {
        return false;
    }

    /** Before the screen sees the key. */
    default boolean keyBefore(Screen screen, Press e) {
        return false;
    }

    /** After the screen, if it had no use for the key. */
    default boolean keyAfter(Screen screen, Press e) {
        return false;
    }

    default boolean typed(Screen screen, char c, int modifiers) {
        return false;
    }

    /** A new picture begins, before anything of the screen. */
    default void frame() {}

    /** Over everything, the screen's own tooltips too. */
    default void last(GuiGraphics g) {}
}
