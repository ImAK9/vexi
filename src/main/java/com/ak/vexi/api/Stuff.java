package com.ak.vexi.api;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.List;

/**
 * Something that isn't an item or a fluid, like mana, souls or your own gas. It works in slots, can be looked up and is counted in recipe trees and the
 * planner. Two are the same if their {@link #id} is the same. If your gas is a registered fluid use {@link Slot#fluid} instead.
 *
 * <p>Create one with {@link #of}, or implement this yourself. To draw the icon with code see {@code DrawnStuff} in the client package.
 */
public interface Stuff {
    /** Its id. The tooltip shows the name of the mod before the colon. */
    ResourceLocation id();

    Component name();

    Icon icon();

    /** Extra tooltip lines below the amount. */
    default List<Component> tip() {
        return List.of();
    }

    /** Goes after the amount, so "mB" shows "250 mB". */
    default String unit() {
        return "mB";
    }

    /** A 16x16 icon. */
    sealed interface Icon {
        /** Looks like this item. */
        record OfItem(ItemStack stack) implements Icon {}

        /** Looks like this block, fully grown if it grows. For blocks without an item, like crops. */
        record OfBlock(Block block) implements Icon {}

        /**
         * A 16x16 texture.
         *
         * @param texture the file, like "mymod:textures/gui/mana.png"
         * @param colour  tint as 0xAARRGGBB, 0xFFFFFFFF for none
         */
        record Texture(ResourceLocation texture, int colour) implements Icon {}
    }

    /** Creates a simple one. */
    static Stuff of(ResourceLocation id, Component name, Icon icon, String unit) {
        return new Plain(id, name, icon, unit);
    }

    /** What {@link #of} makes. */
    record Plain(ResourceLocation id, Component name, Icon icon, String unit) implements Stuff {}
}
