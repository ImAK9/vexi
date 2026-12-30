package com.ak.vexi.jei;

import com.ak.vexi.api.client.DrawnStuff;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.ingredients.rendering.IIngredientRenderContext;
import mezz.jei.api.runtime.IIngredientManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** What only JEI and its mod know, a gas for one, as VEXI counts it. */
final class JeiStuff<T> implements DrawnStuff {
    private static final Map<Class<?>, Optional<Method>> AMOUNTS = new HashMap<>();

    final IIngredientType<T> type;
    final T thing;
    private final IIngredientRenderer<T> renderer;
    private final ResourceLocation id;
    private final Component name;
    /** How much of it there is here, or -1 if that can not be told. */
    final long amount;

    private JeiStuff(IIngredientType<T> type, T thing, IIngredientHelper<T> helper, IIngredientRenderer<T> renderer) {
        this.type = type;
        this.renderer = renderer;
        this.thing = helper.normalizeIngredient(thing);
        ResourceLocation own = helper.getResourceLocation(thing);
        id = own.withPrefix(kind(type.getUid()) + "/");
        name = Component.literal(helper.getDisplayName(thing));
        long said = helper.getAmount(thing);
        amount = said >= 0 ? said : amount(thing);
    }

    /** Null if its mod can not say what it is. */
    static <T> @Nullable JeiStuff<T> of(IIngredientManager all, IIngredientType<T> type, T thing) {
        try {
            return new JeiStuff<>(type, thing, all.getIngredientHelper(type), all.getIngredientRenderer(type));
        } catch (RuntimeException | LinkageError e) {
            Bridge.LOG.debug("{} can not be counted", type.getUid(), e);
            return null;
        }
    }

    static <T> @Nullable JeiStuff<T> of(IIngredientManager all, ITypedIngredient<T> thing) {
        return of(all, thing.getType(), thing.getIngredient());
    }

    /** "chemical" of "mekanism.api.chemical.ChemicalStack": two kinds may have things of the same id. */
    static String kind(String uid) {
        String last = uid.substring(Math.max(uid.lastIndexOf('.'), Math.max(uid.lastIndexOf(':'), uid.lastIndexOf('/'))) + 1).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
        return last.length() > 5 && last.endsWith("stack") ? last.substring(0, last.length() - 5) : last;
    }

    /** Most mods' stacks say it themselves, though not to JEI. */
    static long amount(Object thing) {
        Method m = AMOUNTS.computeIfAbsent(thing.getClass(), c -> {
            for (String n : List.of("getAmount", "amount")) {
                try {
                    Method found = c.getMethod(n);
                    if ((found.getReturnType() == long.class || found.getReturnType() == int.class) && found.trySetAccessible()) return Optional.of(found);
                } catch (NoSuchMethodException none) { /* the next */ }
            }
            return Optional.empty();
        }).orElse(null);
        try {
            return m == null ? -1 : ((Number) m.invoke(thing)).longValue();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return -1;
        }
    }

    @Override
    public ResourceLocation id() {
        return id;
    }

    @Override
    public Component name() {
        return name;
    }

    @Override
    public String unit() {
        return amount < 0 ? "" : "mB";
    }

    @Override
    public void draw(GuiGraphics g, int x, int y) {
        renderer.render(g, thing, x, y, IIngredientRenderContext.INGREDIENT);
    }
}
