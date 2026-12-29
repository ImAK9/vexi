package com.ak.vexi.book;

import com.ak.vexi.api.AddItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which items share a cell in the list. Works for any mod by itself: the same item with different things in it (potions), the same
 * thing in the sixteen colours, the many looks a chisel gives a block, and the game's own families by their tags (planks, pickaxes),
 * which mods put theirs in.
 *
 * @param of  a number for each item, the same for those that belong together, -1 for one on its own
 * @param ids what each number stands for, the same each time the game starts
 */
public record Groups(int[] of, List<String> ids) {
    private static TagKey<Item> forge(String name) {
        return ItemTags.create(new ResourceLocation("forge", name));
    }

    /** The families, the first that has an item takes it. */
    private static final List<TagKey<Item>> FAMILIES = List.of(ItemTags.PLANKS, ItemTags.LOGS, ItemTags.LEAVES, ItemTags.SAPLINGS, ItemTags.WOODEN_STAIRS, ItemTags.WOODEN_SLABS,
            ItemTags.WOODEN_FENCES, ItemTags.FENCE_GATES, ItemTags.WOODEN_DOORS, ItemTags.WOODEN_TRAPDOORS, ItemTags.WOODEN_BUTTONS, ItemTags.WOODEN_PRESSURE_PLATES,
            ItemTags.HANGING_SIGNS, ItemTags.SIGNS, ItemTags.CHEST_BOATS, ItemTags.BOATS, ItemTags.WALLS, ItemTags.SMALL_FLOWERS,
            ItemTags.PICKAXES, ItemTags.AXES, ItemTags.SHOVELS, ItemTags.HOES, ItemTags.SWORDS,
            forge("armors/helmets"), forge("armors/chestplates"), forge("armors/leggings"), forge("armors/boots"), ItemTags.DECORATED_POT_SHERDS, forge("heads"));
    /** Ends of an item's id that make a family where the game has no tag. */
    private static final List<String> ENDS = List.of("_armor_trim_smithing_template", "_banner_pattern");
    /** A name counts as one of the colours only if at least this many of them are there: "red_sand" is no set. */
    private static final int COLOURS = 8;
    /** So many looks of a block make a family. */
    private static final int LOOKS = 4;
    /** Longest first, so light_blue is not taken for blue. */
    private static final List<String> COLOUR_NAMES = java.util.Arrays.stream(DyeColor.values()).map(DyeColor::getName).sorted(Comparator.comparingInt(String::length).reversed()).toList();

    static Groups of(ItemStack[] items, List<AddItems.Family> told) {
        int n = items.length;
        String[] keys = new String[n], looks = looks(items);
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
            keys[i] = t != null ? t.id() == null ? null : "family:" + t.id() : looks[i] != null ? "#" + looks[i] : sets[i] != null && colours.get(sets[i]) >= COLOURS ? sets[i] : family(items[i], times.get(items[i].getItem()) > 1);
        }
        return numbered(keys);
    }

    private static Groups numbered(@Nullable String[] keys) {
        int n = keys.length;
        List<String> ids = new ArrayList<>();
        Map<String, Integer> count = new HashMap<>(), number = new HashMap<>();
        for (String k : keys) if (k != null) count.merge(k, 1, Integer::sum);
        int[] groups = new int[n];
        for (int i = 0; i < n; i++) {
            if (keys[i] == null || count.get(keys[i]) < 2) groups[i] = -1;
            else {
                Integer g = number.get(keys[i]);
                if (g == null) {
                    number.put(keys[i], g = number.size());
                    ids.add(keys[i]);
                }
                groups[i] = g;
            }
        }
        return new Groups(groups, ids);
    }

    private static @Nullable String[] looks(ItemStack[] items) {
        Set<String> names = new HashSet<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) names.add(id.getPath());
        String[] mods = new String[items.length];
        List<List<ResourceLocation>> tags = new ArrayList<>(items.length);
        for (int i = 0; i < items.length; i++) {
            mods[i] = Hidden.mod(items[i]);
            tags.add(mods[i].equals(ResourceLocation.DEFAULT_NAMESPACE) ? List.of() : items[i].getTags().map(TagKey::location).toList());
        }
        return looks(mods, tags, names);
    }

    /**
     * The looks a chisel gives a block, each an item of its own: such mods have a tag for each block, named like it, "chipped:oak_planks". Taken for any mod's
     * tag of that kind if at least four of its own items are in it; of several the smallest.
     *
     * @param mods  whose item it is
     * @param tags  the tags each item has
     * @param names the names of all items there are, without their mods
     * @return the tag for each item, or null
     */
    public static @Nullable String[] looks(String[] mods, List<List<ResourceLocation>> tags, Set<String> names) {
        Map<ResourceLocation, Integer> count = new HashMap<>();
        for (int i = 0; i < mods.length; i++) for (ResourceLocation t : tags.get(i)) if (t.getNamespace().equals(mods[i]) && names.contains(t.getPath())) count.merge(t, 1, Integer::sum);
        String[] looks = new String[mods.length];
        for (int i = 0; i < mods.length; i++) {
            ResourceLocation best = null;
            for (ResourceLocation t : tags.get(i)) {
                if (!t.getNamespace().equals(mods[i]) || count.getOrDefault(t, 0) < LOOKS) continue;
                int less = best == null ? -1 : Integer.compare(count.get(t), count.get(best));
                if (less < 0 || less == 0 && t.compareTo(best) < 0) best = t;
            }
            if (best != null) looks[i] = best.toString();
        }
        return looks;
    }

    private static @Nullable String family(ItemStack stack, boolean varied) {
        for (TagKey<Item> tag : FAMILIES) if (stack.is(tag)) return "#" + tag.location();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (varied) return id.toString();
        if (stack.getItem() instanceof SpawnEggItem) return "spawn_eggs";
        String path = id.getPath();
        for (String end : ENDS) if (path.endsWith(end)) return "*" + end;
        return null;
    }

    /** The id with its colour taken out, "minecraft:*_wool", or null without one. */
    private static @Nullable String colourSet(ResourceLocation id) {
        String path = id.getPath();
        for (String c : COLOUR_NAMES) {
            if (path.startsWith(c + "_")) return id.getNamespace() + ":*" + path.substring(c.length());
            if (path.endsWith("_" + c)) return id.getNamespace() + ":" + path.substring(0, path.length() - c.length()) + "*";
        }
        return null;
    }
}
