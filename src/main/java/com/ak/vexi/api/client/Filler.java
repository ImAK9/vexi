package com.ak.vexi.api.client;

import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.crafting.Recipe;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Predicate;

/** What the + on a recipe does in a menu. A mod adds its own with {@link AddScreens#plus(Filler)}. */
public interface Filler {
    /**
     * @param can   whether it works now; if not, the + is grey and slots are marked red
     * @param tip   what the + says
     * @param run   does it, told whether shift is held
     * @param wrong which slots are marked when it does not work, or null for those that lack something the player does not carry
     * @param own   for one that marks and says things its own way, or null
     * @param times for one that can lay out so many at once, or null
     */
    record Offer(boolean can, Component tip, Consumer<Boolean> run, @Nullable Predicate<Slot> wrong, @Nullable Own own, @Nullable Times times) {
        public Offer(boolean can, Component tip, Consumer<Boolean> run, @Nullable Predicate<Slot> wrong, @Nullable Own own) {
            this(can, tip, run, wrong, own, null);
        }

        public Offer(boolean can, Component tip, Consumer<Boolean> run, @Nullable Predicate<Slot> wrong) {
            this(can, tip, run, wrong, null);
        }

        public Offer(boolean can, Component tip, Consumer<Boolean> run) {
            this(can, tip, run, null, null);
        }

        /** It does not work, and these slots are why. */
        public static Offer no(Component why, Predicate<Slot> wrong) {
            return new Offer(false, why, shift -> {}, wrong);
        }
    }

    /** more: lines under the tip. tint: laid over the +, 0 for nothing. marks: drawn on the recipe while the mouse is on the +; x and y are the recipe's place in the window. */
    record Own(List<Component> more, int tint, Marks marks) {}

    /** most: how often the recipe can be made of what is there. run: lays it out this often. */
    record Times(int most, IntConsumer run) {}

    interface Marks {
        void draw(GuiGraphicsExtractor g, int mx, int my, int x, int y);
    }

    /** What it can do for this recipe in this menu, or null for nothing: then there is no +. */
    @Nullable Offer offer(AbstractContainerMenu menu, Kind<?> kind, @Nullable ResourceKey<Recipe<?>> recipe, Page page);
}
