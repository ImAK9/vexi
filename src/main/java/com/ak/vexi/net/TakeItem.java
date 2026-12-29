package com.ak.vexi.net;

import com.ak.vexi.api.Same;
import com.ak.vexi.net.codec.ByteBufCodecs;
import com.ak.vexi.net.codec.CustomPacketPayload;
import com.ak.vexi.net.codec.StreamCodec;
import com.ak.vexi.Viewer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** A stack from the item list onto the mouse, in creative mode or for who may cheat. The game's own packet only puts things into slots. */
public record TakeItem(ItemStack stack) implements CustomPacketPayload {
    public static final Type<TakeItem> TYPE = new Type<>(Viewer.id("take_item"));
    public static final StreamCodec<FriendlyByteBuf, TakeItem> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.STACK, TakeItem::stack, TakeItem::new);

    /** What the game asks of who may use /give. */
    public static final int COMMANDS = 2;

    @Override
    public Type<TakeItem> type() {
        return TYPE;
    }

    public static void receive(TakeItem t, ServerPlayer player) {
        if (t.apply(player, player.hasPermissions(COMMANDS)) && !player.getAbilities().instabuild) Viewer.LOG.info("{} took {} from the item list", player.getScoreboardName(), t.stack);
    }

    /** commands: whether they have what the game asks for /give, {@link #COMMANDS}. */
    public static boolean allowed(boolean creative, boolean commands) {
        return creative || commands;
    }

    /** The game's own rules for creative mode and for /give. False if nothing was given; what hangs on the mouse already is never lost for it. */
    public boolean apply(ServerPlayer player, boolean commands) {
        if (!allowed(player.getAbilities().instabuild, commands) || player.isSpectator() || stack.isEmpty() || stack.getCount() > stack.getMaxStackSize() || !stack.isItemEnabled(player.level().enabledFeatures())) return false;
        ItemStack held = player.containerMenu.getCarried();
        if (!held.isEmpty() && !Same.thing(held, stack)) return false;
        player.containerMenu.setCarried(stack.copy());
        player.containerMenu.broadcastChanges();
        return true;
    }
}
