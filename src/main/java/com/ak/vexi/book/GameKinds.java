package com.ak.vexi.book;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.AddRecipes;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.loader.Loader;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.display.FurnaceRecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SmithingRecipeDisplay;
import net.minecraft.world.item.crafting.display.StonecutterRecipeDisplay;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.FuelValues;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The game's own ways of making things, and any mod's recipes that say how they look in the game's own words (RecipeDisplay). */
public final class GameKinds {
    /** The arrow's note of a recipe without a shape. */
    public static final Component ANY_ORDER = Component.translatable("vexi.any_order");

    /** A recipe and one of the ways it says it looks. */
    record Shown(RecipeHolder<?> holder, RecipeDisplay display) {}

    private static final Map<RecipeType<?>, ItemLike[]> STATIONS = new LinkedHashMap<>();

    static {
        STATIONS.put(RecipeType.CRAFTING, new ItemLike[]{Items.CRAFTING_TABLE, Items.CRAFTER});
        STATIONS.put(RecipeType.SMELTING, new ItemLike[]{Items.FURNACE});
        STATIONS.put(RecipeType.BLASTING, new ItemLike[]{Items.BLAST_FURNACE});
        STATIONS.put(RecipeType.SMOKING, new ItemLike[]{Items.SMOKER});
        STATIONS.put(RecipeType.CAMPFIRE_COOKING, new ItemLike[]{Items.CAMPFIRE, Items.SOUL_CAMPFIRE});
        STATIONS.put(RecipeType.STONECUTTING, new ItemLike[]{Items.STONECUTTER});
        STATIONS.put(RecipeType.SMITHING, new ItemLike[]{Items.SMITHING_TABLE});
    }

    private GameKinds() {}

    /** Adds them all: the game's before the mods' kinds that are in the event already, other mods' recipes by their displays after. */
    public static List<Kind<?>> addTo(AddRecipes event, ContextMap context, PotionBrewing brewing, FuelValues fuel, List<ItemStack> items) {
        Map<RecipeType<?>, List<Shown>> byType = new LinkedHashMap<>();
        for (RecipeType<?> t : STATIONS.keySet()) byType.put(t, new ArrayList<>());
        for (RecipeHolder<?> h : event.recipes().values()) {
            if (event.isClaimed(h.value().getType())) continue;
            try {
                for (RecipeDisplay d : h.value().display()) byType.computeIfAbsent(h.value().getType(), t -> new ArrayList<>()).add(new Shown(h, d));
            } catch (RuntimeException | LinkageError e) {
                // a mod's recipe that can not say how it looks: not shown
            }
        }
        AddRecipes mine = new AddRecipes(event.registries(), event.recipes());
        for (RecipeType<?> t : STATIONS.keySet()) mine.add(kind(t, byType.remove(t), context, STATIONS.get(t)));
        mine.add(brewing(event, brewing, items));
        mine.add(fuel(fuel));
        mine.add(stripping(items));
        List<Kind<?>> all = new ArrayList<>();
        List<Kind<?>> theirs = event.finish();
        Set<Identifier> taken = new HashSet<>();
        for (Kind<?> k : theirs) taken.add(k.id());
        for (Kind<?> k : mine.finish()) if (!taken.contains(k.id())) all.add(event.finished(k));
        all.addAll(theirs);
        byType.forEach((t, shown) -> {
            if (shown.isEmpty()) return;
            ItemStack station = shown.getFirst().display.craftingStation().resolveForFirstStack(context);
            Kind<?> k = kind(t, shown, context, station.isEmpty() ? new ItemLike[0] : new ItemLike[]{station.getItem()});
            if (!taken.contains(k.id())) all.add(event.finished(k));
        });
        return all;
    }

    private static Kind<Shown> kind(RecipeType<?> type, List<Shown> recipes, ContextMap context, ItemLike... blocks) {
        Identifier id = BuiltInRegistries.RECIPE_TYPE.getKey(type);
        List<ItemStack> stations = new ArrayList<>();
        for (ItemLike b : blocks) stations.add(new ItemStack(b));
        Component title = stations.isEmpty() ? Component.literal(id.getPath().replace('_', ' ').replace('/', ' ')) : stations.getFirst().getHoverName();
        return new Kind<>(id, title, stations, recipes, s -> wet(type, page(s.display, context)), s -> s.holder.id());
    }

    /** The game's own trick with a wet sponge: an empty bucket where the fuel goes comes out full. */
    private static Page wet(RecipeType<?> type, Page page) {
        return type == RecipeType.SMELTING && page.slots().stream().anyMatch(s -> s.role() == Slot.Role.IN && s.items().stream().anyMatch(i -> i.is(Items.WET_SPONGE))) ? page.plus(Component.translatable("vexi.sponge_bucket")) : page;
    }

    private static Slot slot(Slot.Role role, SlotDisplay display, ContextMap context) {
        return Slot.items(role, display.resolveForStacks(context).stream().filter(s -> !s.isEmpty()).toList());
    }

