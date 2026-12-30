package com.ak.vexi.api;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * An upgrade that goes into a machine, for the factory planner. Players pick how many they put in where they pick the machine. See
 * {@link AddRecipes#addUpgrades}.
 *
 * @param item   the upgrade
 * @param most   how many of it fit into one machine
 * @param place  upgrades with the same place take turns, only one kind fits. Null if it goes in next to all others
 * @param effect what it does to the machine
 */
public record Upgrade(ItemStack item, int most, @Nullable String place, Effect effect) {
    public Upgrade {
        if (item.isEmpty() || most < 1) throw new IllegalArgumentException("An upgrade needs an item and at least one that fits");
    }

    /** What an upgrade does to a machine. */
    @FunctionalInterface
    public interface Effect {
        /**
         * Returns the machine with this many of the upgrade in it. Several kinds of upgrades run one after the other. Only the time, the energy and the fluid
         * are used, the machine itself stays the same. {@link Work#with} does the maths for you.
         *
         * @param count how many are in the machine, at least 1
         */
        Work with(Work work, int count);
    }

    /** For your own formula. */
    public static Upgrade of(ItemLike item, int most, Effect effect) {
        return new Upgrade(new ItemStack(item), most, null, effect);
    }

    /** For machines that work out themselves what their upgrades do, see {@link Work#upgraded(Work.Upgraded)}. */
    public static Upgrade of(ItemLike item, int most) {
        return of(item, most, (work, count) -> work);
    }

    /** The same upgrade, but only one kind with this place fits into a machine. The name can be anything. */
    public Upgrade in(String place) {
        return new Upgrade(item, most, place, effect);
    }

    /**
     * An upgrade that multiplies: every one you add helps by the same factor. For example, 8 of them make it 10 times as fast.
     *
     * @param speed how many times as fast it is with all of them in, 1 if it doesn't change
     * @param power how many times the power it uses each tick with all of them in, 1 if it doesn't change
     */
    public static Upgrade of(ItemLike item, int most, double speed, double power) {
        return of(item, most, (work, count) -> work.with(Math.pow(speed, count / (double) most), Math.pow(power, count / (double) most)));
    }

    /** The same, but every one you add gives the same amount. For example, each one adds 50% speed: with 4 of them the speed is 3. */
    public static Upgrade even(ItemLike item, int most, double speed, double power) {
        return of(item, most, (work, count) -> work.with(1 + (speed - 1) * count / most, 1 + (power - 1) * count / most));
    }

    /**
     * The upgrades of one machine.
     *
     * @param slots how many fit in total, or 0 if only each one's own limit counts
     */
    public record Slots(int slots, List<Upgrade> upgrades) {
        public Slots {
            upgrades = List.copyOf(upgrades);
        }
    }
}
