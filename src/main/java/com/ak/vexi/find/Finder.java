package com.ak.vexi.find;

import com.ak.vexi.Viewer;
import com.ak.vexi.book.ByHand;
import com.ak.vexi.book.Fuels;
import com.ak.vexi.loader.Loader;
import com.ak.vexi.net.CraftSteps;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.dimension.LevelStem;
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
        Loader.server(Finder::start, () -> {
            finds = null;
            CraftSteps.stop();
        }, (server, player) -> {
            if (player == null || finds == null) start(server);
            var now = finds;
            now.thenAcceptAsync(found -> {
                if (now != finds) return;   // read again since: those players are sent the newer one
                (player == null ? server.getPlayerList().getPlayers() : List.of(player)).forEach(p -> send(p, found));
            }, server);
        });
    }

    private static void send(ServerPlayer player, Finds found) {
        if (!player.hasDisconnected() && Loader.hears(player, Finds.TYPE)) Loader.send(player, found);
    }

    private static void start(MinecraftServer server) {
        var registries = server.reloadableRegistries().lookup();
        Map<ResourceKey<LevelStem>, LevelStem> dimensions = new HashMap<>();
        server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM).entrySet().forEach(e -> dimensions.put(e.getKey(), e.getValue()));
        var burns = Fuels.read(server.overworld());
        var composts = ByHand.composts(server.reloadableRegistries().lookup());
        var changes = Loader.lootChanges(server);
        finds = CompletableFuture.supplyAsync(() -> {
            long from = System.nanoTime();
            Finds found = read(registries, dimensions, changes, burns, composts);
            Viewer.LOG.info("{} ores, {} trades and {} drops and chests read in {} ms", found.ores().size(), found.trades().size(), found.size() - found.ores().size() - found.trades().size(), (System.nanoTime() - from) / 1_000_000);
            return found;
        }, Util.backgroundExecutor()).exceptionally(problem -> {
            Viewer.LOG.error("Where things are found could not be read", problem);
            return Finds.NONE;
        });
    }

    /** registries: with the loot tables among them. changes: what mods add to them while they are rolled. */
    public static Finds read(net.minecraft.core.HolderLookup.Provider registries, Map<ResourceKey<LevelStem>, LevelStem> dimensions, List<JsonObject> changes, Map<Item, Fuels.Burn> burns, Map<Item, Float> composts) {
        LootReader loot = new LootReader(registries, changes);
        List<Finds.Source> sources = loot.all();
        if (loot.unread() > 0) Viewer.LOG.warn("{} loot tables hold something of a mod that can not be read; they are left out", loot.unread());
        return new Finds(new OreReader(registries, b -> gives(loot, b)).all(dimensions), sources, new TradeReader(registries, loot).all(), burns, composts);
    }

    /** What an ore gives. A block that drops itself, as gravel does, is only found as itself. */
    private static List<ItemStack> gives(LootReader loot, Block block) {
        return loot.dropsItself(block) ? List.of() : loot.block(block).stream().filter(l -> l.only() == 0).map(Finds.Loot::item).toList();
    }
}
