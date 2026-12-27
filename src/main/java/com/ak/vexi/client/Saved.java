package com.ak.vexi.client;

import com.ak.vexi.Viewer;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * What a player set, in config/vexi.json: the favourites and whether the list shows. A favourite whose mod is gone, or
 * that can not be read in this world, stays in the file as it is.
 */
final class Saved {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve(Viewer.ID + ".json");

    /** With its bridge to JEI the viewer takes JEI's place. Without it JEI's list can not make room, so the viewer waits for its key. */
    boolean shown = !ModList.get().isLoaded("jei") || ModList.get().isLoaded("vexi_jei");
    final List<ItemStack> favourites = new ArrayList<>();
    private JsonArray written = new JsonArray();
    /** What could not be read. */
    private final List<JsonElement> unread = new ArrayList<>();

    Saved() {
        read(FILE, j -> {
            if (j.has("shown")) shown = j.get("shown").getAsBoolean();
            if (j.has("favourites")) written = j.getAsJsonArray("favourites");
        });
    }

    /** Reads a file if there is one. One that can not be read is kept beside it, as the next save writes over it. */
    static void read(Path file, Consumer<JsonObject> to) {
        if (!Files.exists(file)) return;
        try {
            to.accept(JsonParser.parseString(Files.readString(file)).getAsJsonObject());
        } catch (IOException | RuntimeException e) {
            Viewer.LOG.error("{} can not be read; it is kept as {}.old", file, file.getFileName(), e);
            try {
                Files.copy(file, file.resolveSibling(file.getFileName() + ".old"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException again) {
                Viewer.LOG.error("nor copied", again);
            }
        }
    }

    /** The items can be read once there is a world, whose data they may name. */
    void open(HolderLookup.Provider registries) {
        favourites.clear();
        unread.clear();
        var ops = registries.createSerializationContext(JsonOps.INSTANCE);
        for (JsonElement e : written) ItemStack.CODEC.parse(ops, e).result().filter(s -> !s.isEmpty()).ifPresentOrElse(favourites::add, () -> unread.add(e));
    }

    int indexOf(ItemStack stack) {
        for (int i = 0; i < favourites.size(); i++) if (ItemStack.isSameItemSameComponents(favourites.get(i), stack)) return i;
        return -1;
    }

    /** Adds it, or takes it away if it is there. */
    void toggle(ItemStack stack, HolderLookup.Provider registries) {
        int at = indexOf(stack);
        if (at >= 0) favourites.remove(at);
        else favourites.add(stack.copyWithCount(1));
        var ops = registries.createSerializationContext(JsonOps.INSTANCE);
        JsonArray all = new JsonArray();
        for (ItemStack s : favourites) ItemStack.CODEC.encodeStart(ops, s).result().ifPresent(all::add);
        unread.forEach(all::add);
        written = all;
        save();
    }

    void save() {
        JsonObject j = new JsonObject();
        j.addProperty("shown", shown);
        j.add("favourites", written);
        write(FILE, j);
    }

    static void write(Path file, JsonObject j) {
        try {
            Path to = file.resolveSibling(file.getFileName() + ".new");   // whole or not at all
            Files.writeString(to, GSON.toJson(j));
            Files.move(to, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Viewer.LOG.error("{} can not be written", file, e);
        }
    }
}
