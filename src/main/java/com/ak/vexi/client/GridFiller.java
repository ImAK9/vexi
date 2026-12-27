package com.ak.vexi.client;

import com.ak.vexi.api.client.Filler;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.net.FillGrid;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

/** The + for the game's crafting grids and furnaces, and any mod's that are made like them. */
final class GridFiller implements Filler {
    @Override
    public @Nullable Offer offer(AbstractContainerMenu menu, Kind<?> kind, @Nullable ResourceKey<Recipe<?>> key, Page page) {
        Minecraft mc = Minecraft.getInstance();
        var recipes = ClientBook.recipes();
        if (key == null || recipes == null || !(menu instanceof RecipeBookMenu grid) || mc.player == null || !mc.player.connection.hasChannel(FillGrid.TYPE)) return null;
        var holder = recipes.byKey(key);
        if (holder == null || !FillGrid.fits(menu, holder.value())) return null;
        StackedItemContents have = new StackedItemContents();
        mc.player.getInventory().fillStackedContents(have);
        grid.fillCraftSlotsStackedContents(have);
        boolean can = have.canCraft(holder.value(), null);
        return new Offer(can, Component.translatable(can ? "vexi.fill" : "vexi.fill.missing"), max -> ClientPacketDistributor.sendToServer(new FillGrid(menu.containerId, key, max)), null, null,
                new Times(can ? FillGrid.most(holder.value(), have) : 0, times -> ClientPacketDistributor.sendToServer(new FillGrid(menu.containerId, key, times))));
    }
}
