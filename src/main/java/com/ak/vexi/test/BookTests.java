package com.ak.vexi.test;

import com.ak.vexi.book.ByHand;
import com.ak.vexi.book.Fuels;
import com.ak.vexi.api.AddRecipes;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.Ask;
import com.ak.vexi.book.Book;
import com.ak.vexi.book.Places;
import com.ak.vexi.book.GameKinds;
import com.ak.vexi.loader.Loader;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.tree.Ways;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/** What is found when an item is looked up, on the game's real recipes. */
final class BookTests {
    private static Book game;

    private BookTests() {}

    static List<ItemStack> items(GameTestHelper h) {
        CreativeModeTabs.tryRebuildTabContents(h.getLevel().enabledFeatures(), false, h.getLevel().registryAccess());
        return CreativeModeTabs.searchTab().getDisplayItems().stream().map(ItemStack::copy).toList();
    }

    static Book make(GameTestHelper h, Consumer<AddRecipes> more) {
        return make(h, h.getLevel().recipeAccess().getRecipes(), more);
    }

    private static Book make(GameTestHelper h, Collection<RecipeHolder<?>> recipes) {
        return make(h, recipes, e -> {});
    }

    private static Book make(GameTestHelper h, Collection<RecipeHolder<?>> recipes, Consumer<AddRecipes> more) {
        var level = h.getLevel();
        AddRecipes event = new AddRecipes(level.registryAccess(), Loader.map(new ArrayList<>(recipes)));
        more.accept(event);
        List<ItemStack> items = items(h);
        return Book.make(items, GameKinds.addTo(event, SlotDisplayContext.fromLevel(level), Fuels.read(level)::get, ByHand.composts(level), items),
                Loader::name);
    }

    static Book game(GameTestHelper h) {
        if (game == null) game = make(h, e -> {});
        return game;
    }

    static List<String> kinds(List<Book.Tab> tabs) {
        return tabs.stream().map(t -> t.kind().id().getPath()).toList();
    }

    static void check(GameTestHelper h, boolean ok, String what) {
        h.assertTrue(ok, Component.literal(what));
    }

    static void same(GameTestHelper h, Object is, Object should, String what) {
        check(h, should.equals(is), what + ": " + is + ", should be " + should);
    }

    static void everyPage(GameTestHelper h) {
        Book book = game(h);
        same(h, kinds(IntStream.of(0).boxed().flatMap(i -> book.kinds().stream().map(k -> new Book.Tab(k, new int[0]))).toList()),
                List.of("crafting", "smelting", "blasting", "smoking", "campfire_cooking", "stonecutting", "smithing", "brewing", "fuel", "compostable", "stripping", "tilling", "paths", "copper", "feeding"), "the game's kinds");
        check(h, book.size() > 1500, "only " + book.size() + " recipes");
        for (int i = 0; i < book.size(); i++) {
            Page p = book.page(i);
            check(h, p != null, "recipe " + i + " has no page");
            same(h, book.height(i) + " " + book.texts(i) + " " + book.isListed(i) + " " + book.empty(i), p.height() + " " + p.lines().size() + " " + p.isListed() + " " + Places.empty(p), "the size kept for recipe " + i);
            check(h, p.width() + 21 <= 166 && p.height() <= 90, "a page is " + p.width() + " by " + p.height());
            check(h, p.arrowX() >= 0 || p.slots().size() != 1 || p.width() == 18, "one slot alone, as fuel has, is in the middle");
            for (int a = 0; a < p.slots().size(); a++) {
                Slot s = p.slots().get(a);
                check(h, s.x() >= 0 && s.y() >= 0 && s.x() + s.size() <= p.width() && s.y() + s.size() <= p.height(), "a slot sticks out of the page of " + book.key(i));
                check(h, p.arrowX() < 0 || s.x() + s.size() <= p.arrowX() || s.x() >= p.arrowX() + Page.ARROW_W, "a slot lies on the arrow of " + book.key(i));
                for (int b = 0; b < a; b++) {
                    Slot o = p.slots().get(b);
                    check(h, s.x() >= o.x() + o.size() || o.x() >= s.x() + s.size() || s.y() >= o.y() + o.size() || o.y() >= s.y() + s.size(), "two slots lie on each other in " + book.key(i));
                }
            }
        }
        for (Kind<?> k : book.kinds()) check(h, !k.icon().isEmpty(), k.id() + " has no icon");
    }

