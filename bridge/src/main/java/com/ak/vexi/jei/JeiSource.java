package com.ak.vexi.jei;

import com.ak.vexi.api.AddRecipes;
import com.ak.vexi.api.Area;
import com.ak.vexi.api.Ask;
import com.ak.vexi.api.Known;
import com.ak.vexi.api.Stuff;
import com.ak.vexi.api.client.Filler;
import com.ak.vexi.api.client.Source;
import com.ak.vexi.api.client.Vexi;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.ingredients.rendering.IIngredientRenderContext;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IFocusFactory;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferManager;
import mezz.jei.api.recipe.vanilla.IJeiBrewingRecipe;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IIngredientVisibility;
import mezz.jei.api.runtime.IRecipesGui;
import mezz.jei.api.runtime.IScreenHelper;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.function.Supplier;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Asks JEI what it knows, only when someone looks something up: JEI has already sorted the recipes, so nothing is read twice.
 * What VEXI shows itself is left out; what mods add to the game's own tabs joins them, in VEXI's look where it can be told.
 */
final class JeiSource implements Source {
    /** The parts of JEI that are asked. */
    record Jei(IRecipeManager recipes, IIngredientManager ingredients, IIngredientVisibility visible, IFocusFactory focuses, IRecipeTransferManager transfers, IScreenHelper screens) {}

    /** So many of VEXI's recipes are remembered as JEI has them. */
    private static final int KEEP = 64;
    private final Supplier<@Nullable Player> player;
    private @Nullable Jei jei;
    private @Nullable JeiScreens screens;

    JeiSource(Supplier<@Nullable Player> player) {
        this.player = player;
    }

    void ready(@Nullable Jei jei) {
        this.jei = jei;
        screens = jei == null ? null : new JeiScreens(jei.screens, jei.ingredients);
        brewed = null;
        stuffs = null;
        astray = false;
        forget();
    }

    /** A mod's plugin answers with a tab that is not there. */
    private boolean astray;

