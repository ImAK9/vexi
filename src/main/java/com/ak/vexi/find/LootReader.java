package com.ak.vexi.find;

import com.ak.vexi.Viewer;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.advancements.predicates.BlockPredicate;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.LevelBasedValue;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctions;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Works out what loot tables give, with exact chances: nothing is rolled. A table is read the way its file is written, as the
 * game has it after mods changed it. What a table asks about (the tool, the block's state, who killed it) is tried each way, and
 * the answers are compared: that is how "only with Silk Touch" is found out. What is not understood is tried both ways too, and if
 * it matters the loot is marked UNSURE and gets no number.
 */
public final class LootReader {
    private static final int[] PLAIN = {0}, LEVELS = {0, 1, 2, 3};
    private static final int MOST_CASES = 2048;
    /** Functions that change neither what it is nor how many. */
    private static final Set<String> HARMLESS = Set.of("set_custom_data", "set_components", "furnace_smelt", "set_damage", "set_attributes", "set_name", "set_stew_effect", "copy_name", "set_contents",
            "modify_contents", "set_loot_table", "explosion_decay", "set_lore", "fill_player_head", "copy_custom_data", "copy_state", "set_banner_pattern", "set_random_dyes", "set_random_potion", "set_instrument",
            "copy_components", "set_fireworks", "set_firework_explosion", "set_book_cover", "set_written_book_pages", "set_writable_book_pages", "toggle_tooltips", "set_ominous_bottle_amplifier", "set_custom_model_data");

    private final HolderLookup.Provider registries;
    private final DynamicOps<JsonElement> ops;
    private final Map<Identifier, JsonObject> tables = new HashMap<>();
    /** Tables that are only a part of another one of the same mod. */
    private final Set<Identifier> parts = new HashSet<>();
    private final List<Identifier> chests = new ArrayList<>();
    /** The other tables that are no block's and no mob's, by the kind of table. */
    private final Map<Finds.Where, List<Identifier>> others = new EnumMap<>(Finds.Where.class);
    private int unread;

    /** registries: with the loot tables among them. */
    public LootReader(HolderLookup.Provider registries) {
        this(registries, List.of());
    }

    /** changes: what mods add to tables while they are rolled, as their files say it. */
    public LootReader(HolderLookup.Provider registries, List<JsonObject> changes) {
        this.registries = registries;
        ops = registries.createSerializationContext(JsonOps.INSTANCE);
        registries.lookupOrThrow(Registries.LOOT_TABLE).listElements().forEach(h -> {
            Identifier id = h.key().identifier();
            try {
                JsonObject json = full(LootTable.DIRECT_CODEC.encodeStart(ops, h.value()).getOrThrow(), 0).getAsJsonObject();
                tables.put(id, json);
                var set = h.value().getParamSet();
                if (set == LootContextParamSets.CHEST) chests.add(id);
                Finds.Where where = set == LootContextParamSets.FISHING ? Finds.Where.FISHING : set == LootContextParamSets.PIGLIN_BARTER ? Finds.Where.BARTER : set == LootContextParamSets.ARCHAEOLOGY ? Finds.Where.BRUSH
                        : set == LootContextParamSets.GIFT || set == LootContextParamSets.SHEARING || set == LootContextParamSets.ENTITY_INTERACT ? Finds.Where.GIFT : null;
                if (where != null) others.computeIfAbsent(where, w -> new ArrayList<>()).add(id);
                inside(json, id);
            } catch (RuntimeException | LinkageError e) {
                unread++;   // a mod's own piece in it that can not be written down
            }
        });
        chests.sort(null);
        others.values().forEach(l -> l.sort(null));
        for (JsonObject c : changes) {
            try {
                change(full(c, 0).getAsJsonObject());
            } catch (RuntimeException | LinkageError e) {
                unread++;
            }
        }
    }

    /** Adds what a mod's change adds as one more pool of the tables it is for. Changes for everything, and those that take or swap things, are left out. */
    private void change(JsonObject c) {
        String type = c.has("type") ? Identifier.parse(c.get("type").getAsString()).getPath() : "";
        if (!type.contains("add") && !type.contains("inject")) return;
        JsonObject entry = new JsonObject();
        String table = c.has("table") ? "table" : "loot_table";
        if (c.get(table) instanceof JsonPrimitive t) {
            entry.addProperty("type", "minecraft:loot_table");
            entry.add("value", t);
        } else if (c.get("item") instanceof JsonPrimitive i) {
            entry.addProperty("type", "minecraft:item");
            entry.add("name", i);
            if (c.get("count") instanceof JsonPrimitive n) {
                JsonObject count = new JsonObject();
                count.addProperty("function", "minecraft:set_count");
                count.add("count", n);
                entry.add("functions", count);
            }
        } else return;
        Set<Identifier> to = new LinkedHashSet<>();
        JsonArray rest = new JsonArray();
        for (JsonElement e : each(list(c, "conditions"))) {
            Set<Identifier> these = tables(e.getAsJsonObject());
            if (these == null) rest.add(e);
            else if (to.isEmpty()) to.addAll(these);
            else to.retainAll(these);
        }
        JsonObject pool = new JsonObject();
        pool.addProperty("rolls", 1);
        JsonArray entries = new JsonArray();
        entries.add(entry);
        pool.add("entries", entries);
        pool.add("conditions", rest);
        for (Identifier id : to) {
            JsonObject old = tables.get(id);
            if (old == null) continue;
            JsonObject more = old.deepCopy();
            JsonArray pools = new JsonArray();
            list(more, "pools").forEach(pools::add);
            pools.add(pool);
            more.add("pools", pools);
            tables.put(id, more);
        }
    }

    /** Several conditions that all have to be met one by one. */
    private static List<JsonElement> each(List<JsonElement> conditions) {
        return conditions.stream().flatMap(e -> Dist.bare(e.getAsJsonObject().get("condition").getAsString()).equals("all_of") ? each(list(e.getAsJsonObject(), "terms")).stream() : java.util.stream.Stream.of(e)).toList();
    }

    /** The tables a condition stands for, if that is all it asks: by name, or by a block or a mob. Null for any other. */
    private @Nullable Set<Identifier> tables(JsonObject c) {
        Set<Identifier> all = new LinkedHashSet<>();
        switch (Dist.bare(c.get("condition").getAsString())) {
            case "neoforge:loot_table_id" -> all.add(Identifier.parse(c.get("loot_table_id").getAsString()));
            case "any_of" -> {
                for (JsonElement t : list(c, "terms")) {
                    Set<Identifier> some = tables(t.getAsJsonObject());
                    if (some == null) return null;
                    all.addAll(some);
                }
            }
            case "match_block" -> {
                if (c.size() != 2 || !c.has("blocks")) return null;
                for (Holder<Block> b : RegistryCodecs.holderSet(Registries.BLOCK).parse(ops, c.get("blocks")).getOrThrow()) b.value().getLootTable().ifPresent(t -> all.add(t.identifier()));
            }
            case "entity_properties" -> {
                if (!(c.get("predicate") instanceof JsonObject p) || p.size() != 1 || !c.get("entity").getAsString().equals("this")) return null;
                JsonElement types = p.entrySet().iterator().next().getValue();
                if (!Dist.bare(p.keySet().iterator().next()).matches("type|entity_type")) return null;
                for (JsonElement t : types instanceof JsonArray a ? a : List.of(types)) {
                    if (t.getAsString().startsWith("#")) BuiltInRegistries.ENTITY_TYPE.getTagOrEmpty(TagKey.create(Registries.ENTITY_TYPE, Identifier.parse(t.getAsString().substring(1)))).forEach(e -> e.value().getDefaultLootTable().ifPresent(l -> all.add(l.identifier())));
                    else BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.parse(t.getAsString())).flatMap(EntityType::getDefaultLootTable).ifPresent(l -> all.add(l.identifier()));
                }
            }
            default -> {
                return null;
            }
        }
        return all;
    }

    // ---- the file with all that stands elsewhere put in ----

    /** Conditions become a list under "conditions" and modifiers one under "functions", each with its kind under "condition" or "function", so that nothing else is taken for one. */
    private JsonElement full(JsonElement e, int depth) {
        if (e instanceof JsonArray a) {
            JsonArray all = new JsonArray();
            for (JsonElement x : a) all.add(full(x, depth));
            return all;
        }
        if (!(e instanceof JsonObject o)) return e;
        JsonObject all = new JsonObject();
        for (var x : o.entrySet()) switch (x.getKey()) {
            case "condition" -> all.add("conditions", each(Registries.PREDICATE, LootItemCondition.DIRECT_CODEC, "condition", x.getValue(), depth));
            case "modifier" -> all.add("functions", each(Registries.ITEM_MODIFIER, LootItemFunctions.DIRECT_CODEC, "function", x.getValue(), depth));
            default -> all.add(x.getKey(), full(x.getValue(), depth));
        }
        return all;
    }

    /** One condition or modifier or several, written out, named or by a tag. */
    private <T> JsonArray each(ResourceKey<Registry<T>> from, Codec<T> codec, String kind, JsonElement e, int depth) {
        JsonArray all = new JsonArray();
        if (e instanceof JsonArray a) for (JsonElement x : a) all.addAll(each(from, codec, kind, x, depth));
        else if (e instanceof JsonObject o) {
            JsonObject one = new JsonObject();
            for (var x : o.entrySet()) switch (x.getKey()) {
                case "type" -> one.add(kind, x.getValue());
                case "term" -> one.add("term", each(from, codec, kind, x.getValue(), depth).get(0));
                case "terms" -> one.add("terms", each(from, codec, kind, x.getValue(), depth));
                case "condition" -> one.add("conditions", each(Registries.PREDICATE, LootItemCondition.DIRECT_CODEC, "condition", x.getValue(), depth));
                case "functions", "on_pass", "on_fail" -> one.add(x.getKey(), each(from, codec, kind, x.getValue(), depth));
                default -> one.add(x.getKey(), x.getValue());
            }
            all.add(one);
        } else for (Holder<T> h : named(from, e.getAsString())) {
            if (depth > 12 || !h.isBound()) throw new IllegalStateException(e + " can not be read");
            all.addAll(each(from, codec, kind, codec.encodeStart(ops, h.value()).getOrThrow(), depth + 1));
        }
        return all;
    }

    JsonArray conditions(JsonElement e) {
        return each(Registries.PREDICATE, LootItemCondition.DIRECT_CODEC, "condition", e, 0);
    }

    JsonArray functions(JsonElement e) {
        return each(Registries.ITEM_MODIFIER, LootItemFunctions.DIRECT_CODEC, "function", e, 0);
    }

    private <T> List<Holder<T>> named(ResourceKey<Registry<T>> from, String name) {
        var all = registries.lookupOrThrow(from);
        if (name.startsWith("#")) return all.get(TagKey.create(from, Identifier.parse(name.substring(1)))).map(t -> t.stream().toList()).orElse(List.of());
        return List.of(all.getOrThrow(ResourceKey.create(from, Identifier.parse(name))));
    }

    /** The tables an entry holds: written out, or by name. */
    private List<JsonElement> held(JsonObject entry) {
        List<JsonElement> all = new ArrayList<>();
        for (JsonElement e : list(entry, "value")) {
            if (e.isJsonObject() || !e.getAsString().startsWith("#")) all.add(e);
            else for (Holder<LootTable> h : named(Registries.LOOT_TABLE, e.getAsString())) h.unwrapKey().ifPresent(k -> all.add(new JsonPrimitive(k.identifier().toString())));
        }
        return all;
    }

    /** How many tables could not be read. */
    public int unread() {
        return unread;
    }

    private void inside(JsonElement e, Identifier outer) {
        if (e.isJsonArray()) for (JsonElement x : e.getAsJsonArray()) inside(x, outer);
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        if (Dist.type(o, "").equals("loot_table")) for (JsonElement held : held(o)) if (held.isJsonPrimitive()) {
            Identifier in = Identifier.tryParse(held.getAsString());
            if (in != null && in.getNamespace().equals(outer.getNamespace()) && !in.equals(outer)) parts.add(in);
        }
        for (var x : o.entrySet()) inside(x.getValue(), outer);
    }

    public List<Finds.Source> all() {
        List<Finds.Source> all = new ArrayList<>();
        Set<Identifier> done = new HashSet<>();
        for (Block b : BuiltInRegistries.BLOCK) {
            Identifier table = b.getLootTable().map(ResourceKey::identifier).orElse(null);
            // a torch on a wall has the torch's table, and is no item; a pot with a plant in it is none either
            if (table == null || b.asItem() == Items.AIR || !tables.containsKey(table) || !done.add(table)) continue;
            List<Finds.Loot> loot = new ArrayList<>(block(b));
            loot.addAll(sheared(b));
            add(all, Finds.Where.BLOCK, BuiltInRegistries.BLOCK.getKey(b), loot);
        }
        for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
            Identifier table = t.getDefaultLootTable().map(ResourceKey::identifier).orElse(null);
            if (table != null && tables.containsKey(table)) add(all, Finds.Where.MOB, BuiltInRegistries.ENTITY_TYPE.getKey(t), loot(table, null, "looting"));
        }
        for (Identifier table : of(Finds.Where.GIFT)) if (!picks(tables.get(table))) add(all, Finds.Where.GIFT, table, gift(table));
        fishing(all);
        for (Finds.Where w : List.of(Finds.Where.BARTER, Finds.Where.BRUSH)) for (Identifier table : of(w)) if (!parts.contains(table)) add(all, w, table, loot(table, null, w == Finds.Where.BARTER ? ALL : ""));
        for (Identifier table : chests) if (!parts.contains(table)) add(all, Finds.Where.CHEST, table, loot(table, null, ""));
        return all;
    }

    private List<Identifier> of(Finds.Where where) {
        return others.getOrDefault(where, List.of());
    }

    /** Whether a table only picks another that is there by itself, as a sheep's colours. */
    private boolean picks(JsonElement e) {
        if (e instanceof JsonArray a) return a.asList().stream().anyMatch(this::picks);
        return e instanceof JsonObject o && (o.get("value") instanceof JsonPrimitive v && v.isString() && of(Finds.Where.GIFT).contains(Identifier.tryParse(v.getAsString())) || o.asMap().values().stream().anyMatch(this::picks));
    }

    /** What shears get from a block that stays: a pumpkin's seeds, a hive's honeycomb. */
    private List<Finds.Loot> sheared(Block block) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(block);
        Identifier table = block == Blocks.BEE_NEST || block == Blocks.BEEHIVE ? HIVE : id.withPrefix("carve/");
        return loot(table, null, ALL).stream().map(l -> l.but(l.only() | Finds.SHEARS)).toList();
    }

    /** In place of an enchantment's name: none helps, but all that comes at once is counted together. */
    private static final String ALL = "none";
    private static final Identifier HIVE = Identifier.withDefaultNamespace("harvest/beehive"), FISHING = Identifier.withDefaultNamespace("gameplay/fishing");

    /** What a mob gives by itself. What only hangs on its kind, as the colour of a chicken's egg, is certain once it is that kind. */
    private List<Finds.Loot> gift(Identifier table) {
        List<Finds.Loot> loot = loot(table, null, ALL);
        return !mentions(table, "/variant\"") ? loot : loot.stream().map(l -> l.is(Finds.UNSURE) ? l.but(l.only() & ~Finds.UNSURE | Finds.KIND) : l).toList();
    }

    /** The game's own table by its parts, each with the chances it has in the whole: fish, junk and treasure. Others are a mod's, and nobody knows when it uses them. */
    private void fishing(List<Finds.Source> all) {
        JsonObject whole = tables.get(FISHING);
        Set<Identifier> done = new HashSet<>(Set.of(FISHING));
        if (whole != null) {
            Map<Identifier, Integer> names = new LinkedHashMap<>();
            for (JsonElement p : list(whole, "pools")) for (JsonElement e : list(p.getAsJsonObject(), "entries")) names.put(part(e), 0);
            for (Identifier name : names.keySet()) {
                JsonObject only = whole.deepCopy();
                for (JsonElement p : list(only, "pools")) for (JsonElement e : list(p.getAsJsonObject(), "entries")) if (!part(e).equals(name)) e.getAsJsonObject().addProperty("type", "minecraft:empty");
                done.add(name);
                try {
                    add(all, Finds.Where.FISHING, name, loot(only, null, "luck"));
                } catch (RuntimeException | LinkageError e) {
                    unread++;
                }
            }
        }
        for (Identifier table : of(Finds.Where.FISHING)) if (!parts.contains(table) && done.add(table))
            add(all, Finds.Where.FISHING, table, loot(table, null, "luck").stream().map(l -> l.but(l.only() | Finds.UNSURE)).toList());
    }

    /** The table this entry leads to, or the whole one if it is a thing by itself. */
    private static Identifier part(JsonElement entry) {
        return entry.getAsJsonObject().get("value") instanceof JsonPrimitive v && !v.getAsString().startsWith("#") ? Identifier.parse(v.getAsString()) : FISHING;
    }

    private static void add(List<Finds.Source> all, Finds.Where where, Identifier id, List<Finds.Loot> loot) {
        if (!loot.isEmpty()) all.add(new Finds.Source(where, id, loot));
    }

    /** What a block gives, without what is no news: a block that drops itself, unless that needs a tool or Fortune makes it more, as with carrots. */
    public List<Finds.Loot> block(Block block) {
        Identifier table = block.getLootTable().map(ResourceKey::identifier).orElse(null);
        if (table == null) return List.of();
        return loot(table, block, "fortune").stream().filter(l -> !l.item().is(block.asItem()) || (l.only() & ~Finds.STATE) != 0 || l.is(Finds.STATE) && !BuiltInRegistries.ITEM.getKey(l.item().getItem()).equals(BuiltInRegistries.BLOCK.getKey(block)) || l.levels().getLast().high() > l.levels().getFirst().high()).toList();
    }

    /** Whether it drops itself without a special tool. */
    boolean dropsItself(Block block) {
        return block.getLootTable().map(t -> loot(t.identifier(), block, "fortune")).orElse(List.of()).stream().anyMatch(l -> l.only() == 0 && l.item().is(block.asItem()));
    }

    /** What a chest gives. */
    public List<Finds.Loot> chest(Identifier table) {
        return loot(table, null, "");
    }

    public List<Finds.Loot> mob(EntityType<?> type) {
        return type.getDefaultLootTable().map(t -> loot(t.identifier(), null, "looting")).orElse(List.of());
    }

    // ---- the cases ----

    /** What a table asks about. */
    private static final class Asked {
        final Set<String> tools = new LinkedHashSet<>(), unknown = new LinkedHashSet<>(), states = new TreeSet<>();
        /** Conditions that only ask for biomes, and which. */
        final Map<String, Set<Identifier>> places = new LinkedHashMap<>();
        final Set<Identifier> seen = new HashSet<>();
        boolean player, bonus;
    }

    /** One way things can be. */
    private record Case(@Nullable BlockState state, String tool, boolean player, Set<String> yes, String enchantment, int level) {}

    private record Key(Item item, @Nullable String potion) {}

    /** count: how many come in all. missed: the chance that it is not picked at all. low, high: how many one pick gives. */
    private record Found(Dist count, double missed, int low, int high, boolean unsure) {
        Found and(Found o) {
            return new Found(count.plus(o.count), missed * o.missed, Math.min(low, o.low), Math.max(high, o.high), unsure || o.unsure);
        }

        /** Only with this chance. */
        Found with(double chance) {
            return chance >= 1 ? this : new Found(count.or(chance, Dist.ZERO), 1 - chance * (1 - missed), low, high, unsure);
        }
    }

    /** The same over all levels, for one tool, state and killer. */
    private record Answer(List<Finds.Level> levels, double any, boolean unsure) {
        double chance() {
            return levels.getFirst().chance();
        }
    }

    private List<Finds.Loot> loot(Identifier id, @Nullable Block block, String enchantment) {
        JsonObject table = tables.get(id);
        if (table == null) return List.of();
        try {
            return loot(table, block, enchantment);
        } catch (RuntimeException | LinkageError e) {
            if (unread++ == 0) Viewer.LOG.warn("The loot of {} can not be worked out", id, e);
            return List.of();
        }
    }

    private List<Finds.Loot> loot(JsonObject table, @Nullable Block block, String enchantment) {
        Asked asked = new Asked();
        ask(table, asked, block, enchantment, false);
        asked.places.keySet().removeAll(asked.unknown);
        List<Finds.Loot> all = new ArrayList<>(loot(table, block, enchantment, asked, Set.of()));
        // what only some biomes give comes on top; all else has the chances it has in the others
        int everywhere = all.size();
        asked.places.entrySet().stream().limit(16).forEach(place -> {
            for (Finds.Loot l : loot(table, block, enchantment, asked, Set.of(place.getKey()))) {
                int at = at(all, l);
                if (at < 0) all.add(in(l, place.getValue()));
                else if (at >= everywhere) {
                    Set<Identifier> both = new LinkedHashSet<>(all.get(at).biomes());
                    both.addAll(place.getValue());
                    all.set(at, in(l.levels().getFirst().chance() > all.get(at).levels().getFirst().chance() ? l : all.get(at), both));
                }
            }
        });
        if (asked.places.size() > 1) for (Finds.Loot l : loot(table, block, enchantment, asked, asked.places.keySet())) if (at(all, l) < 0) all.add(l.but(l.only() | Finds.UNSURE));
        return List.copyOf(all);
    }

    private static int at(List<Finds.Loot> all, Finds.Loot l) {
        for (int i = 0; i < all.size(); i++) if (ItemStack.isSameItemSameComponents(all.get(i).item(), l.item())) return i;
        return -1;
    }

    private static Finds.Loot in(Finds.Loot l, Set<Identifier> biomes) {
        return new Finds.Loot(l.item(), l.levels(), l.any(), l.only(), List.copyOf(biomes));
    }

    /** places: the conditions about biomes that are met. */
    private List<Finds.Loot> loot(JsonObject table, @Nullable Block block, String enchantment, Asked asked, Set<String> places) {
        List<String> tools = new ArrayList<>(List.of("plain"));
        for (String t : List.of("silk", "shears")) if (asked.tools.contains(t)) tools.add(t);
        for (String t : asked.tools) if (!tools.contains(t)) tools.add(t);
        List<BlockState> states = states(block, asked.states);
        int[] levels = asked.bonus ? LEVELS : PLAIN;
        List<Set<String>> guesses = new ArrayList<>(List.of(Set.of()));
        for (String u : asked.unknown) if (guesses.size() < 32) guesses.add(Set.of(u));
        if (asked.unknown.size() > 1) guesses.add(asked.unknown);
        if (!places.isEmpty()) guesses.replaceAll(g -> {
            Set<String> with = new HashSet<>(g);
            with.addAll(places);
            return with;
        });

        Map<Key, Finds.Loot> found = new LinkedHashMap<>();
        Map<Key, Integer> only = new HashMap<>();
        for (String tool : tools) {
            int flag = switch (tool) { case "plain" -> 0; case "silk" -> Finds.SILK; case "shears" -> Finds.SHEARS; default -> Finds.TOOL; };
            int[] at = tool.equals("silk") || tool.equals("shears") ? PLAIN : levels;
            List<Map<Key, Answer>> byState = new ArrayList<>();
            Set<Key> all = new LinkedHashSet<>(), needPlayer = new HashSet<>();
            for (BlockState state : states) {
                Map<Key, Answer> answers = answers(table, state, tool, true, guesses, enchantment, at);
                if (asked.player) {
                    Map<Key, Answer> others = answers(table, state, tool, false, guesses, enchantment, at);
                    for (Key k : answers.keySet()) if (!others.containsKey(k)) needPlayer.add(k);
                }
                byState.add(answers);
                all.addAll(answers.keySet());
            }
            for (Key k : all) {
                int before = only.getOrDefault(k, -1);
                if (before == Finds.SILK && flag == Finds.SHEARS) only.put(k, Finds.SILK | Finds.SHEARS);
                if (before >= 0) continue;   // found without this tool already
                only.put(k, flag);
                BlockState usual = block == null ? null : block.defaultBlockState();
                boolean usually = states.contains(usual) && byState.get(states.indexOf(usual)).containsKey(k);
                found.put(k, one(k, byState, flag | (needPlayer.contains(k) ? Finds.PLAYER : 0), usually, asked.states));
            }
        }
        List<Finds.Loot> loot = new ArrayList<>();
        found.forEach((k, l) -> loot.add(only.get(k) == (Finds.SILK | Finds.SHEARS) ? l.but(l.only() | Finds.SHEARS) : l));
        return List.copyOf(loot);
    }

    /** One item over all states of the block: the best chance, and the fewest and the most of any state. usually: the block as it is placed gives it. */
    private Finds.Loot one(Key k, List<Map<Key, Answer>> byState, int only, boolean usually, Set<String> asked) {
        Answer best = null;
        int none = 0;
        boolean unsure = false;
        for (Map<Key, Answer> answers : byState) {
            Answer a = answers.get(k);
            if (a == null) none++;
            else {
                unsure |= a.unsure;
                if (best == null || a.chance() > best.chance() || a.chance() == best.chance() && a.levels.getFirst().high() > best.levels.getFirst().high()) best = a;
            }
        }
        List<Finds.Level> levels = new ArrayList<>();
        for (int l = 0; l < best.levels.size(); l++) {
            int low = Integer.MAX_VALUE, high = 0;
            for (Map<Key, Answer> answers : byState) if (answers.get(k) != null) {
                low = Math.min(low, answers.get(k).levels.get(l).low());
                high = Math.max(high, answers.get(k).levels.get(l).high());
            }
            levels.add(new Finds.Level(best.levels.get(l).chance(), low, high));
        }
        // half a door or half a tall flower is no state anybody chooses
        if (none > 0 && !usually && !Set.of("half", "part").containsAll(asked)) only |= asked.equals(Set.of("age")) && !byState.getFirst().containsKey(k) ? Finds.GROWN : Finds.STATE;
        if (levels.stream().distinct().count() == 1) levels = List.of(levels.getFirst());
        return new Finds.Loot(stack(k), List.copyOf(levels), (float) best.any, only | (unsure ? Finds.UNSURE : 0), List.of());
    }

    private ItemStack stack(Key k) {
        if (k.potion != null) {
            var potion = registries.lookupOrThrow(Registries.POTION).get(ResourceKey.create(Registries.POTION, Identifier.parse(k.potion)));
            if (potion.isPresent()) return PotionContents.createItemStack(k.item, potion.get());
        }
        return new ItemStack(k.item);
    }

    /** The block's states as far as the table asks about them, each value of those properties once, the lowest first. */
    private static List<BlockState> states(@Nullable Block block, Set<String> names) {
        List<BlockState> states = new ArrayList<>();
        states.add(block == null ? null : block.defaultBlockState());
        if (block == null) return states;
        for (String name : names) {
            Property<?> property = block.getStateDefinition().getProperty(name);
            if (property == null || states.size() * property.getPossibleValues().size() > 128) continue;
            List<BlockState> more = new ArrayList<>();
            for (BlockState s : states) each(s, property, more);
            states = more;
        }
        return states;
    }

    private static <T extends Comparable<T>> void each(BlockState state, Property<T> property, List<BlockState> to) {
        for (T value : property.getPossibleValues()) to.add(state.setValue(property, value));
    }

    /** Asks every guess about what is not known; where they differ the answer is unsure. */
    private Map<Key, Answer> answers(JsonObject table, @Nullable BlockState state, String tool, boolean player, List<Set<String>> guesses, String enchantment, int[] levels) {
        Map<Key, Answer> merged = new LinkedHashMap<>();
        Map<Key, Integer> times = new HashMap<>();
        for (Set<String> guess : guesses) {
            Map<Key, List<Found>> byKey = new LinkedHashMap<>();
            for (int i = 0; i < levels.length; i++) {
                Map<Key, Found> here = new Reading(new Case(state, tool, player, guess, enchantment, levels[i])).table(table, List.of(), 0);
                for (var e : here.entrySet()) {
                    List<Found> list = byKey.computeIfAbsent(e.getKey(), k -> new ArrayList<>());
                    while (list.size() < i) list.add(new Found(Dist.ZERO, 1, 0, 0, false));   // only from this level on
                    list.add(e.getValue());
                }
            }
            byKey.forEach((k, list) -> {
                while (list.size() < levels.length) list.add(new Found(Dist.ZERO, 1, 0, 0, false));
                Found some = list.stream().filter(f -> f.high > 0).findFirst().orElseThrow();   // a level that gives none says no numbers of its own
                Answer mine = new Answer(list.stream().map(f -> level(f.high > 0 ? f : some, f, !enchantment.isEmpty())).toList(), 1 - list.getFirst().count.at(0), list.stream().anyMatch(Found::unsure));
                times.merge(k, 1, Integer::sum);
                merged.merge(k, mine, (a, b) -> a.equals(b) ? a : mixed(a, b));
            });
        }
        merged.replaceAll((k, a) -> times.get(k) == guesses.size() || a.unsure ? a : new Answer(a.levels, a.any, true));
        return merged;
    }

    /** together: all of it in one drop, as a mob may be asked several times; else one stack, as things lie in a chest. */
    private static Finds.Level level(Found numbers, Found chance, boolean together) {
        return new Finds.Level((float) (1 - chance.missed), together && numbers.missed < 1e-12 ? numbers.count.low() : numbers.low, together ? numbers.count.high() : numbers.high);
    }

    private static Answer mixed(Answer a, Answer b) {
        List<Finds.Level> levels = new ArrayList<>();
        for (int i = 0; i < a.levels.size(); i++) {
            Finds.Level x = a.levels.get(i), y = b.levels.get(i);
            levels.add(new Finds.Level(Math.max(x.chance(), y.chance()), Math.min(x.low(), y.low()), Math.max(x.high(), y.high())));
        }
        return new Answer(List.copyOf(levels), Math.max(a.any, b.any), true);
    }

    /** Collects what the table asks about, also in the tables inside it. not: whether the opposite is asked for here. */
    private void ask(JsonElement e, Asked asked, @Nullable Block block, String enchantment, boolean not) {
        if (e.isJsonArray()) for (JsonElement x : e.getAsJsonArray()) ask(x, asked, block, enchantment, not);
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        if (o.has("function") && HARMLESS.contains(Dist.bare(o.get("function").getAsString()))) return;   // when it works does not matter either
        if (o.has("enchantment") && Dist.bare(o.get("enchantment").getAsString()).equals(enchantment)) asked.bonus = true;
        if (enchantment.equals("luck") && (o.has("quality") && o.get("quality").getAsInt() != 0 || o.has("bonus_rolls") && !Double.valueOf(0).equals(Dist.constant(o.get("bonus_rolls"))))) asked.bonus = true;
        if (o.has("condition")) {
            switch (kind(o, block)) {
                case KNOWN -> {}
                case STATE -> asked.states.addAll(o.getAsJsonObject("state").keySet());
                case TOOL -> asked.tools.add(tool(o, block));
                case PLAYER -> asked.player = true;
                case UNKNOWN -> {
                    Set<Identifier> biomes = not ? Set.of() : biomes(o);
                    if (biomes.isEmpty()) asked.unknown.add(o.toString());
                    else asked.places.put(o.toString(), biomes);
                    return;
                }
            }
        }
        if (Dist.type(o, "").equals("loot_table")) for (JsonElement held : held(o)) if (held.isJsonPrimitive()) {
            Identifier in = Identifier.tryParse(held.getAsString());
            if (in != null && asked.seen.add(in) && tables.containsKey(in)) ask(tables.get(in), asked, block, enchantment, not);
        }
        boolean turned = not || o.has("condition") && Dist.bare(o.get("condition").getAsString()).equals("inverted");
        for (var x : o.entrySet()) ask(x.getValue(), asked, block, enchantment, turned);
    }

    /** The biomes a condition asks for, if it asks for nothing else. */
    private Set<Identifier> biomes(JsonObject c) {
        Set<Identifier> all = new LinkedHashSet<>();
        if (!Dist.bare(c.get("condition").getAsString()).equals("location_check") || !(c.get("predicate") instanceof JsonObject p) || p.size() != 1 || !p.has("biomes")) return all;
        if (List.of("offsetX", "offsetY", "offsetZ").stream().anyMatch(c::has)) return all;
        JsonElement in = p.get("biomes");
        for (JsonElement b : in instanceof JsonArray a ? a : List.of(in)) {
            String id = b.getAsString();
            if (!id.startsWith("#")) all.add(Identifier.parse(id));
            else registries.lookupOrThrow(Registries.BIOME).get(TagKey.create(Registries.BIOME, Identifier.parse(id.substring(1)))).ifPresent(t -> t.forEach(h -> h.unwrapKey().ifPresent(k -> all.add(k.identifier()))));
        }
        return all;
    }

    private enum Kind { KNOWN, STATE, TOOL, PLAYER, UNKNOWN }

    private static Kind kind(JsonObject o, @Nullable Block block) {
        return switch (Dist.bare(o.get("condition").getAsString())) {
            case "survives_explosion", "inverted", "any_of", "all_of", "random_chance_with_enchanted_bonus", "table_bonus" -> Kind.KNOWN;
            case "random_chance" -> Dist.constant(o.get("chance")) != null ? Kind.KNOWN : Kind.UNKNOWN;
            case "entity_properties" -> o.toString().contains("\"in_open_water\":true") ? Kind.PLAYER : !o.has("predicate") || o.get("predicate").isJsonObject() && o.getAsJsonObject("predicate").isEmpty() ? Kind.KNOWN : Kind.UNKNOWN;
            case "match_block" -> block == null || o.has("nbt") || o.has("components") || o.has("predicates") ? Kind.UNKNOWN : o.has("state") ? Kind.STATE : Kind.KNOWN;
            case "match_tool", "neoforge:can_item_perform_ability" -> block != null ? Kind.TOOL : Kind.UNKNOWN;
            case "killed_by_player" -> Kind.PLAYER;
            case "location_check" -> block != null && otherHalf(o, block) ? Kind.KNOWN : Kind.UNKNOWN;
            default -> Kind.UNKNOWN;
        };
    }

    /** Whether it asks if the other half of a tall plant is there, which it is. */
    private static boolean otherHalf(JsonObject o, Block block) {
        return o.has("predicate") && o.getAsJsonObject("predicate").get("block") instanceof JsonObject b && b.has("blocks")
                && b.get("blocks").toString().equals("\"" + BuiltInRegistries.BLOCK.getKey(block) + "\"");
    }

    /** The tool anybody would take to this block. */
    public static ItemStack plainTool(Block block) {
        BlockState state = block.defaultBlockState();
        return new ItemStack(state.is(BlockTags.MINEABLE_WITH_AXE) ? Items.DIAMOND_AXE : state.is(BlockTags.MINEABLE_WITH_SHOVEL) ? Items.DIAMOND_SHOVEL : state.is(BlockTags.MINEABLE_WITH_HOE) ? Items.DIAMOND_HOE : Items.DIAMOND_PICKAXE);
    }

    /** Which tool a condition asks for: plain if the usual one will do, silk, shears, or its own words. */
    private String tool(JsonObject o, Block block) {
        if (o.get("predicate") instanceof JsonObject p && ItemPredicate.CODEC.parse(ops, p).result().filter(x -> x.test(plainTool(block))).isPresent()) return "plain";
        if (o.has("ability")) return o.get("ability").getAsString().contains("shears") ? "shears" : o.toString();
        if (!(o.get("predicate") instanceof JsonObject p) || p.isEmpty()) return "plain";
        if (p.has("items")) return p.get("items").toString().contains("shears") ? "shears" : o.toString();
        return p.toString().contains("minecraft:silk_touch") ? "silk" : o.toString();
    }

    // ---- one case ----

    /** Something that can be picked, or several that come together. */
    private record Pick(int weight, Map<Key, Found> gives) {}

    /** One way a pool's entries can turn out: how likely it is, what can be picked, and whether the entry worked. */
    private record Way(double chance, List<Pick> picks, boolean worked) {}

    private final class Reading {
        private final Case now;

        Reading(Case now) {
            this.now = now;
        }

        /** outer: the functions around the table, the innermost first. */
        Map<Key, Found> table(JsonObject table, List<JsonElement> outer, int depth) {
            Map<Key, Found> all = new LinkedHashMap<>();
            if (depth > 12) return all;   // a table that holds itself
            List<JsonElement> functions = around(table, outer);
            for (JsonElement e : list(table, "pools")) {
                JsonObject pool = e.getAsJsonObject();
                double chance = all(list(pool, "conditions"));
                if (chance <= 0) continue;
                Dist rolls = pool.has("rolls") ? Dist.whole(pool.get("rolls")) : Dist.ONE;
                if (now.enchantment.equals("luck") && now.level > 0 && pool.has("bonus_rolls") && !Double.valueOf(0).equals(Dist.constant(pool.get("bonus_rolls")))) rolls = null;   // more with luck: not worked out
                boolean guessed = rolls == null;
                if (guessed) rolls = Dist.ONE;
                for (var f : pool(pool, around(pool, functions), depth, rolls).entrySet()) {
                    Found x = f.getValue().with(chance);
                    all.merge(f.getKey(), guessed ? new Found(x.count, x.missed, x.low, x.high, true) : x, Found::and);
                }
            }
            return all;
        }

        private List<JsonElement> around(JsonObject o, List<JsonElement> outer) {
            if (!o.has("functions")) return outer;
            List<JsonElement> all = new ArrayList<>();
            JsonElement f = o.get("functions");
            if (f.isJsonArray()) f.getAsJsonArray().forEach(all::add);
            else all.add(f);
            all.addAll(outer);
            return all;
        }

        private Map<Key, Found> pool(JsonObject pool, List<JsonElement> functions, int depth, Dist rolls) {
            List<Way> ways = every(list(pool, "entries"), functions, depth);
            Map<Key, Found> once = new LinkedHashMap<>();
            Map<Key, Double> picked = new HashMap<>();
            Map<Key, Dist> counts = new HashMap<>();
            for (Way way : ways) {
                double weight = way.picks.stream().mapToInt(Pick::weight).sum();
                if (weight <= 0) continue;
                for (Pick p : way.picks) for (var e : p.gives.entrySet()) {
                    double share = way.chance * p.weight / weight;
                    Found f = e.getValue(), old = once.get(e.getKey());
                    double before = picked.getOrDefault(e.getKey(), 0.0);
                    // counts so far hold the shares seen until now; the rest of the roll is added below
                    counts.merge(e.getKey(), f.count, (a, b) -> b.or(share / (before + share), a));
                    picked.put(e.getKey(), before + share);
                    double missed = share * f.missed;
                    once.put(e.getKey(), old == null ? new Found(f.count, missed, f.low, f.high, f.unsure)
                            : new Found(old.count, old.missed + missed, Math.min(old.low, f.low), Math.max(old.high, f.high), old.unsure || f.unsure));
                }
            }
            Map<Key, Found> all = new LinkedHashMap<>();
            once.forEach((k, f) -> {
                double share = Math.min(1, picked.get(k));
                Found one = new Found(counts.get(k).or(share, Dist.ZERO), 1 - share + f.missed, f.low, f.high, f.unsure);
                // so many rolls
                Dist count = null, sum = Dist.ZERO;
                double missed = 0, seen = 0, none = 1;
                for (int n = 0; n <= Math.min(rolls.high(), 512); n++) {
                    if (n > 0) {
                        sum = sum.plus(one.count);
                        none *= one.missed;
                    }
                    double p = n == 0 ? below(rolls) : rolls.at(n);
                    if (p <= 0) continue;
                    seen += p;
                    count = count == null ? sum : sum.or(p / seen, count);
                    missed += p * none;
                }
                if (count != null && missed < 1 - 1e-12) all.put(k, new Found(count, missed, f.low, f.high, f.unsure));
            });
            return all;
        }

        /** No rolls, or fewer than none. */
        private static double below(Dist rolls) {
            double p = 0;
            for (int n = Math.min(0, rolls.min()); n <= 0; n++) p += rolls.at(n);
            return p;
        }

        /** Every entry, each on its own. */
        private List<Way> every(List<JsonElement> entries, List<JsonElement> functions, int depth) {
            List<Way> ways = List.of(new Way(1, List.of(), true));
            for (JsonElement e : entries) ways = after(ways, entry(e.getAsJsonObject(), functions, depth), w -> true);
            return ways;
        }

        private interface Goes {
            boolean on(Way way);
        }

        /** The ways so far, with the next entry's ways after those that go on. */
        private static List<Way> after(List<Way> ways, List<Way> next, Goes goes) {
            List<Way> all = new ArrayList<>();
            for (Way w : ways) {
                if (!goes.on(w)) all.add(w);
                else for (Way n : next) {
                    List<Pick> picks = new ArrayList<>(w.picks);
                    picks.addAll(n.picks);
                    all.add(new Way(w.chance * n.chance, picks, n.worked));
                }
            }
            if (all.size() > MOST_CASES) throw new IllegalStateException("too many cases");
            return all;
        }

        private List<Way> entry(JsonObject e, List<JsonElement> outer, int depth) {
            double chance = all(list(e, "conditions"));
            Way not = new Way(1 - chance, List.of(), false);
            if (chance <= 0) return List.of(not);
            List<JsonElement> functions = around(e, outer);
            List<Way> ways = switch (Dist.type(e, "")) {
                case "alternatives" -> {
                    List<Way> w = List.of(new Way(1, List.of(), false));
                    for (JsonElement c : list(e, "children")) w = after(w, entry(c.getAsJsonObject(), functions, depth), x -> !x.worked);
                    yield w;
                }
                case "sequence" -> {
                    List<Way> w = List.of(new Way(1, List.of(), true));
                    for (JsonElement c : list(e, "children")) w = after(w, entry(c.getAsJsonObject(), functions, depth), Way::worked);
                    yield w;
                }
                case "group" -> every(list(e, "children"), functions, depth).stream().map(w -> new Way(w.chance, w.picks, true)).toList();
                case "tag" -> {
                    HolderSet<Item> items = RegistryCodecs.holderSet(Registries.ITEM).parse(ops, e.get("items")).getOrThrow();
                    yield several(e, items.stream().map(i -> item(i.value(), functions)).toList());
                }
                case "item" -> List.of(new Way(1, List.of(new Pick(weight(e), item(BuiltInRegistries.ITEM.getValue(Identifier.parse(e.get("name").getAsString())), functions))), true));
                case "loot_table" -> several(e, held(e).stream().map(in -> in instanceof JsonObject o ? o : tables.get(Identifier.parse(in.getAsString()))).map(in -> in == null ? Map.<Key, Found>of() : table(in, functions, depth + 1)).toList());
                default -> List.of(new Way(1, List.of(new Pick(weight(e), Map.of())), true));   // nothing, or something we can not name; its share of the rolls is right
            };
            if (chance >= 1) return ways;
            List<Way> all = new ArrayList<>(List.of(not));
            for (Way w : ways) all.add(new Way(w.chance * chance, w.picks, w.worked));
            return all;
        }

        /** An entry with several things: one of them is picked, or all come together. */
        private List<Way> several(JsonObject e, List<Map<Key, Found>> gives) {
            if (e.has("expand") && e.get("expand").getAsBoolean()) return List.of(new Way(1, gives.stream().map(g -> new Pick(weight(e), g)).toList(), true));
            Map<Key, Found> together = new LinkedHashMap<>();
            for (Map<Key, Found> g : gives) g.forEach((k, f) -> together.merge(k, f, Found::and));
            return List.of(new Way(1, List.of(new Pick(weight(e), together)), true));
        }

        private int weight(JsonObject e) {
            int weight = e.has("weight") ? e.get("weight").getAsInt() : 1, luck = now.enchantment.equals("luck") ? now.level : 0;
            return luck == 0 || !e.has("quality") ? weight : Math.max(0, weight + e.get("quality").getAsInt() * luck);
        }

        // ---- an item and what is done to it ----

        private Map<Key, Found> item(Item item, List<JsonElement> functions) {
            Stack s = new Stack(item);
            for (JsonElement f : functions) apply(s, f);
            int high = Math.max(0, s.count.high());
            if (s.item == Items.AIR || high == 0) return Map.of();
            return Map.of(new Key(s.item, s.potion), new Found(s.count, 0, Math.max(0, s.count.low()), high, s.unsure));
        }

        private void apply(Stack s, JsonElement e) {
            if (e.isJsonArray()) {
                for (JsonElement x : e.getAsJsonArray()) apply(s, x);
                return;
            }
            JsonObject f = e.getAsJsonObject();
            String name = Dist.bare(f.get("function").getAsString());
            if (HARMLESS.contains(name)) return;
            double chance = all(list(f, "conditions"));
            if (chance <= 0) return;
            switch (name) {
                case "set_count" -> {
                    Dist n = Dist.whole(f.get("count"));
                    boolean add = f.has("add") && f.get("add").getAsBoolean();
                    count(s, chance, n == null ? null : add ? s.count.plus(n) : n);
                }
                case "limit_count" -> {
                    Double[] limit = limit(f.get("limit"));
                    count(s, chance, limit == null ? null : s.count.then(n -> Dist.of((int) Math.clamp(n, limit[0], limit[1]))));
                }
                case "enchanted_count_increase" -> {
                    int level = level(f);
                    if (level == 0) return;
                    Dist more = Dist.rounded(f.get("count"), level);
                    int most = f.has("limit") ? f.get("limit").getAsInt() : 0;
                    count(s, chance, more == null ? null : s.count.plus(more).then(n -> Dist.of(most > 0 ? Math.min(n, most) : n)));
                }
                case "apply_bonus" -> bonus(s, chance, f, level(f));
                case "set_item" -> become(s, chance, f.has("item") ? BuiltInRegistries.ITEM.getValue(Identifier.parse(f.get("item").getAsString())) : null);
                case "discard" -> count(s, chance, Dist.ZERO);
                case "exploration_map" -> {
                    if (s.item == Items.MAP) become(s, chance, Items.FILLED_MAP);
                }
                case "enchant_randomly", "enchant_with_levels", "set_enchantments" -> {
                    if (s.item == Items.BOOK) become(s, chance, Items.ENCHANTED_BOOK);
                }
                case "set_potion" -> {
                    if (chance < 1) s.unsure = true;
                    else s.potion = f.get("id").getAsString();
                }
                case "sequence" -> {
                    if (f.has("functions")) apply(s, f.get("functions"));
                }
                case "filtered" -> {
                    if (s.item != Items.FILLED_MAP) s.unsure = true;   // a map that found no place is thrown away; we say it found one
                }
                default -> s.unsure = true;
            }
        }

        private static void count(Stack s, double chance, @Nullable Dist to) {
            if (to == null) s.unsure = true;
            else s.count = to.then(n -> Dist.of(Math.max(0, n))).or(chance, s.count);   // fewer than none is none
        }

        private static void become(Stack s, double chance, @Nullable Item item) {
            if (item == null || chance < 1) s.unsure = true;
            else s.item = item;
        }

        /** Fortune. */
        private void bonus(Stack s, double chance, JsonObject f, int level) {
            JsonObject with = f.has("parameters") ? f.getAsJsonObject("parameters") : new JsonObject();
            switch (Dist.bare(f.get("formula").getAsString())) {
                case "ore_drops" -> {
                    if (level > 0) count(s, chance, s.count.then(n -> new Dist(-1, Dist.even(-1, level).p()).then(b -> Dist.of(n * (Math.max(0, b) + 1)))));
                }
                case "binomial_with_bonus_count" -> count(s, chance, s.count.plus(Dist.binomial(level + with.get("extra").getAsInt(), with.get("probability").getAsDouble())));
                case "uniform_bonus_count" -> count(s, chance, s.count.plus(Dist.even(0, with.get("bonusMultiplier").getAsInt() * level)));
                default -> s.unsure = true;
            }
        }

        private int level(JsonObject o) {
            return o.has("enchantment") && Dist.bare(o.get("enchantment").getAsString()).equals(now.enchantment) ? now.level : 0;
        }

        private static Double @Nullable [] limit(@Nullable JsonElement e) {
            if (e == null) return null;
            Double exact = Dist.constant(e);
            if (exact != null) return new Double[]{exact, exact};
            JsonObject o = e.getAsJsonObject();
            Double low = o.has("min") ? Dist.constant(o.get("min")) : (Double) (double) Integer.MIN_VALUE, high = o.has("max") ? Dist.constant(o.get("max")) : (Double) (double) Integer.MAX_VALUE;
            return low == null || high == null ? null : new Double[]{Math.rint(low), Math.max(Math.rint(low), Math.rint(high))};
        }

        // ---- conditions ----

        private double all(List<JsonElement> conditions) {
            double p = 1;
            for (JsonElement c : conditions) p *= chance(c.getAsJsonObject());
            return p;
        }

        private double chance(JsonObject c) {
            Block block = now.state == null ? null : now.state.getBlock();
            return switch (kind(c, block)) {
                case UNKNOWN -> now.yes.contains(c.toString()) ? 1 : 0;
                case PLAYER -> now.player ? 1 : 0;
                case TOOL -> List.of(now.tool, "plain").contains(tool(c, block)) ? 1 : 0;
                case STATE -> BlockPredicate.CODEC.parse(ops, c).getOrThrow().matchesState(now.state) ? 1 : 0;
                case KNOWN -> switch (Dist.bare(c.get("condition").getAsString())) {
                    case "inverted" -> 1 - chance(c.getAsJsonObject("term"));
                    case "all_of" -> all(list(c, "terms"));
                    case "any_of" -> {
                        double none = 1;
                        for (JsonElement t : list(c, "terms")) none *= 1 - chance(t.getAsJsonObject());
                        yield 1 - none;
                    }
                    case "match_block" -> BlockPredicate.CODEC.parse(ops, c).getOrThrow().matchesState(now.state) ? 1 : 0;
                    case "random_chance" -> Math.clamp(Dist.constant(c.get("chance")), 0, 1);
                    case "random_chance_with_enchanted_bonus" -> level(c) == 0 ? Math.clamp(c.get("unenchanted_chance").getAsDouble(), 0, 1)
                            : Math.clamp(LevelBasedValue.CODEC.parse(ops, c.get("enchanted_chance")).getOrThrow().calculate(level(c)), 0, 1);
                    case "table_bonus" -> {
                        List<JsonElement> chances = list(c, "chances");
                        yield Math.clamp(chances.get(Math.min(level(c), chances.size() - 1)).getAsDouble(), 0, 1);
                    }
                    default -> 1;
                };
            };
        }
    }

    private static final class Stack {
        Item item;
        @Nullable String potion;
        Dist count = Dist.ONE;
        boolean unsure;

        Stack(Item item) {
            this.item = item;
        }
    }

    private static List<JsonElement> list(JsonObject o, String name) {
        JsonElement e = o.get(name);
        return e == null ? List.of() : e instanceof JsonArray a ? a.asList() : List.of(e);
    }

    // ---- for the tests ----

    /** The chance of at least one and how many there are on average, for each item, killed by a player and with a plain tool. A potion's name stands after its item's. */
    public Map<String, double[]> expect(Identifier table, @Nullable BlockState state, String enchantment, int level) {
        Map<String, double[]> all = new HashMap<>();
        new Reading(new Case(state, "plain", true, Set.of(), enchantment, level)).table(tables.get(table), List.of(), 0).forEach((k, f) -> all.put(k.item + (k.potion == null ? "" : " " + k.potion), new double[]{1 - f.count.at(0), f.count.mean()}));
        return all;
    }

    /** Tables of these that are no block's, mob's or chest's. */
    public List<Identifier> tables(Finds.Where where) {
        return of(where);
    }

    public List<Identifier> chests() {
        return chests;
    }

    /** Whether a table's file says this word. */
    public boolean mentions(Identifier table, String word) {
        return tables.get(table).toString().contains(word);
    }
}
