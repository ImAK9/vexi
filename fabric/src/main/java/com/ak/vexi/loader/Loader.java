package com.ak.vexi.loader;

import com.ak.vexi.api.FluidStack;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.registry.StrippableBlockRegistry;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** What only the mod loader knows, for both sides. There is one class of this name for each loader, with the same methods. */
public final class Loader {
    private Loader() {}

    public static boolean has(String mod) {
        return FabricLoader.getInstance().isModLoaded(mod);
    }

    /** The mod's name, or its id if there is no such mod. */
    public static String name(String mod) {
        return FabricLoader.getInstance().getModContainer(mod).map(m -> m.getMetadata().getName()).orElse(mod);
    }

    /** The folder of the settings. */
    public static Path config() {
        return FabricLoader.getInstance().getConfigDir();
    }

    /** Reads the .json files in a folder of a mod's jar; nothing without the mod. */
    public static void files(String mod, String folder, Consumer<Reader> read) {
        for (Path root : FabricLoader.getInstance().getModContainer(mod).map(ModContainer::getRootPaths).orElse(java.util.List.of())) {
            Path in = root.resolve(folder);
            if (!Files.isDirectory(in)) continue;
            try (Stream<Path> all = Files.walk(in)) {
                for (Path one : (Iterable<Path>) all.filter(p -> p.toString().endsWith(".json")).sorted()::iterator) try (Reader r = Files.newBufferedReader(one)) {
                    read.accept(r);
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    /** The liquid in one bucket, cell or can; empty if there is none. A bottle is none: Fabric counts it as water, but it is a thing of its own. */
    public static FluidStack held(ItemStack one) {
        if (one.isEmpty() || one.getItem() instanceof PotionItem) return FluidStack.EMPTY;
        var tank = FluidStorage.ITEM.find(one, ContainerItemContext.withConstant(one));
        if (tank != null) for (StorageView<FluidVariant> in : tank.nonEmptyViews()) return FluidStack.ofDroplets(in.getResource().getFluid(), in.getAmount());
        return FluidStack.EMPTY;
    }

    public static Component name(Fluid fluid) {
        return FluidVariantAttributes.getName(FluidVariant.of(fluid));
    }

    /** Whether the player's game has the viewer and can be sent this. */
    public static boolean hears(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return ServerPlayNetworking.canSend(player, type);
    }

    public static void send(ServerPlayer player, CustomPacketPayload what) {
        ServerPlayNetworking.send(player, what);
    }

    /** synced: a player joined, or null when all are sent the data again after /reload. */
    public static void server(Consumer<MinecraftServer> started, Runnable stopped, BiConsumer<MinecraftServer, @Nullable ServerPlayer> synced) {
        ServerLifecycleEvents.SERVER_STARTED.register(started::accept);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> stopped.run());
        ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS.register((player, joined) -> {
            if (joined) synced.accept(player.level().getServer(), player);
        });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, data, worked) -> {
            if (worked) synced.accept(server, null);
        });
    }

    /** After each of the server's ticks. */
    public static void ticks(Runnable what) {
        ServerTickEvents.END_SERVER_TICK.register(server -> what.run());
    }

    /** A player nobody plays, for the tests. */
    public static ServerPlayer nobody(ServerLevel level, GameProfile profile) {
        return FakePlayer.get(level, profile);
    }

    /** Whether this goes into a brewing stand's lower slots. */
    public static boolean bottle(PotionBrewing brewing, ItemStack stack) {
        return brewing.isContainer(stack);
    }

    /** What an axe makes of this block, or null. */
    public static @Nullable Block stripped(BlockState block) {
        BlockState to = StrippableBlockRegistry.getStrippedBlockState(block);
        return to == null ? null : to.getBlock();
    }

    /** What a hoe makes of this block, or null. */
    public static @Nullable Block tilled(BlockState block) {
        BlockState to = Tilling.of(block);
        return to == null ? null : to.getBlock();
    }

    /** What a shovel makes of this block, or null. */
    public static @Nullable Block flattened(BlockState block) {
        BlockState to = Shovel.all().get(block.getBlock());
        return to == null ? null : to.getBlock();
    }

    /** Only here to see the game's list, which mods add to. */
    private abstract static class Shovel extends ShovelItem {
        private Shovel() {
            super(null, 0, 0, null);
        }

        static Map<Block, BlockState> all() {
            return FLATTENABLES;
        }
    }

    /** How likely this makes a composter fuller, 0 to 1; 0 or less if it does not go in. */
    public static float composts(ItemStack stack) {
        return ComposterBlock.COMPOSTABLES.getFloat(stack.getItem());
    }

    /** What mods add to loot tables while they are rolled. Nothing here: they change the tables as those are read. */
    public static List<JsonObject> lootChanges(MinecraftServer server) {
        return List.of();
    }
}
