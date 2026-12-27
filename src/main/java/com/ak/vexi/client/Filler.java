package com.ak.vexi.client;

import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.crafting.Recipe;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;
import java.util.function.Predicate;

/** What the + on a recipe does in a menu. A mod adds its own with {@link ViewerClient#addFiller}. */
public interface Filler {
    /**
     * @param can   whether it works now; if not, the + is grey and slots are marked red
     * @param tip   what the + says
     * @param run   does it, told whether shift is held
     * @param wrong which slots are marked when it does not work, or null for those that lack something the player does not carry
     */
    record Offer(boolean can, Component tip, Consumer<Boolean> run, @Nullable Predicate<Slot> wrong) {
        public Offer(boolean can, Component tip, Consumer<Boolean> run) {
            this(can, tip, run, null);
        }

        /** It does not work, and these slots are why. */
        public static Offer no(Component why, Predicate<Slot> wrong) {
            return new Offer(false, why, shift -> {}, wrong);
        }
    }

    /** What it can do for this recipe in this menu, or null for nothing: then there is no +. */
    @Nullable Offer offer(AbstractContainerMenu menu, Kind<?> kind, @Nullable ResourceKey<Recipe<?>> recipe, Page page);
}
