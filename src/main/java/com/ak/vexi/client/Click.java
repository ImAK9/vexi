package com.ak.vexi.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** A mouse button and where it was pressed or let go. */
public record Click(double x, double y, int button) {
    boolean hasControlDown() {
        return net.minecraft.client.gui.screens.Screen.hasControlDown();
    }

    /** Where the mouse is now, as screens count. */
    static double mouseX() {
        Minecraft mc = Minecraft.getInstance();
        return mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth();
    }

    static double mouseY() {
        Minecraft mc = Minecraft.getInstance();
        return mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight();
    }

    boolean hasShiftDown() {
        return Screen.hasShiftDown();
    }
}
