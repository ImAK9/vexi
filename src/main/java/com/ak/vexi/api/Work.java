package com.ak.vexi.api;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * How one machine does one recipe, for the factory planner: how long, and what it runs on. See {@link AddKindsEvent#addWork}.
 *
 * @param name   what it is called, if not as the item is
 * @param tier   how good it is: the same number for what a player has at the same time, higher for better, 0 for what needs nothing. The planner takes one
 *               tier for all, unless the player picks another machine
 * @param ticks  how long one time takes when it runs without a pause, warmed up; a part of it for a machine that does several at once
 * @param energy what one time takes, below 0 for a machine that makes energy
 * @param unit   the energy's name, "EU"; empty for none; null if nobody knows what it runs on
 * @param fluid  a liquid it runs on, for one time, that its page does not show: steam
 * @param build  what it is built from, if it is no one block: empty for the item itself
 */
public record Work(ItemStack machine, @Nullable Component name, int tier, double ticks, double energy, @Nullable String unit, FluidStack fluid, List<ItemStack> build) {
    public Work {
        if (!(ticks > 0)) throw new IllegalArgumentException("A machine that takes no time: " + machine);
        build = List.copyOf(build);
    }

    /** One that only its time is known of. */
    public static Work timed(ItemStack machine, double ticks) {
        return new Work(machine, null, 0, ticks, 0, null, FluidStack.EMPTY, List.of());
    }

    /** One that runs on nothing. */
    public static Work free(ItemStack machine, int tier, double ticks) {
        return new Work(machine, null, tier, ticks, 0, "", FluidStack.EMPTY, List.of());
    }

    public Component title() {
        return name == null ? machine.getHoverName() : name;
    }

    /** To be saved by. */
    public String id() {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(machine.getItem()) + "|" + tier;
    }

    /** Every machine that does a recipe of one kind. */
    public interface Worker {
        /**
         * null if it can not be said in time, as it is done by hand or by strikes; then nobody guesses.
         *
         * @param recipe the kind's own recipe; the page itself for a page another viewer has
         */
        @Nullable List<Work> of(Object recipe, Page page);
    }
}
