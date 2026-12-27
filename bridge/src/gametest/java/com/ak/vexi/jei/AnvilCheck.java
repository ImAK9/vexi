package com.ak.vexi.jei;

import com.mojang.logging.LogUtils;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.advanced.ISimpleRecipeManagerPlugin;
import mezz.jei.api.recipe.vanilla.IJeiAnvilRecipe;
import mezz.jei.api.recipe.vanilla.IVanillaRecipeFactory;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.library.plugins.vanilla.anvil.AnvilRecipeMaker;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** The stand-in works out an anvil's recipes when they are asked for: the same must come out as when JEI works out all of them. */
final class AnvilCheck {
    private static final Logger LOG = LogUtils.getLogger();

    private AnvilCheck() {}

    /** Null with the real JEI, which has no such thing. */
    @SuppressWarnings("unchecked")
    static @Nullable ISimpleRecipeManagerPlugin<IJeiAnvilRecipe> asked(IVanillaRecipeFactory factory, IIngredientManager items, ContextMap context, AnvilMenu menu) {
        try {
            return (ISimpleRecipeManagerPlugin<IJeiAnvilRecipe>) AnvilRecipeMaker.class.getMethod("asked", IVanillaRecipeFactory.class, IIngredientManager.class, ContextMap.class, Supplier.class).invoke(null, factory, items, context, (Supplier<AnvilMenu>) () -> menu);
        } catch (NoSuchMethodException e) {
            return null;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Looks up about this many things, evenly from all that occur, and says what is wrong; empty if all is right. */
    static String compare(IVanillaRecipeFactory factory, IIngredientManager items, ContextMap context, AnvilMenu menu, int most) {
        ISimpleRecipeManagerPlugin<IJeiAnvilRecipe> asked = asked(factory, items, context, menu);
        if (asked == null) return "";
        IIngredientHelper<ItemStack> helper = items.getIngredientHelper(VanillaTypes.ITEM_STACK);
        long began = System.nanoTime();
        List<IJeiAnvilRecipe> all = AnvilRecipeMaker.getAnvilRecipes(factory, items, context, menu);
        LOG.info("PACK anvil: all {} at once took {} ms", all.size(), (System.nanoTime() - began) / 1_000_000);
        Map<Object, ItemStack> things = new LinkedHashMap<>();
        Map<Object, Set<Object>> in = new HashMap<>(), out = new HashMap<>();
        for (IJeiAnvilRecipe r : all) {
            Object name = name(helper, r);
            for (List<ItemStack> list : List.of(r.getLeftInputs(), r.getRightInputs())) for (ItemStack s : list) note(helper, s, name, things, in);
            for (ItemStack s : r.getOutputs()) note(helper, s, name, things, out);
        }
        Map<Object, ItemStack> list = new LinkedHashMap<>();
        for (ItemStack s : items.getAllItemStacks()) list.put(helper.getUid(s, UidContext.Recipe), s);   // most are in no recipe
        things.keySet().removeAll(list.keySet());   // what is left only comes out of the anvil: mostly books that hold two things
        LOG.info("PACK anvil: sorted for the comparison after {} ms", (System.nanoTime() - began) / 1_000_000);
        List<Map.Entry<Object, ItemStack>> look = new ArrayList<>();
        some(list, most, look);
        some(things, most / 4, look);
        long worst = 0, first = 0;
        ItemStack slow = ItemStack.EMPTY;
        for (int i = 0; i < look.size(); i++) {
            var thing = items.createTypedIngredient(VanillaTypes.ITEM_STACK, look.get(i).getValue(), true).orElseThrow();
            long from = System.nanoTime();
            List<IJeiAnvilRecipe> uses = asked.getRecipesForInput(thing), makes = asked.getRecipesForOutput(thing);
            long took = System.nanoTime() - from;
            if (i == 0) first = took;
            else if (took > worst) {
                worst = took;
                slow = look.get(i).getValue();
            }
            if (took > 100_000_000) LOG.info("PACK anvil: slow, {} ms for {} with {} uses", took / 1_000_000, look.get(i).getKey(), uses.size());
            for (boolean use : new boolean[]{true, false}) {
                Set<Object> now = new HashSet<>();
                (use ? uses : makes).forEach(r -> now.add(name(helper, r)));
                Set<Object> right = (use ? in : out).getOrDefault(look.get(i).getKey(), Set.of());
                if (!now.equals(right)) return (use ? "uses of " : "ways to make ") + look.get(i).getValue() + ": " + now.size() + " and not " + right.size() + ", such as " + now.stream().filter(n -> !right.contains(n)).findFirst() + " and " + right.stream().filter(n -> !now.contains(n)).findFirst();
                if (now.size() != (use ? uses : makes).size()) return look.get(i).getValue() + " has one twice";
            }
        }
        long from = System.nanoTime();
        int self = asked.getAllRecipes().size();
        LOG.info("PACK anvil: {} recipes, {} of {} things looked up, all the same; the first took {} ms, the slowest after it {} ms: {}; the anvil itself {} recipes in {} ms", all.size(), look.size(), list.size() + things.size(), first / 1_000_000F, worst / 1_000_000F, slow, self, (System.nanoTime() - from) / 1_000_000F);
        return "";
    }

    private static void some(Map<Object, ItemStack> of, int most, List<Map.Entry<Object, ItemStack>> to) {
        List<Map.Entry<Object, ItemStack>> all = new ArrayList<>(of.entrySet());
        for (int i = 0; i < all.size(); i += Math.max(1, all.size() / most)) to.add(all.get(i));
    }

    private static void note(IIngredientHelper<ItemStack> helper, ItemStack s, Object name, Map<Object, ItemStack> things, Map<Object, Set<Object>> to) {
        Object uid = helper.getUid(s, UidContext.Recipe);
        things.putIfAbsent(uid, s);
        to.computeIfAbsent(uid, k -> new HashSet<>()).add(name);
    }

    /** With the damage only for repairs: JEI lends every stack out for a second, and some mod in the pack damages one of them. Not all components, as some mods' are never equal to themselves worked out again. */
    private static Object name(IIngredientHelper<ItemStack> helper, IJeiAnvilRecipe r) {
        List<Object> name = new ArrayList<>();
        for (List<ItemStack> list : List.of(r.getLeftInputs(), r.getRightInputs(), r.getOutputs())) name.add(list.stream().map(s -> List.of(helper.getUid(s, UidContext.Recipe), s.getCount(), r.getUid() == null ? 0 : s.getDamageValue(), EnchantmentHelper.getEnchantmentsForCrafting(s))).toList());
        return name;
    }
}
