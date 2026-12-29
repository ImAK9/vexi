package com.ak.vexi.net;

import com.ak.vexi.Viewer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.BlastFurnaceMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.SmokerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.gamerules.GameRules;

import java.util.ArrayList;
import java.util.List;

/**
 * The + on a recipe, sent to the server: lay it out in the crafting grid (or furnace) the player has open, from what they carry.
 * times: how often it is to be made, or 0 for as many as fit. The game's recipe book does the moving, so nothing is made or lost; its own packet only does
 * recipes the player has unlocked, this one any, unless the limited crafting rule is on.
 */
public record FillGrid(int menu, ResourceKey<Recipe<?>> recipe, int times) implements CustomPacketPayload {
    public static final Type<FillGrid> TYPE = new Type<>(Viewer.id("fill_grid"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FillGrid> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.CONTAINER_ID, FillGrid::menu, ResourceKey.streamCodec(Registries.RECIPE), FillGrid::recipe, ByteBufCodecs.VAR_INT, FillGrid::times, FillGrid::new);

    /** max: as many as fit, not one. */
    public FillGrid(int menu, ResourceKey<Recipe<?>> recipe, boolean max) {
        this(menu, recipe, max ? 0 : 1);
    }

    @Override
    public Type<FillGrid> type() {
        return TYPE;
    }

    /** Whether this recipe can lie in this menu: its kind, and its size. The same answer on both sides. */
    public static boolean fits(AbstractContainerMenu menu, Recipe<?> recipe) {
        if (menu instanceof AbstractCraftingMenu grid) return fits(grid.getGridWidth(), grid.getGridHeight(), recipe);
        if (recipe.isSpecial() || recipe.placementInfo().isImpossibleToPlace()) return false;
        RecipeType<?> type = menu instanceof FurnaceMenu ? RecipeType.SMELTING : menu instanceof BlastFurnaceMenu ? RecipeType.BLASTING : menu instanceof SmokerMenu ? RecipeType.SMOKING : null;
        return type != null && recipe.getType() == type;
    }

    /** Whether it can lie in a crafting grid of this size. */
    public static boolean fits(int wide, int high, Recipe<?> recipe) {
        if (!(recipe instanceof CraftingRecipe) || recipe.isSpecial() || recipe.placementInfo().isImpossibleToPlace()) return false;
        return recipe instanceof ShapedRecipe s ? s.getWidth() <= wide && s.getHeight() <= high : recipe.placementInfo().ingredients().size() <= wide * high;
    }

    /** How often it can be laid out at once from this: what is there, and what fits in a slot. */
    public static int most(Recipe<?> recipe, StackedItemContents have) {
        List<Holder<Item>> used = new ArrayList<>();
        int most = have.getBiggestCraftableStack(recipe, 64, used::add);
        for (Holder<Item> item : used) most = Math.min(most, item.components().getOrDefault(DataComponents.MAX_STACK_SIZE, 1));
        return most;
    }

    /** How many lie in the slot of the grid that has the fewest. */
    private static int laid(AbstractContainerMenu menu) {
        List<Slot> grid = menu instanceof AbstractCraftingMenu c ? c.getInputGridSlots() : List.of(menu.getSlot(0));
        return grid.stream().filter(Slot::hasItem).mapToInt(s -> s.getItem().getCount()).min().orElse(0);
    }

    public static void receive(FillGrid f, ServerPlayer player) {
        f.apply(player);
    }

    /** False if nothing was done: another screen by now, no such recipe, or one that does not go in it. */
    public boolean apply(ServerPlayer player) {
        AbstractContainerMenu open = player.containerMenu;
        if (player.isSpectator() || open.containerId != menu || !(open instanceof RecipeBookMenu grid) || !open.stillValid(player)) return false;
        player.resetLastActionTime();
        var holder = player.level().recipeAccess().byKey(recipe).orElse(null);
        if (holder == null || !fits(open, holder.value())) return false;
        if (player.level().getGameRules().get(GameRules.LIMITED_CRAFTING) && !player.getRecipeBook().contains(recipe)) return false;
        if (open instanceof AbstractCraftingMenu crafting && holder.value() instanceof CraftingRecipe r && Grid.hasTool(r)) return tool(crafting, r, player);
        grid.handlePlacement(times <= 0, player.isCreative(), holder, player.level(), player.getInventory());
        for (int laid = laid(open); times > 1 && laid > 0 && laid < times; ) {   // the game adds one more each time
            grid.handlePlacement(false, player.isCreative(), holder, player.level(), player.getInventory());
            int now = laid(open);
            if (now <= laid) break;
            laid = now;
        }
        if (open instanceof AbstractCraftingMenu crafting) result(crafting);
        open.broadcastChanges();
        return true;
    }

    /** The game's recipe book takes no worn tool, and only as many of the rest as fit on it. */
    private boolean tool(AbstractCraftingMenu open, CraftingRecipe r, ServerPlayer player) {
        int want = times <= 0 ? 64 : times;
        if (times == 1 && r.matches(CraftingInput.of(open.getGridWidth(), open.getGridHeight(), open.getInputGridSlots().stream().map(Slot::getItem).toList()), player.level()))   // one more, as the game does
            want = 1 + open.getInputGridSlots().stream().map(Slot::getItem).filter(s -> !s.isEmpty() && !Grid.stays(s)).mapToInt(ItemStack::getCount).min().orElse(0);
        Grid grid = new Grid(open, player);
        Grid.Laid laid = grid.lay(r, List.of(), Math.min(want, 64), false);
        if (laid == null) return false;
        List<FillSlots.Put> puts = grid.puts(laid.cells(), laid.times());
        return grid.fits(puts, ItemStack.EMPTY, 0) && new FillSlots(menu, puts).apply(player);
    }

    /** Mods with a result slot of their own (FastWorkbench) do not show what the game finds after laying out, only what a change in the grid brings, so it is found again. */
    private static void result(AbstractCraftingMenu open) {
        Slot result = open.getResultSlot();
        if (!(result.container instanceof ResultContainer) || result.getClass() == ResultSlot.class) return;
        result.container.setItem(0, ItemStack.EMPTY);
        open.slotsChanged(result.container);
    }
}
