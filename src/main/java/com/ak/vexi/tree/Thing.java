package com.ak.vexi.tree;

import com.ak.vexi.api.Slot;
import com.ak.vexi.api.Stuff;
import com.ak.vexi.book.Stuffs;
import com.ak.vexi.api.Ask;
import com.ak.vexi.loader.Loader;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

/** An item, a liquid or {@link Stuff} without an amount, to be told apart in a map. An item without anything of its own stands for all of that item, as in {@link Ask}. */
public final class Thing {
    /** Empty for a liquid. Never changed. */
    public final ItemStack stack;
    public final Fluid fluid;
    /** Neither: a gas, mana. Else null. */
    public final @Nullable Stuff stuff;
    private final int hash;

    private Thing(ItemStack stack, Fluid fluid, @Nullable Stuff stuff) {
        this.stack = stack;
        this.fluid = fluid;
        this.stuff = stuff;
        hash = stuff != null ? stuff.id().hashCode() : stack.isEmpty() ? System.identityHashCode(fluid) : ItemStack.hashItemAndComponents(stack);
    }

    /** Wear does not matter: a worn pickaxe is made like a new one. */
    public static Thing of(ItemStack stack) {
        ItemStack one = stack.copyWithCount(1);
        if (one.isDamaged()) one.setDamageValue(0);
        return new Thing(one, Fluids.EMPTY, null);
    }

    public static Thing of(Fluid fluid) {
        return new Thing(ItemStack.EMPTY, fluid, null);
    }

    public static Thing of(Stuff stuff) {
        return new Thing(ItemStack.EMPTY, Fluids.EMPTY, stuff);
    }

    /** What is looked up: a bucket stays a bucket. */
    public static Thing of(Ask ask) {
        return ask.stuff() != null ? of(ask.stuff()) : ask.stack().isEmpty() ? of(ask.fluid()) : of(ask.stack());
    }

    /** Whether it is measured, not counted: a liquid, or stuff. */
    public boolean isFluid() {
        return stack.isEmpty();
    }

    /** For looking up: only the item, not what is in a bucket. */
    public Ask ask() {
        return new Ask(stack, fluid, stuff);
    }

    /** Its item or liquid. */
    Object base() {
        return stuff != null ? Stuffs.key(stuff.id()) : isFluid() ? fluid : stack.getItem();
    }

    /** Whether the other does for it. */
    boolean takes(Thing other) {
        return equals(other) || !isFluid() && !other.isFluid() && stack.is(other.stack.getItem()) && (Ask.variant(stack) != null && ask().is(other.stack)) || !isFluid() && !other.isFluid() && stack.is(other.stack.getItem()) && stack.getComponentsPatch().isEmpty() && !ask().strict() && !other.ask().strict();
    }

    /** Whether a recipe that makes the other makes it. */
    boolean madeAs(Thing other) {
        return isFluid() || other.isFluid() ? equals(other) : ask().is(other.stack);
    }

    /** Whether it comes out of this slot. */
    public boolean isMadeBy(Slot slot) {
        return madeAs(slot.stuff() != null ? of(slot.stuff()) : slot.fluid().isEmpty() ? of(slot.items().getFirst()) : of(slot.fluid().getFluid()));
    }

    public Identifier id() {
        return stuff != null ? stuff.id() : isFluid() ? BuiltInRegistries.FLUID.getKey(fluid) : BuiltInRegistries.ITEM.getKey(stack.getItem());
    }

    public Component name() {
        return plain(stuff != null ? stuff.name() : isFluid() ? Loader.name(fluid) : stack.getHoverName());
    }

    /** Without colours of its own: names are often bright, made for dark tooltips, and can not be read on the light windows. */
    public static Component plain(Component text) {
        if (text.visitUnbounded((style, part) -> style.getColor() == null && part.indexOf('\u00a7') < 0 ? Optional.empty() : Optional.of(part), Style.EMPTY).isEmpty()) return text;
        MutableComponent out = Component.empty();
        text.visitUnbounded((style, part) -> {
            out.append(Component.literal(part.replaceAll("\u00a7[0-9a-fA-F]", "")).withStyle(style.withColor((TextColor) null)));
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    /** What stands behind an amount of it. */
    public String unit() {
        return stuff != null ? stuff.unit() : isFluid() ? "mB" : "";
    }

    /** As a slot with nothing said about how much. */
    public Slot slot() {
        if (stuff != null) return Slot.stuff(Slot.Role.SHOWN, stuff, 1).marked(Component.empty(), null);
        return isFluid() ? Slot.fluid(Slot.Role.SHOWN, new FluidStack(fluid, 1)).marked(Component.empty(), null) : Slot.item(Slot.Role.SHOWN, stack);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Thing t && fluid == t.fluid && hash == t.hash && (stuff == null ? t.stuff == null : t.stuff != null && stuff.id().equals(t.stuff.id())) && ItemStack.isSameItemSameComponents(stack, t.stack);
    }

    @Override
    public int hashCode() {
        return hash;
    }

    @Override
    public String toString() {
        return id().toString();
    }
}
