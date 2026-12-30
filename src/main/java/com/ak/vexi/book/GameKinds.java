package com.ak.vexi.book;

import com.ak.vexi.Nums;
import com.ak.vexi.Viewer;
import com.ak.vexi.api.AddRecipes;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Same;
import com.ak.vexi.api.Slot;
import com.ak.vexi.loader.Loader;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShulkerBoxColoring;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.item.crafting.SuspiciousStewRecipe;
import net.minecraft.world.item.crafting.TippedArrowRecipe;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SuspiciousStewItem;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SuspiciousEffectHolder;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.function.Supplier;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Stream;

/** The game's own ways of making things, with what other mods add to them. A mod's own recipe types need a plugin. */
public final class GameKinds {
    /** The arrow's note of a recipe without a shape. */
    public static final Component ANY_ORDER = Component.translatable("vexi.any_order");

    /** A recipe, with the id of its file, and how its page is made. */
    record Shown(@Nullable ResourceLocation id, Supplier<Page> page) {}

    private static final Map<RecipeType<?>, ItemLike[]> STATIONS = new LinkedHashMap<>();

    static {
        STATIONS.put(RecipeType.CRAFTING, new ItemLike[]{Items.CRAFTING_TABLE});
        STATIONS.put(RecipeType.SMELTING, new ItemLike[]{Items.FURNACE});
        STATIONS.put(RecipeType.BLASTING, new ItemLike[]{Items.BLAST_FURNACE});
        STATIONS.put(RecipeType.SMOKING, new ItemLike[]{Items.SMOKER});
        STATIONS.put(RecipeType.CAMPFIRE_COOKING, new ItemLike[]{Items.CAMPFIRE, Items.SOUL_CAMPFIRE});
        STATIONS.put(RecipeType.STONECUTTING, new ItemLike[]{Items.STONECUTTER});
        STATIONS.put(RecipeType.SMITHING, new ItemLike[]{Items.SMITHING_TABLE});
    }

    private GameKinds() {}

    /**
     * Adds them all: the game's before the mods' kinds that are in the event already.
     *
     * @param fuel how long everything burns, see {@link #fuels}
     */
    public static List<Kind<?>> addTo(AddRecipes event, Map<Item, Integer> fuel, List<ItemStack> items) {
        Map<RecipeType<?>, List<Shown>> byType = new LinkedHashMap<>();
        for (RecipeType<?> t : STATIONS.keySet()) byType.put(t, new ArrayList<>());
        for (Recipe<?> h : event.recipes().getRecipes()) {
            List<Shown> to = byType.get(h.getType());
            if (to == null || event.isClaimed(h.getType())) continue;
            if (h instanceof ShulkerBoxColoring) dyed(to);
            else if (h instanceof TippedArrowRecipe) tipped(to);
            else if (h instanceof SuspiciousStewRecipe) stews(to);
            // what has no fixed parts can not be shown
            else if (!h.isSpecial()) to.add(new Shown(h.getId(), () -> page(h, event.registries())));
        }
        AddRecipes mine = new AddRecipes(event.registries(), event.recipes());
        for (RecipeType<?> t : STATIONS.keySet()) mine.add(kind(t, byType.get(t), STATIONS.get(t)));
        mine.add(brewing(event, items));
        mine.add(fuel(fuel));
        mine.add(compost(items));
        mine.add(tool("stripping", Items.IRON_AXE, ItemTags.AXES, Component.translatable("vexi.any_axe"), items, Loader::stripped));
        mine.add(tool("tilling", Items.IRON_HOE, ItemTags.HOES, Component.translatable("vexi.any_hoe"), items, Loader::tilled));
        mine.add(tool("paths", Items.IRON_SHOVEL, ItemTags.SHOVELS, Component.translatable("vexi.any_shovel"), items, Loader::flattened));
        mine.add(copper());
        mine.add(feeding());
        List<Kind<?>> all = new ArrayList<>();
        List<Kind<?>> theirs = event.finish();
        Set<ResourceLocation> taken = new HashSet<>();
        for (Kind<?> k : theirs) taken.add(k.id());
        for (Kind<?> k : mine.finish()) if (!taken.contains(k.id())) all.add(event.finished(k));
        all.addAll(theirs);
        return all;
    }

    private static Kind<Shown> kind(RecipeType<?> type, List<Shown> recipes, ItemLike... blocks) {
        List<ItemStack> stations = new ArrayList<>();
        for (ItemLike b : blocks) stations.add(new ItemStack(b));
        return new Kind<>(BuiltInRegistries.RECIPE_TYPE.getKey(type), stations.get(0).getHoverName(), stations, recipes, s -> wet(type, s.page.get()), s -> s.id);
    }