    private static Ask ask(Item item) {
        return Ask.of(new ItemStack(item));
    }

    static void recipes(GameTestHelper h) {
        Book book = game(h);
        same(h, kinds(book.recipes(ask(Items.IRON_INGOT))), List.of("crafting", "smelting", "blasting"), "ways to make an iron ingot");
        same(h, book.recipes(ask(Items.IRON_INGOT)).getFirst().recipes().length, 2, "ways to craft an iron ingot");
        same(h, book.recipes(ask(Items.BEDROCK)).size(), 0, "ways to make bedrock");
        for (Item item : List.of(Items.SPONGE, Items.IRON_INGOT)) for (Book.Tab t : book.recipes(ask(item))) for (int r : t.recipes())
            same(h, book.page(r).lines().toString().contains("vexi.sponge_bucket"), item == Items.SPONGE, "says that a bucket fills beside " + item);
        // each thing found really makes it
        for (Item item : List.of(Items.IRON_INGOT, Items.STICK, Items.TORCH, Items.STONE_BRICKS))
            for (Book.Tab t : book.recipes(ask(item)))
                for (int r : t.recipes()) check(h, book.page(r).slots().stream().anyMatch(s -> s.role() == Slot.Role.OUT && s.items().stream().anyMatch(i -> i.is(item))), "a recipe of " + item + " that makes none");
        // an item with something of its own is still that item
        ItemStack worn = new ItemStack(Items.IRON_PICKAXE);
        worn.setDamageValue(20);
        same(h, kinds(book.recipes(Ask.of(worn))), List.of("crafting"), "ways to make a worn pickaxe");
    }

    static void uses(GameTestHelper h) {
        Book book = game(h);
        List<Book.Tab> stick = book.uses(ask(Items.STICK));
        same(h, kinds(stick), List.of("crafting", "fuel"), "uses of a stick");
        check(h, stick.getFirst().recipes().length > 25, "few uses of a stick");
        same(h, stick.get(1).recipes().length, 1, "a stick as fuel");
        // by a tag: any plank makes sticks
        check(h, IntStream.of(book.uses(ask(Items.CHERRY_PLANKS)).getFirst().recipes()).anyMatch(r -> book.page(r).slots().getLast().items().getFirst().is(Items.STICK)), "cherry planks make no sticks");
        // a trim does not make the armor
        check(h, !kinds(book.recipes(ask(Items.DIAMOND_CHESTPLATE))).contains("smithing"), "a trim makes a chestplate");
        check(h, kinds(book.uses(ask(Items.DIAMOND_CHESTPLATE))).contains("smithing"), "a chestplate takes no trim");
        same(h, kinds(book.recipes(ask(Items.NETHERITE_CHESTPLATE))), List.of("smithing"), "ways to make a netherite chestplate");
    }

