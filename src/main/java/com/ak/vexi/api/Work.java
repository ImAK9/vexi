package com.ak.vexi.api;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * How one machine does a recipe, for the factory planner. See {@link AddRecipes#addWork}.
 *
 * @param name   a different name for the machine, or null to use the item's name
 * @param tier   machines players get around the same time share a number, higher is better. 0 is for things that need nothing. The planner uses one tier for
 *               everything until the player picks another machine
 * @param ticks  time for one recipe at full speed. If the machine does several at once, divide by that
 * @param energy energy for one recipe, negative if the machine makes energy
 * @param unit   name of the energy, like "EU". Empty if it uses none, null if you don't know
 * @param fluid  a fluid one recipe needs that isn't on the page, like steam
 * @param build  the blocks it's built from if it's a multiblock, otherwise empty
 * @param upgraded what upgrades do to it if that depends on the recipe, see {@link #upgraded(Upgraded)}. Usually null
 */
public record Work(ItemStack machine, @Nullable Component name, int tier, double ticks, double energy, @Nullable String unit, FluidStack fluid, List<ItemStack> build, @Nullable Upgraded upgraded) {
    public Work {
        if (!(ticks > 0)) throw new IllegalArgumentException("A machine that takes no time: " + machine);
        build = List.copyOf(build);
    }

    public Work(ItemStack machine, @Nullable Component name, int tier, double ticks, double energy, @Nullable String unit, FluidStack fluid, List<ItemStack> build) {
        this(machine, name, tier, ticks, energy, unit, fluid, build, null);
    }

    /** For a machine where you only know the time. */
    public static Work timed(ItemStack machine, double ticks) {
        return new Work(machine, null, 0, ticks, 0, null, FluidStack.EMPTY, List.of());
    }

    /** For a machine that doesn't use any power. */
    public static Work free(ItemStack machine, int tier, double ticks) {
        return new Work(machine, null, tier, ticks, 0, "", FluidStack.EMPTY, List.of());
    }

    /**
     * The same machine with upgrades in it.
     *
     * @param speed how many times as fast it is
     * @param power how many times the power it uses each tick. This also counts for the fluid it runs on
     */
    public Work with(double speed, double power) {
        double each = power / speed;
        FluidStack runs = fluid.isEmpty() ? fluid : new FluidStack(fluid.getFluid(), Math.max(1, (int) Math.round(fluid.getAmount() * each)));
        return new Work(machine, name, tier, ticks / speed, energy * each, unit, runs, build, upgraded);
    }

    /**
     * The same machine, but you work out yourself what its upgrades do. Use it if that depends on the recipe, or if the upgrades change each other. Their own
     * effects aren't used then.
     */
    public Work upgraded(Upgraded how) {
        return new Work(machine, name, tier, ticks, energy, unit, fluid, build, how);
    }

    /** Returns the machine with these upgrades in it, and how many of each. Only the time, the energy and the fluid are used. */
    @FunctionalInterface
    public interface Upgraded {
        Work with(Map<Upgrade, Integer> upgrades);
    }

    public Component title() {
        return name == null ? machine.getHoverName() : name;
    }

    /** An id for saving it. */
    public String id() {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(machine.getItem()) + "|" + tier;
    }

    /** Returns the machines for the recipes of a tab. */
    public interface Worker {
        /**
         * Every machine that can do this recipe. Return null if there's no fixed time, like for things done by hand. The planner won't guess a number then.
         *
         * @param recipe the object the tab was made with. For a page from another viewer it's the recipe that viewer has, or the page itself if it doesn't say
         */
        @Nullable List<Work> of(Object recipe, Page page);
    }
}
