package com.ak.vexi.api;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

/** Compares what's in item stacks. A new tool may or may not have "Damage: 0" written in its tag, here both are the same. */
public final class Same {
    private Same() {}

    /** What's special about the stack, or null if it's a plain one. Don't change it. */
    public static @Nullable CompoundTag data(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || tag.isEmpty()) return null;
        if (!tag.contains(ItemStack.TAG_DAMAGE) || tag.getInt(ItemStack.TAG_DAMAGE) != 0) return tag;
        if (tag.size() == 1) return null;
        CompoundTag rest = tag.copy();
        rest.remove(ItemStack.TAG_DAMAGE);
        return rest;
    }

    /** Is there nothing special about it? */
    public static boolean plain(ItemStack stack) {
        return data(stack) == null;
    }

    /** Is it the same item with the same data? The count doesn't matter. */
    public static boolean thing(ItemStack a, ItemStack b) {
        return a == b || a.isEmpty() && b.isEmpty() || a.is(b.getItem()) && Objects.equals(data(a), data(b));
    }

    /** The same number for all stacks that are the same {@link #thing}. */
    public static int hash(ItemStack stack) {
        return 31 * stack.getItem().hashCode() + Objects.hashCode(data(stack));
    }
}
