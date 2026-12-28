package com.ak.vexi.test.example;

import com.ak.vexi.api.Area;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** The example machine's screen, with a side panel, a tank and a filter slot. */
public class PressScreen extends AbstractContainerScreen<PressMenu> {
    public ItemStack filter = ItemStack.EMPTY;

    public PressScreen(PressMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void renderBg(GuiGraphics g, float part, int mouseX, int mouseY) {
        // a real one draws its picture here
    }

    public Area panel() {
        return new Area(leftPos + imageWidth, topPos + 10, 60, 80);
    }

    public Area tank() {
        return new Area(leftPos + 8, topPos + 17, 16, 52);
    }

    public Fluid inTank() {
        return Fluids.WATER;
    }

    public Area filterSlot() {
        return new Area(leftPos + 150, topPos + 35, 16, 16);
    }

    public void setFilter(ItemStack stack) {
        filter = stack.copyWithCount(1);   // a real one tells the server, too
    }
}
