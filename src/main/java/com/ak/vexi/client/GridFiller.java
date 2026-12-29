package com.ak.vexi.client;

import com.ak.vexi.api.client.Filler;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.net.FillGrid;
import com.ak.vexi.net.Grid;
import com.ak.vexi.loader.ClientLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.item.crafting.CraftingRecipe;
import org.jspecify.annotations.Nullable;

/** The + for the game's crafting grids and furnaces, and any mod's that are made like them. */
final class GridFiller implements Filler {
    @Override
    public @Nullable Offer offer(AbstractContainerMenu menu, Kind<?> kind, @Nullable ResourceLocation key, Page page) {
        Minecraft mc = Minecraft.getInstance();
        var recipes = ClientBook.recipes();
        if (key == null || recipes == null || !(menu instanceof RecipeBookMenu grid) || mc.player == null || !ClientLoader.hears(FillGrid.TYPE)) return null;
        var holder = recipes.byKey(key).orElse(null);
        if (holder == null || !FillGrid.fits(menu, holder.value())) return null;
        StackedContents have = new StackedContents();
        mc.player.getInventory().fillStackedContents(have);
        grid.fillCraftSlotsStackedContents(have);
        int most = FillGrid.grid(menu) instanceof RecipeBookMenu<?, ?> open && holder.value() instanceof CraftingRecipe r && Grid.hasTool(r) ? new Grid(open, mc.player).most(r)
                : have.canCraft(holder.value(), null) ? FillGrid.most(holder, have) : 0;
        boolean can = most > 0;
        return new Offer(can, Component.translatable(can ? "vexi.fill" : "vexi.fill.missing"), max -> ClientLoader.send(new FillGrid(menu.containerId, key, max)), null, null,
                new Times(most, times -> ClientLoader.send(new FillGrid(menu.containerId, key, times))));
    }
}
