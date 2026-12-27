package com.ak.vexi.book;

import com.ak.vexi.api.AddItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which items share a cell in the list. Works for any mod by itself: the same item with different things in it (potions), the same
 * thing in the sixteen colours, and the game's own families by their tags (planks, pickaxes), which mods put theirs in.
 */
final class Groups {
    /** The families, the first that has an item takes it. */
    private static final List<TagKey<Item>> FAMILIES = List.of(ItemTags.PLANKS, ItemTags.LOGS, ItemTags.LEAVES, ItemTags.SAPLINGS, ItemTags.WOODEN_STAIRS, ItemTags.WOODEN_SLABS,
            ItemTags.WOODEN_FENCES, ItemTags.FENCE_GATES, ItemTags.WOODEN_DOORS, ItemTags.WOODEN_TRAPDOORS, ItemTags.WOODEN_BUTTONS, ItemTags.WOODEN_PRESSURE_PLATES,
            ItemTags.WOODEN_SHELVES, ItemTags.HANGING_SIGNS, ItemTags.SIGNS, ItemTags.CHEST_BOATS, ItemTags.BOATS, ItemTags.WALLS, ItemTags.SMALL_FLOWERS,
            ItemTags.PICKAXES, ItemTags.AXES, ItemTags.SHOVELS, ItemTags.HOES, ItemTags.SWORDS, ItemTags.SPEARS,
            ItemTags.HEAD_ARMOR, ItemTags.CHEST_ARMOR, ItemTags.LEG_ARMOR, ItemTags.FOOT_ARMOR, ItemTags.DECORATED_POT_SHERDS, ItemTags.SKULLS);
    /** Ends of an item's id that make a family where the game has no tag. */
    private static final List<String> ENDS = List.of("_armor_trim_smithing_template", "_banner_pattern");
    /** A name counts as one of the colours only if at least this many of them are there: "red_sand" is no set. */
    private static final int COLOURS = 8;
    /** Longest first, so light_blue is not taken for blue. */
    private static final List<String> COLOUR_NAMES = java.util.Arrays.stream(DyeColor.values()).map(DyeColor::getName).sorted(Comparator.comparingInt(String::length).reversed()).toList();

    private Groups() {}

    /** A number for each item, the same for those that belong together, -1 for one on its own. */
    static int[] of(ItemStack[] items, List<AddItems.Family> told) {
        int n = items.length;
        Object[] keys = new Object[n];
        Map<String, Integer> colours = new HashMap<>();
        String[] sets = new String[n];
        Map<Item, Integer> times = new HashMap<>();
        for (int i = 0; i < n; i++) {
            times.merge(items[i].getItem(), 1, Integer::sum);
            sets[i] = colourSet(BuiltInRegistries.ITEM.getKey(items[i].getItem()));
            if (sets[i] != null) colours.merge(sets[i], 1, Integer::sum);
        }
        for (int i = 0; i < n; i++) {
            ItemStack s = items[i];
            AddItems.Family t = told.isEmpty() ? null : told.stream().filter(f -> f.has().test(s)).findFirst().orElse(null);
            keys[i] = t != null ? t.id() == null ? null : t : sets[i] != null && colours.get(sets[i]) >= COLOURS ? sets[i] : family(items[i], times.get(items[i].getItem()) > 1);
        }
        Map<Object, Integer> count = new HashMap<>(), number = new HashMap<>();
        for (Object k : keys) if (k != null) count.merge(k, 1, Integer::sum);
        int[] groups = new int[n];
        for (int i = 0; i < n; i++) {
            if (keys[i] == null || count.get(keys[i]) < 2) groups[i] = -1;
            else {
                Integer g = number.get(keys[i]);
                if (g == null) number.put(keys[i], g = number.size());
                groups[i] = g;
            }
        }
        return groups;
    }

    private static @Nullable Object family(ItemStack stack, boolean varied) {
        for (TagKey<Item> tag : FAMILIES) if (stack.is(tag)) return tag;
        if (varied) return stack.getItem();
        if (stack.getItem() instanceof SpawnEggItem) return SpawnEggItem.class;
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        for (String end : ENDS) if (path.endsWith(end)) return end;
        return null;
    }

    /** The id with its colour taken out, "minecraft:*_wool", or null without one. */
    private static @Nullable String colourSet(Identifier id) {
        String path = id.getPath();
        for (String c : COLOUR_NAMES) {
            if (path.startsWith(c + "_")) return id.getNamespace() + ":*" + path.substring(c.length());
            if (path.endsWith("_" + c)) return id.getNamespace() + ":" + path.substring(0, path.length() - c.length()) + "*";
        }
        return null;
    }
}