    /** The game's own trick with a wet sponge: an empty bucket where the fuel goes comes out full. */
    private static Page wet(RecipeType<?> type, Page page) {
        return type == RecipeType.SMELTING && page.slots().stream().anyMatch(s -> s.role() == Slot.Role.IN && s.items().stream().anyMatch(i -> i.is(Items.WET_SPONGE))) ? page.plus(Component.translatable("vexi.sponge_bucket")) : page;
    }

    private static Slot in(Ingredient of) {
        return Slot.items(Slot.Role.IN, Arrays.stream(of.getItems()).filter(s -> !s.isEmpty()).toList());
    }

    private static Slot out(Recipe<?> recipe, RegistryAccess registries) {
        ItemStack made = recipe.getResultItem(registries);
        if (made == null || made.isEmpty()) throw new Book.NoPage(recipe.getClass().getName());   // it does not say what it makes
        return Slot.item(Slot.Role.OUT, made);
    }

    private static Page page(Recipe<?> recipe, RegistryAccess registries) {
        if (recipe instanceof CraftingRecipe r) return crafting(r, registries);
        if (recipe instanceof AbstractCookingRecipe r) return Page.flow(List.of(in(r.getIngredients().get(0))), List.of(out(r, registries)), r.getCookingTime(),
                r.getExperience() > 0 ? List.of(Component.translatable("vexi.experience", number(r.getExperience()))) : List.of());
        if (recipe instanceof StonecutterRecipe r) return Page.flow(List.of(in(r.getIngredients().get(0))), List.of(out(r, registries)), 0, List.of());
        if (recipe instanceof SmithingTransformRecipe r) return Page.row(List.of(in(r.template), in(r.base), in(r.addition)), out(r, registries));
        // an armor trim shows any armor with the trim on: no way to make the armor itself
        if (recipe instanceof SmithingTrimRecipe r) return Page.row(List.of(in(r.template), in(r.base), in(r.addition)), Slot.items(Slot.Role.SHOWN, trimmed(r, registries)));
        throw new Book.NoPage(recipe.getClass().getName());
    }

    private static Page crafting(CraftingRecipe r, RegistryAccess registries) {
        List<Ingredient> parts = r.getIngredients();
        if (parts.isEmpty() || parts.size() > 9) throw new Book.NoPage(r.getClass().getName());
        int wide = r instanceof ShapedRecipe s ? s.getWidth() : 3;
        boolean shape = r instanceof ShapedRecipe;
        if (!shape && parts.stream().anyMatch(Ingredient::isEmpty)) {   // a mod's own kind with holes in it, so it has a shape: the narrowest grid it says it fits
            shape = true;
            for (int w = 1; w < 3; w++) if (parts.size() % w == 0 && r.canCraftInDimensions(w, parts.size() / w)) {
                wide = w;
                break;
            }
        }
        return Page.grid(parts.stream().map(GameKinds::in).toList(), wide, out(r, registries), shape || parts.size() == 1 ? null : ANY_ORDER);
    }

    private static List<ItemStack> trimmed(SmithingTrimRecipe r, RegistryAccess registries) {
        ItemStack[] templates = r.template.getItems(), materials = r.addition.getItems();
        List<ItemStack> all = new ArrayList<>();
        if (templates.length > 0 && materials.length > 0) for (ItemStack base : r.base.getItems()) {
            ItemStack made = r.assemble(new SimpleContainer(templates[0], base, materials[all.size() % materials.length]), registries);
            if (!made.isEmpty()) all.add(made);
        }
        return all;
    }

    /** The game keeps no parts for these three, but anybody would look for them. */
    private static void dyed(List<Shown> to) {
        List<ItemStack> boxes = Stream.concat(Stream.of(ShulkerBoxBlock.getBlockByColor(null)), Arrays.stream(DyeColor.values()).map(ShulkerBoxBlock::getBlockByColor)).map(ItemStack::new).toList();
        for (DyeColor c : DyeColor.values()) {
            ItemStack made = new ItemStack(ShulkerBoxBlock.getBlockByColor(c));
            to.add(new Shown(null, () -> Page.grid(List.of(Slot.items(Slot.Role.IN, boxes.stream().filter(b -> !b.is(made.getItem())).toList()), in(Ingredient.of(TagKey.create(Registries.ITEM, new ResourceLocation("forge", "dyes/" + c.getName()))))), 3, Slot.item(Slot.Role.OUT, made), ANY_ORDER)));
        }
    }