    /** What the server says, and what we take from the game's files if it says nothing. */
    static void fuels(GameTestHelper h) {
        var burns = Fuels.read(h.getLevel());
        same(h, burns.get(Items.COAL), new Fuels.Burn(1600, 1), "coal");
        same(h, burns.get(Items.LAVA_BUCKET), new Fuels.Burn(20000, 1), "a lava bucket");
        var files = h.getLevel().getServer().getResourceManager();
        burns.forEach((item, burn) -> {
            if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("minecraft")) same(h, Fuels.usual(item, id -> {
                try (var in = files.openAsReader(id)) {
                    return com.google.gson.JsonParser.parseReader(in);
                } catch (java.io.IOException e) {
                    return null;
                }
            }), burn, item + " without the server");
        });
    }

    static void stripping(GameTestHelper h) {
        Book book = game(h);
        Book.Tab made = book.recipes(ask(Items.STRIPPED_OAK_LOG)).stream().filter(t -> t.kind().id().getPath().equals("stripping")).findFirst().orElseThrow();
        same(h, made.recipes().length, 1, "ways to strip an oak log");
        Page p = book.page(made.recipes()[0]);
        check(h, p.slots().get(0).items().getFirst().is(Items.OAK_LOG) && p.slots().get(1).role() == Slot.Role.KEPT && p.slots().get(1).items().stream().anyMatch(i -> i.is(Items.DIAMOND_AXE)), "an oak log and any axe");
        for (var item : List.of(Items.OAK_LOG, Items.CRIMSON_HYPHAE, Items.BAMBOO_BLOCK, Items.IRON_AXE)) check(h, kinds(book.uses(ask(item))).contains("stripping"), item + " strips or is stripped");
        check(h, !kinds(book.recipes(ask(Items.OAK_LOG))).contains("stripping") && !kinds(book.uses(ask(Items.STRIPPED_OAK_LOG))).contains("stripping"), "not the other way round");
    }

    private static List<Page> pages(Book book, List<Book.Tab> tabs, String kind) {
        return tabs.stream().filter(t -> t.kind().id().getPath().equals(kind)).flatMapToInt(t -> IntStream.of(t.recipes())).mapToObj(book::page).toList();
    }

    private static List<Item> last(List<Page> pages) {
        return pages.stream().map(p -> p.slots().getLast().items().getFirst().getItem()).toList();
    }

    static void byHand(GameTestHelper h) {
        Book book = game(h);
        same(h, last(pages(book, book.uses(ask(Items.DIRT)), "tilling")), List.of(Items.FARMLAND), "dirt under a hoe");
        same(h, pages(book, book.recipes(ask(Items.FARMLAND)), "tilling").size(), 3, "ways to farmland");
        same(h, pages(book, book.recipes(ask(Items.HANGING_ROOTS)), "tilling").size(), 1, "roots from rooted dirt");
        same(h, last(pages(book, book.uses(ask(Items.PODZOL)), "paths")), List.of(Items.DIRT_PATH), "podzol under a shovel");
        same(h, pages(book, book.recipes(ask(Items.DIRT_PATH)), "paths").size(), 6, "ways to a path");
        same(h, Set.copyOf(last(pages(book, book.uses(ask(Items.COPPER_BLOCK.weathering().unaffected())), "copper"))), Set.of(Items.COPPER_BLOCK.waxed().unaffected(), Items.COPPER_BLOCK.weathering().exposed()), "what becomes of copper");
        same(h, pages(book, book.recipes(ask(Items.COPPER_BLOCK.weathering().oxidized())), "copper").getFirst().extra().from().name().getString(), "Ageing", "how copper turns green");
        check(h, pages(book, book.uses(ask(Items.COPPER_BLOCK.waxed().unaffected())), "copper").isEmpty(), "waxed copper ages");
    }

    /** Fills real composters and counts. */
    static void compost(GameTestHelper h) {
        Book book = game(h);
        same(h, pages(book, book.recipes(ask(Items.BONE_MEAL)), "compostable").size(), 5, "how well things fill a composter");
        BlockPos at = h.absolutePos(new BlockPos(0, 2, 0));
        for (Item item : List.of(Items.WHEAT_SEEDS, Items.APPLE, Items.CAKE)) {
            Page p = pages(book, book.uses(ask(item)), "compostable").getFirst();
            check(h, p.slots().getFirst().items().stream().anyMatch(s -> s.is(item)), item + " is not on its page");
            int times = 400, put = 0;
            for (int i = 0; i < times; i++) {
                BlockState state = Blocks.COMPOSTER.defaultBlockState();
                while (state.getValue(ComposterBlock.LEVEL) < 7) {
                    state = ComposterBlock.insertItem(null, state, h.getLevel(), new ItemStack(item), at);
                    put++;
                }
            }
            double real = (double) put / times;
            check(h, Math.abs(real - p.slots().getFirst().count()) < 1.2, "a composter took " + real + " " + item + ", we say " + p.slots().getFirst().count());
        }
        h.getLevel().setBlock(at, Blocks.AIR.defaultBlockState(), 2);
        var files = h.getLevel().getServer().getResourceManager();   // what the viewer says if the server says nothing
        ByHand.composts(h.getLevel().getServer().reloadableRegistries().lookup()).forEach((item, chance) -> {
            if (BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("minecraft")) same(h, ByHand.composts(item, id -> {
                try (var in = files.openAsReader(id.withPath(p -> "context_int_provider/" + p + ".json"))) {
                    return com.google.gson.JsonParser.parseReader(in);
                } catch (java.io.IOException e) {
                    return null;
                }
            }), chance, item + " without the server");
        });
    }

    /** Feeds every animal of the game everything: ours must say what makes it breed, and nothing else. */
    static void feeding(GameTestHelper h) {
        Book book = game(h);
        var player = Loader.nobody(h.getLevel(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "feeder"));
        List<String> wrong = new ArrayList<>();
        int loved = 0;
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (!(type.create(h.getLevel(), EntitySpawnReason.COMMAND) instanceof Animal) || SpawnEggItem.byId(type).isEmpty()) continue;
            Set<Item> ours = new HashSet<>(), real = new HashSet<>();
            for (Page p : pages(book, book.uses(ask(SpawnEggItem.byId(type).get().value())), "feeding")) ours.add(p.slots().getFirst().items().getFirst().getItem());
            for (Item item : BuiltInRegistries.ITEM) {
                if (!new ItemStack(item).is(net.minecraft.tags.TagKey.create(Registries.ITEM, BuiltInRegistries.ENTITY_TYPE.getKey(type).withSuffix("_food"))) && !ours.contains(item) && item.components().get(DataComponents.FOOD) == null) continue;
                Animal[] two = new Animal[2];   // a mule falls in love too, but nothing comes of it
                for (int i = 0; i < 2; i++) {
                    Animal one = two[i] = (Animal) type.create(h.getLevel(), EntitySpawnReason.COMMAND);
                    one.setPos(h.absoluteVec(new Vec3(0.5, 2, 0.5)));
                    if (one instanceof TamableAnimal t) t.tame(player);
                    if (one instanceof AbstractHorse t) t.setTamed(true);
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
                    one.mobInteract(player, InteractionHand.MAIN_HAND);
                }
                if (two[0].isInLove() && two[0].canMate(two[1]) && young(h, two)) real.add(item);
            }
            loved += real.size();
            if (!ours.equals(real)) wrong.add(BuiltInRegistries.ENTITY_TYPE.getKey(type) + " breeds with " + real + ", we say " + ours);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        same(h, wrong, List.of(), "animals");
        check(h, loved > 40, "only " + loved + " kinds of food");
    }

    private static boolean young(GameTestHelper h, Animal[] two) {
        try {
            return two[0].getBreedOffspring(h.getLevel(), two[1]) != null;
        } catch (IllegalArgumentException e) {   // llamas made by hand have no strength to pass on
            return true;
        }
    }

    static void potions(GameTestHelper h) {
        Book book = game(h);
        ItemStack swift = PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS), healing = PotionContents.createItemStack(Items.POTION, Potions.HEALING);
        List<Book.Tab> made = book.recipes(Ask.of(swift));
        same(h, kinds(made), List.of("brewing"), "ways to make a potion of swiftness");
        same(h, made.getFirst().recipes().length, 1, "ways to brew swiftness");
        Page p = book.page(made.getFirst().recipes()[0]);
        check(h, p.slots().get(1).items().getFirst().is(Items.SUGAR), "swiftness without sugar");
        check(h, p.ticks() == 400, "brewing takes " + p.ticks());
        check(h, !java.util.Arrays.equals(book.uses(Ask.of(swift)).getFirst().recipes(), book.uses(Ask.of(healing)).getFirst().recipes()), "two potions have the same uses");
    }

    private static Consumer<AddRecipes> pump() {
        Slot water = Slot.fluid(Slot.Role.IN, new FluidStack(Fluids.WATER, 1000)), lava = Slot.fluid(Slot.Role.OUT, new FluidStack(Fluids.LAVA, 250));
        return e -> e.add(new Kind<>(Identifier.parse("other:heater"), Component.literal("Heater"), List.of(new ItemStack(Items.MAGMA_BLOCK), new ItemStack(Items.OBSERVER)), List.of(1, 2),
                i -> Page.flow(List.of(water, Slot.item(Slot.Role.KEPT, new ItemStack(Items.BLAZE_ROD))), List.of(lava, Slot.item(Slot.Role.OUT, new ItemStack(Items.OBSIDIAN, i))), 100, List.of()), i -> null));
    }

    static void buckets(GameTestHelper h) {
        Book book = make(h, pump());
        check(h, kinds(book.uses(ask(Items.WATER_BUCKET))).contains("heater"), "a water bucket does not find what takes water");
        check(h, kinds(book.recipes(ask(Items.LAVA_BUCKET))).contains("heater"), "a lava bucket does not find what makes lava");
        same(h, kinds(book.recipes(Ask.of(new FluidStack(Fluids.LAVA, 5)))), List.of("heater"), "ways to make lava");
        check(h, !kinds(book.uses(ask(Items.BUCKET))).contains("heater"), "an empty bucket finds liquids");
    }

    static void stations(GameTestHelper h) {
        Book book = make(h, pump());
        List<Book.Tab> tabs = book.uses(ask(Items.STONECUTTER));
        same(h, tabs.getFirst().kind().id().getPath(), "stonecutting", "the first use of a stonecutter");
        check(h, tabs.getFirst().recipes().length > 200, "few stonecutter recipes");
        same(h, kinds(book.uses(ask(Items.OBSERVER))).getFirst(), "heater", "the second station's recipes");
        same(h, book.all(tabs.getFirst().kind()).getFirst().recipes().length, tabs.getFirst().recipes().length, "all of a kind");
    }

    static void otherKind(GameTestHelper h) {
        Book book = make(h, pump().andThen(e -> e.addStations(Identifier.withDefaultNamespace("smelting"), Items.LODESTONE)));
        Kind<?> smelting = book.kinds().get(1);
        check(h, smelting.stations().size() == 2 && smelting.stations().get(1).is(Items.LODESTONE), "another mod's furnace is no station");
        check(h, kinds(book.uses(ask(Items.BLAZE_ROD))).contains("heater"), "what is not used up is no use");
        int[] made = book.recipes(ask(Items.OBSIDIAN)).getFirst().recipes();
        same(h, made.length, 2, "ways to make obsidian");
        // recipes of one machine all have the same slots, liquids the last ones
        Slot water = Slot.fluid(Slot.Role.IN, new FluidStack(Fluids.WATER, 1000)), lava = Slot.fluid(Slot.Role.OUT, new FluidStack(Fluids.LAVA, 250));
        Slot dirt = Slot.item(Slot.Role.IN, new ItemStack(Items.DIRT)), stick = Slot.item(Slot.Role.IN, new ItemStack(Items.STICK)), gem = Slot.item(Slot.Role.OUT, new ItemStack(Items.BEDROCK));
        List<Page> mixes = List.of(Page.flow(List.of(dirt), List.of(gem), 1, List.of()), Page.flow(List.of(dirt, stick, stick, water), List.of(gem, lava), 1, List.of()), Page.flow(List.of(water), List.of(lava), 1, List.of(Component.literal("a line"))),
                Page.flow(List.of(dirt, dirt, dirt, dirt, water), List.of(gem), 1, List.of()));
        Book mixer = make(h, e -> e.add(Kind.of(Identifier.parse("other:mixer"), mixes, m -> m).stations(Items.DIRT).build()));
        Kind<?> mixing = mixer.kinds().stream().filter(k -> k.id().getPath().equals("mixer")).findFirst().orElseThrow();
        for (int r : mixer.all(mixing).getFirst().recipes()) {
            Page p = mixer.page(r), was = (Page) mixer.recipe(r);
            java.util.Set<String> places = new java.util.TreeSet<>();
            for (Slot s : p.slots()) check(h, places.add(s.x() + "," + s.y() + s.big()), "two things in one slot");
            for (Page.Part part : p.extra().parts()) check(h, part instanceof Page.Part.Cell c && places.add(c.x() + "," + c.y() + false), "an empty slot on another");
            same(h, places.toString(), "[0,0false, 0,18false, 18,0false, 18,18false, 36,0false, 36,18false, 92,0false, 92,18false]", "the mixer's slots");
            same(h, p.slots().stream().map(s -> s.role() + "" + s.items() + s.fluid()).toList(), was.slots().stream().map(s -> s.role() + "" + s.items() + s.fluid()).toList(), "what is in them, in order");
            for (Slot s : p.slots()) if (!s.fluid().isEmpty()) same(h, s.x() + "," + s.y(), s.role() == Slot.Role.OUT ? "92,18" : "36,18", "the liquid's place");
            same(h, mixer.height(r) + " " + mixer.empty(r) + " " + mixer.texts(r), p.height() + " " + Places.empty(p) + " " + p.lines().size(), "the size kept for a mix");
        }
        // nine things and a liquid: it stands beside them, so there are three rows
        List<Page> large = List.of(Page.flow(List.of(dirt), List.of(gem), 1, List.of()), Page.flow(List.of(dirt, dirt, dirt, dirt, dirt, dirt, dirt, dirt, dirt, water), List.of(gem), 1, List.of()));
        Book bench = make(h, e -> e.add(Kind.of(Identifier.parse("other:bench"), large, m -> m).stations(Items.DIRT).build()));
        for (int r : bench.all(bench.kinds().stream().filter(k -> k.id().getPath().equals("bench")).findFirst().orElseThrow()).getFirst().recipes()) {
            Page p = bench.page(r);
            same(h, p.width() + "x" + p.height() + " " + p.arrowX() + " " + bench.height(r) + " " + (p.slots().size() + p.extra().parts().size()), "139x54 82 54 11", "the bench's page");
            for (Slot s : p.slots()) if (!s.fluid().isEmpty()) same(h, s.x() + "," + s.y(), "57,36", "the liquid beside the rest");
            for (Slot s : p.slots()) check(h, s.role() != Slot.Role.OUT || s.big() && s.x() == 113, "the result's place");
        }
        // of the same id as the game's: theirs instead
        Book theirs = make(h, e -> e.add(new Kind<>(Identifier.withDefaultNamespace("smelting"), Component.literal("Mine"), List.of(new ItemStack(Items.FURNACE)), List.of(1),
                i -> Page.flow(List.of(Slot.item(Slot.Role.IN, new ItemStack(Items.DIRT))), List.of(Slot.item(Slot.Role.OUT, new ItemStack(Items.DIAMOND))), 1, List.of()), i -> null)));
        same(h, theirs.kinds().stream().filter(k -> k.id().getPath().equals("smelting")).toList().size(), 1, "smelting tabs");
    }

    static void broken(GameTestHelper h) {
        Book book = make(h, e -> e.add(new Kind<>(Identifier.parse("other:broken"), Component.literal("Broken"), List.of(new ItemStack(Items.DIRT)), List.of(0, 1, 2), i -> {
            if (i == 1) throw new IllegalStateException("on purpose, for the test");
            return Page.flow(List.of(Slot.item(Slot.Role.IN, new ItemStack(Items.DIRT))), List.of(Slot.item(Slot.Role.OUT, new ItemStack(Items.BEDROCK))), 0, List.of());
        }, i -> null)));
        same(h, book.recipes(ask(Items.BEDROCK)).getFirst().recipes().length, 2, "recipes that work");
        check(h, book.recipes(ask(Items.IRON_INGOT)).size() == 3, "a broken recipe hides others");
    }

    /** Two mods smelt the same dust, as Occultism and others do; a third gives other experience for it. */
    static void twins(GameTestHelper h) {
        List<RecipeHolder<?>> all = new ArrayList<>(h.getLevel().recipeAccess().getRecipes());
        all.add(smelt("one:dust", 0.7f));
        all.add(smelt("two:dust", 0.7f));
        all.add(smelt("three:dust", 0.1f));
        Book book = make(h, all);
        same(h, book.size(), game(h).size() + 2, "recipes with three more, two of them the same");
        int[] dust = book.uses(ask(Items.GLOWSTONE_DUST)).stream().filter(t -> t.kind().id().getPath().equals("smelting")).findFirst().orElseThrow().recipes();
        same(h, java.util.Arrays.stream(dust).mapToObj(i -> book.key(i).identifier().toString()).sorted().toList(), List.of("one:dust", "three:dust"), "what is shown");
        check(h, book.has(key("two:dust")), "the one left out counts as unknown, so another mod's page would show it again");
        same(h, book.shown("minecraft:smelting|two:dust"), "minecraft:smelting|one:dust", "a favourite of the one left out");
        same(h, book.shown("minecraft:smelting|three:dust"), "minecraft:smelting|three:dust", "a favourite of another");
        same(h, book.without(dust, Set.of(key("one:dust"))).length, 2, "left with one of the two hidden");
        same(h, book.without(dust, Set.of(key("one:dust"), key("two:dust"))).length, 1, "left with both hidden");
        Ways ways = new Ways(book, (t, to) -> Set.of());
        Thing gem = Thing.of(new ItemStack(Items.DIAMOND));
        check(h, ways.byId(gem, "minecraft:smelting|two:dust") == ways.byId(gem, "minecraft:smelting|one:dust") && ways.byId(gem, "minecraft:smelting|one:dust") != null, "a tree forgets the recipe picked for it");

        java.util.Collections.reverse(all);
        Book back = make(h, all);
        check(h, back.has(key("two:dust")) && back.shown("minecraft:smelting|two:dust").endsWith("|one:dust"), "which one is shown depends on the order they come in");
    }

    private static RecipeHolder<?> smelt(String id, float experience) {
        return new RecipeHolder<>(key(id), new SmeltingRecipe(new Recipe.CommonInfo(false), new AbstractCookingRecipe.CookingBookInfo(CookingBookCategory.MISC, ""), Ingredient.of(Items.GLOWSTONE_DUST),
                new ItemStackTemplate(Items.DIAMOND), experience, 200));
    }

    private static ResourceKey<Recipe<?>> key(String id) {
        return ResourceKey.create(Registries.RECIPE, Identifier.parse(id));
    }

    /** A source hides one recipe of a kind that also has some without a name. */
    static void without(GameTestHelper h) {
        Book book = game(h);
        int[] all = java.util.stream.IntStream.range(0, book.size()).toArray();
        int named = java.util.Arrays.stream(all).filter(i -> book.key(i) != null).findFirst().orElseThrow();
        check(h, java.util.Arrays.stream(all).anyMatch(i -> book.key(i) == null), "all have names");
        int[] left = book.without(all, java.util.Set.of(book.key(named)));
        same(h, left.length, all.length - 1, "all but one");
        check(h, java.util.Arrays.stream(left).noneMatch(i -> i == named), "the hidden one is there");
    }
}
