package com.ak.viewer.client;

import com.ak.viewer.api.Kind;
import com.ak.viewer.api.Page;
import com.ak.viewer.net.FillGrid;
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
        return new Offer(can, Component.translatable(can ? "recipe_viewer.fill" : "recipe_viewer.fill.missing"), max -> ClientPacketDistributor.sendToServer(new FillGrid(menu.containerId, key, max)));
    }
}
