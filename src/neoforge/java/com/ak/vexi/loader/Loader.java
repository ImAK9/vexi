package com.ak.vexi.loader;

import com.google.gson.JsonObject;
import java.util.List;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeHolder;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.core.component.BlockTransformer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.DataMapHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.resource.NeoForgeReloadListeners;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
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

    /** These recipes, sorted as the game does it. */
    public static RecipeMap map(java.util.Collection<RecipeHolder<?>> recipes) {
        return RecipeMap.createClient(List.copyOf(recipes));
    }

    /** What a tool does to blocks: what its file says and what mods add. */
    public static Iterable<BlockTransformer.BlockTransformData> changes(Holder<BlockTransformer> tool) {
        return DataMapHooks.getAllTransformers(tool);
    }

    /** What mods add to loot tables while they are rolled, as their files say it. */
    public static List<JsonObject> lootChanges(MinecraftServer server) {
        List<JsonObject> all = new ArrayList<>();
        var ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        for (IGlobalLootModifier m : server.getServerResources().managers().getListener(NeoForgeReloadListeners.LOOT_MODIFIERS_KEY).getSortedModifiers()) {
            try {
                if (IGlobalLootModifier.DIRECT_CODEC.encodeStart(ops, m).getOrThrow() instanceof JsonObject o) all.add(o);
            } catch (RuntimeException | LinkageError e) {
                // it can only be read, not written
            }
        }
        return all;
    }
}
