package com.ak.vexi.find;

import com.ak.vexi.Viewer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.dimension.LevelStem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** On the server: reads where things are found once it runs and after each /reload, beside the game's thread, and sends it to the players. */
public final class Finder {
    private static @Nullable CompletableFuture<Finds> finds;

    private Finder() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> start(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> finds = null);
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent e) -> {
            MinecraftServer server = e.getPlayerList().getServer();
            if (e.getPlayer() == null || finds == null) start(server);
            var now = finds;
            now.thenAcceptAsync(found -> {
                if (now != finds) return;   // read again since: those players are sent the newer one
                (e.getPlayer() == null ? server.getPlayerList().getPlayers() : List.of(e.getPlayer())).forEach(p -> send(p, found));
            }, server);
        });
    }

    private static void send(ServerPlayer player, Finds found) {
        if (!player.hasDisconnected() && player.connection.hasChannel(Finds.TYPE)) PacketDistributor.sendToPlayer(player, found);
    }

    private static void start(MinecraftServer server) {
        var registries = server.reloadableRegistries().lookup();
        Map<ResourceKey<LevelStem>, LevelStem> dimensions = new HashMap<>();
        server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM).entrySet().forEach(e -> dimensions.put(e.getKey(), e.getValue()));
        finds = CompletableFuture.supplyAsync(() -> {
            long from = System.nanoTime();
            Finds found = read(registries, dimensions);
            Viewer.LOG.info("{} ores and {} drops and chests read in {} ms", found.ores().size(), found.size() - found.ores().size(), (System.nanoTime() - from) / 1_000_000);
            return found;
        }, Util.backgroundExecutor()).exceptionally(problem -> {
            Viewer.LOG.error("Where things are found could not be read", problem);
            return Finds.NONE;
        });
    }

    /** registries: with the loot tables among them. */
    public static Finds read(net.minecraft.core.HolderLookup.Provider registries, Map<ResourceKey<LevelStem>, LevelStem> dimensions) {
        LootReader loot = new LootReader(registries);
        List<Finds.Source> sources = loot.all();
        if (loot.unread() > 0) Viewer.LOG.warn("{} loot tables hold something of a mod that can not be read; they are left out", loot.unread());
        return new Finds(new OreReader(registries, b -> gives(loot, b)).all(dimensions), sources);
    }

    /** What an ore gives. A block that drops itself, as gravel does, is only found as itself. */
    private static List<ItemStack> gives(LootReader loot, Block block) {
        return loot.dropsItself(block) ? List.of() : loot.block(block).stream().filter(l -> l.only() == 0).map(Finds.Loot::item).toList();
    }
}
