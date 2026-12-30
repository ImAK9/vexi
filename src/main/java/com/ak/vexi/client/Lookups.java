package com.ak.vexi.client;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Known;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.client.Source;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.tree.Ways;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** What the sources find, for the trees. Public only for the bridge's tests. */
public final class Lookups {
    /** The so-manieth recipe of what was found, made again when it is needed. */
    public record Again(Source.Found found, int n) {}

    /** Other mods' recipes of one tab that a tree looks at for one thing: each is laid out for it. */
    private static final int MOST = 64;

    private Lookups() {}

    /** Gives a tree what was found to make a thing. Returns which of the viewer's own recipes are hidden. */
    public static Set<ResourceKey<Recipe<?>>> give(List<Source.Found> found, Thing thing, Known book, Ways.Taker to) {
        Set<ResourceKey<Recipe<?>>> hidden = new HashSet<>();
        for (Source.Found f : found) {
            hidden.addAll(f.hidden());
            if (Ways.isNone(f.id())) continue;
            ItemStack station = f.stations().isEmpty() ? ItemStack.EMPTY : f.stations().getFirst();
            if (station.isEmpty()) for (Kind<?> k : book.kinds()) if (k.id().equals(f.id())) station = k.stations().isEmpty() ? k.icon() : k.stations().getFirst();
            for (int i = 0; i < Math.min(MOST, f.count()); i++) try {
                int n = i;
                Source.Made made = f.recipe().apply(i);
                Page page = made == null ? null : made.contents();
                if (page != null) to.take(f.id(), f.title(), station, null, made.live() == null ? page : sure(page, thing), made.recipe(), new Again(f, n));
            } catch (RuntimeException | LinkageError e) {
                Viewer.LOG.error("A recipe of {} can not be in a tree", f.id(), e);
                break;   // the others would fail too
            }
        }
        return hidden;
    }

    /** Whether something always comes is often only drawn on such a page. So of several results only the first and what is asked for count. */
    private static Page sure(Page page, Thing thing) {
        List<Slot> slots = new ArrayList<>();
        boolean first = true;
        for (Slot s : page.slots()) {
            boolean out = s.role() == Slot.Role.OUT && !s.isEmpty();
            if (!out || first || thing.isMadeBy(s)) slots.add(s);
            first &= !out;
        }
        return new Page(page.width(), page.height(), slots, -1, 0, 0, null, List.of());
    }
}
