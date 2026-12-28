package com.ak.vexi.book;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DynamicOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Things of the list the player picked: single ones, whole mods, and what a rule fits. Those the list leaves out, whose recipes are still there; and those of a
 * group in {@link Own}.
 */
public final class Hidden {
    /** Things as they are, by item; and those of an item that differ, as one potion of many. */
    private final Set<Item> plain = new java.util.LinkedHashSet<>();
    private final List<ItemStack> special = new ArrayList<>();
    private final Set<String> mods = new TreeSet<>();
    /** "#c:ingots" for a tag, "create:*_casing" for ids; only written by hand. */
    private final Map<String, Predicate<ItemStack>> rules = new TreeMap<>();
    /** What could not be read, as of a mod that is gone: it is written again as it is. */
    private final List<JsonElement> unread = new ArrayList<>();
    private int changes;
    private @Nullable Shelf shelf;
    private int then;
    private BitSet on = new BitSet();

    public static String mod(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
    }

    /** Goes up with each change. */
    public int changes() {
        return changes;
    }

    /** Which numbers of the list are hidden. Not to be changed. */
    public BitSet of(Shelf list) {
        if (shelf == list && then == changes) return on;
        BitSet all = new BitSet();
        if (!plain.isEmpty() || !special.isEmpty() || !mods.isEmpty() || !rules.isEmpty()) for (int i = 0; i < list.size(); i++) if (has(list.item(i))) all.set(i);
        shelf = list;
        then = changes;
        return on = all;
    }

    public boolean has(ItemStack stack) {
        return !mods.isEmpty() && mods.contains(mod(stack)) || !rules.isEmpty() && rules.values().stream().anyMatch(r -> r.test(stack)) || (stack.getComponentsPatch().isEmpty() ? plain.contains(stack.getItem()) : special.stream().anyMatch(s -> ItemStack.isSameItemSameComponents(s, stack)));
    }

    /** Takes these in, or out if all of them are in. */
    public void toggle(Shelf list, int... members) {
        boolean show = Arrays.stream(members).allMatch(i -> has(list.item(i)));
        if (show) for (int i : members) {   // one of a hidden mod: the rest of it stays hidden
            String mod = mod(list.item(i));
            if (!mods.remove(mod)) continue;
            for (int n = 0; n < list.size(); n++) if (mod(list.item(n)).equals(mod)) hide(list.item(n));
        }
        if (show) for (int i : members) for (String rule : List.copyOf(rules.keySet())) {   // the same for a rule
            if (!rules.get(rule).test(list.item(i))) continue;
            Predicate<ItemStack> fits = rules.remove(rule);
            for (int n = 0; n < list.size(); n++) if (fits.test(list.item(n))) hide(list.item(n));
        }
        for (int i : members) {
            ItemStack s = list.item(i);
            if (!show) hide(s);
            else if (s.getComponentsPatch().isEmpty()) plain.remove(s.getItem());
            else special.removeIf(o -> ItemStack.isSameItemSameComponents(o, s));
        }
        changes++;
    }

    /** Takes all of a mod in, or out if all of it is in. */
    public void toggle(Shelf list, String mod) {
        boolean show = true;
        for (int i = 0; i < list.size() && show; i++) show = !mod(list.item(i)).equals(mod) || has(list.item(i));
        plain.removeIf(i -> BuiltInRegistries.ITEM.getKey(i).getNamespace().equals(mod));   // the mod stands for them
        special.removeIf(s -> mod(s).equals(mod));
        if (show) {
            mods.remove(mod);
            for (int i = 0; i < list.size(); i++) if (mod(list.item(i)).equals(mod) && has(list.item(i))) {   // a rule still has some
                toggle(list, java.util.stream.IntStream.range(0, list.size()).filter(n -> mod(list.item(n)).equals(mod) && has(list.item(n))).toArray());
                break;
            }
        } else mods.add(mod);
        changes++;
    }

    public void hide(ItemStack stack) {
        if (stack.isEmpty() || has(stack)) return;
        if (stack.getComponentsPatch().isEmpty()) plain.add(stack.getItem());
        else special.add(stack.copyWithCount(1));
        changes++;
    }

    public void hide(String mod) {
        if (mods.add(mod)) changes++;
    }

    boolean isEmpty() {
        return mods.isEmpty() && rules.isEmpty() && plain.isEmpty() && special.isEmpty() && unread.isEmpty();
    }

    /** Whether nothing was picked at all, or only one thing, which makes no group. */
    boolean isAlone() {
        return mods.isEmpty() && rules.isEmpty() && plain.size() + special.size() + unread.size() < 2;
    }

    /** Reads what {@link #write} wrote: "minecraft:stone", "@minecraft" for a mod, "#c:ingots" for a tag, "create:*_casing" for all such ids, or an item with more to it. */
    public void read(JsonArray from, DynamicOps<JsonElement> ops) {
        clear();
        for (JsonElement e : from) {
            String text = e.isJsonPrimitive() ? e.getAsString() : "";
            if (text.startsWith("@") && text.length() > 1) hide(text.substring(1));
            else if (text.startsWith("#") && ResourceLocation.tryParse(text.substring(1)) instanceof ResourceLocation tag) {
                TagKey<Item> key = TagKey.create(Registries.ITEM, tag);
                rules.put(text, s -> s.is(key));
            } else if (text.contains("*")) {
                Pattern fits = Pattern.compile(Arrays.stream(text.split("\\*", -1)).map(Pattern::quote).collect(Collectors.joining(".*")));
                rules.put(text, s -> fits.matcher(BuiltInRegistries.ITEM.getKey(s.getItem()).toString()).matches());
            } else {
                ResourceLocation id = ResourceLocation.tryParse(text);
                ItemStack stack = e.isJsonObject() ? ItemStack.CODEC.parse(ops, e).result().orElse(ItemStack.EMPTY) : id != null && !text.isEmpty() && BuiltInRegistries.ITEM.containsKey(id) ? new ItemStack(BuiltInRegistries.ITEM.get(id)) : ItemStack.EMPTY;
                if (stack.isEmpty()) unread.add(e);
                else hide(stack);
            }
        }
        changes++;
    }

    public JsonArray write(DynamicOps<JsonElement> ops) {
        JsonArray all = new JsonArray();
        for (String m : mods) all.add(new JsonPrimitive("@" + m));
        for (String r : rules.keySet()) all.add(new JsonPrimitive(r));
        for (Item i : plain) all.add(new JsonPrimitive(BuiltInRegistries.ITEM.getKey(i).toString()));
        for (ItemStack s : special) ItemStack.CODEC.encodeStart(ops, s).result().ifPresent(all::add);
        unread.forEach(all::add);
        return all;
    }

    public void clear() {
        plain.clear();
        special.clear();
        mods.clear();
        rules.clear();
        unread.clear();
        changes++;
    }

    public Set<Item> plain() {
        return plain;
    }

    public List<ItemStack> special() {
        return special;
    }

    public Set<String> mods() {
        return mods;
    }
}
