package com.ak.vexi.client;

import com.ak.vexi.net.TakeItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

/** Things straight from the item list, in creative mode or by cheating. */
final class Creative {
    private Creative() {}

    /** Whether a thing of the list can be taken: always in creative mode, else in cheat mode if the server lets the player cheat. */
    static boolean can(@Nullable Screen screen, boolean cheat) {
        if (inCreative(screen)) return true;
        var player = Minecraft.getInstance().player;
        return cheat && player != null && !player.isSpectator() && screen instanceof AbstractContainerScreen<?> && TakeItem.allowed(false, player.hasPermissions(TakeItem.COMMANDS)) && player.connection.hasChannel(TakeItem.TYPE);
    }

    static boolean inCreative(@Nullable Screen screen) {
        var player = Minecraft.getInstance().player;
        return player != null && player.hasInfiniteMaterials() && screen instanceof AbstractContainerScreen<?>;
    }

    /** Onto the mouse: a stack, or one, or one more. Not if something else hangs there. */
    static void take(Screen screen, ItemStack wanted, boolean one) {
        var player = Minecraft.getInstance().player;
        var menu = ((AbstractContainerScreen<?>) screen).getMenu();
        ItemStack held = menu.getCarried();
        if (!held.isEmpty() && !ItemStack.isSameItemSameComponents(held, wanted)) return;
        ItemStack stack = wanted.copyWithCount(one ? Math.min(held.getCount() + 1, wanted.getMaxStackSize()) : wanted.getMaxStackSize());
        if (screen instanceof CreativeModeInventoryScreen) menu.setCarried(stack);   // the server knows nothing of this window
        else if (player.connection.hasChannel(TakeItem.TYPE)) {
            menu.setCarried(stack);
            PacketDistributor.sendToServer(new TakeItem(stack));
        } else {   // a server without the viewer: into a free slot, which the game can do itself
            int free = player.getInventory().getFreeSlot();
            if (free >= 0) put(stack, free);
        }
    }

    /** A stack into a slot of the inventory, by its number there; the first nine are the hotbar. */
    static void put(ItemStack wanted, int slot) {
        Minecraft mc = Minecraft.getInstance();
        ItemStack stack = wanted.copyWithCount(wanted.getCount() > 1 ? wanted.getCount() : wanted.getMaxStackSize());
        mc.player.getInventory().setItem(slot, stack);
        mc.gameMode.handleCreativeModeItemAdd(stack, slot < 9 ? 36 + slot : slot);
    }
}