    private static Page page(RecipeDisplay display, ContextMap context) {
        return switch (display) {
            case ShapedCraftingRecipeDisplay d -> Page.grid(d.ingredients().stream().map(i -> slot(Slot.Role.IN, i, context)).toList(), d.width(), slot(Slot.Role.OUT, d.result(), context), null);
            case ShapelessCraftingRecipeDisplay d -> Page.grid(d.ingredients().stream().map(i -> slot(Slot.Role.IN, i, context)).toList(), 3, slot(Slot.Role.OUT, d.result(), context),
                    d.ingredients().size() > 1 ? ANY_ORDER : null);
            case FurnaceRecipeDisplay d -> Page.flow(List.of(slot(Slot.Role.IN, d.ingredient(), context)), List.of(slot(Slot.Role.OUT, d.result(), context)), d.duration(),
                    d.experience() > 0 ? List.of(Component.translatable("vexi.experience", number(d.experience()))) : List.of());
            case StonecutterRecipeDisplay d -> Page.flow(List.of(slot(Slot.Role.IN, d.input(), context)), List.of(slot(Slot.Role.OUT, d.result(), context)), 0, List.of());
            case SmithingRecipeDisplay d -> {
                // an armor trim shows any armor with the trim on: no way to make the armor itself
                Slot.Role out = d.result() instanceof SlotDisplay.SmithingTrimDemoSlotDisplay ? Slot.Role.SHOWN : Slot.Role.OUT;
                yield Page.row(List.of(slot(Slot.Role.IN, d.template(), context), slot(Slot.Role.IN, d.base(), context), slot(Slot.Role.IN, d.addition(), context)), slot(out, d.result(), context));
            }
            default -> throw new Book.NoPage(display.getClass().getName());
        };
    }

    /** 0.7, 1, 0.35. */
    static String number(double n) {
        String s = String.format(Locale.ROOT, "%.2f", n);
        return s.contains(".") ? s.replaceAll("\\.?0+$", "") : s;
    }

    private record Brew(ItemStack ingredient, ItemStack from, ItemStack to) {}

    /** The brewing stand has no recipe files: every bottle is tried with everything that brews. */
    private static Kind<Brew> brewing(AddRecipes event, PotionBrewing brewing, List<ItemStack> items) {
        List<ItemStack> ingredients = new ArrayList<>();
        Set<Item> seen = new HashSet<>();
        for (ItemStack s : items) if (seen.add(s.getItem()) && brewing.isIngredient(s)) ingredients.add(s);
        List<ItemStack> bottles = new ArrayList<>();
        for (Item container : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION))
            event.registries().lookupOrThrow(net.minecraft.core.registries.Registries.POTION).listElements().forEach((Holder.Reference<Potion> p) -> bottles.add(PotionContents.createItemStack(container, p)));
        for (ItemStack s : items) if (!s.is(Items.POTION) && !s.is(Items.SPLASH_POTION) && !s.is(Items.LINGERING_POTION) && Loader.bottle(brewing, s)) bottles.add(s);
        List<Brew> brews = new ArrayList<>();
        for (ItemStack bottle : bottles)
            for (ItemStack ingredient : ingredients)
                if (brewing.hasMix(bottle, ingredient)) {
                    ItemStack to = brewing.mix(ingredient, bottle);
                    if (!to.isEmpty() && !ItemStack.isSameItemSameComponents(to, bottle)) brews.add(new Brew(ingredient, bottle, to));
                }
        // the first of a chain first: a water bottle before what is brewed from what it makes
        brews.sort(java.util.Comparator.comparingInt(b -> b.from.getOrDefault(net.minecraft.core.component.DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER) ? 0 : 1));
        return new Kind<>(Identifier.withDefaultNamespace("brewing"), new ItemStack(Items.BREWING_STAND).getHoverName(), List.of(new ItemStack(Items.BREWING_STAND)), brews,
                b -> Page.row(List.of(Slot.item(Slot.Role.IN, b.from), Slot.item(Slot.Role.IN, b.ingredient)), Slot.item(Slot.Role.OUT, b.to)).taking(PotionBrewing.BREWING_TIME_SECONDS * 20), b -> null);
    }

    private record Strip(Item from, Item to) {}

    /** What an axe does to logs, by hand. */
    private static Kind<Strip> stripping(List<ItemStack> items) {
        List<ItemStack> axes = new ArrayList<>();
        Set<Item> seen = new HashSet<>();
        for (ItemStack s : items) if (s.is(ItemTags.AXES) && seen.add(s.getItem())) axes.add(new ItemStack(s.getItem()));
        if (axes.isEmpty()) axes.add(new ItemStack(Items.IRON_AXE));
        List<Strip> all = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block.asItem() == Items.AIR) continue;
            try {
                Block to = Loader.stripped(block.defaultBlockState());
                if (to != null && to.asItem() != Items.AIR && to.asItem() != block.asItem()) all.add(new Strip(block.asItem(), to.asItem()));
            } catch (RuntimeException | LinkageError e) {
                Viewer.LOG.warn("What an axe makes of {} is not known", BuiltInRegistries.BLOCK.getKey(block), e);
            }
        }
        Slot axe = Slot.items(Slot.Role.KEPT, List.copyOf(axes)).noted(Component.translatable("vexi.any_axe"));
        return new Kind<>(Viewer.id("stripping"), Component.translatable("vexi.stripping"), new ItemStack(Items.IRON_AXE), List.of(), all,
                s -> Page.row(List.of(Slot.item(Slot.Role.IN, new ItemStack(s.from)), axe), Slot.item(Slot.Role.OUT, new ItemStack(s.to))), s -> null);
    }

    private static Kind<Item> fuel(FuelValues fuel) {
        return new Kind<>(Identifier.withDefaultNamespace("fuel"), Component.translatable("vexi.fuel"), new ItemStack(Items.COAL), List.of(), List.copyOf(fuel.fuelItems()), item -> {
            int ticks = fuel.burnDuration(new ItemStack(item));
            return Page.flow(List.of(Slot.item(Slot.Role.IN, new ItemStack(item))), List.of(), 0,
                    List.of(Component.translatable("vexi.burns", number(ticks / 20.0), number(ticks / 200.0))));
        }, i -> null);
    }
}
