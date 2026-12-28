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
 * Where a plugin changes the item list and says things about items. Given to it each time the list is read, on the game's thread. The list begins with what
 * the creative search shows, in its order.
 */
public final class AddItems {
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();

    /** Lines under a thing's name. */
    @FunctionalInterface
    public interface Tip {
        /** The lines for this thing, or an empty list. Asked on every frame while the mouse is on it, so it must be quick. */
        List<Component> of(Ask thing);
    }

    /** Which items share a cell: those of the same family. id: null for never together with others. */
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

    /** Every registry, with what data packs added. */
    public RegistryAccess registries() {
        return registries;
    }

    /** The list as it is now, also with what will be hidden. */
    public List<ItemStack> items() {
        return List.copyOf(items);
    }

    /** Adds stacks at the end: something the creative tabs lack. */
    public void add(ItemStack... stacks) {
        for (ItemStack s : stacks) if (!s.isEmpty()) items.add(s.copyWithCount(1));
    }

    /** Adds stacks behind the last one of this item, or at the end if it is not there. */
    public void addAfter(ItemLike item, ItemStack... stacks) {
        int at = items.size();
        for (int i = items.size() - 1; i >= 0; i--) if (items.get(i).is(item.asItem())) {
            at = i + 1;
            break;
        }
        for (ItemStack s : stacks) if (!s.isEmpty()) items.add(at++, s.copyWithCount(1));
    }

    /** Takes items out of the list. Their recipes stay: see {@link AddRecipes#hide}. */
    public void hide(ItemLike... all) {
        java.util.Set<Item> gone = new java.util.HashSet<>();
        for (ItemLike i : all) gone.add(i.asItem());
        hide(s -> gone.contains(s.getItem()));
    }

    /** Takes out every stack that fits, whoever added it. */
    public void hide(Predicate<ItemStack> which) {
        hidden.add(safe(which, "hide"));
    }

    /** More words to find an item by, besides its name: "ebf". Also in the player's language, with Component.translatable(...).getString(). */
    public void addWords(ItemLike item, String... more) {
        words.merge(item.asItem(), String.join(" ", more).toLowerCase(Locale.ROOT), (a, b) -> a + " " + b);
    }

    /** These share one cell with a + in the list. The first family that has an item takes it, before VEXI's own (colours, planks, pickaxes). May only read: it is asked away from the game's thread. */
    public void addFamily(ResourceLocation id, Predicate<ItemStack> has) {
        families.add(new Family(id, safe(has, "group")));
    }

    public void addFamily(TagKey<Item> tag) {
        addFamily(tag.location(), s -> s.is(tag));
    }

    /** These have a cell of their own each, though VEXI would put them together. */
    public void alone(Predicate<ItemStack> which) {
        families.add(new Family(null, safe(which, "group")));
    }

    /**
     * Tells the stacks of one item apart by what is in them, so looking up one finds only its recipes: which gas a canister holds, but not how full it is.
     * Potions and enchanted books are told apart already.
     *
     * @param what the part that matters, compared with equals; null for a plain one, which stands for all of them. May only read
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

    /** Lines under the name of things, wherever VEXI shows a tooltip, and only there. */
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
