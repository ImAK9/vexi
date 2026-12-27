package com.ak.vexi.jei;

import com.ak.vexi.api.AddKindsEvent;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.book.Ask;
import com.ak.vexi.book.Book;
import com.ak.vexi.client.Source;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IFocusFactory;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.recipe.vanilla.IJeiBrewingRecipe;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IIngredientVisibility;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Asks JEI what it knows, only when someone looks something up: JEI has already sorted the recipes, so nothing is read twice.
 * What VEXI shows itself is left out; what mods add to the game's own tabs joins them, in VEXI's look where it can be told.
 */
final class JeiSource implements Source {
    /** The parts of JEI that are asked. */
    record Jei(IRecipeManager recipes, IIngredientManager ingredients, IIngredientVisibility visible, IFocusFactory focuses) {}

    /** VEXI has one page for all fuel. */
    private static final Set<IRecipeType<?>> FUEL = Set.of(RecipeTypes.SMELTING_FUEL, RecipeTypes.SMOKING_FUEL, RecipeTypes.BLASTING_FUEL);
    private @Nullable Jei jei;

    void ready(@Nullable Jei jei) {
        this.jei = jei;
        brewed = null;
    }

    // ---- the item list ----

    /** Without what JEI was told to hide, and with what it was told to add at the end. */
    @Override
    public List<ItemStack> items(List<ItemStack> all) {
        if (jei == null) return all;
        long from = System.nanoTime();
        Collection<ItemStack> theirs = jei.ingredients.getAllItemStacks();
        if (theirs.isEmpty()) return all;
        IIngredientHelper<ItemStack> helper = jei.ingredients.getIngredientHelper(VanillaTypes.ITEM_STACK);
        Set<Object> known = new HashSet<>(theirs.size() * 2), here = new HashSet<>(all.size() * 2);
        for (ItemStack s : theirs) known.add(helper.getUid(s, UidContext.Ingredient));
        List<ItemStack> list = new ArrayList<>(all.size());
        for (ItemStack s : all) {
            Object id = helper.getUid(s, UidContext.Ingredient);
            here.add(id);
            if (known.contains(id) && jei.visible.isIngredientVisible(VanillaTypes.ITEM_STACK, s)) list.add(s);
        }
        for (ItemStack s : theirs) if (here.add(helper.getUid(s, UidContext.Ingredient)) && jei.visible.isIngredientVisible(VanillaTypes.ITEM_STACK, s)) list.add(s.copyWithCount(1));
        Bridge.LOG.info("JEI's item list compared in {} ms: {} items, {} before", (System.nanoTime() - from) / 1_000_000, list.size(), all.size());
        return list;
    }

    // ---- what VEXI need not show ----

