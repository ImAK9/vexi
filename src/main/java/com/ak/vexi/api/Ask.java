package com.ak.vexi.api;

import com.ak.vexi.loader.Loader;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.TippedArrowItem;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

import java.util.function.Function;
import java.util.Map;
import java.util.Objects;

/**
 * What's being looked up: an item, a fluid or {@link Stuff}. A filled bucket counts as both the item and the fluid.
 *
 * @param stack empty if it's not an item
 * @param fluid Fluids.EMPTY if it's not a fluid
 * @param stuff null if it's not stuff
 */
public record Ask(ItemStack stack, Fluid fluid, @Nullable Stuff stuff) {
    /** What tells the stacks of an item apart, as mods said it with {@link AddItems#variants}. */
    static volatile Map<Item, Function<ItemStack, @Nullable Object>> variants = Map.of();

    public Ask(ItemStack stack, Fluid fluid) {
        this(stack, fluid, null);
    }

    /** An item, and the fluid inside if it's a bucket or tank. */
    public static Ask of(ItemStack stack) {
        ItemStack one = stack.copyWithCount(1);
        Fluid held = Fluids.EMPTY;
        try {
            held = Loader.held(one).getFluid();
        } catch (RuntimeException e) {
            // another mod's container that can not say: only the item, then
        }
        return new Ask(one, held);
    }

    public static Ask of(ItemLike item) {
        return of(new ItemStack(item));
    }

    public static Ask of(FluidStack fluid) {
        return new Ask(ItemStack.EMPTY, fluid.getFluid());
    }

    public static Ask of(Stuff stuff) {
        return new Ask(ItemStack.EMPTY, Fluids.EMPTY, stuff);
    }

    /** What's in a slot. shown is the item it's showing right now. */
    public static Ask of(Slot slot, ItemStack shown) {
        return slot.stuff() != null ? of(slot.stuff()) : slot.fluid().isEmpty() ? of(shown) : of(slot.fluid());
    }

    public boolean isEmpty() {
        return stack.isEmpty() && fluid.isSame(Fluids.EMPTY) && stuff == null;
    }

    /** What makes this stack different from others of the same item, or null. See {@link AddItems#variants}. */
    public static @Nullable Object variant(ItemStack stack) {
        var f = variants.get(stack.getItem());
        return f == null ? null : f.apply(stack);
    }

    /** Is this a different thing than a plain stack of the item? True for potions, false for a half charged drill. */
    public boolean strict() {
        return stack.getItem() instanceof PotionItem || stack.getItem() instanceof TippedArrowItem || stack.getItem() instanceof EnchantedBookItem || PotionUtils.getPotion(stack) != Potions.EMPTY || variant(stack) != null;
    }

    /** Does this stack match? A plain stack on either side matches every stack of that item. */
    public boolean is(ItemStack other) {
        if (!stack.is(other.getItem())) return false;
        if (Same.thing(stack, other)) return true;
        if (variants.containsKey(stack.getItem())) {   // what else is in it does not matter: its charge
            Object a = variant(stack), b = variant(other);
            return a == null || b == null || Objects.equals(a, b);
        }
        return !strict() && Same.plain(stack) || Same.plain(other);
    }

    /** Is it in this slot? */
    public boolean in(Slot slot) {
        if (slot.stuff() != null) return stuff != null && stuff.id().equals(slot.stuff().id());
        if (!slot.fluid().isEmpty()) return !fluid.isSame(Fluids.EMPTY) && fluid.isSame(slot.fluid().getFluid());
        if (stack.isEmpty()) return false;
        for (ItemStack s : slot.items()) if (is(s)) return true;
        return false;
    }

    /** Do both mean the same thing? */
    public boolean same(Ask other) {
        return fluid == other.fluid && Same.thing(stack, other.stack) && (stuff == null ? other.stuff == null : other.stuff != null && stuff.id().equals(other.stuff.id()));
    }
}
