package com.ak.vexi.test.example;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The example machine's window: slot 0 takes what is pressed, slot 1 the mold, slot 2 gives the result. */
public class PressMenu extends AbstractContainerMenu {
    public static final int INPUT = 0, MOLD = 1, RESULT = 2;

    public PressMenu(int id, Inventory inventory, Container machine) {
        super(null, id);
        addSlot(new Slot(machine, INPUT, 44, 35, Slot.Section.INPUT));
        addSlot(new Slot(machine, MOLD, 62, 35, Slot.Section.SECOND_INPUT) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return !stack.is(Items.DIRT);
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });
        addSlot(new Slot(machine, RESULT, 116, 35, Slot.Section.RESULT) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });
        addStandardInventorySlots(inventory, 8, 84);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }
}
