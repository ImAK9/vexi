package com.ak.vexi.book;

import com.ak.vexi.Viewer;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.item.crafting.PotionIngredient;
import net.minecraft.world.item.crafting.BrewingRecipe;
import com.ak.vexi.api.AddRecipes;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.loader.Loader;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.alchemy.Potion;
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
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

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
    public static List<Kind<?>> addTo(AddRecipes event, ContextMap context, Function<Item, Fuels.@Nullable Burn> burns, Function<Item, Float> composts, List<ItemStack> items) {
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
        mine.add(brewing(event, items));
        mine.add(fuel(burns));
        mine.add(compost(items, composts));
        mine.add(tool("stripping", Items.IRON_AXE, ItemTags.AXES, Component.translatable("vexi.any_axe"), items, ByHand.with(Items.IRON_AXE)));
        mine.add(tool("tilling", Items.IRON_HOE, ItemTags.HOES, Component.translatable("vexi.any_hoe"), items, ByHand.with(Items.IRON_HOE)));
        mine.add(tool("paths", Items.IRON_SHOVEL, ItemTags.SHOVELS, Component.translatable("vexi.any_shovel"), items, ByHand.with(Items.IRON_SHOVEL)));
        mine.add(copper());
        mine.add(feeding());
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

    private record Brew(RecipeHolder<BrewingRecipe> holder, List<ItemStack> from, List<ItemStack> with, ItemStack to) {}

    private static Kind<Brew> brewing(AddRecipes event, List<ItemStack> items) {
        // the bottles as they are in the list, then every potion there is in each
        List<ItemStack> bottles = new ArrayList<>();
        for (Item container : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION))
            event.registries().lookupOrThrow(net.minecraft.core.registries.Registries.POTION).listElements().forEach((Holder.Reference<Potion> p) -> bottles.add(PotionContents.createItemStack(container, p)));
        Map<Item, List<ItemStack>> looks = new java.util.HashMap<>();
        for (ItemStack s : bottles) looks.computeIfAbsent(s.getItem(), i -> new ArrayList<>()).add(s);
        for (ItemStack s : items) if (!looks.containsKey(s.getItem()) || bottles.stream().noneMatch(b -> b.is(s.getItem()))) looks.computeIfAbsent(s.getItem(), i -> new ArrayList<>()).add(s);
        List<Brew> brews = new ArrayList<>();
        if (!event.isClaimed(RecipeType.BREWING)) for (RecipeHolder<BrewingRecipe> h : event.recipes().byType(RecipeType.BREWING)) {
            List<ItemStack> from = takes(h.value().getInput(), looks), with = takes(h.value().getReagent(), looks);
            ItemStack to = h.value().getOutput().create();
            if (!from.isEmpty() && !with.isEmpty() && !to.isEmpty()) brews.add(new Brew(h, from, with, to));
        }
        // the first of a chain first: a water bottle before what is brewed from what it makes
        brews.sort(java.util.Comparator.comparingInt((Brew b) -> b.from.getFirst().getOrDefault(net.minecraft.core.component.DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER) ? 0 : 1));
        return new Kind<>(Identifier.withDefaultNamespace("brewing"), new ItemStack(Items.BREWING_STAND).getHoverName(), List.of(new ItemStack(Items.BREWING_STAND)), brews,
                b -> Page.row(List.of(Slot.items(Slot.Role.IN, b.from), Slot.items(Slot.Role.IN, b.with)), Slot.item(Slot.Role.OUT, b.to)).taking(BrewingStandBlockEntity.BREWING_TIME_SECONDS * 20), b -> b.holder.id());
    }

    /** All that goes in there, each as it looks in the list. */
    private static List<ItemStack> takes(PotionIngredient what, Map<Item, List<ItemStack>> looks) {
        List<ItemStack> all = new ArrayList<>();
        what.ingredient().items().forEach(i -> {
            for (ItemStack s : looks.getOrDefault(i.value(), List.of(new ItemStack(i.value())))) if (what.test(s)) all.add(s);
        });
        return all;
    }

    private record Change(Item from, Item to) {}

    /** What a tool does to blocks, by hand: an axe to logs, a hoe to dirt, a shovel to grass. */
    private static Kind<Change> tool(String id, Item icon, TagKey<Item> tools, Component any, List<ItemStack> items, Function<BlockState, @Nullable Block> with) {
        List<ItemStack> able = new ArrayList<>();
        Set<Item> seen = new HashSet<>();
        for (ItemStack s : items) if (s.is(tools) && seen.add(s.getItem())) able.add(new ItemStack(s.getItem()));
        if (able.isEmpty()) able.add(new ItemStack(icon));
        List<Change> all = changes(b -> with.apply(b.defaultBlockState()));
        for (Change c : List.copyOf(all)) if (c.from == Items.ROOTED_DIRT && c.to == Items.DIRT) all.add(new Change(c.from, Items.HANGING_ROOTS));   // these fall out as well
        Slot tool = Slot.items(Slot.Role.KEPT, List.copyOf(able)).noted(any);
        return new Kind<>(Viewer.id(id), Component.translatable("vexi." + id), new ItemStack(icon), List.of(), all,
                c -> Page.row(List.of(Slot.item(Slot.Role.IN, new ItemStack(c.from)), tool), Slot.item(Slot.Role.OUT, new ItemStack(c.to))), c -> null);
    }

    private static List<Change> changes(Function<Block, @Nullable Block> what) {
        List<Change> all = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block.asItem() == Items.AIR) continue;
            try {
                Block to = what.apply(block);
                if (to != null && to.asItem() != Items.AIR && to.asItem() != block.asItem()) all.add(new Change(block.asItem(), to.asItem()));
            } catch (RuntimeException | LinkageError e) {
                Viewer.LOG.warn("What becomes of {} is not known", BuiltInRegistries.BLOCK.getKey(block), e);
            }
        }
        return all;
    }

    private record Copper(Change change, boolean wax) {}

    /** What honeycomb and time do to copper. */
    private static Kind<Copper> copper() {
        List<Copper> all = new ArrayList<>();
        changes(b -> HoneycombItem.getWaxed(b.defaultBlockState()).map(BlockState::getBlock).orElse(null)).forEach(c -> all.add(new Copper(c, true)));
        changes(b -> WeatheringCopper.getNext(b).orElse(null)).forEach(c -> all.add(new Copper(c, false)));
        return new Kind<>(Viewer.id("copper"), Component.translatable("vexi.copper"), new ItemStack(Items.HONEYCOMB), List.of(), all, c -> {
            ItemStack to = new ItemStack(c.change.to);
            Slot from = Slot.item(Slot.Role.IN, new ItemStack(c.change.from));
            Component name = Component.translatable(c.wax ? "vexi.waxing" : "vexi.ageing");
            return Page.row(c.wax ? List.of(from, Slot.item(Slot.Role.IN, new ItemStack(Items.HONEYCOMB))) : List.of(from), Slot.item(Slot.Role.OUT, to))
                    .plus(c.wax ? to.getHoverName() : Component.translatable("vexi.by_itself")).with(new Page.From(name, name), List.of(), List.of());   // waxed and not look the same
        }, c -> null);
    }

    private record Compost(float chance, List<Item> items) {}

    /** The first always fills it, then six more have to. */
    static int composted(float chance) {
        return Math.round(1 + 6 / Math.min(1, chance));
    }

    /** All that fills a composter equally well on one page. */
    private static Kind<Compost> compost(List<ItemStack> items, Function<Item, Float> composts) {
        Map<Float, List<Item>> by = new TreeMap<>(Comparator.reverseOrder());
        Set<Item> seen = new HashSet<>();
        for (ItemStack s : items) if (seen.add(s.getItem())) {
            float chance = composts.apply(s.getItem());
            if (chance > 0) by.computeIfAbsent(chance, c -> new ArrayList<>()).add(s.getItem());
        }
        List<Compost> all = new ArrayList<>();
        by.forEach((chance, some) -> all.add(new Compost(chance, List.copyOf(some))));
        ItemStack composter = new ItemStack(Items.COMPOSTER);
        return new Kind<>(COMPOST, composter.getHoverName(), List.of(composter), all, c -> {
            int count = composted(c.chance);
            Component line = c.chance >= 1 ? Component.translatable("vexi.compost_all", count) : Component.translatable("vexi.compost", number(c.chance * 100) + "%", count);
            return Page.flow(List.of(Slot.items(Slot.Role.IN, c.items.stream().map(i -> new ItemStack(i, count)).toList())), List.of(Slot.item(Slot.Role.OUT, new ItemStack(Items.BONE_MEAL))), 0, List.of(line));
        }, c -> null);
    }

    public static final Identifier COMPOST = Identifier.withDefaultNamespace("compostable");

    /** Food and the eggs of the animals it makes breed. */
    private record Food(Item item, List<ItemStack> eggs) {}

    /** Animals whose food does something else, and those that breed with less than they eat. */
    private static final Set<String> NO_BREEDING = Set.of("minecraft:parrot", "minecraft:piglin", "minecraft:happy_ghast", "minecraft:zombie_horse", "minecraft:camel_husk");
    private static final Map<String, String> BREED_WITH = Map.of("minecraft:horse", "horse_tempt_items", "minecraft:donkey", "horse_tempt_items", "minecraft:llama", "llama_tempt_items", "minecraft:trader_llama", "llama_tempt_items", "minecraft:mooshroom", "cow_food");
    private static final int ANIMALS = 5;

    /** What animals eat, by the tags the game and most mods have for it: "cow_food" of the mod a cow is from. */
    private static Kind<Food> feeding() {
        Map<Item, List<ItemStack>> by = new LinkedHashMap<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (NO_BREEDING.contains(id.toString())) continue;
            ItemStack egg = SpawnEggItem.byId(type).map(ItemStack::new).orElse(ItemStack.EMPTY);
            if (egg.isEmpty()) continue;
            TagKey<Item> tag = TagKey.create(Registries.ITEM, id.withPath(BREED_WITH.getOrDefault(id.toString(), id.getPath() + "_food")));
            for (Holder<Item> food : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) if (type != net.minecraft.world.entity.EntityTypes.BEE || !(Block.byItem(food.value()) instanceof FlowerBlock f) || f.getBeeInteractionEffect() == null) by.computeIfAbsent(food.value(), f -> new ArrayList<>()).add(egg);
        }
        List<Food> all = new ArrayList<>();
        by.forEach((item, eggs) -> all.add(new Food(item, List.copyOf(eggs))));
        return new Kind<>(Viewer.id("feeding"), Component.translatable("vexi.feeding"), new ItemStack(Items.WHEAT), List.of(), all, GameKinds::fed, f -> null);
    }

    private static Page fed(Food f) {
        int n = f.eggs.size(), rows = Math.clamp((n + ANIMALS - 1) / ANIMALS, 1, 4), columns = Math.min(n, ANIMALS), height = Math.max(rows * 18, Page.BIG);
        List<Slot> slots = new ArrayList<>(), unseen = new ArrayList<>();
        slots.add(Slot.item(Slot.Role.IN, new ItemStack(f.item)).at(0, (height - 18) / 2));
        for (int i = 0; i < Math.min(n, rows * ANIMALS); i++) {
            List<ItemStack> here = i == rows * ANIMALS - 1 ? f.eggs.subList(i, n) : List.of(f.eggs.get(i));   // the last one takes turns if there is no room for all
            slots.add(Slot.items(Slot.Role.SHOWN, here).at(48 + i % ANIMALS * 18, (height - rows * 18) / 2 + i / ANIMALS * 18));
        }
        for (ItemStack egg : f.eggs) unseen.add(Slot.item(Slot.Role.IN, egg));   // an animal's egg finds what it eats
        Component breed = Component.translatable("vexi.breeds");
        return new Page(48 + columns * 18, height, List.copyOf(slots), 22, (height - Page.ARROW_H) / 2, 0, null, List.of()).with(new Page.From(breed, breed), unseen, List.of());
    }

    private static Kind<Item> fuel(Function<Item, Fuels.@Nullable Burn> burns) {
        return new Kind<>(Identifier.withDefaultNamespace("fuel"), Component.translatable("vexi.fuel"), new ItemStack(Items.COAL), List.of(), Fuels.all(), item -> {
            Fuels.Burn burn = burns.apply(item);
            return Page.flow(List.of(Slot.item(Slot.Role.IN, new ItemStack(item))), List.of(), 0,
                    burn == null ? List.of() : List.of(Component.translatable("vexi.burns", number(burn.ticks() / 20.0), number(burn.ticks() * burn.speed() / 200.0))));
        }, i -> null);
    }
}
