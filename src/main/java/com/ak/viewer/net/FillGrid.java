package com.ak.viewer.net;

import com.ak.viewer.Viewer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.BlastFurnaceMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.inventory.SmokerMenu;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The + on a recipe, sent to the server: lay it out in the crafting grid (or furnace) the player has open, from what they carry.
 * max: as many as fit, not one. The game's recipe book does the moving, so nothing is made or lost; its own packet only does
 * recipes the player has unlocked, this one any, unless the limited crafting rule is on.
 */
public record FillGrid(int menu, ResourceKey<Recipe<?>> recipe, boolean max) implements CustomPacketPayload {
    public static final Type<FillGrid> TYPE = new Type<>(Viewer.id("fill_grid"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FillGrid> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.CONTAINER_ID, FillGrid::menu, ResourceKey.streamCodec(Registries.RECIPE), FillGrid::recipe, ByteBufCodecs.BOOL, FillGrid::max, FillGrid::new);

    @Override
    public Type<FillGrid> type() {
        return TYPE;
    }

    /** Whether this recipe can lie in this menu: its kind, and its size. The same answer on both sides. */
    public static boolean fits(AbstractContainerMenu menu, Recipe<?> recipe) {
        if (recipe.isSpecial() || recipe.placementInfo().isImpossibleToPlace()) return false;
        if (menu instanceof AbstractCraftingMenu grid) {
            if (!(recipe instanceof CraftingRecipe)) return false;
            return recipe instanceof ShapedRecipe s ? s.getWidth() <= grid.getGridWidth() && s.getHeight() <= grid.getGridHeight()
                    : recipe.placementInfo().ingredients().size() <= grid.getGridWidth() * grid.getGridHeight();
        }
        RecipeType<?> type = menu instanceof FurnaceMenu ? RecipeType.SMELTING : menu instanceof BlastFurnaceMenu ? RecipeType.BLASTING : menu instanceof SmokerMenu ? RecipeType.SMOKING : null;
        return type != null && recipe.getType() == type;
    }

    public static void receive(FillGrid f, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) f.apply(player);
    }

    /** False if nothing was done: another screen by now, no such recipe, or one that does not go in it. */
    public boolean apply(ServerPlayer player) {
        AbstractContainerMenu open = player.containerMenu;
        if (player.isSpectator() || open.containerId != menu || !(open instanceof RecipeBookMenu grid) || !open.stillValid(player)) return false;
        player.resetLastActionTime();
        var holder = player.level().recipeAccess().byKey(recipe).orElse(null);
        if (holder == null || !fits(open, holder.value())) return false;
        if (player.level().getGameRules().get(GameRules.LIMITED_CRAFTING) && !player.getRecipeBook().contains(recipe)) return false;
        grid.handlePlacement(max, player.isCreative(), holder, player.level(), player.getInventory());
        open.broadcastChanges();
        return true;
    }
}
