package com.ak.vexi.client;

import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.client.Filler;
import com.ak.vexi.net.FillSlots;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** The + for a machine whose mod only said which slots take what goes in. */
record SlotFiller(Class<?> menu, Identifier of, int[] slots) implements Filler {
    @Override
    public @Nullable Offer offer(AbstractContainerMenu open, Kind<?> kind, @Nullable ResourceKey<Recipe<?>> recipe, Page page) {
        Minecraft mc = Minecraft.getInstance();
        if (!menu.isInstance(open) || !kind.id().equals(of) || mc.player == null || !mc.player.connection.hasChannel(FillSlots.TYPE) || !FillSlots.fits(open, mc.player, slots, page)) return null;
        int most = FillSlots.most(open, mc.player, slots, page);
        return new Offer(most > 0, Component.translatable(most > 0 ? "vexi.fill.machine" : "vexi.fill.missing"), max -> send(open, page, max ? most : 1), null, null, new Times(most, times -> send(open, page, Math.min(times, most))));
    }

    private void send(AbstractContainerMenu open, Page page, int times) {
        List<FillSlots.Put> puts = FillSlots.plan(open, Minecraft.getInstance().player, slots, page, times);
        if (puts != null) ClientPacketDistributor.sendToServer(new FillSlots(open.containerId, puts));
    }
}
