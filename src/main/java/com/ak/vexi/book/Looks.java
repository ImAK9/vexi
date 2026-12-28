package com.ak.vexi.book;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModList;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;

/** Which blocks of Chisel are looks of the same one. It has thousands and no tags for them, but a file for each block with all its looks. */
public final class Looks {
    static final String MOD = "chisel", FOLDER = "data/chisel/chisel/variant_families";
    private static Map<String, String> known;

    private Looks() {}

    /** The family of each block, by its id; empty without the mod. */
    static synchronized Map<String, String> chisel() {
        if (known != null) return known;
        Map<String, String> all = new HashMap<>();
        try {
            var mod = ModList.get().getModFileById(MOD);
            if (mod != null) mod.getFile().getContents().visitContent(FOLDER, (path, file) -> {
                if (!path.endsWith(".json")) return;
                try (Reader in = file.bufferedReader()) {
                    read(JsonParser.parseReader(in).getAsJsonObject(), all);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        } catch (RuntimeException e) {
            LogUtils.getLogger().warn("The looks of Chisel's blocks can not be read, they stay on their own", e);
            all.clear();
        }
        return known = Map.copyOf(all);
    }

    /** Only the mod's own blocks: the block itself and what other mods add keep their place in the list. */
    public static void read(JsonObject file, Map<String, String> into) {
        String family = file.get("family_name").getAsString();
        for (JsonElement v : file.getAsJsonArray("variants")) {
            String block = v.getAsJsonObject().get("block").getAsString();
            if (block.startsWith(MOD + ":")) into.putIfAbsent(block, MOD + ":" + family);
        }
    }
}
