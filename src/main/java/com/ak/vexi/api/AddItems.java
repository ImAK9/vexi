package com.ak.vexi.api;

import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Changes the item list and adds extra info to items. You get a new one every time the list is built, on the main thread. The list starts out the same as
 * creative search.
 */
public final class AddItems {
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();

    /** Extra lines below an item's name. */
    @FunctionalInterface
    public interface Tip {
        /** The lines for this item, or an empty list. Runs every frame while the player hovers it, so keep it fast. */
        List<Component> of(Ask thing);
    }

    /** Items that share a group in the list. If id is null they're never grouped. */
    public record Family(@Nullable ResourceLocation id, Predicate<ItemStack> has) {}

    private final RegistryAccess registries;
    private final List<ItemStack> items;
    private final List<Predicate<ItemStack>> hidden = new ArrayList<>();
    private final Map<Item, String> words = new HashMap<>();
    private final List<Family> families = new ArrayList<>();
    private final Map<Item, Function<ItemStack, @Nullable Object>> variants = new HashMap<>();
    private final List<Tip> tips = new ArrayList<>();

    public AddItems(RegistryAccess registries, List<ItemStack> items) {
        this.registries = registries;
        this.items = new ArrayList<>(items);
    }

    /** All registries, including what data packs added. */
    public RegistryAccess registries() {
        return registries;
    }

    /** The list so far, including items that will be hidden. */
    public List<ItemStack> items() {
        return List.copyOf(items);
    }

    /** Adds items at the end, for things that aren't in a creative tab. */
    public void add(ItemStack... stacks) {
        for (ItemStack s : stacks) if (!s.isEmpty()) items.add(s.copyWithCount(1));
    }

    /** Adds items behind this one, or at the end if it's not in the list. */
    public void addAfter(ItemLike item, ItemStack... stacks) {
        int at = items.size();
        for (int i = items.size() - 1; i >= 0; i--) if (items.get(i).is(item.asItem())) {
            at = i + 1;
            break;
        }
        for (ItemStack s : stacks) if (!s.isEmpty()) items.add(at++, s.copyWithCount(1));
    }

    /** Removes items from the list. Their recipes stay, use {@link AddRecipes#hide} for those. */
    public void hide(ItemLike... all) {
        java.util.Set<Item> gone = new java.util.HashSet<>();
        for (ItemLike i : all) gone.add(i.asItem());
        hide(s -> gone.contains(s.getItem()));
    }

    /** Removes everything that matches, no matter who added it. */
    public void hide(Predicate<ItemStack> which) {
        hidden.add(safe(which, "hide"));
    }

    /** Extra words to find an item by, like "ebf". For translated words use Component.translatable(...).getString(). */
    public void addWords(ItemLike item, String... more) {
        words.merge(item.asItem(), String.join(" ", more).toLowerCase(Locale.ROOT), (a, b) -> a + " " + b);
    }

    /**
     * Puts these items in one group. If an item matches several groups the first one gets it, and VEXI's own groups come last. Doesn't run on the main
     * thread, so only read data.
     */
    public void addFamily(ResourceLocation id, Predicate<ItemStack> has) {
        families.add(new Family(id, safe(has, "group")));
    }

    public void addFamily(TagKey<Item> tag) {
        addFamily(tag.location(), s -> s.is(tag));
    }

    /** Keeps these items out of groups. */
    public void alone(Predicate<ItemStack> which) {
        families.add(new Family(null, safe(which, "group")));
    }

    /**
     * Tells apart stacks of the same item, like canisters with different gases, so looking up one only shows its own recipes. Potions and enchanted books
     * already work.
     *
     * @param what returns whatever makes them different, compared with equals. Return null for a plain one, that matches all of them. Only read data in here
     */
    public void variants(ItemLike item, Function<ItemStack, @Nullable Object> what) {
        variants.put(item.asItem(), s -> {
            try {
                return what.apply(s);
            } catch (RuntimeException | LinkageError e) {
                return null;
            }
        });
    }

    /** Adds lines below the name of items, only in VEXI's tooltips. */
    public void addTip(Tip tip) {
        tips.add(tip);
    }

    /** One that throws says no, and is named once. */
    private static Predicate<ItemStack> safe(Predicate<ItemStack> which, String what) {
        boolean[] said = {false};
        return s -> {
            try {
                return which.test(s);
            } catch (RuntimeException | LinkageError e) {
                if (!said[0]) LOG.error("{} could not be asked which items to {}", which.getClass().getName(), what, e);
                said[0] = true;
                return false;
            }
        };
    }

    // ---- for VEXI itself: what was said ----

    /** The list without what is hidden. From here on lookups tell variants apart. */
    public List<ItemStack> finish() {
        Ask.variants = Map.copyOf(variants);
        return items.stream().filter(s -> hidden.stream().noneMatch(h -> h.test(s))).toList();
    }

    public Map<Item, String> words() {
        return Map.copyOf(words);
    }

    public List<Family> families() {
        return List.copyOf(families);
    }

    public List<Tip> tips() {
        return List.copyOf(tips);
    }
}
