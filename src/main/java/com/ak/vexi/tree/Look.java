package com.ak.vexi.tree;

import net.minecraft.world.item.crafting.RecipeHolder;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Looks into other mods' objects by name: a method that takes nothing, or a field. */
public final class Look {
    private record Name(Class<?> of, String name) {}

    private static final Map<Name, Optional<AccessibleObject>> KNOWN = new ConcurrentHashMap<>();

    private Look() {}

    /** path: a name, or several with dots between. Null if there is none, or nothing in it. */
    public static @Nullable Object get(@Nullable Object of, String path) {
        Object now = of instanceof RecipeHolder<?> h ? h.value() : of;
        for (String name : path.split("\\.")) {
            if (now == null) return null;
            AccessibleObject found = KNOWN.computeIfAbsent(new Name(now.getClass(), name), Look::find).orElse(null);
            try {
                now = found instanceof Method m ? m.invoke(now) : found instanceof Field f ? f.get(now) : null;
            } catch (IllegalAccessException | InvocationTargetException e) {
                throw new IllegalStateException(path + " of " + of.getClass().getName() + " can not be asked", e);
            }
        }
        return now;
    }

    /** NaN if it is no number. */
    public static double number(@Nullable Object of, String path) {
        return get(of, path) instanceof Number n ? n.doubleValue() : Double.NaN;
    }

    private static Optional<AccessibleObject> find(Name n) {
        for (Class<?> c = n.of; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(n.name);
                if (m.getReturnType() != void.class && m.trySetAccessible()) return Optional.of(m);
            } catch (NoSuchMethodException none) { /* a field, or further up */ }
            try {
                Field f = c.getDeclaredField(n.name);
                if (f.trySetAccessible()) return Optional.of(f);
            } catch (NoSuchFieldException none) { /* further up */ }
        }
        try {
            Method m = n.of.getMethod(n.name);   // one an interface brings
            if (m.getReturnType() != void.class && m.trySetAccessible()) return Optional.of(m);
        } catch (NoSuchMethodException none) { /* nothing */ }
        return Optional.empty();
    }
}
