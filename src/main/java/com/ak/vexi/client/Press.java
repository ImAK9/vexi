package com.ak.vexi.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.screens.Screen;

/** A key as the game tells it. */
public record Press(int key, int scan, int modifiers) {
    public InputConstants.Key which() {
        return InputConstants.getKey(key, scan);
    }

    boolean isEscape() {
        return key == InputConstants.KEY_ESCAPE;
    }

    boolean hasControlDown() {
        return Screen.hasControlDown();
    }

    /** Shift, Ctrl and Alt as they are held now, for what gets no key: a click. */
    static int held() {
        return (Screen.hasShiftDown() ? 1 : 0) | (Screen.hasControlDown() ? 2 : 0) | (Screen.hasAltDown() ? 4 : 0);
    }
}