    private void forget() {
        views.clear();
        twins.clear();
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

    /** What VEXI calls the tab: the game's name for its recipes, where JEI has one of its own. */
    static ResourceLocation name(RecipeType<?> type) {
        if (type.equals(RecipeTypes.SMELTING)) return new ResourceLocation("smelting");
        return type.equals(RecipeTypes.CAMPFIRE_COOKING) ? new ResourceLocation("campfire_cooking") : type.getUid();
    }

    /** Recipe types with a page here, as VEXI would only make a plain one of them; and other mods' furnaces and the like, for the game's own tabs. */
    void claim(AddRecipes event) {
        if (jei == null) return;
        jei.recipes.createRecipeCategoryLookup().includeHidden().get().forEach(c -> {   // hidden ones too, or VEXI would show what the pack hides
            ResourceLocation id = name(c.getRecipeType());
            if (id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE)) jei.recipes.createRecipeCatalystLookup(c.getRecipeType()).getItemStack().forEach(s -> event.addStations(id, s.getItem()));
            var type = typeOf(c);
            if (type != null && !ResourceLocation.DEFAULT_NAMESPACE.equals(BuiltInRegistries.RECIPE_TYPE.getKey(type).getNamespace())) event.claim(type);
            // a tab may start with other recipes than its own, as uncrafting does with the crafting table's
            else if (type != null && !id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE)) BuiltInRegistries.RECIPE_TYPE.getOptional(id).ifPresent(event::claim);
        });
    }

    private <R> net.minecraft.world.item.crafting.@Nullable RecipeType<?> typeOf(IRecipeCategory<R> category) {
        return jei.recipes.createRecipeLookup(category.getRecipeType()).includeHidden().get().findFirst().map(r -> r instanceof Recipe<?> p ? p.getType() : null)
                .filter(t -> BuiltInRegistries.RECIPE_TYPE.getKey(t) != null).orElse(null);
    }

    // ---- looking up ----

    @Override
    public List<Found> find(Ask ask, boolean uses, Known book) {
        if (jei == null) return List.of();
        List<IFocus<?>> focuses = new ArrayList<>();
        for (RecipeIngredientRole role : roles(uses)) {
            if (!ask.stack().isEmpty()) focuses.add(jei.focuses.createFocus(role, VanillaTypes.ITEM_STACK, ask.stack()));
            JeiStuff<?> own = ask.stuff() == null ? null : stuff(ask.stuff());
            if (own != null) focuses.add(focus(role, own));
            if (!ask.fluid().isSame(Fluids.EMPTY)) focuses.add(jei.focuses.createFocus(role, Liquids.TYPE, Liquids.theirs(new FluidStack(ask.fluid(), Liquids.BUCKET))));
        }
        return focuses.isEmpty() ? List.of() : find(focuses, book);
    }

    private <T> IFocus<T> focus(RecipeIngredientRole role, JeiStuff<T> stuff) {
        return jei.focuses.createFocus(role, stuff.type, stuff.thing);
    }

    /** All that JEI knows and that is neither item nor liquid, once a tree from a file asks for one. */
    private @Nullable Map<ResourceLocation, JeiStuff<?>> stuffs;

    private @Nullable JeiStuff<?> stuff(Stuff asked) {
        if (asked instanceof JeiStuff<?> own) return own;
        if (stuffs == null) {
            stuffs = new HashMap<>();
            for (IIngredientType<?> type : jei.ingredients.getRegisteredIngredientTypes()) if (type != VanillaTypes.ITEM_STACK && type != Liquids.TYPE) all(type);
        }
        return stuffs.get(asked.id());
    }

    private <T> void all(IIngredientType<T> type) {
        for (T thing : jei.ingredients.getAllIngredients(type)) {
            JeiStuff<T> s = JeiStuff.of(jei.ingredients, type, thing);
            if (s != null) stuffs.put(s.id(), s);
        }
    }

    /** VEXI has its own pages for the composter, JEI's say the same. */
    private static boolean composts(RecipeType<?> type, Set<ResourceLocation> ours) {
        return type.equals(RecipeTypes.COMPOSTING) && ours.contains(type.getUid());
    }

    private static List<RecipeIngredientRole> roles(boolean uses) {
        return uses ? List.of(RecipeIngredientRole.INPUT, RecipeIngredientRole.CATALYST) : List.of(RecipeIngredientRole.OUTPUT);
    }

    private List<Found> find(List<IFocus<?>> focuses, Known book) {
        forget();   // JEI may have been given more since
        Set<ResourceLocation> ours = new HashSet<>();
        book.kinds().forEach(k -> ours.add(k.id()));
        IFocusGroup group = jei.focuses.createFocusGroup(focuses);
        List<Found> all = new ArrayList<>(), last = new ArrayList<>();
        Set<IRecipeCategory<?>> visible = Set.copyOf(tabs(focuses, false));
        tabs(focuses, true).forEach(c -> {
            if (c.getRecipeType().equals(RecipeTypes.FUELING) || composts(c.getRecipeType(), ours)) return;   // VEXI has all of it
            try {
                boolean known = ours.contains(name(c.getRecipeType()));
                if (!known && !visible.contains(c)) return;
                Found f = known ? joined(c, visible.contains(c), book, focuses, group) : own(c, focuses, group);
                (name(c.getRecipeType()).getNamespace().equals("jei") ? last : all).add(f);   // JEI's own pages, as the texts about an item, are no recipes
            } catch (RuntimeException | LinkageError e) {
                Bridge.LOG.error("The recipes of {} could not be looked up", name(c.getRecipeType()), e);
            }
        });
        all.addAll(last);
        return all;
    }

    /** The tabs with something about it. If one mod answers with a tab that is not there, JEI gives nothing at all; then every tab is asked by itself. */
    private List<IRecipeCategory<?>> tabs(List<IFocus<?>> focuses, boolean hidden) {
        if (!astray) try {
            var some = jei.recipes.createRecipeCategoryLookup().limitFocus(focuses);
            return (hidden ? some.includeHidden() : some).get().toList();
        } catch (RuntimeException e) {
            Bridge.LOG.error("A mod's JEI plugin names a tab that is not there", e);
            astray = true;
        }
        var all = jei.recipes.createRecipeCategoryLookup();
        return (hidden ? all.includeHidden() : all).get().filter(c -> has(c, focuses, hidden)).toList();
    }

    private <R> boolean has(IRecipeCategory<R> category, List<IFocus<?>> focuses, boolean hidden) {
        try {
            var some = jei.recipes.createRecipeLookup(category.getRecipeType()).limitFocus(focuses);
            return (hidden ? some.includeHidden() : some).get().findAny().isPresent();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** A tab of its own, drawn by the mod it is from. */
    private <R> Found own(IRecipeCategory<R> category, List<IFocus<?>> focuses, IFocusGroup group) {
        List<R> recipes = jei.recipes.createRecipeLookup(category.getRecipeType()).limitFocus(focuses).get().toList();
        return new Found(name(category.getRecipeType()), title(category), picture(category), stations(category), recipes.size(), i -> live(category, recipes.get(i), group), Set.of());
    }

    /** What the mod calls the tab; its machine's name if it forgot to write one. */
    private Component title(IRecipeCategory<?> category) {
        Component title = category.getTitle();
        if (!(title.getContents() instanceof TranslatableContents t) || t.getFallback() != null || Language.getInstance().has(t.getKey())) return title;
        return stations(category).stream().findFirst().map(ItemStack::getHoverName).orElse(title);
    }

    private static @Nullable Picture picture(IRecipeCategory<?> category) {
        IDrawable icon = category.getIcon();
        return icon == null ? null : (g, x, y) -> icon.draw(g, x + (16 - icon.getWidth()) / 2, y + (16 - icon.getHeight()) / 2);
    }

    private List<ItemStack> stations(IRecipeCategory<?> category) {
        return jei.recipes.createRecipeCatalystLookup(category.getRecipeType()).getItemStack().filter(s -> !s.isEmpty()).toList();
    }

    private <R> @Nullable Made live(IRecipeCategory<R> category, R recipe, IFocusGroup group) {
        return jei.recipes.createRecipeLayoutDrawable(category, recipe, group, (g, x, y, w, h) -> {}, 0).map(l -> Made.of(new JeiPage(l, this), l.getRect().getWidth(), l.getRect().getHeight()).with(s -> plus(l, l.getRecipeSlotsView(), s))
                .holding(() -> holds(l, stations(category), jei.ingredients)).showing(recipe)).orElse(null);
    }

    private static final Pattern CHANCE = Pattern.compile("(\\d{1,3}(?:[.,]\\d+)?) ?%");
    /** Asking for a slot's tooltip failed once: JEI marked it to go away. */
    private static boolean mute, said;

    /** What a page that draws itself takes and makes, or null if it takes something nobody can name: a tree could not count it. */
    static @Nullable Page holds(IRecipeLayoutDrawable<?> layout, List<ItemStack> stations, @Nullable IIngredientManager ingredients) {
        List<Slot> all = new ArrayList<>(), beside = new ArrayList<>();
        boolean gas = false;
        int goesIn = CreateLiquids.in(layout.getRecipe(), CreateLiquids.CREATE);
        for (IRecipeSlotView s : layout.getRecipeSlotsView().getSlotViews()) {
            Slot.Role role = switch (s.getRole()) {
                case INPUT -> Slot.Role.IN;
                case OUTPUT -> Slot.Role.OUT;
                case CATALYST -> Slot.Role.KEPT;
                default -> Slot.Role.SHOWN;
            };
            if (s.isEmpty() || role == Slot.Role.SHOWN) continue;
            List<ItemStack> items = s.getItemStacks().filter(i -> !i.isEmpty()).toList();
            FluidStack fluid = s.getIngredients(Liquids.TYPE).map(Liquids::ours).filter(f -> !f.isEmpty()).findFirst().orElse(FluidStack.EMPTY);
            if (items.isEmpty() && !fluid.isEmpty() && goesIn-- > 0) role = Slot.Role.IN;
            if (items.isEmpty() && fluid.isEmpty()) {
                JeiStuff<?> stuff = ingredients == null ? null : s.getAllIngredients().findFirst().map(i -> JeiStuff.of(ingredients, i)).orElse(null);
                if (stuff != null) {
                    all.add(Slot.stuff(role, stuff, stuff.amount < 0 ? 1 : stuff.amount));
                    gas |= role == Slot.Role.IN;
                } else if (role == Slot.Role.IN) return null;
                continue;
            }
            if (role == Slot.Role.KEPT && !items.isEmpty() && stations.stream().anyMatch(i -> i.is(items.get(0).getItem()))) continue;   // the machine itself
            Slot slot = items.isEmpty() ? Slot.fluid(role, fluid) : Slot.items(role, items);
            String chance = role != Slot.Role.KEPT && s instanceof IRecipeSlotDrawable d ? chance(d, items) : null;
            if (role == Slot.Role.IN && chance != null && Float.parseFloat(chance.substring(0, chance.length() - 1).replace(',', '.')) == 0) {   // never used up
                slot = items.isEmpty() ? Slot.fluid(Slot.Role.KEPT, fluid) : Slot.items(Slot.Role.KEPT, items);
                chance = null;
            }
            (s.getRole() == RecipeIngredientRole.CATALYST ? beside : all).add(chance == null ? slot : slot.marked(Component.literal(chance), null));
        }
        if (!gas) all.addAll(beside);   // else they are what the gas can be made of, which has pages of its own
        return new Page(0, 0, all, -1, 0, 0, null, List.of());
    }

    /** "25%", if the mod says so in the slot's tooltip; "0%" for what goes in and is not used up. */
    @SuppressWarnings("removal")
    private static @Nullable String chance(IRecipeSlotDrawable slot, List<ItemStack> items) {
        if (mute || Minecraft.getInstance() == null) return null;
        try {
            return chance(slot.getTooltip(), items.isEmpty() ? List.of() : Screen.getTooltipFromItem(Minecraft.getInstance(), items.get(0)));
        } catch (RuntimeException | LinkageError e) {
            if (!said) Bridge.LOG.warn("What a slot says could not be read", e);
            said = true;
            mute = e instanceof LinkageError;
            return null;
        }
    }

    /** own: what the item says by itself, which is no chance. */
    static @Nullable String chance(List<Component> lines, List<Component> own) {
        Set<String> known = new HashSet<>();
        own.forEach(c -> known.add(c.getString()));
        for (Component line : lines) {
            if (known.contains(line.getString())) continue;
            if (line.getContents() instanceof TranslatableContents t && t.getKey().toLowerCase(Locale.ROOT).replace("_", "").endsWith("notconsumed")) return "0%";
            Matcher m = CHANCE.matcher(line.getString());
            if (m.find() && Float.parseFloat(m.group(1).replace(',', '.')) <= 100) return m.group(1) + "%";
        }
        return null;
    }

    /** What JEI makes of recipes the game says nothing about, and VEXI too. */
    private static final List<String> MADE = List.of("/jei.tipped.arrow.", "jei.shulker.color.", "jei.suspicious.stew.");

    /** JEI's second recipe for a sponge, dried with a bucket as the fuel: VEXI's own page says so. */
    private static final String SPONGE = "/sponge_with_bucket";

    /** One of the game's own ways: only what VEXI does not have, and which of VEXI's are hidden in JEI. */
    private <R> Found joined(IRecipeCategory<R> category, boolean visible, Known book, List<IFocus<?>> focuses, IFocusGroup group) {
        RecipeType<R> type = category.getRecipeType();
        List<R> seen = !visible ? List.of() : jei.recipes.createRecipeLookup(type).limitFocus(focuses).get().toList();
        Set<ResourceLocation> hidden = new HashSet<>();
        jei.recipes.createRecipeLookup(type).limitFocus(focuses).includeHidden().get().forEach(r -> {
            if (r instanceof Recipe<?> h) hidden.add(h.getId());
        });
        Set<Brew> brews = type.equals(RecipeTypes.BREWING) ? brews(book, name(type)) : Set.of();
        List<R> more = new ArrayList<>();
        for (R r : seen) {
            if (r instanceof Recipe<?> h) {
                hidden.remove(h.getId());
                if (book.has(h.getId()) || h.getId().getPath().equals(SPONGE) || type.equals(RecipeTypes.CRAFTING) && MADE.stream().anyMatch(h.getId().getPath()::startsWith)) continue;
            }
            if (r instanceof IJeiBrewingRecipe b && known(b, brews)) continue;
            more.add(r);
        }
        return new Found(name(type), title(category), null, List.of(), more.size(), i -> made(category, more.get(i), group), Set.copyOf(hidden));
    }

    /** In VEXI's look if it can be told, else as the mod draws it. */
    private <R> @Nullable Made made(IRecipeCategory<R> category, R recipe, IFocusGroup group) {
        IRecipeLayoutDrawable<R> layout = plain(category, recipe);
        Page page = layout == null ? null : page(category.getRecipeType(), layout.getRecipeSlotsView());
        if (page == null) return live(category, recipe, group);
        IRecipeSlotsView slots = JeiPlus.on(layout.getRecipeSlotsView(), page);
        return Made.of(page).with(s -> plus(layout, slots, s)).showing(recipe);
    }

    // ---- opening VEXI's window for JEI ----

    /** What JEI is asked to show. */
    <T> void open(IFocus<T> focus) {
        open(focus.getTypedValue(), focus.getRole() != RecipeIngredientRole.OUTPUT);
    }

    <T> boolean open(ITypedIngredient<T> thing, boolean uses) {
        Ask ask = JeiPage.ask(thing);
        if (ask != null && ask.isEmpty()) return false;
        if (ask != null && uses) Vexi.showUses(ask);
        else if (ask != null) Vexi.showRecipes(ask);
        else {
            Topic topic = topic(thing);
            if (topic == null || topic.find().find(uses).isEmpty()) return false;
            Vexi.showTopic(topic, uses);
        }
        return true;
    }

    /** A thing of a kind that only its mod knows: a gas, an aspect, a mob. */
    <T> @Nullable Topic topic(ITypedIngredient<T> thing) {
        if (jei == null) return null;
        IIngredientHelper<T> helper = jei.ingredients.getIngredientHelper(thing.getType());
        IIngredientRenderer<T> renderer = jei.ingredients.getIngredientRenderer(thing.getType());
        T is = thing.getIngredient();
        return new Topic(List.of(thing.getType().getUid(), helper.getUid(is, UidContext.Recipe)), Component.literal(helper.getDisplayName(is)),
                (g, x, y) -> renderer.render(g, is, x, y, IIngredientRenderContext.INGREDIENT), List.of(), true, uses -> jei == null ? List.of()
                : find(roles(uses).stream().<IFocus<?>>map(r -> jei.focuses.createFocus(r, thing)).toList(), Vexi.known()));
    }

    /** All recipes of these tabs, as a click on a machine's arrow asks for. */
    void open(List<RecipeType<?>> types) {
        Topic topic = topic(types, Vexi.known());
        if (topic != null) Vexi.showTopic(topic, true);
    }

    @Nullable Topic topic(List<RecipeType<?>> asked, Known now) {
        if (jei == null) return null;
        List<RecipeType<?>> types = asked.stream().filter(t -> jei.recipes.getRecipeType(t.getUid()).isPresent()).toList();   // JEI throws for a tab that nobody made
        if (types.isEmpty()) return null;
        List<ResourceLocation> ids = types.stream().map(JeiSource::name).distinct().toList();
        Topic topic = new Topic(ids, null, null, ids, false, uses -> jei == null ? List.of() : all(types, Vexi.known()));
        boolean any = now.kinds().stream().anyMatch(k -> ids.contains(k.id()));
        return any || all(types, now).stream().anyMatch(f -> f.count() > 0) ? topic : null;
    }

    private List<Found> all(List<RecipeType<?>> types, Known book) {
        Set<ResourceLocation> ours = new HashSet<>();
        book.kinds().forEach(k -> ours.add(k.id()));
        Set<IRecipeCategory<?>> visible = jei.recipes.createRecipeCategoryLookup().limitTypes(types).get().collect(Collectors.toSet());
        IFocusGroup none = jei.focuses.getEmptyFocusGroup();
        List<Found> all = new ArrayList<>();
        for (RecipeType<?> type : types) {
            if (type.equals(RecipeTypes.FUELING) || composts(type, ours)) continue;
            jei.recipes.createRecipeCategoryLookup().limitTypes(List.of(type)).includeHidden().get().forEach(c -> {
                boolean known = ours.contains(name(type));
                if (known) all.add(joined(c, visible.contains(c), book, List.of(), none));
                else if (visible.contains(c)) all.add(own(c, List.of(), none));
            });
        }
        return all;
    }

    /** Just these recipes. */
    <R> void open(IRecipeCategory<R> category, List<R> recipes, List<IFocus<?>> focuses) {
        if (jei == null || recipes.isEmpty()) return;
        IFocusGroup group = jei.focuses.createFocusGroup(focuses);
        Found found = new Found(name(category.getRecipeType()), title(category), picture(category), stations(category), recipes.size(), i -> made(category, recipes.get(i), group), Set.of());
        Vexi.showTopic(new Topic(List.copyOf(recipes), null, null, List.of(), false, uses -> List.of(found)), true);
    }

    @Override
    public boolean look(Screen screen, double mx, double my, boolean uses) {
        return screens != null && screens.under(screen, mx, my).map(t -> open(t, uses)).orElse(false);
    }

    @Override
    public boolean click(AbstractContainerScreen<?> screen, double mx, double my) {
        return screens != null && jei != null && gui != null && screens.click(screen, mx, my, jei.focuses, gui);
    }

    @Override
    public List<Component> hint(AbstractContainerScreen<?> screen, double mx, double my) {
        return screens == null ? List.of() : screens.hint(screen, mx, my);
    }

    private @Nullable IRecipesGui gui;

    void gui(IRecipesGui gui) {
        this.gui = gui;
    }

    private @Nullable Known brewed;
    private Set<Brew> brews = Set.of();

    /** What is brewed from what with what, to tell whether VEXI has it: these recipes have no names. */
    private record Brew(Object from, Object with, Object to) {}

    /** All of the book's, as one of JEI's may be for many ingredients at once. Kept until there is a new book. */
    private Set<Brew> brews(Known book, ResourceLocation id) {
        if (brewed == book) return brews;
        Set<Brew> all = new HashSet<>();
        for (Known.Entry e : book.all(id)) {
            List<Slot> s = e.page().slots();
            if (s.size() != 3) continue;
            all.add(new Brew(uid(s.get(0).items().get(0)), uid(s.get(1).items().get(0)), uid(s.get(2).items().get(0))));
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

    private <R> @Nullable IRecipeLayoutDrawable<R> plain(IRecipeCategory<R> category, R recipe) {
        return jei.recipes.createRecipeLayoutDrawable(category, recipe, jei.focuses.getEmptyFocusGroup()).orElse(null);
    }

    /** A recipe of the game's own kinds in VEXI's look, or null if it holds more than such a page can show: then JEI draws it. */
    static @Nullable Page page(RecipeType<?> type, IRecipeSlotsView view) {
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

    // ---- the + ----

    private Filler.@Nullable Offer plus(IRecipeLayoutDrawable<?> layout, IRecipeSlotsView slots, AbstractContainerScreen<?> screen) {
        Player who = player.get();
        return jei == null || who == null ? null : JeiPlus.offer(jei.transfers, layout.getRecipeCategory(), layout.getRecipe(), slots, screen, who);
    }

    /** One of VEXI's own recipes, in a menu whose mod told only JEI how to fill it: a storage's crafting grid, a terminal that writes patterns. */
    @Override
    public Filler.@Nullable Offer offer(AbstractContainerScreen<?> screen, Kind<?> kind, @Nullable ResourceLocation key, Page page) {
        Player who = player.get();
        if (jei == null || who == null) return null;
        IRecipeCategory<?> category = jei.recipes.createRecipeCategoryLookup().includeHidden().get().filter(c -> name(c.getRecipeType()).equals(kind.id())).findFirst().orElse(null);
        return category == null ? null : offer(category, screen, key, page, who);
    }

    private <R> Filler.@Nullable Offer offer(IRecipeCategory<R> category, AbstractContainerScreen<?> screen, @Nullable ResourceLocation key, Page page, Player who) {
        var handler = jei.transfers.getRecipeTransferHandler(screen.getMenu(), category).orElse(null);
        if (handler == null) return null;
        IRecipeSlotsView slots;
        R twin = key == null ? null : twin(category, key, page);
        if (twin != null) slots = views.computeIfAbsent(key, k -> Optional.ofNullable(plain(category, twin)).map(l -> JeiPlus.on(l.getRecipeSlotsView(), page))).orElse(null);
        else if (!handler.getRecipeType().equals(category.getRecipeType())) slots = views.computeIfAbsent(page, k -> Optional.of(JeiPlus.of(page, jei.ingredients))).orElse(null);
        else return null;
        return slots == null ? null : JeiPlus.offer(jei.transfers, category, twin != null ? twin : page, slots, screen, who);
    }

    /** JEI's slots for VEXI's pages, by the page or its recipe's name. */
    private final Map<Object, Optional<IRecipeSlotsView>> views = last();
    private final Map<Object, Optional<Object>> twins = last();

    private static <T> Map<Object, T> last() {
        return new LinkedHashMap<>(16, 0.75F, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Object, T> eldest) {
                return size() > KEEP;
            }
        };
    }

    /** The recipe of this name as JEI has it, looked for among those that make the same thing, never among all. */
    @SuppressWarnings("unchecked")
    private <R> @Nullable R twin(IRecipeCategory<R> category, ResourceLocation key, Page page) {
        return (R) twins.computeIfAbsent(key, k -> {
            Slot by = page.slots().stream().filter(s -> s.role() == Slot.Role.OUT && !s.isEmpty()).findFirst().or(() -> page.slots().stream().filter(s -> s.role() == Slot.Role.IN && !s.isEmpty()).findFirst()).orElse(null);
            if (by == null) return Optional.empty();
            RecipeIngredientRole role = by.role() == Slot.Role.OUT ? RecipeIngredientRole.OUTPUT : RecipeIngredientRole.INPUT;
            IFocus<?> focus = by.fluid().isEmpty() ? jei.focuses.createFocus(role, VanillaTypes.ITEM_STACK, by.items().get(0)) : jei.focuses.createFocus(role, Liquids.TYPE, Liquids.theirs(by.fluid()));
            return jei.recipes.createRecipeLookup(category.getRecipeType()).limitFocus(List.of(focus)).includeHidden().get().filter(r -> r instanceof Recipe<?> h && h.getId().equals(key)).findFirst().map(r -> (Object) r);
        }).orElse(null);
    }

    // ---- JEI's switch for the item list ----

    private @Nullable JeiList list;

    void list(JeiList list) {
        this.list = list;
    }

    @Override
    public void shown(boolean on) {
        if (list != null) list.follow(on);
    }

    // ---- beside other mods' screens ----

    @Override
    public @Nullable Area window(Screen screen) {
        return screens == null ? null : screens.window(screen);
    }

    @Override
    public List<Area> taken(Screen screen) {
        return screens == null ? List.of() : screens.taken(screen);
    }

    @Override
    public @Nullable Drops drops(Screen screen, Ask thing) {
        return screens == null ? null : screens.drops(screen, thing);
    }

    @Override
    public boolean send(Screen screen, Ask thing) {
        return screens != null && screens.send(screen, thing);
    }
}
