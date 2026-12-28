package com.ak.vexi.loader;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.PreeditEvent;
import org.jspecify.annotations.Nullable;

/** What happens on any screen. Whoever answers true took it: the screen itself is not told. */
public interface ScreenListener {
    /** Before it opens; null: the game goes on without one. */
    default void opening(@Nullable Screen screen) {}

    /** Its parts are in their places. */
    default void placed(Screen screen) {}

    default void closing(Screen screen) {}

    /** Over the screen, under its tooltips. */
    default void draw(Screen screen, GuiGraphicsExtractor g, int mx, int my) {}

    /** Whether the effects beside the inventory shall be small. */
    default boolean smallEffects() {
        return false;
    }

    default boolean pressed(Screen screen, MouseButtonEvent e, boolean twice) {
        return false;
    }

    default boolean released(Screen screen, MouseButtonEvent e) {
        return false;
    }

    default boolean dragged(Screen screen, MouseButtonEvent e, double dx, double dy) {
        return false;
    }

    default boolean scrolled(Screen screen, double mx, double my, double by) {
        return false;
    }

    /** Before the screen sees the key. */
    default boolean keyBefore(Screen screen, KeyEvent e) {
        return false;
    }

    /** After the screen, if it had no use for the key. */
    default boolean keyAfter(Screen screen, KeyEvent e) {
        return false;
    }

    default boolean typed(Screen screen, CharacterEvent e) {
        return false;
    }

    /** Text that is still being put together, as Chinese and Japanese are. */
    default boolean composing(Screen screen, @Nullable PreeditEvent e) {
        return false;
    }
}
