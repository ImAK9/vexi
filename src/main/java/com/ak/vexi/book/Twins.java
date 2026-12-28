package com.ak.vexi.book;

import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Recipes two mods both add, as iron from any iron dust: nobody can tell them apart, so one is shown. */
final class Twins {
    /** Which of them is shown: the game's own, else always the same one. */
    static final Comparator<ResourceLocation> FIRST = Comparator.<ResourceLocation>comparingInt(i -> i.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE) ? 0 : 1).thenComparing(ResourceLocation::toString);

    private Twins() {}

    /** The same for pages that are the same; others mostly differ. */
    static int hash(Page p) {
        int hash = p.ticks() * 31 + p.slots().size();
        for (Slot s : p.slots()) {
            hash = hash * 31 + s.x() * 31 + s.y();
            hash = hash * 31 + s.items().size();
            if (!s.items().isEmpty()) hash = hash * 31 + System.identityHashCode(s.items().getFirst().getItem());
            if (!s.fluid().isEmpty()) hash = hash * 31 + System.identityHashCode(s.fluid().getFluid());
        }
        return hash;
    }

    static boolean same(Page a, Page b) {
        if (a.width() != b.width() || a.height() != b.height() || a.arrowX() != b.arrowX() || a.arrowY() != b.arrowY() || a.ticks() != b.ticks() || a.slots().size() != b.slots().size()
                || !Objects.equals(a.arrowNote(), b.arrowNote()) || !a.lines().equals(b.lines()) || !a.extra().equals(b.extra())) return false;
        for (int i = 0; i < a.slots().size(); i++) if (!same(a.slots().get(i), b.slots().get(i))) return false;
        return true;
    }

    private static boolean same(Slot a, Slot b) {
        return a.x() == b.x() && a.y() == b.y() && a.role() == b.role() && a.amount() == b.amount() && a.big() == b.big() && a.instead() == b.instead() && a.bare() == b.bare()
                && Objects.equals(a.mark(), b.mark()) && Objects.equals(a.note(), b.note()) && Objects.equals(a.stuff(), b.stuff()) && a.fluid().getFluid() == b.fluid().getFluid() && a.fluid().getAmount() == b.fluid().getAmount() && same(a.items(), b.items());
    }

    private static boolean same(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        return true;
    }
}
