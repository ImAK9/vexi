package com.ak.vexi.client;

import com.ak.vexi.Viewer;
import com.ak.vexi.tree.Pool;
import com.ak.vexi.tree.Thing;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Map;

/** What Applied Energistics' terminals show, theirs and those other mods make of them. Asked by name, so that the viewer needs nothing of that mod. */
final class Terminals {
    /** What is read there. */
    private record Names(Class<?> menu, Method repo, Method entries, Method what, Method stored, Class<?> item, Method stack, Class<?> liquid, Method fluid) {}

    private static final @Nullable Names NAMES = names();

    private Terminals() {}

    private static @Nullable Names names() {
        Class<?> menu;
        try {
            menu = Class.forName("appeng.menu.me.common.MEStorageMenu");
        } catch (ClassNotFoundException | LinkageError e) {
            return null;   // not there
        }
        try {
            Class<?> entry = Class.forName("appeng.menu.me.common.GridInventoryEntry"), item = Class.forName("appeng.api.stacks.AEItemKey"), liquid = Class.forName("appeng.api.stacks.AEFluidKey");
            return new Names(menu, menu.getMethod("getClientRepo"), Class.forName("appeng.menu.me.common.IClientRepo").getMethod("getAllEntries"), entry.getMethod("getWhat"), entry.getMethod("getStoredAmount"),
                    item, item.getMethod("toStack"), liquid, liquid.getMethod("getFluid"));
        } catch (ReflectiveOperationException | LinkageError e) {
            Viewer.LOG.warn("Applied Energistics has changed: what its terminals hold is not counted", e);
            return null;
        }
    }

    static boolean isOne(AbstractContainerMenu menu) {
        return NAMES != null && NAMES.menu.isInstance(menu);
    }

    /** null while it shows nothing, as before the server has said what there is. */
    static @Nullable Map<Thing, Long> look(AbstractContainerMenu menu) {
        try {
            Object repo = NAMES.repo.invoke(menu);
            return repo == null ? null : read((Iterable<?>) NAMES.entries.invoke(repo));
        } catch (ReflectiveOperationException e) {
            Viewer.LOG.error("A terminal could not be read", e);
            return null;
        }
    }

    static @Nullable Map<Thing, Long> read(Iterable<?> entries) throws ReflectiveOperationException {
        Pool in = new Pool();
        for (Object e : entries) {
            Object what = NAMES.what.invoke(e);
            long n = (long) NAMES.stored.invoke(e);   // 0 for what can only be ordered
            if (NAMES.item.isInstance(what)) in.add(Thing.of((ItemStack) NAMES.stack.invoke(what)), n);
            else if (NAMES.liquid.isInstance(what)) in.add(Thing.of((Fluid) NAMES.fluid.invoke(what)), n);
        }
        Map<Thing, Long> all = in.rest();
        return all.isEmpty() ? null : all;
    }
}
