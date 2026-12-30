package com.ak.vexi.book;

import com.ak.vexi.api.Slot;
import com.ak.vexi.api.Stuff;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Every {@link Stuff} seen on a page, so that a tree read from its file finds it again. */
public final class Stuffs {
    private static final Map<ResourceLocation, Stuff> SEEN = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, ResourceLocation> KEYS = new ConcurrentHashMap<>();

    private Stuffs() {}

    /** The same object for the same id. */
    public static ResourceLocation key(ResourceLocation id) {
        return KEYS.computeIfAbsent(id, i -> i);
    }

    public static void see(Stuff stuff) {
        if (!(stuff instanceof Later)) SEEN.put(stuff.id(), stuff);
    }

    /** What was seen of it, if this one was only read from a file. */
    public static Stuff real(Stuff stuff) {
        return stuff instanceof Later ? SEEN.getOrDefault(stuff.id(), stuff) : stuff;
    }

    /** The one of this id, also before any page was read: it says what it is as soon as that is known. */
    public static Stuff of(ResourceLocation id) {
        return new Later(id);
    }

    private record Later(ResourceLocation id) implements Stuff {
        @Override
        public Component name() {
            Stuff s = SEEN.get(id);
            return s != null ? s.name() : Component.literal(id.toString());
        }

        @Override
        public Icon icon() {
            Stuff s = SEEN.get(id);
            return s != null ? s.icon() : new Icon.OfItem(new ItemStack(Items.BARRIER));
        }

        @Override
        public List<Component> tip() {
            Stuff s = SEEN.get(id);
            return s != null ? s.tip() : List.of();
        }

        @Override
        public String unit() {
            Stuff s = SEEN.get(id);
            return s != null ? s.unit() : "mB";
        }
    }

    /** What a slot is found by, if it holds neither item nor liquid. */
    static ResourceLocation key(Slot slot) {
        see(slot.stuff());
        return key(slot.stuff().id());
    }
}
