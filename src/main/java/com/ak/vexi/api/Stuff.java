package com.ak.vexi.api;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Something that is neither an item nor a liquid: a gas, mana, souls. It lies in slots, can be looked up, and counts in trees, Materials and the factory
 * planner. Two are the same if their {@link #id} is. A gas that is a fluid in the game's registry needs none of this: use {@link Slot#fluid}.
 *
 * <p>Make one with {@link #of}, or let your own class implement this.
 */
public interface Stuff {
    /** Its own id. The part before the colon is the mod whose name its tooltip shows. */
    ResourceLocation id();

    Component name();

    Icon icon();

    /** More lines for its tooltip, below the amount. */
    default List<Component> tip() {
        return List.of();
    }

    /** What stands behind an amount: "mB" gives "250 mB". */
    default String unit() {
        return "mB";
    }

    /** 16 by 16 pixels. */
    sealed interface Icon {
        /** Looks like this item. */
        record OfItem(ItemStack stack) implements Icon {}

        /**
         * A picture of 16 by 16 pixels.
         *
         * @param texture the file, as "mymod:textures/gui/mana.png"
         * @param colour  laid over it as 0xAARRGGBB; 0xFFFFFFFF leaves it as it is
         */
        record Texture(ResourceLocation texture, int colour) implements Icon {}
    }

    /** One that is only data. */
    static Stuff of(ResourceLocation id, Component name, Icon icon, String unit) {
        return new Plain(id, name, icon, unit);
    }

    /** What {@link #of} makes. */
    record Plain(ResourceLocation id, Component name, Icon icon, String unit) implements Stuff {}
}
