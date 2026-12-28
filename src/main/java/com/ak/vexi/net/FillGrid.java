package com.ak.vexi.net;

import com.ak.vexi.Viewer;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.BlastFurnaceMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.inventory.RecipeBookType;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.SmokerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameRules;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

import java.util.stream.IntStream;

/**
 * The + on a recipe, sent to the server: lay it out in the crafting grid (or furnace) the player has open, from what they carry.
 * times: how often it is to be made, or 0 for as many as fit. The game's recipe book does the moving, so nothing is made or lost; its own packet only does
 * recipes the player has unlocked, this one any, unless the limited crafting rule is on.
 */
public record FillGrid(int menu, ResourceLocation recipe, int times) implements CustomPacketPayload {
    public static final Type<FillGrid> TYPE = new Type<>(Viewer.id("fill_grid"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FillGrid> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FillGrid::menu, ResourceLocation.STREAM_CODEC, FillGrid::recipe, ByteBufCodecs.VAR_INT, FillGrid::times, FillGrid::new);

    /** max: as many as fit, not one. */
    public FillGrid(int menu, ResourceLocation recipe, boolean max) {
        this(menu, recipe, max ? 0 : 1);
    }

    @Override
    public Type<FillGrid> type() {
        return TYPE;
    }

    /** The menu if it has a crafting grid, any mod's too. */
    private static @Nullable RecipeBookMenu<?, ?> grid(AbstractContainerMenu menu) {
        return menu instanceof RecipeBookMenu<?, ?> m && m.getRecipeBookType() == RecipeBookType.CRAFTING ? m : null;
    }

    /** Whether this recipe can lie in this menu: its kind, and its size. The same answer on both sides. */
    public static boolean fits(AbstractContainerMenu menu, Recipe<?> recipe) {
        if (grid(menu) instanceof RecipeBookMenu<?, ?> grid) return fits(grid.getGridWidth(), grid.getGridHeight(), recipe);
        if (recipe.isSpecial() || recipe.isIncomplete()) return false;
        RecipeType<?> type = menu instanceof FurnaceMenu ? RecipeType.SMELTING : menu instanceof BlastFurnaceMenu ? RecipeType.BLASTING : menu instanceof SmokerMenu ? RecipeType.SMOKING : null;
        return type != null && recipe.getType() == type;
    }

    /** Whether it can lie in a crafting grid of this size. */
    public static boolean fits(int wide, int high, Recipe<?> recipe) {
        if (!(recipe instanceof CraftingRecipe) || recipe.isSpecial() || recipe.isIncomplete()) return false;
        return recipe.canCraftInDimensions(wide, high);
    }

    /** How often it can be laid out at once from this: what is there, and what fits in a slot. */
    public static int most(RecipeHolder<?> recipe, StackedContents have) {
        IntList used = new IntArrayList();
        int most = have.getBiggestCraftableStack(recipe, 64, used);
        for (int item : used) most = Math.min(most, StackedContents.fromStackingIndex(item).getMaxStackSize());
        return most;
    }

    /** How many lie in the slot of the grid that has the fewest. */
    private static int laid(AbstractContainerMenu menu) {
        RecipeBookMenu<?, ?> grid = grid(menu);
        IntStream slots = grid == null ? IntStream.of(0) : IntStream.rangeClosed(0, grid.getGridWidth() * grid.getGridHeight()).filter(i -> i != grid.getResultSlotIndex());
        return slots.mapToObj(menu::getSlot).filter(Slot::hasItem).mapToInt(s -> s.getItem().getCount()).min().orElse(0);
    }

    public static void receive(FillGrid f, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) f.apply(player);
    }

    /** False if nothing was done: another screen by now, no such recipe, or one that does not go in it. */
    public boolean apply(ServerPlayer player) {
        AbstractContainerMenu open = player.containerMenu;
        if (player.isSpectator() || open.containerId != menu || !(open instanceof RecipeBookMenu<?, ?> grid) || !open.stillValid(player)) return false;
        player.resetLastActionTime();
        var holder = player.level().getRecipeManager().byKey(recipe).orElse(null);
        if (holder == null || !fits(open, holder.value())) return false;
        if (player.level().getGameRules().getBoolean(GameRules.RULE_LIMITED_CRAFTING) && !player.getRecipeBook().contains(recipe)) return false;
        // the game only lays out what the player has unlocked, so for this moment it counts as that; the player is told nothing
        boolean known = player.getRecipeBook().contains(recipe);
        if (!known) player.getRecipeBook().add(holder);
        try {
            grid.handlePlacement(times <= 0, holder, player);
            for (int laid = laid(open); times > 1 && laid > 0 && laid < times; ) {   // the game adds one more each time
                grid.handlePlacement(false, holder, player);
                int now = laid(open);
                if (now <= laid) break;
                laid = now;
            }
        } finally {
            if (!known) player.getRecipeBook().remove(holder);
        }
        result(open, grid);
        open.broadcastChanges();
        return true;
    }

    /** Mods with a result slot of their own (FastWorkbench) do not show what the game finds after laying out, only what a change in the grid brings, so it is found again. */
    private static void result(AbstractContainerMenu open, RecipeBookMenu<?, ?> grid) {
        Slot result = open.getSlot(grid.getResultSlotIndex());
        if (!(result.container instanceof ResultContainer) || result.getClass() == ResultSlot.class) return;
        result.container.setItem(0, ItemStack.EMPTY);
        open.slotsChanged(result.container);
    }
}
