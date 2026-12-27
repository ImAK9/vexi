package com.ak.viewer.client;

import com.ak.viewer.api.Kind;
import com.ak.viewer.api.Page;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.crafting.Recipe;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/** What the + on a recipe does in a menu. A mod adds its own with {@link ViewerClient#addFiller}. */
public interface Filler {
    /**
     * @param can whether it works now; if not, the + is grey and the slots that lack something are marked
     * @param tip what the + says
     * @param run does it, told whether shift is held
     */
    record Offer(boolean can, Component tip, Consumer<Boolean> run) {}

    /** What it can do for this recipe in this menu, or null for nothing: then there is no +. */
    @Nullable Offer offer(AbstractContainerMenu menu, Kind<?> kind, @Nullable ResourceKey<Recipe<?>> recipe, Page page);
}
