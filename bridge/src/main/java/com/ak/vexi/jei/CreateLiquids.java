package com.ak.vexi.jei;

import java.util.Collection;
import java.util.List;

/** Create for 1.20.1 tells JEI that the liquids its machines take come out of them. Its recipes know better, and it draws what goes in first. */
final class CreateLiquids {
    static final String CREATE = "com.simibubi.create.";

    private CreateLiquids() {}

    /** How many of the liquids on a page go in, whatever the page says: 0 for all other mods. */
    static int in(Object recipe, String mod) {
        Class<?> c = recipe.getClass();
        while (c != null && !c.getName().startsWith(mod)) c = c.getSuperclass();
        if (c == null) return 0;
        try {
            return recipe.getClass().getMethod("getFluidIngredients").invoke(recipe) instanceof Collection<?> all ? all.size() : 0;
        } catch (ReflectiveOperationException | LinkageError e) {
            return in(recipe, c);
        }
    }

    /** Recipes of several steps never give a liquid. */
    private static int in(Object recipe, Class<?> c) {
        try {
            return c.getMethod("getSequence").invoke(recipe) instanceof List<?> ? Integer.MAX_VALUE : 0;
        } catch (ReflectiveOperationException | LinkageError e) {
            return 0;
        }
    }
}
