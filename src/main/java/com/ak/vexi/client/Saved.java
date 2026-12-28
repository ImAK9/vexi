package com.ak.vexi.client;

import com.ak.vexi.Viewer;
import com.ak.vexi.book.Places;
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
 * What a player set, in config/vexi.json: the favourites, whether the list shows, and what is in {@link SettingsScreen}. A favourite whose mod is gone, or
 * that can not be read in this world, stays in the file as it is.
 */
final class Saved {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve(Viewer.ID + ".json");

    /** With its bridge to JEI the viewer takes JEI's place. Without it JEI's list can not make room, so the viewer waits for its key. */
    boolean shown = !ModList.get().isLoaded("jei") || ModList.get().isLoaded("vexi_jei");
    /** How many columns the list has at most. */
    int columns = Places.MOST_COLUMNS;
    /** Where things are: the list on the left and the favourites on the right; how many quarters of the height the list takes; the search bar below the list, above it or in the middle; the buttons beside it; how many columns of favourites. */
    boolean listLeft, buttons = true;
    int part = 4, searchBar, favouriteColumns = 4;
    /** The list: things that are alike share a cell; a click in creative mode takes a stack; tooltips say the mod, and what a click does. */
    boolean alike = true, cheat, modNames = true, hints = true, showFavourites = true, keepSearch = true;
    /** The recipe window: as high as it can be; the tabs on where to find things, those of tags; the machines' power; moving arrows; the button for a tree; a recipe's id. */
    boolean large, places = true, tags = true, power = true, arrows = true, treeButton = true, ids;
    /** Trees: a large one opens as a whole; on the pinned one, what to make next, so many lines, and how dark it is behind it, from 0 to 2. */
    boolean wholeTrees, pinNext = true;
    int pinLines = 8, pinBack = 2;
    /** Goes up with each change of a setting, for what is worked out with them. */
    int changes;
    final List<ItemStack> favourites = new ArrayList<>();
    private JsonArray written = new JsonArray();
    /** What could not be read. */
    private final List<JsonElement> unread = new ArrayList<>();

    /** Each setting by its name in the file. */
    private record Flag(String name, java.util.function.Predicate<Saved> is, java.util.function.BiConsumer<Saved, Boolean> set) {}

    private static final List<Flag> FLAGS = List.of(new Flag("shown", s -> s.shown, (s, v) -> s.shown = v), new Flag("alike", s -> s.alike, (s, v) -> s.alike = v), new Flag("cheat_mode", s -> s.cheat, (s, v) -> s.cheat = v),
            new Flag("mod_names", s -> s.modNames, (s, v) -> s.modNames = v), new Flag("hints", s -> s.hints, (s, v) -> s.hints = v), new Flag("show_favourites", s -> s.showFavourites, (s, v) -> s.showFavourites = v),
            new Flag("keep_search", s -> s.keepSearch, (s, v) -> s.keepSearch = v), new Flag("large_window", s -> s.large, (s, v) -> s.large = v), new Flag("where_to_find", s -> s.places, (s, v) -> s.places = v),
            new Flag("tags", s -> s.tags, (s, v) -> s.tags = v), new Flag("power", s -> s.power, (s, v) -> s.power = v), new Flag("moving_arrows", s -> s.arrows, (s, v) -> s.arrows = v),
            new Flag("tree_button", s -> s.treeButton, (s, v) -> s.treeButton = v), new Flag("recipe_ids", s -> s.ids, (s, v) -> s.ids = v), new Flag("whole_trees", s -> s.wholeTrees, (s, v) -> s.wholeTrees = v),
            new Flag("list_left", s -> s.listLeft, (s, v) -> s.listLeft = v), new Flag("search_buttons", s -> s.buttons, (s, v) -> s.buttons = v), new Flag("pin_next", s -> s.pinNext, (s, v) -> s.pinNext = v));

    private Saved(boolean usual) {}

    /** Everything as it is before the player changes it. */
    static Saved usual() {
        return new Saved(true);
    }

    /** A setting was changed. */
    void changed() {
        changes++;
        save();
    }

    Saved() {
        read(FILE, j -> {
            for (Flag f : FLAGS) if (j.has(f.name)) f.set.accept(this, j.get(f.name).getAsBoolean());
            if (j.has("columns")) columns = Math.clamp(j.get("columns").getAsInt(), Places.FEWEST, Places.MOST_COLUMNS);
            if (j.has("list_height")) part = Math.clamp(j.get("list_height").getAsInt(), 2, 4);
            if (j.has("search_bar")) searchBar = Math.clamp(j.get("search_bar").getAsInt(), 0, 2);
            if (j.has("favourite_columns")) favouriteColumns = Math.clamp(j.get("favourite_columns").getAsInt(), 1, 9);
            if (j.has("pin_lines")) pinLines = Math.clamp(j.get("pin_lines").getAsInt(), 1, 12);
            if (j.has("pin_background")) pinBack = Math.clamp(j.get("pin_background").getAsInt(), 0, 2);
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
        for (Flag f : FLAGS) j.addProperty(f.name, f.is.test(this));
        j.addProperty("columns", columns);
        j.addProperty("list_height", part);
        j.addProperty("search_bar", searchBar);
        j.addProperty("favourite_columns", favouriteColumns);
        j.addProperty("pin_lines", pinLines);
        j.addProperty("pin_background", pinBack);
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
