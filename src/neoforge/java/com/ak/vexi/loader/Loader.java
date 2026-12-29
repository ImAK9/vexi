package com.ak.vexi.loader;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.file.Path;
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

    /** Reads the .json files in a folder of a mod's jar; nothing without the mod. */
    public static void files(String mod, String folder, Consumer<Reader> read) {
        var file = ModList.get().getModFileById(mod);
        if (file != null) file.getFile().getContents().visitContent(folder, (path, one) -> {
            if (!path.endsWith(".json")) return;
            try (Reader in = one.bufferedReader()) {
                read.accept(in);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    /** The liquid in one bucket, cell or can; empty if there is none. */
    public static FluidStack held(ItemStack one) {
        return FluidUtil.getFirstStackContained(one);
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

    /** What an axe makes of this block, or null. */
    public static @Nullable Block stripped(BlockState block) {
        BlockState to = null;
        try {   // a block may answer by itself; there is no world to ask about here
            to = block.getToolModifiedState(new UseOnContext(null, null, InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE), new BlockHitResult(Vec3.ZERO, Direction.UP, BlockPos.ZERO, false)), ItemAbilities.AXE_STRIP, true);
        } catch (RuntimeException | LinkageError e) {
            // then what the game's own list says
        }
        if (to == null) to = AxeItem.getAxeStrippingState(block);
        return to == null ? null : to.getBlock();
    }
}