    /** Recipe types with a page here, as VEXI would only make a plain one of them; and other mods' furnaces and the like, for the game's own tabs. */
    void claim(AddKindsEvent event) {
        if (jei == null) return;
        jei.recipes.createRecipeCategoryLookup().includeHidden().get().forEach(c -> {   // hidden ones too, or VEXI would show what the pack hides
            Identifier id = c.getRecipeType().getUid();
            if (id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)) jei.recipes.createCraftingStationLookup(c.getRecipeType()).getItemStack().forEach(s -> event.addStations(id, s.getItem()));
            RecipeType<?> type = typeOf(c);
            if (type != null && !Identifier.DEFAULT_NAMESPACE.equals(BuiltInRegistries.RECIPE_TYPE.getKey(type).getNamespace())) event.claim(type);
        });
    }

    private <R> @Nullable RecipeType<?> typeOf(IRecipeCategory<R> category) {
        return jei.recipes.createRecipeLookup(category.getRecipeType()).includeHidden().get().findFirst().map(r -> r instanceof RecipeHolder<?> h ? h.value().getType() : r instanceof Recipe<?> p ? p.getType() : null)
                .filter(t -> BuiltInRegistries.RECIPE_TYPE.getKey(t) != null).orElse(null);
    }

    // ---- looking up ----

    @Override
    public List<Found> find(Ask ask, boolean uses, Book book) {
        if (jei == null) return List.of();
        List<IFocus<?>> focuses = new ArrayList<>();
        for (RecipeIngredientRole role : uses ? List.of(RecipeIngredientRole.INPUT, RecipeIngredientRole.CRAFTING_STATION) : List.of(RecipeIngredientRole.OUTPUT)) {
            if (!ask.stack().isEmpty()) focuses.add(jei.focuses.createFocus(role, VanillaTypes.ITEM_STACK, ask.stack()));
            if (!ask.fluid().isSame(Fluids.EMPTY)) focuses.add(jei.focuses.createFocus(role, NeoForgeTypes.FLUID_STACK, new FluidStack(ask.fluid(), FluidType.BUCKET_VOLUME)));
        }
        if (focuses.isEmpty()) return List.of();
        Set<Identifier> ours = new HashSet<>();
        book.kinds().forEach(k -> ours.add(k.id()));
        IFocusGroup group = jei.focuses.createFocusGroup(focuses);
        List<Found> all = new ArrayList<>(), last = new ArrayList<>();
        Set<IRecipeCategory<?>> visible = jei.recipes.createRecipeCategoryLookup().limitFocus(focuses).get().collect(Collectors.toSet());
        jei.recipes.createRecipeCategoryLookup().limitFocus(focuses).includeHidden().get().forEach(c -> {
            if (FUEL.contains(c.getRecipeType())) return;
            try {
                boolean known = ours.contains(c.getRecipeType().getUid());
                if (!known && !visible.contains(c)) return;
                Found f = known ? joined(c, visible.contains(c), book, focuses, group) : own(c, focuses, group);
                (c.getRecipeType().getUid().getNamespace().equals("jei") ? last : all).add(f);   // JEI's own pages, as the texts about an item, are no recipes
            } catch (RuntimeException | LinkageError e) {
                Bridge.LOG.error("The recipes of {} could not be looked up", c.getRecipeType().getUid(), e);
            }
        });
        all.addAll(last);
        return all;
    }

    /** A tab of its own, drawn by the mod it is from. */
    private <R> Found own(IRecipeCategory<R> category, List<IFocus<?>> focuses, IFocusGroup group) {
        List<R> recipes = jei.recipes.createRecipeLookup(category.getRecipeType()).limitFocus(focuses).get().toList();
        IDrawable icon = category.getIcon();
        List<ItemStack> stations = jei.recipes.createCraftingStationLookup(category.getRecipeType()).getItemStack().filter(s -> !s.isEmpty()).toList();
        return new Found(category.getRecipeType().getUid(), category.getTitle(), icon == null ? null : (g, x, y) -> icon.draw(g, x + (16 - icon.getWidth()) / 2, y + (16 - icon.getHeight()) / 2),
                stations, recipes.size(), i -> live(category, recipes.get(i), group), Set.of());
    }

    private <R> @Nullable Made live(IRecipeCategory<R> category, R recipe, IFocusGroup group) {
        return jei.recipes.createRecipeLayoutDrawable(category, recipe, group, (g, x, y, w, h) -> {}, 0).map(l -> Made.of(new JeiPage(l), l.getRect().getWidth(), l.getRect().getHeight())).orElse(null);
    }

    /** One of the game's own ways: only what VEXI does not have, and which of VEXI's are hidden in JEI. */
    private <R> Found joined(IRecipeCategory<R> category, boolean visible, Book book, List<IFocus<?>> focuses, IFocusGroup group) {
        IRecipeType<R> type = category.getRecipeType();
        List<R> seen = !visible ? List.of() : jei.recipes.createRecipeLookup(type).limitFocus(focuses).get().toList();
        Set<ResourceKey<Recipe<?>>> hidden = new HashSet<>();
        jei.recipes.createRecipeLookup(type).limitFocus(focuses).includeHidden().get().forEach(r -> {
            if (r instanceof RecipeHolder<?> h) hidden.add(h.id());
        });
        Set<Brew> brews = type.equals(RecipeTypes.BREWING) ? brews(book, type.getUid()) : Set.of();
        List<R> more = new ArrayList<>();
        for (R r : seen) {
            if (r instanceof RecipeHolder<?> h) {
                hidden.remove(h.id());
                if (book.has(h.id())) continue;
            }
            if (r instanceof IJeiBrewingRecipe b && known(b, brews)) continue;
            more.add(r);
        }
        return new Found(type.getUid(), category.getTitle(), null, List.of(), more.size(), i -> {
            R recipe = more.get(i);
            Page page = page(category, recipe);
            return page != null ? Made.of(page) : live(category, recipe, group);
        }, Set.copyOf(hidden));
    }

    private @Nullable Book brewed;
    private Set<Brew> brews = Set.of();

    /** What is brewed from what with what, to tell whether VEXI has it: these recipes have no names. */
    private record Brew(Object from, Object with, Object to) {}

    /** All of the book's, as one of JEI's may be for many ingredients at once. Kept until there is a new book. */
    private Set<Brew> brews(Book book, Identifier id) {
        if (brewed == book) return brews;
        Set<Brew> all = new HashSet<>();
        for (var kind : book.kinds()) if (kind.id().equals(id)) for (Book.Tab t : book.all(kind)) for (int r : t.recipes()) {
            Page p = book.page(r);
            if (p == null || p.slots().size() != 3) continue;
            List<Slot> s = p.slots();
            all.add(new Brew(uid(s.get(0).items().getFirst()), uid(s.get(1).items().getFirst()), uid(s.get(2).items().getFirst())));
        }
        brewed = book;
        return brews = all;
    }

    private boolean known(IJeiBrewingRecipe b, Set<Brew> brews) {
        for (ItemStack from : b.getPotionInputs()) for (ItemStack with : b.getIngredients()) if (!brews.contains(new Brew(uid(from), uid(with), uid(b.getPotionOutput())))) return false;
        return true;
    }

    private Object uid(ItemStack stack) {
        return jei.ingredients.getIngredientHelper(VanillaTypes.ITEM_STACK).getUid(stack, UidContext.Recipe);
    }

    /** A recipe of the game's own kinds in VEXI's look, or null if it holds more than such a page can show: then JEI draws it. */
    private <R> @Nullable Page page(IRecipeCategory<R> category, R recipe) {
        IRecipeSlotsView view = jei.recipes.createRecipeLayoutDrawable(category, recipe, jei.focuses.getEmptyFocusGroup()).map(l -> l.getRecipeSlotsView()).orElse(null);
        return view == null ? null : page(category.getRecipeType(), view);
    }

    static @Nullable Page page(IRecipeType<?> type, IRecipeSlotsView view) {
        if (!type.equals(RecipeTypes.CRAFTING) && !type.equals(RecipeTypes.STONECUTTING) && !type.equals(RecipeTypes.SMITHING)) return null;   // the others say more: a time, a chance
        List<Slot> in = new ArrayList<>();
        Slot out = null;
        for (IRecipeSlotView s : view.getSlotViews()) {
            List<ItemStack> items = s.getItemStacks().filter(i -> !i.isEmpty()).toList();
            if (items.isEmpty() && !s.isEmpty()) return null;   // something that is no item
            switch (s.getRole()) {
                case INPUT -> in.add(Slot.items(Slot.Role.IN, items));
                case OUTPUT -> {
                    if (out != null) return null;
                    out = Slot.items(Slot.Role.OUT, items);
                }
                default -> {
                    return null;
                }
            }
        }
        if (out == null || out.isEmpty()) return null;
        if (type.equals(RecipeTypes.CRAFTING)) return in.size() == 9 ? Page.grid(in, 3, out, null) : null;
        return type.equals(RecipeTypes.STONECUTTING) ? in.size() == 1 ? Page.flow(in, List.of(out), 0, List.of()) : null : in.size() == 3 ? Page.row(in, out) : null;
    }
}