    private static void tipped(List<Shown> to) {
        for (Potion p : BuiltInRegistries.POTION) {
            if (p.getEffects().isEmpty()) continue;
            Slot arrow = Slot.item(Slot.Role.IN, new ItemStack(Items.ARROW)), potion = Slot.item(Slot.Role.IN, PotionUtils.setPotion(new ItemStack(Items.LINGERING_POTION), p));
            ItemStack made = PotionUtils.setPotion(new ItemStack(Items.TIPPED_ARROW), p);
            made.setCount(8);
            to.add(new Shown(null, () -> Page.grid(List.of(arrow, arrow, arrow, arrow, potion, arrow, arrow, arrow, arrow), 3, Slot.item(Slot.Role.OUT, made), null)));
        }
    }

    private static void stews(List<Shown> to) {
        for (Holder<Item> flower : BuiltInRegistries.ITEM.getTagOrEmpty(ItemTags.SMALL_FLOWERS)) {
            SuspiciousEffectHolder what = SuspiciousEffectHolder.tryGet(flower.value());
            if (what == null) continue;
            ItemStack made = new ItemStack(Items.SUSPICIOUS_STEW);
            SuspiciousStewItem.saveMobEffect(made, what.getSuspiciousEffect(), what.getEffectDuration());
            to.add(new Shown(null, () -> Page.grid(Stream.of(Items.BROWN_MUSHROOM, Items.RED_MUSHROOM, Items.BOWL, flower.value()).map(i -> Slot.item(Slot.Role.IN, new ItemStack(i))).toList(), 3, Slot.item(Slot.Role.OUT, made), ANY_ORDER)));
        }
    }

    /** 0.7, 1, 0.35. */
    static String number(double n) {
        String s = String.format(Locale.ROOT, "%.2f", n);
        return s.contains(".") ? s.replaceAll("\\.?0+$", "") : s;
    }

    private record Brew(ItemStack ingredient, ItemStack from, ItemStack to) {}

