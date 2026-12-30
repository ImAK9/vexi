package com.ak.vexi.loader;

import com.ak.vexi.Viewer;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifierManager;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.fluids.FluidUtil;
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
        return player.connection.hasChannel(type);
    }

    public static void send(ServerPlayer player, CustomPacketPayload what) {
        PacketDistributor.sendToPlayer(player, what);
    }

    /** synced: a player joined, or null when all are sent the data again after /reload. */
    public static void server(Consumer<MinecraftServer> started, Runnable stopped, BiConsumer<MinecraftServer, @Nullable ServerPlayer> synced) {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> started.accept(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> stopped.run());
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent e) -> synced.accept(e.getPlayerList().getServer(), e.getPlayer()));
    }

    /** After each of the server's ticks. */
    public static void ticks(Runnable what) {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> what.run());
    }

    /** A player nobody plays, for the tests. */
    public static ServerPlayer nobody(ServerLevel level, GameProfile profile) {
        return FakePlayerFactory.get(level, profile);
    }

    /** Whether this goes into a brewing stand's lower slots. */
    public static boolean bottle(PotionBrewing brewing, ItemStack stack) {
        return brewing.isInput(stack);
    }

    /** How many ticks it burns in a furnace. */
    public static int burns(ItemStack fuel) {
        return fuel.getBurnTime(RecipeType.SMELTING);
    }

    /** What is left of it in the grid once something is crafted. */
    public static ItemStack left(ItemStack used) {
        return used.getCraftingRemainingItem();
    }

    /** What an axe makes of this block, or null. */
    public static @Nullable Block stripped(BlockState block) {
        return with(Items.IRON_AXE, ItemAbilities.AXE_STRIP, block, AxeItem.getAxeStrippingState(block));
    }

    /** What a hoe makes of this block, or null. */
    public static @Nullable Block tilled(BlockState block) {
        return with(Items.IRON_HOE, ItemAbilities.HOE_TILL, block, Tilling.of(block));
    }

    /** What a shovel makes of this block, or null. */
    public static @Nullable Block flattened(BlockState block) {
        return with(Items.IRON_SHOVEL, ItemAbilities.SHOVEL_FLATTEN, block, ShovelItem.getShovelPathingState(block));
    }

    /** otherwise: what the game's own list says. */
    private static @Nullable Block with(Item tool, ItemAbility does, BlockState block, @Nullable BlockState otherwise) {
        BlockState to = null;
        try {   // the block itself, not mods' listeners: there is no world here, and they fail without one
            to = block.getBlock().getToolModifiedState(block, new UseOnContext(null, null, InteractionHand.MAIN_HAND, new ItemStack(tool), new BlockHitResult(Vec3.ZERO, Direction.UP, BlockPos.ZERO, false)), does, true);
        } catch (RuntimeException | LinkageError e) {
            // it wanted to look at the world
        }
        if (to == null) to = otherwise;
        return to == null ? null : to.getBlock();
    }

    /** How likely this makes a composter fuller, 0 to 1; 0 or less if it does not go in. */
    public static float composts(ItemStack stack) {
        return ComposterBlock.getValue(stack);
    }

    /** What mods add to loot tables while they are rolled, as their files say it. */
    public static List<JsonObject> lootChanges(MinecraftServer server) {
        List<JsonObject> all = new ArrayList<>();
        LootModifierManager changes = changes();
        if (changes == null) return all;
        var ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        for (IGlobalLootModifier m : changes.getAllLootMods()) {
            try {
                if (IGlobalLootModifier.DIRECT_CODEC.encodeStart(ops, m).getOrThrow() instanceof JsonObject o) all.add(o);
            } catch (RuntimeException | LinkageError e) {
                // it can only be read, not written
            }
        }
        return all;
    }

    /** NeoForge keeps them to itself here; null if it keeps them elsewhere. */
    public static @Nullable LootModifierManager changes() {
        try {
            var get = Class.forName("net.neoforged.neoforge.common.NeoForgeEventHandler").getDeclaredMethod("getLootModifierManager");
            get.setAccessible(true);
            return (LootModifierManager) get.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Viewer.LOG.warn("What mods add to loot tables is not known, their drops may be missing", e);
            return null;
        }
    }
}
