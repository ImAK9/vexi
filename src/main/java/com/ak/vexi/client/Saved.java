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
import com.ak.vexi.book.Hidden;
import com.google.gson.JsonPrimitive;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * What a player set, in config/vexi.json: the favourites, what was looked up last, what is hidden, and what is in {@link SettingsScreen}. What is of a mod that is gone, or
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
    boolean alike = true, cheat, modNames = true, hints = true, showFavourites = true, keepSearch = true, showRecent = true;
    /** The recipe window: as high as it can be; the tabs on where to find things, those of tags; the machines' power; moving arrows; the button for a tree; a recipe's id. */
    boolean large, places = true, tags = true, power = true, arrows = true, treeButton = true, ids;
    /** Trees: a large one opens as a whole; on the pinned one, what to make next, so many lines, and how dark it is behind it, from 0 to 2. */
    boolean wholeTrees, pinNext = true;
    int pinLines = 8, pinBack = 2;
    /** Goes up with each change of a setting, for what is worked out with them. */
    int changes;
    final List<Favourite> favourites = new ArrayList<>();
    /** What was looked up last, the newest first. */
    final List<ItemStack> recent = new ArrayList<>();
    static final int RECENT = 40;
    final Hidden hidden = new Hidden();
    private JsonArray written = new JsonArray(), writtenRecent = new JsonArray(), writtenHidden = new JsonArray();
    /** What could not be read. */
    private final List<JsonElement> unread = new ArrayList<>(), unreadHidden = new ArrayList<>();
    private boolean looked;

    /**
     * A thing, or one recipe for it.
     *
     * @param recipe  which one, by {@link com.ak.vexi.tree.Way#id()}; null for the thing alone
     * @param tab     where it is in the recipe window
     * @param station the machine, or empty
     */
    record Favourite(ItemStack stack, @Nullable String recipe, @Nullable ResourceLocation tab, ItemStack station) {
        static Favourite of(ItemStack stack) {
            return new Favourite(stack.copyWithCount(1), null, null, ItemStack.EMPTY);
        }

        boolean same(Favourite other) {
            return ItemStack.isSameItemSameComponents(stack, other.stack) && java.util.Objects.equals(recipe, other.recipe);
        }
    }

    /** Each setting by its name in the file. */
    private record Flag(String name, java.util.function.Predicate<Saved> is, java.util.function.BiConsumer<Saved, Boolean> set) {}

    private static final List<Flag> FLAGS = List.of(new Flag("shown", s -> s.shown, (s, v) -> s.shown = v), new Flag("alike", s -> s.alike, (s, v) -> s.alike = v), new Flag("cheat_mode", s -> s.cheat, (s, v) -> s.cheat = v),
            new Flag("mod_names", s -> s.modNames, (s, v) -> s.modNames = v), new Flag("hints", s -> s.hints, (s, v) -> s.hints = v), new Flag("show_favourites", s -> s.showFavourites, (s, v) -> s.showFavourites = v),
            new Flag("keep_search", s -> s.keepSearch, (s, v) -> s.keepSearch = v), new Flag("large_window", s -> s.large, (s, v) -> s.large = v), new Flag("where_to_find", s -> s.places, (s, v) -> s.places = v),
            new Flag("tags", s -> s.tags, (s, v) -> s.tags = v), new Flag("power", s -> s.power, (s, v) -> s.power = v), new Flag("moving_arrows", s -> s.arrows, (s, v) -> s.arrows = v),
            new Flag("tree_button", s -> s.treeButton, (s, v) -> s.treeButton = v), new Flag("recipe_ids", s -> s.ids, (s, v) -> s.ids = v), new Flag("whole_trees", s -> s.wholeTrees, (s, v) -> s.wholeTrees = v),
            new Flag("list_left", s -> s.listLeft, (s, v) -> s.listLeft = v), new Flag("search_buttons", s -> s.buttons, (s, v) -> s.buttons = v), new Flag("show_recent", s -> s.showRecent, (s, v) -> s.showRecent = v), new Flag("pin_next", s -> s.pinNext, (s, v) -> s.pinNext = v));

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
            if (j.has("recent")) writtenRecent = j.getAsJsonArray("recent");
            if (j.has("hidden")) writtenHidden = j.getAsJsonArray("hidden");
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
        recent.clear();
        hidden.clear();
        unreadHidden.clear();
        looked = false;
        var ops = registries.createSerializationContext(JsonOps.INSTANCE);
        for (JsonElement e : written) {
            Favourite f = read(e, ops);
            if (f != null) favourites.add(f);
            else unread.add(e);
        }
        for (JsonElement e : writtenRecent) if (recent.size() < RECENT) stack(e, ops).ifPresent(recent::add);
        for (JsonElement e : writtenHidden) {   // "minecraft:stone", "@minecraft" for a mod, or a thing with more to it
            String text = e.isJsonPrimitive() ? e.getAsString() : "";
            ResourceLocation id = text.startsWith("@") ? null : ResourceLocation.tryParse(text);
            if (text.startsWith("@")) hidden.hide(text.substring(1));
            else if (e.isJsonObject() && stack(e, ops).isPresent()) hidden.hide(stack(e, ops).get());
            else if (id != null && !text.isEmpty() && BuiltInRegistries.ITEM.containsKey(id)) hidden.hide(new ItemStack(BuiltInRegistries.ITEM.get(id)));
            else unreadHidden.add(e);
        }
    }

    private static java.util.Optional<ItemStack> stack(@Nullable JsonElement e, com.mojang.serialization.DynamicOps<JsonElement> ops) {
        return e == null ? java.util.Optional.empty() : ItemStack.CODEC.parse(ops, e).result().filter(s -> !s.isEmpty());
    }

    private static @Nullable Favourite read(JsonElement e, com.mojang.serialization.DynamicOps<JsonElement> ops) {
        if (!(e instanceof JsonObject j) || !j.has("recipe")) return stack(e, ops).map(Favourite::of).orElse(null);
        ItemStack stack = stack(j.get("item"), ops).orElse(ItemStack.EMPTY);
        ResourceLocation tab = j.has("tab") ? ResourceLocation.tryParse(j.get("tab").getAsString()) : null;
        if (stack.isEmpty() || tab == null) return null;
        return new Favourite(stack, j.get("recipe").getAsString(), tab, stack(j.get("made_in"), ops).orElse(ItemStack.EMPTY));
    }

    private static @Nullable JsonElement write(Favourite f, com.mojang.serialization.DynamicOps<JsonElement> ops) {
        JsonElement stack = ItemStack.CODEC.encodeStart(ops, f.stack).result().orElse(null);
        if (f.recipe == null || stack == null) return stack;
        JsonObject j = new JsonObject();
        j.add("item", stack);
        j.addProperty("recipe", f.recipe);
        j.addProperty("tab", f.tab.toString());
        if (!f.station.isEmpty()) ItemStack.CODEC.encodeStart(ops, f.station).result().ifPresent(s -> j.add("made_in", s));
        return j;
    }

    boolean has(Favourite f) {
        return favourites.stream().anyMatch(f::same);
    }

    /** Adds it, or takes it away if it is there. */
    void toggle(Favourite f, HolderLookup.Provider registries) {
        if (!favourites.removeIf(f::same)) favourites.add(f);
        var ops = registries.createSerializationContext(JsonOps.INSTANCE);
        JsonArray all = new JsonArray();
        for (Favourite one : favourites) if (write(one, ops) instanceof JsonElement e) all.add(e);
        unread.forEach(all::add);
        written = all;
        save();
    }

    /** This was looked up. */
    void looked(ItemStack stack) {
        if (stack.isEmpty() || !recent.isEmpty() && ItemStack.isSameItemSameComponents(recent.getFirst(), stack)) return;
        recent.removeIf(s -> ItemStack.isSameItemSameComponents(s, stack));
        recent.addFirst(stack.copyWithCount(1));
        if (recent.size() > RECENT) recent.removeLast();
        looked = true;
    }

    /** Called when the player is back in the world: not a file for every look. */
    void closed(HolderLookup.Provider registries) {
        if (!looked) return;
        looked = false;
        var ops = registries.createSerializationContext(JsonOps.INSTANCE);
        JsonArray all = new JsonArray();
        for (ItemStack s : recent) ItemStack.CODEC.encodeStart(ops, s).result().ifPresent(all::add);
        writtenRecent = all;
        save();
    }

    /** Something was hidden or shown again. */
    void hid(HolderLookup.Provider registries) {
        var ops = registries.createSerializationContext(JsonOps.INSTANCE);
        JsonArray all = new JsonArray();
        for (String m : hidden.mods()) all.add(new JsonPrimitive("@" + m));
        for (var i : hidden.plain()) all.add(new JsonPrimitive(BuiltInRegistries.ITEM.getKey(i).toString()));
        for (ItemStack s : hidden.special()) ItemStack.CODEC.encodeStart(ops, s).result().ifPresent(all::add);
        unreadHidden.forEach(all::add);
        writtenHidden = all;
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
        j.add("recent", writtenRecent);
        j.add("hidden", writtenHidden);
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