    /** The brewing stand has no recipe files: every bottle is tried with everything that brews. */
    private static Kind<Brew> brewing(AddRecipes event, List<ItemStack> items) {
        List<ItemStack> ingredients = new ArrayList<>();
        Set<Item> seen = new HashSet<>();
        for (ItemStack s : items) if (seen.add(s.getItem()) && Loader.brews(s)) ingredients.add(s);
        List<ItemStack> bottles = new ArrayList<>();
        for (Item container : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION))
            for (Potion p : BuiltInRegistries.POTION) bottles.add(PotionUtils.setPotion(new ItemStack(container), p));
        for (ItemStack s : items) if (!s.is(Items.POTION) && !s.is(Items.SPLASH_POTION) && !s.is(Items.LINGERING_POTION) && Loader.bottle(s)) bottles.add(s);
        List<Brew> brews = new ArrayList<>();
        for (ItemStack bottle : bottles)
            for (ItemStack ingredient : ingredients) {
                ItemStack to = Loader.brewed(bottle, ingredient);
                if (!to.isEmpty() && !Same.thing(to, bottle)) brews.add(new Brew(ingredient, bottle, to));
            }
        // the first of a chain first: a water bottle before what is brewed from what it makes
        brews.sort(java.util.Comparator.comparingInt(b -> PotionUtils.getPotion(b.from) == Potions.WATER ? 0 : 1));
        return new Kind<>(new ResourceLocation("brewing"), new ItemStack(Items.BREWING_STAND).getHoverName(), List.of(new ItemStack(Items.BREWING_STAND)), brews,
                b -> Page.row(List.of(Slot.item(Slot.Role.IN, b.from), Slot.item(Slot.Role.IN, b.ingredient)), Slot.item(Slot.Role.OUT, b.to)).taking(PotionBrewing.BREWING_TIME_SECONDS * 20), b -> null);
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
    private static Kind<Compost> compost(List<ItemStack> items) {
        Map<Float, List<Item>> by = new TreeMap<>(Comparator.reverseOrder());
        Set<Item> seen = new HashSet<>();
        for (ItemStack s : items) if (seen.add(s.getItem())) {
            float chance = Loader.composts(new ItemStack(s.getItem()));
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

    public static final ResourceLocation COMPOST = new ResourceLocation("compostable");

    /** Food and the eggs of the animals it makes breed. */
    private record Food(Item item, List<ItemStack> eggs) {}

    /** What the game's own animals breed with: it has tags for only four of them. */
    private static boolean feeds(EntityType<?> type, ItemStack food) {
        return switch (BuiltInRegistries.ENTITY_TYPE.getKey(type).toString()) {
            case "minecraft:cow", "minecraft:mooshroom", "minecraft:sheep", "minecraft:goat" -> food.is(Items.WHEAT);
            case "minecraft:chicken" -> food.is(Items.WHEAT_SEEDS) || food.is(Items.MELON_SEEDS) || food.is(Items.PUMPKIN_SEEDS) || food.is(Items.BEETROOT_SEEDS) || food.is(Items.TORCHFLOWER_SEEDS) || food.is(Items.PITCHER_POD);
            case "minecraft:pig" -> food.is(Items.CARROT) || food.is(Items.POTATO) || food.is(Items.BEETROOT);
            case "minecraft:rabbit" -> food.is(Items.CARROT) || food.is(Items.GOLDEN_CARROT) || food.is(Items.DANDELION);
            case "minecraft:horse", "minecraft:donkey" -> food.is(Items.GOLDEN_CARROT) || food.is(Items.GOLDEN_APPLE) || food.is(Items.ENCHANTED_GOLDEN_APPLE);
            case "minecraft:llama", "minecraft:trader_llama" -> food.is(Items.HAY_BLOCK);
            case "minecraft:camel" -> food.is(Items.CACTUS);
            case "minecraft:cat", "minecraft:ocelot" -> food.is(Items.COD) || food.is(Items.SALMON);
            case "minecraft:wolf" -> food.getItem().getFoodProperties() != null && food.getItem().getFoodProperties().isMeat();
            case "minecraft:fox" -> food.is(ItemTags.FOX_FOOD);
            case "minecraft:axolotl" -> food.is(ItemTags.AXOLOTL_TEMPT_ITEMS);
            case "minecraft:bee" -> food.is(ItemTags.FLOWERS);
            case "minecraft:sniffer" -> food.is(ItemTags.SNIFFER_FOOD);
            case "minecraft:frog" -> food.is(Items.SLIME_BALL);
            case "minecraft:panda" -> food.is(Items.BAMBOO);
            case "minecraft:turtle" -> food.is(Items.SEAGRASS);
            case "minecraft:hoglin" -> food.is(Items.CRIMSON_FUNGUS);
            case "minecraft:strider" -> food.is(Items.WARPED_FUNGUS);
            default -> false;
        };
    }

    private static final int ANIMALS = 5;

    /** What animals eat: the game's own by the list above, mods' if they have a tag for it, like "yak_food" for a yak. */
    private static Kind<Food> feeding() {
        Map<Item, List<ItemStack>> by = new LinkedHashMap<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            SpawnEggItem spawns = Loader.egg(type);
            if (spawns == null) continue;
            ItemStack egg = new ItemStack(spawns);
            if (id.getNamespace().equals("minecraft")) {
                for (Item food : BuiltInRegistries.ITEM) if (feeds(type, new ItemStack(food))) by.computeIfAbsent(food, f -> new ArrayList<>()).add(egg);
            } else {
                for (Holder<Item> food : BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, id.withPath(id.getPath() + "_food")))) by.computeIfAbsent(food.value(), f -> new ArrayList<>()).add(egg);
            }
        }
        List<Food> all = new ArrayList<>();
        by.forEach((item, eggs) -> all.add(new Food(item, List.copyOf(eggs))));
        return new Kind<>(Viewer.id("feeding"), Component.translatable("vexi.feeding"), new ItemStack(Items.WHEAT), List.of(), all, GameKinds::fed, f -> null);
    }

    private static Page fed(Food f) {
        int n = f.eggs.size(), rows = Nums.clamp((n + ANIMALS - 1) / ANIMALS, 1, 4), columns = Math.min(n, ANIMALS), height = Math.max(rows * 18, Page.BIG);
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

    /** How long each thing burns in a furnace. Mods may answer for theirs, so it is asked on the game's thread. */
    public static Map<Item, Integer> fuels() {
        Map<Item, Integer> all = new LinkedHashMap<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) continue;
            try {
                int ticks = Loader.burns(new ItemStack(item));
                if (ticks > 0) all.put(item, ticks);
            } catch (RuntimeException | LinkageError e) {
                // a mod's item that can not say: no fuel
            }
        }
        return all;
    }

    private static Kind<Item> fuel(Map<Item, Integer> fuel) {
        return new Kind<>(new ResourceLocation("fuel"), Component.translatable("vexi.fuel"), new ItemStack(Items.COAL), List.of(), List.copyOf(fuel.keySet()), item -> {
            int ticks = fuel.get(item);
            return Page.flow(List.of(Slot.item(Slot.Role.IN, new ItemStack(item))), List.of(), 0,
                    List.of(Component.translatable("vexi.burns", number(ticks / 20.0), number(ticks / 200.0))));
        }, i -> null);
    }
}
