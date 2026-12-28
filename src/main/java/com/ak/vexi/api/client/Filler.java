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

/** What the + button does for a menu. Add yours with {@link AddScreens#plus(Filler)}. */
public interface Filler {
    /**
     * What the + looks like and does.
     *
     * @param can   can it be used right now? If not, the + is grey and slots are marked red
     * @param tip   the tooltip of the +
     * @param run   runs on click, true if Shift is held
     * @param wrong which slots to mark red when it can't be used. null marks everything the player doesn't have
     * @param own   your own tooltip lines and markings, or null
     * @param times set this if it can do several at once, otherwise null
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

        /** A grey + with a reason. The slots you pick are marked red. */
        public static Offer no(Component why, Predicate<Slot> wrong) {
            return new Offer(false, why, shift -> {}, wrong);
        }
    }

    /**
     * more: extra tooltip lines. tint: a color over the +, 0 for none. marks: drawn on the recipe while the mouse is over the +, x and y are the recipe's
     * position in the window.
     */
    record Own(List<Component> more, int tint, Marks marks) {}

    /** most: how many times the player can make it with what they have. run: fills it in that many times. */
    record Times(int most, IntConsumer run) {}

    interface Marks {
        void draw(GuiGraphicsExtractor g, int mx, int my, int x, int y);
    }

    /** What the + does for this recipe in this menu. Return null if it's not yours. */
    @Nullable Offer offer(AbstractContainerMenu menu, Kind<?> kind, @Nullable ResourceKey<Recipe<?>> recipe, Page page);
}
