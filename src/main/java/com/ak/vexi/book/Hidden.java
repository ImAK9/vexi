package com.ak.vexi.book;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** What the player does not want to see in the item list: single things and whole mods. Their recipes are still there. */
public final class Hidden {
    /** Things as they are, by item; and those of an item that differ, as one potion of many. */
    private final Set<Item> plain = new java.util.LinkedHashSet<>();
    private final List<ItemStack> special = new ArrayList<>();
    private final Set<String> mods = new TreeSet<>();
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
        if (!plain.isEmpty() || !special.isEmpty() || !mods.isEmpty()) for (int i = 0; i < list.size(); i++) if (has(list.item(i))) all.set(i);
        shelf = list;
        then = changes;
        return on = all;
    }

    public boolean has(ItemStack stack) {
        return !mods.isEmpty() && mods.contains(mod(stack)) || (stack.getComponentsPatch().isEmpty() ? plain.contains(stack.getItem()) : special.stream().anyMatch(s -> ItemStack.isSameItemSameComponents(s, stack)));
    }

    /** Hides these, or shows them again if all of them are hidden. */
    public void toggle(Shelf list, int... members) {
        boolean show = Arrays.stream(members).allMatch(i -> has(list.item(i)));
        if (show) for (int i : members) {   // one of a hidden mod: the rest of it stays hidden
            String mod = mod(list.item(i));
            if (!mods.remove(mod)) continue;
            for (int n = 0; n < list.size(); n++) if (mod(list.item(n)).equals(mod)) hide(list.item(n));
        }
        for (int i : members) {
            ItemStack s = list.item(i);
            if (!show) hide(s);
            else if (s.getComponentsPatch().isEmpty()) plain.remove(s.getItem());
            else special.removeIf(o -> ItemStack.isSameItemSameComponents(o, s));
        }
        changes++;
    }

    /** Hides all of a mod, or shows all of it again if none of it is seen. */
    public void toggle(Shelf list, String mod) {
        boolean show = true;
        for (int i = 0; i < list.size() && show; i++) show = !mod(list.item(i)).equals(mod) || has(list.item(i));
        plain.removeIf(i -> BuiltInRegistries.ITEM.getKey(i).getNamespace().equals(mod));   // the mod stands for them
        special.removeIf(s -> mod(s).equals(mod));
        if (show) mods.remove(mod);
        else mods.add(mod);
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

    public void clear() {
        plain.clear();
        special.clear();
        mods.clear();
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
