package com.ak.vexi.loader;

import com.ak.vexi.Viewer;
import com.ak.vexi.find.Finds;
import com.ak.vexi.net.codec.CustomPacketPayload;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifierManager;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** What only the mod loader knows, for both sides. There is one class of this name for each loader, with the same methods. */
public final class Loader {
    private Loader() {}

    public static boolean has(String mod) {
        return ModList.get().isLoaded(mod);
    }

    /** The mod's name, or its id if there is no such mod. */
    public static String name(String mod) {
        return ModList.get().getModContainerById(mod).map(m -> m.getModInfo().getDisplayName()).orElse(mod);
    }

    /** The folder of the settings. */
    public static Path config() {
        return FMLPaths.CONFIGDIR.get();
    }

    /** The liquid in one bucket, cell or can; empty if there is none. */
    public static FluidStack held(ItemStack one) {
        return FluidUtil.getFluidContained(one).orElse(FluidStack.EMPTY);
    }

    public static Component name(Fluid fluid) {
        return fluid.getFluidType().getDescription();
    }

    /** Whether the player's game has the viewer and can be sent this. */
    public static boolean hears(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return Net.CHANNEL.isRemotePresent(player.connection.connection);
    }

    public static void send(ServerPlayer player, CustomPacketPayload what) {
        if (what instanceof Finds finds) Parts.cut(finds, Parts.SIZE).forEach(p -> Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), p));
        else Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), what);
    }

    /** synced: a player joined, or null when all are sent the data again after /reload. */
    public static void server(Consumer<MinecraftServer> started, Runnable stopped, BiConsumer<MinecraftServer, @Nullable ServerPlayer> synced) {
        MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent e) -> started.accept(e.getServer()));
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> stopped.run());
        MinecraftForge.EVENT_BUS.addListener((OnDatapackSyncEvent e) -> synced.accept(e.getPlayerList().getServer(), e.getPlayer()));
    }

    /** After each of the server's ticks. */
    public static void ticks(Runnable what) {
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) what.run();
        });
    }

    /** A player nobody plays, for the tests. */
    public static ServerPlayer nobody(ServerLevel level, GameProfile profile) {
        return FakePlayerFactory.get(level, profile);
    }

    /** Whether this goes on top of a brewing stand. */
    public static boolean brews(ItemStack stack) {
        return BrewingRecipeRegistry.isValidIngredient(stack);
    }

    /** Whether this goes into a brewing stand's lower slots. */
    public static boolean bottle(ItemStack stack) {
        return BrewingRecipeRegistry.isValidInput(stack);
    }

    /** What a bottle becomes with this on top, or empty. */
    public static ItemStack brewed(ItemStack bottle, ItemStack ingredient) {
        return BrewingRecipeRegistry.getOutput(bottle, ingredient);
    }

    /** How many ticks it burns in a furnace. */
    public static int burns(ItemStack fuel) {
        return ForgeHooks.getBurnTime(fuel, RecipeType.SMELTING);
    }

    /** What is left of it in the grid once something is crafted. */
    public static ItemStack left(ItemStack used) {
        return used.getCraftingRemainingItem();
    }

    /** What an axe makes of this block, or null. */
    public static @Nullable Block stripped(BlockState block) {
        return with(Items.IRON_AXE, ToolActions.AXE_STRIP, block, AxeItem.getAxeStrippingState(block));
    }

    /** What a hoe makes of this block, or null. */
    public static @Nullable Block tilled(BlockState block) {
        return with(Items.IRON_HOE, ToolActions.HOE_TILL, block, Tilling.of(block));
    }

    /** What a shovel makes of this block, or null. */
    public static @Nullable Block flattened(BlockState block) {
        return with(Items.IRON_SHOVEL, ToolActions.SHOVEL_FLATTEN, block, ShovelItem.getShovelPathingState(block));
    }

    /** otherwise: what the game's own list says. */
    private static @Nullable Block with(Item tool, ToolAction does, BlockState block, @Nullable BlockState otherwise) {
        BlockState to = null;
        try {   // the block itself, not mods' listeners: there is no world here, and they fail without one
            to = block.getBlock().getToolModifiedState(block, new UseOnContext(null, null, InteractionHand.MAIN_HAND, new ItemStack(tool), new BlockHitResult(Vec3.ZERO, Direction.UP, BlockPos.ZERO, false)), does, true);
        } catch (RuntimeException | LinkageError e) {
            // it wanted to look at the world
        }
        if (to == null) to = otherwise;
        return to == null ? null : to.getBlock();
    }

    /** The egg this comes out of, mods' too, or null. */
    public static @Nullable SpawnEggItem egg(EntityType<?> type) {
        return ForgeSpawnEggItem.fromEntityType(type);
    }

    /** How likely this makes a composter fuller, 0 to 1; 0 or less if it does not go in. */
    public static float composts(ItemStack stack) {
        return ComposterBlock.COMPOSTABLES.getFloat(stack.getItem());
    }

    /** What mods add to loot tables while they are rolled, as their files say it. */
    public static List<JsonObject> lootChanges(MinecraftServer server) {
        List<JsonObject> all = new ArrayList<>();
        LootModifierManager changes = changes();
        if (changes == null) return all;
        var ops = RegistryOps.create(JsonOps.INSTANCE, server.registryAccess());
        for (IGlobalLootModifier m : changes.getAllLootMods()) {
            try {
                if (IGlobalLootModifier.DIRECT_CODEC.encodeStart(ops, m).getOrThrow(false, problem -> {}) instanceof JsonObject o) all.add(o);
            } catch (RuntimeException | LinkageError e) {
                // it can only be read, not written
            }
        }
        return all;
    }

    /** Forge keeps them to itself; null if it keeps them elsewhere. */
    public static @Nullable LootModifierManager changes() {
        try {
            var get = Class.forName("net.minecraftforge.common.ForgeInternalHandler").getDeclaredMethod("getLootModifierManager");
            get.setAccessible(true);
            return (LootModifierManager) get.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Viewer.LOG.warn("What mods add to loot tables is not known, their drops may be missing", e);
            return null;
        }
    }
}
