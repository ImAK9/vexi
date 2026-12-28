package com.ak.vexi.net;

import com.ak.vexi.Viewer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A stack from the item list onto the mouse, in creative mode or for who may cheat. The game's own packet only puts things into slots. */
public record TakeItem(ItemStack stack) implements CustomPacketPayload {
    public static final Type<TakeItem> TYPE = new Type<>(Viewer.id("take_item"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TakeItem> STREAM_CODEC = StreamCodec.composite(ItemStack.validatedStreamCodec(ItemStack.OPTIONAL_UNTRUSTED_STREAM_CODEC), TakeItem::stack, TakeItem::new);

    @Override
    public Type<TakeItem> type() {
        return TYPE;
    }

    public static void receive(TakeItem t, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player && t.apply(player, player.permissions()) && !player.hasInfiniteMaterials()) Viewer.LOG.info("{} took {} from the item list", player.getScoreboardName(), t.stack);
    }

    /** Whether somebody may take things out of nothing: in creative mode, or with what the game asks for /give. */
    public static boolean allowed(boolean creative, PermissionSet permissions) {
        return creative || permissions.hasPermission(Permissions.COMMANDS_GAMEMASTER);
    }

    /** The game's own rules for creative mode and for /give. False if nothing was given; what hangs on the mouse already is never lost for it. */
    public boolean apply(ServerPlayer player, PermissionSet permissions) {
        if (!allowed(player.hasInfiniteMaterials(), permissions) || player.isSpectator() || stack.isEmpty() || stack.getCount() > stack.getMaxStackSize() || !stack.isItemEnabled(player.level().enabledFeatures())) return false;
        ItemStack held = player.containerMenu.getCarried();
        if (!held.isEmpty() && !ItemStack.isSameItemSameComponents(held, stack)) return false;
        player.containerMenu.setCarried(stack.copy());
        player.containerMenu.broadcastChanges();
        return true;
    }
}
