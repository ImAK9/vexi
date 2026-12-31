package com.ak.vexi.test;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Ask;
import com.ak.vexi.book.Book;
import com.ak.vexi.find.FindKinds;
import com.ak.vexi.find.Finder;
import com.ak.vexi.find.Finds;
import com.ak.vexi.find.LootReader;
import com.ak.vexi.find.OreReader;
import com.ak.vexi.find.TradeReader;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static com.ak.vexi.test.BookTests.check;
import static com.ak.vexi.test.BookTests.same;

/** Where things are found: the chances and heights we work out against what the game really does. */
final class FindTests {
    private static LootReader loot;
    private static Finds finds;
    private static Book book;

    private FindTests() {}

    private static LootReader loot(GameTestHelper h) {
        if (loot == null) loot = new LootReader(h.getLevel().getServer().reloadableRegistries().get());
        return loot;
    }

    /** Of the normal world: the tests' own is flat and has no ores. */
    static Finds finds(GameTestHelper h) {
        if (finds == null) {
            long from = System.nanoTime();
            finds = Finder.read(h.getLevel().getServer().reloadableRegistries().get(), WorldPresets.createNormalWorldDimensions(h.getLevel().registryAccess()).dimensions(), List.of(), new TradeReader(h.getLevel(), true));
            Viewer.LOG.info("Finds: {} ores, {} in all, in {} ms", finds.ores().size(), finds.size(), (System.nanoTime() - from) / 1_000_000);
        }
        return finds;
    }

    static Book book(GameTestHelper h) {
        if (book == null) book = Book.make(BookTests.items(h), FindKinds.of(finds(h)), id -> id);
        return book;
    }

    // ---- against real rolls ----

    /** Rolls a table and compares, for each item, how often there is any and how many there are on average. */
    private static void rolled(GameTestHelper h, ResourceLocation id, Map<String, double[]> expect, List<Finds.Loot> shown, int level, LootParams params, int times) {
        LootTable table = h.getLevel().getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
        Map<String, double[]> seen = new HashMap<>();   // times with any, sum, sum of squares
        RandomSource random = RandomSource.create(id.hashCode());
        for (int i = 0; i < times; i++) {
            Map<String, Integer> now = new HashMap<>();
            table.getRandomItemsRaw(new net.minecraft.world.level.storage.loot.LootContext.Builder(params).withOptionalRandomSeed(random.nextLong() | 1).create(java.util.Optional.empty()), s -> {
                if (!s.isEmpty()) now.merge(s.getItem() + s.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).potion().map(p -> " " + p.getRegisteredName()).orElse(""), s.getCount(), Integer::sum);
            });
            // what the page says: never more than that
            for (Finds.Loot l : shown) if (!l.is(Finds.UNSURE)) {
                int n = now.getOrDefault(l.item().getItem().toString(), 0), most = l.levels().get(Math.min(level, l.levels().size() - 1)).high();
                check(h, n <= most, id + " gave " + n + " " + l.item().getItem() + ", we say up to " + most);
            }
            now.forEach((item, n) -> {
                double[] d = seen.computeIfAbsent(item, x -> new double[3]);
                d[0]++;
                d[1] += n;
                d[2] += (double) n * n;
            });
        }
        for (String item : seen.keySet()) check(h, expect.containsKey(item), id + " gives " + item + ", which we do not know of");
        expect.forEach((item, e) -> {
            double[] s = seen.getOrDefault(item, new double[3]);
            double any = s[0] / times, mean = s[1] / times, spread = Math.sqrt(Math.max(e[0] * (1 - e[0]), 1e-9) / times), wide = Math.sqrt(Math.max(s[2] / times - mean * mean, e[1]) / times);
            check(h, Math.abs(any - e[0]) <= 5.5 * spread + 5.0 / times, id + ": " + item + " in " + any + " of the rolls, we say " + e[0]);
            check(h, Math.abs(mean - e[1]) <= 5.5 * wide + 5.0 / times, id + ": " + mean + " " + item + " on average, we say " + e[1]);
        });
    }

    static void chests(GameTestHelper h) {
        LootReader r = loot(h);
        int n = 0;
        for (ResourceLocation id : r.chests()) {
            if (r.mentions(id, "exploration_map")) continue;   // these look for the place the map leads to, each time
            rolled(h, id, r.expect(id, null, "", 0), List.of(), 0, new LootParams.Builder(h.getLevel()).withParameter(LootContextParams.ORIGIN, Vec3.ZERO).create(LootContextParamSets.CHEST), 1500);
            n++;
        }
        check(h, n > 50, "only " + n + " chests rolled");
        same(h, r.unread(), 0, "tables that could not be read");
    }

    static void blocks(GameTestHelper h) {
        LootReader r = loot(h);
        var fortune = h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE);
        int n = 0;
        for (int level : new int[]{0, 3}) {
            for (Block b : BuiltInRegistries.BLOCK) {
                ResourceLocation id = b.getLootTable().location();
                if (id == null || r.mentions(id, "location_check") || r.mentions(id, "entity_properties")) continue;
                ItemStack tool = LootReader.plainTool(b);
                if (level > 0) tool.enchant(fortune, level);
                LootParams params = new LootParams.Builder(h.getLevel()).withParameter(LootContextParams.ORIGIN, Vec3.ZERO).withParameter(LootContextParams.TOOL, tool)
                        .withParameter(LootContextParams.BLOCK_STATE, b.defaultBlockState()).create(LootContextParamSets.BLOCK);
                rolled(h, id, r.expect(id, b.defaultBlockState(), "fortune", level), r.block(b), level, params, r.mentions(id, "apply_bonus") || r.mentions(id, "table_bonus") ? 3000 : 20);
                n++;
            }
        }
        check(h, n > 1500, "only " + n + " blocks rolled");
    }

    static void mobs(GameTestHelper h) {
        LootReader r = loot(h);
        var looting = h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LOOTING);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        for (int level : new int[]{0, 2, 3}) {
            ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
            if (level > 0) sword.enchant(looting, level);
            player.setItemSlot(EquipmentSlot.MAINHAND, sword);
            for (EntityType<?> type : List.of(EntityType.BLAZE, EntityType.COW, EntityType.SKELETON, EntityType.WITHER_SKELETON, EntityType.ENDERMAN, EntityType.WITCH, EntityType.ZOMBIE, EntityType.EVOKER, EntityType.CHICKEN)) {
                var source = h.getLevel().damageSources().playerAttack(player);
                ResourceLocation id = type.getDefaultLootTable().location();
                LootParams params = new LootParams.Builder(h.getLevel()).withParameter(LootContextParams.THIS_ENTITY, type.create(h.getLevel())).withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                        .withParameter(LootContextParams.DAMAGE_SOURCE, source).withParameter(LootContextParams.ATTACKING_ENTITY, player).withParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, player)
                        .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, player).create(LootContextParamSets.ENTITY);
                rolled(h, id, r.expect(id, null, "looting", level), r.mob(type), level, params, 6000);
            }
        }
    }

    // ---- what is said about it ----

    private static Finds.Loot one(GameTestHelper h, List<Finds.Loot> all, Item item) {
        List<Finds.Loot> found = all.stream().filter(l -> l.item().is(item)).toList();
        same(h, found.size(), 1, "times " + item + " is there");
        return found.getFirst();
    }

    private static List<Integer> percents(Finds.Loot l) {
        return l.levels().stream().map(x -> Math.round(x.chance() * 1000)).toList();
    }

    static void words(GameTestHelper h) {
        LootReader r = loot(h);
        Finds.Loot flint = one(h, r.block(Blocks.GRAVEL), Items.FLINT);
        same(h, percents(flint), List.of(100, 143, 250, 1000), "flint from gravel, in thousandths");
        same(h, flint.only(), 0, "what flint needs");
        same(h, r.block(Blocks.GRAVEL).stream().filter(l -> l.item().is(Items.GRAVEL)).toList().size(), 0, "gravel from gravel");
        same(h, one(h, r.block(Blocks.CARROTS), Items.CARROT).levels().getLast().high(), 8, "the most carrots with Fortune III");
        same(h, one(h, r.block(Blocks.CAVE_VINES), Items.GLOW_BERRIES).only(), Finds.STATE, "what glow berries need");
        Finds.Loot rod = one(h, r.mob(EntityType.BLAZE), Items.BLAZE_ROD);
        same(h, rod.only(), Finds.PLAYER, "what a blaze rod needs");
        same(h, rod.levels().stream().map(l -> l.low() + "-" + l.high()).toList(), List.of("0-1", "0-2", "0-3", "0-4"), "blaze rods with Looting");
        check(h, Math.abs(rod.any() - 0.5) < 0.001, "a blaze gives a rod " + rod.any());
        same(h, one(h, r.mob(EntityType.WITCH), Items.GLOWSTONE_DUST).levels().getFirst().high(), 6, "the most glowstone from a witch, who may give some three times");
        same(h, percents(one(h, r.mob(EntityType.WITHER_SKELETON), Items.WITHER_SKELETON_SKULL)), List.of(25, 35, 45, 55), "skulls, in thousandths");
        same(h, one(h, r.block(Blocks.GLASS), Items.GLASS).only(), Finds.SILK, "what glass needs");
        same(h, one(h, r.block(Blocks.OAK_LEAVES), Items.OAK_LEAVES).only(), Finds.SILK | Finds.SHEARS, "what leaves need");
        same(h, percents(one(h, r.block(Blocks.OAK_LEAVES), Items.OAK_SAPLING)).getFirst(), 50, "saplings, in thousandths");
        same(h, one(h, r.block(Blocks.WHEAT), Items.WHEAT).only(), Finds.GROWN, "what wheat needs");
        Finds.Loot iron = one(h, r.block(Blocks.IRON_ORE), Items.RAW_IRON);
        same(h, iron.levels().stream().map(Finds.Level::high).toList(), List.of(1, 2, 3, 4), "raw iron with Fortune");
        same(h, one(h, r.block(Blocks.IRON_ORE), Items.IRON_ORE).only(), Finds.SILK, "what iron ore needs to stay whole");
        for (Block plain : List.of(Blocks.DIRT, Blocks.OAK_SLAB, Blocks.OAK_DOOR, Blocks.OAK_PLANKS, Blocks.TNT, Blocks.CANDLE)) same(h, r.block(plain).size(), 0, "news about " + plain);
        check(h, one(h, r.mob(EntityType.SLIME), Items.SLIME_BALL).is(Finds.UNSURE), "only small slimes drop balls, and we say more");
        check(h, one(h, r.mob(EntityType.SHEEP), Items.WHITE_WOOL).is(Finds.UNSURE), "white wool from any sheep");
        check(h, !one(h, r.mob(EntityType.COW), Items.BEEF).is(Finds.UNSURE), "beef is not sure");
        check(h, r.chest(ResourceLocation.parse("minecraft:chests/simple_dungeon")).stream().anyMatch(l -> l.item().is(Items.ENCHANTED_BOOK)), "no enchanted book in a dungeon");
        check(h, finds(h).sources().stream().noneMatch(s -> s.id().getPath().equals("chests/trial_chambers/reward_common")), "a part of a chest's loot is shown as a chest");
    }

    static void ores(GameTestHelper h) {
        dimensions(h);
        List<Finds.Ore> iron = ores(h, Items.IRON_ORE);
        same(h, iron.size(), 1, "pages for iron ore");
        same(h, caption(h, Items.RAW_IRON), "Most at Y 16", "raw iron");
        same(h, under(h, Items.RAW_IRON), List.of("In mountains also at Y 232", "About 6 blocks a vein"), "iron, most of whose tries are in the air");
        same(h, caption(h, Items.COAL) + ", " + under(h, Items.COAL).getFirst(), "Most at Y 96, In mountains also at Y 136", "coal");
        same(h, caption(h, Items.EMERALD), "Most at Y 232", "emeralds");
        same(h, under(h, Items.EMERALD).getFirst(), "Only mountains are that high", "emeralds");
        check(h, under(h, Items.DIAMOND).stream().noneMatch(l -> l.contains("ountain")), "diamonds are in mountains");
        same(h, caption(h, Items.DIAMOND), "Most at the bottom", "diamonds");
        same(h, caption(h, Items.LAPIS_LAZULI), "Most at Y 0", "lapis");
        same(h, caption(h, Items.QUARTZ), "Y 10 to 117", "quartz");
        check(h, iron.getFirst().biomes().isEmpty(), "iron is not everywhere");
        check(h, !ores(h, Items.EMERALD_ORE).getFirst().biomes().isEmpty(), "emeralds are everywhere");
        List<Finds.Ore> gold = ores(h, Items.GOLD_ORE);
        same(h, gold.size(), 2, "pages for gold ore");   // there is more in the badlands
        check(h, gold.get(0).biomes().isEmpty() && gold.get(1).biomes().size() == 3, "gold's biomes: " + gold.get(1).biomes());
        same(h, ores(h, Items.ANCIENT_DEBRIS).getFirst().dimension().getPath(), "the_nether", "where debris is");
        check(h, finds(h).ores().stream().noneMatch(o -> o.gives().stream().anyMatch(s -> s.is(Items.FLINT))), "flint lies in the ground");
        same(h, java.util.stream.Stream.of(Items.RAW_IRON, Items.QUARTZ, Items.FLINT, Items.LEATHER, Items.OAK_LOG, Items.STICKY_PISTON).map(i -> hint(h, i)).toList(),
                List.of("Iron Ore, Most at Y 16", "Nether Quartz Ore, Y 10 to 117", "Gravel", "Cow", "", ""), "where the guide sends a player");
    }

    private static String hint(GameTestHelper h, Item item) {
        FindKinds.Hint hint = FindKinds.hint(finds(h), new ItemStack(item), net.minecraft.resources.ResourceLocation.withDefaultNamespace("overworld"));
        return hint == null ? "" : hint.from().getString() + (hint.at() == null ? "" : ", " + hint.at().getString());
    }

    private static List<Finds.Ore> ores(GameTestHelper h, Item block) {
        return finds(h).ores().stream().filter(o -> o.blocks().contains(block)).toList();
    }

    private static void dimensions(GameTestHelper h) {
        List<String> all = new java.util.ArrayList<>(List.of("twilightforest:twilight_forest", "minecraft:the_end", "aether:the_aether", "minecraft:overworld", "minecraft:the_nether"));
        all.sort(java.util.Comparator.comparing(net.minecraft.resources.ResourceLocation::parse, OreReader.ORDER));
        same(h, all, List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end", "aether:the_aether", "twilightforest:twilight_forest"), "the order of dimensions");
    }

    private static String caption(GameTestHelper h, Item item) {
        return pages(h, item, "ores").getFirst().extra().chart().caption().getString();
    }

    private static List<String> under(GameTestHelper h, Item item) {
        return pages(h, item, "ores").getFirst().lines().stream().map(net.minecraft.network.chat.Component::getString).toList();
    }

    private static List<Page> pages(GameTestHelper h, Item item, String kind) {
        return book(h).recipes(Ask.of(new ItemStack(item))).stream().filter(t -> t.kind().id().getPath().equals(kind)).flatMapToInt(t -> IntStream.of(t.recipes())).mapToObj(book(h)::page).toList();
    }

    /** Our veins against the game's own, placed in a block of stone. */
    static void veins(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(0, 40, 0));
        int r = 9;
        List<BlockPos> room = BlockPos.betweenClosedStream(at.offset(-r, -r, -r), at.offset(r, r, r)).map(BlockPos::immutable).toList();
        room.forEach(p -> level.setBlock(p, Blocks.STONE.defaultBlockState(), 2));
        RandomSource random = RandomSource.create(7);
        for (String name : List.of("ore_iron", "ore_coal", "ore_lapis")) {
            var feature = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).get(ResourceLocation.withDefaultNamespace(name));
            int size = ((net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration) feature.config()).size, times = 250, blocks = 0;
            for (int i = 0; i < times; i++) {
                feature.place(level, level.getChunkSource().getGenerator(), random, at);
                for (BlockPos p : room) if (!level.getBlockState(p).is(Blocks.STONE)) {
                    blocks++;
                    level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
                }
            }
            double real = (double) blocks / times, ours = OreReader.veinSize(size);
            check(h, Math.abs(real - ours) < 0.08 * real, "a vein of " + name + " has " + real + " blocks, we say " + ours);
        }
        room.forEach(p -> level.setBlock(p, Blocks.AIR.defaultBlockState(), 2));
    }

    /** Our heights against the game's own dice, for every feature that has any. */
    static void heights(GameTestHelper h) {
        List<String> bad = OreReader.compareHeights(h.getLevel().registryAccess(), WorldPresets.createNormalWorldDimensions(h.getLevel().registryAccess()).dimensions().get(LevelStem.OVERWORLD), 20_000);
        same(h, bad, List.of(), "features whose heights we have wrong");
    }

    static void pages(GameTestHelper h) {
        Book b = book(h);
        same(h, b.kinds().stream().map(k -> k.id().getPath()).toList(), List.of("ores", "blocks", "mobs", "gifts", "fishing", "trades", "barter", "brushing", "chests"), "kinds");
        check(h, b.kinds().stream().allMatch(k -> FindKinds.isPlace(k.id())), "a kind counts as a recipe");
        same(h, java.util.stream.Stream.of("vexi:build", "minecraft:crafting", "jeresources:worldgen", "jeresources:enchantment", "jei_biome:biome_blocks", "twilightforest:ores").filter(t -> FindKinds.isPlace(net.minecraft.resources.ResourceLocation.parse(t))).toList(), List.of("jeresources:worldgen", "jei_biome:biome_blocks"), "other tabs");
        same(h, java.util.stream.Stream.of("minecraft:tag_recipes/block", "jeresources:worldgen", "minecraft:crafting").sorted(java.util.Comparator.comparingInt(t -> FindKinds.rank(net.minecraft.resources.ResourceLocation.parse(t)))).toList(), List.of("minecraft:crafting", "jeresources:worldgen", "minecraft:tag_recipes/block"), "the order of the tabs");
        for (int i = 0; i < b.size(); i++) {
            Page p = b.page(i);
            check(h, p != null && p.extra().from() != null, "a page says not where it is from");
            check(h, p.width() <= 174 && p.height() <= 90, "a page is " + p.width() + " by " + p.height());
        }
        same(h, b.kinds().stream().map(k -> k.icon().getItem()).toList(), List.of(Items.GRASS_BLOCK, Items.IRON_PICKAXE, Items.ZOMBIE_HEAD, Items.SHEARS, Items.FISHING_ROD, Items.EMERALD, Items.GOLD_INGOT, Items.BRUSH, Items.CHEST), "the tabs");
        List<Page> ingot = pages(h, Items.IRON_INGOT, "chests");
        check(h, ingot.size() > 15, "few chests with iron");
        same(h, ingot.getFirst().extra().rows().getFirst().name().getString(), "Buried Treasure", "the best chest for iron");
        same(h, ingot.getFirst().extra().rows().getFirst().value().getString(), "99%", "iron in a buried treasure");
        FindKinds.Inside treasure = java.util.stream.IntStream.range(0, b.size()).mapToObj(i -> FindKinds.inside(b.recipe(i))).filter(i -> i != null && i.id().getPath().equals("chests/buried_treasure")).findFirst().orElseThrow();
        same(h, treasure.things().getFirst().item().getItem(), Items.HEART_OF_THE_SEA, "the surest thing in a buried treasure");
        check(h, treasure.things().size() > 8 && treasure.things().stream().anyMatch(t -> t.item().is(Items.IRON_INGOT) && t.chance().equals("99%")), "all of a buried treasure");
        Page rod = pages(h, Items.BLAZE_ROD, "mobs").getFirst();
        same(h, rod.extra().from().title().getString(), "Dropped by Blaze", "where a blaze rod is from");
        same(h, rod.slots().getLast().mark().getString(), "0-1", "how many blaze rods");
        same(h, rod.lines().stream().map(net.minecraft.network.chat.Component::getString).toList(), List.of("Only if a player kills it", "Looting: up to 1 more a level"), "about a blaze rod");
        Page flint = pages(h, Items.FLINT, "blocks").getFirst();
        same(h, flint.extra().rows().stream().map(r -> r.name().getString() + " " + r.value().getString()).toList(), List.of("Fortune I 14%", "Fortune II 25%", "Fortune III 100%"), "flint with Fortune");
        same(h, page(h, Items.NAME_TAG, "fishing"), "Treasure: 0.8% | Only in open water | Luck of the Sea I 1.2%, Luck of the Sea II 1.5%, Luck of the Sea III 1.9%", "a name tag");
        same(h, page(h, Items.ENDER_PEARL, "barter"), "Piglin: 2-4 | 2.2% chance | ", "an ender pearl");
        same(h, java.util.stream.IntStream.range(0, b.size()).mapToObj(b::page).flatMap(p -> p.slots().stream()).filter(s -> s.stuff() != null).map(s -> s.stuff().id().getPath().substring(6)).distinct().sorted().toList(), List.of("beetroots", "carrots", "cave_vines", "nether_wart", "pitcher_crop", "potatoes", "sweet_berry_bush", "wheat"), "blocks that are drawn as they grow");
        Page wheat = pages(h, Items.WHEAT, "blocks").getFirst();
        same(h, wheat.slots().getFirst().stuff().name().getString(), "Wheat Crops", "what wheat is from");
        same(h, b.using(com.ak.vexi.api.Ask.of(wheat.slots().getFirst().stuff())).size(), 2, "what wheat crops drop");
        check(h, b.using(com.ak.vexi.api.Ask.of(Items.WHEAT_SEEDS)).size() >= 2, "seeds do not find what they grow into");
        same(h, page(h, Items.WHITE_WOOL, "gifts"), "Sheep: 1-3 |  | ", "white wool");
        same(h, pages(h, Items.EGG, "gifts").getFirst().lines().stream().map(net.minecraft.network.chat.Component::getString).toList(), List.of("Lays one now and then"), "an egg");
        same(h, page(h, Items.SLIME_BALL, "gifts"), "Panda: 0.1% | When a baby sneezes | ", "a panda's slime");
        same(h, page(h, Items.ARCHER_POTTERY_SHERD, "brushing").replaceAll(":.*", ""), "Desert Pyramid", "where an archer's sherd is");
        same(h, page(h, Items.PUMPKIN_SEEDS, "blocks").contains("Only with shears"), true, "pumpkin seeds from a pumpkin");
        check(h, pages(h, Items.HONEYCOMB, "blocks").stream().anyMatch(p -> p.extra().from().name().getString().equals("Bee Nest")), "no honeycomb in a nest");
        same(h, page(h, Items.BAMBOO, "fishing"), "Junk: 0.9% | Only in jungles | Luck of the Sea I 0.7%, Luck of the Sea II 0.6%, Luck of the Sea III 0.4%", "bamboo");
        FindKinds.Inside junk = list(b, "gameplay/fishing/junk"), piglin = list(b, "gameplay/piglin_bartering"), librarian = list(b, "trades/librarian");
        same(h, junk.things().getFirst().item().getItem() + " " + junk.things().getFirst().chance(), "minecraft:lily_pad 1.7%", "the likeliest junk");
        check(h, junk.things().stream().noneMatch(t -> t.chance().equals("?")), "junk nobody knows the chance of");
        same(h, junk.things().stream().filter(t -> t.item().is(Items.BAMBOO)).map(t -> t.note().getString()).toList(), List.of("Only in jungles"), "bamboo in the list");
        same(h, piglin.things().stream().filter(t -> t.item().is(Items.CRYING_OBSIDIAN)).map(t -> t.count() + " " + t.chance()).toList(), List.of("1-3 8.7%"), "crying obsidian from a piglin");
        same(h, librarian.icon().getItem(), Items.LECTERN, "a librarian's block");
        same(h, librarian.lines().stream().filter(l -> l instanceof FindKinds.Head).map(l -> ((FindKinds.Head) l).text().getString()).toList(), List.of("Novice", "Apprentice", "Journeyman", "Expert", "Master"), "a librarian's levels");
        same(h, librarian.lines().stream().filter(l -> l instanceof FindKinds.Deal d && (d.item().items().getFirst().is(Items.PAPER) || d.item().items().getFirst().is(Items.BOOKSHELF))).map(l -> ((FindKinds.Deal) l).name().getString() + ": " + ((FindKinds.Deal) l).tip().stream().map(net.minecraft.network.chat.Component::getString).toList()).toList(),
                List.of("24 Paper: [+1 Emerald, 67% of them offer it, Restocks after 16 trades]", "Bookshelf: [9 Emerald, 67% of them offer it, Restocks after 12 trades]"), "a librarian's prices");
        Page book = pages(h, Items.ENCHANTED_BOOK, "trades").stream().filter(p -> p.extra().from().name().getString().equals("Librarian")).findFirst().orElseThrow();
        same(h, book.lines().stream().map(net.minecraft.network.chat.Component::getString).filter(l -> !l.startsWith("Only from")).toList(), List.of("With a random enchantment", "Restocks after 12 trades", "How many of them offer it:"), "about a librarian's book");   // the tests' world has the game's trial trades, by biome
        check(h, book.extra().rows().size() > 1 && book.extra().rows().getFirst().name().getString().equals("Novice") && book.extra().rows().stream().allMatch(r -> r.value().getString().endsWith("%")), "which librarians sell books: " + book.extra().rows());
        same(h, pages(h, Items.BOOKSHELF, "trades").getFirst().lines().stream().map(net.minecraft.network.chat.Component::getString).toList(), List.of("Restocks after 12 trades", "Novice: 67% of them offer it"), "about a librarian's bookshelf");
        for (var job : BuiltInRegistries.VILLAGER_PROFESSION.keySet()) if (!List.of("none", "nitwit").contains(job.getPath())) check(h, !list(b, "trades/" + job.getPath()).icon().is(Items.EMERALD), "no block for a " + job);
        check(h, list(b, "zombie") != null && list(b, "trades/wandering_trader").lines().stream().allMatch(l -> l instanceof FindKinds.Deal), "lists of a zombie and the wandering trader");
        for (int i = 0; i < b.size(); i++) check(h, FindKinds.opens(b.recipe(i)) == (FindKinds.inside(b.recipe(i)) != null), "a name that opens nothing");
        check(h, b.uses(Ask.of(new ItemStack(Items.VILLAGER_SPAWN_EGG))).stream().anyMatch(t -> t.kind().id().getPath().equals("trades") && t.recipes().length > 200), "a villager's egg finds few trades");
        // the other way round: what does a blaze give, what comes of gravel
        check(h, !b.uses(Ask.of(new ItemStack(Items.BLAZE_SPAWN_EGG))).isEmpty(), "a blaze's egg finds no drops");
        check(h, !b.uses(Ask.of(new ItemStack(Items.GRAVEL))).isEmpty(), "gravel finds no flint");
    }

    /** What a click on a name shows. */
    private static FindKinds.Inside list(Book b, String id) {
        return IntStream.range(0, b.size()).mapToObj(i -> FindKinds.inside(b.recipe(i))).filter(i -> i != null && i.id().getPath().equals(id)).findFirst().orElseThrow();
    }

    /** "Piglin: 2-4 | lines | rows", for the first page. */
    private static String page(GameTestHelper h, Item item, String kind) {
        List<Page> all = pages(h, item, kind);
        check(h, !all.isEmpty(), "nothing about " + item + " in " + kind);
        Page p = all.getFirst();
        var mark = p.slots().getLast().mark();
        return p.extra().from().name().getString() + ": " + (mark == null ? "" : mark.getString()) + " | " + String.join(", ", p.lines().stream().map(net.minecraft.network.chat.Component::getString).toList())
                + " | " + String.join(", ", p.extra().rows().stream().map(r -> r.name().getString() + " " + r.value().getString()).toList());
    }

    /** Fishing with and without luck, piglins, brushing and gifts. */
    static void others(GameTestHelper h) {
        LootReader r = loot(h);
        var level = h.getLevel();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var hook = new net.minecraft.world.entity.projectile.FishingHook(player, level, 0, 0);
        check(h, hook.isOpenWaterFishing(), "a new hook is not in open water");
        ResourceLocation fishing = ResourceLocation.withDefaultNamespace("gameplay/fishing");
        for (int luck : new int[]{0, 1, 3}) rolled(h, fishing, r.expect(fishing, null, "luck", luck), List.of(), 0, new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO).withParameter(LootContextParams.TOOL, new ItemStack(Items.FISHING_ROD))
                .withParameter(LootContextParams.THIS_ENTITY, hook).withLuck(luck).create(LootContextParamSets.FISHING), 20_000);
        int n = 0;
        for (Finds.Where w : List.of(Finds.Where.BARTER, Finds.Where.BRUSH, Finds.Where.GIFT)) for (ResourceLocation id : r.tables(w)) {
            ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE, id);
            if (r.mentions(id, "/variant") || !level.getServer().reloadableRegistries().getKeys(Registries.LOOT_TABLE).contains(id)) continue;   // these ask the mob, or are only in the game's code: see below
            var set = level.getServer().reloadableRegistries().getLootTable(key).getParamSet();
            var params = new LootParams.Builder(level);
            if (set.getAllowed().contains(LootContextParams.THIS_ENTITY)) params.withParameter(LootContextParams.THIS_ENTITY, player);
            for (var p : set.getRequired()) {
                if (p == LootContextParams.ORIGIN) params.withParameter(LootContextParams.ORIGIN, Vec3.ZERO);
                if (p == LootContextParams.TOOL) params.withParameter(LootContextParams.TOOL, new ItemStack(Items.SHEARS));
            }
            rolled(h, id, r.expect(id, null, "", 0), List.of(), 0, params.create(set), 4000);
            n++;
        }
        check(h, n > 22, "only " + n + " tables rolled");
    }

    /** Lets real villagers of every kind make up their offers and compares, with the game's trial trades and with its usual ones. */
    static void trades(GameTestHelper h) {
        check(h, h.getLevel().enabledFeatures().contains(net.minecraft.world.flag.FeatureFlags.TRADE_REBALANCE), "the tests' world has no trial trades");
        List<Finds.Trade> trial = finds(h).trades(), usual = new TradeReader(h.getLevel(), false).all();
        int offers = 0;
        for (var job : BuiltInRegistries.VILLAGER_PROFESSION) {
            if (job == net.minecraft.world.entity.npc.VillagerProfession.CARTOGRAPHER) continue;   // looks for the place each map leads to
            for (var type : BuiltInRegistries.VILLAGER_TYPE) for (int level = 1; level <= 5; level++) {
                ResourceLocation who = BuiltInRegistries.VILLAGER_PROFESSION.getKey(job), origin = BuiltInRegistries.VILLAGER_TYPE.getKey(type);
                int now = level;
                String name = origin.getPath() + " " + who.getPath() + " " + level;
                offers += offered(h, trial, who, level, origin, name + " (trial)", () -> {
                    var v = new net.minecraft.world.entity.npc.Villager(EntityType.VILLAGER, h.getLevel());
                    v.setVillagerData(v.getVillagerData().setType(type).setProfession(job).setLevel(now));
                    return v.getOffers();
                });
                var usually = net.minecraft.world.entity.npc.VillagerTrades.TRADES.get(job);
                if (usually == null) continue;
                var v = new net.minecraft.world.entity.npc.Villager(EntityType.VILLAGER, h.getLevel());
                v.setVillagerData(v.getVillagerData().setType(type).setProfession(job).setLevel(now));
                offers += offered(h, usual, who, level, origin, name, () -> picked(h, v, usually.get(now), 2));
            }
        }
        check(h, offers > 40_000, "only " + offers + " offers");
        for (List<Finds.Trade> all : List.of(trial, usual)) {
            var trader = all.stream().filter(t -> t.who().equals(Finds.Trade.WANDERER)).toList();
            check(h, trader.size() > 60, "only " + trader.size() + " offers of the wandering trader");
            check(h, all.stream().noneMatch(t -> t.gives().isEmpty() || t.uses() == 0), "offers that sell out after an unknown time");
            same(h, all.stream().filter(t -> t.who().getPath().equals("librarian") && t.level() == 2 && t.gives().is(Items.ENCHANTED_BOOK)).mapToInt(Finds.Trade::high).max().orElse(0), 64, "the most a book costs");
            same(h, all.stream().filter(t -> t.who().getPath().equals("cartographer") && t.gives().is(Items.FILLED_MAP)).count() >= 3, true, "maps of a cartographer");
        }
        var wanderer = new net.minecraft.world.entity.npc.WanderingTrader(EntityType.WANDERING_TRADER, h.getLevel());
        int kinds = 0;
        for (var pool : net.minecraft.world.entity.npc.VillagerTrades.EXPERIMENTAL_WANDERING_TRADER_TRADES) kinds += offered(h, trial, Finds.Trade.WANDERER, 0, Finds.Trade.WANDERER, null, () -> picked(h, wanderer, pool.getLeft(), pool.getRight()));
        for (int rare = 0; rare < 2; rare++) {
            var pool = net.minecraft.world.entity.npc.VillagerTrades.WANDERING_TRADER_TRADES.get(rare + 1);
            int picks = rare == 0 ? 5 : 1;
            kinds += offered(h, usual, Finds.Trade.WANDERER, 0, Finds.Trade.WANDERER, null, () -> picked(h, wanderer, pool, picks));
        }
        check(h, kinds > 500, "only " + kinds + " offers of the wandering trader");
        for (int i = 0; i < 200; i++) for (var o : new net.minecraft.world.entity.npc.WanderingTrader(EntityType.WANDERING_TRADER, h.getLevel()).getOffers())
            check(h, trial.stream().anyMatch(t -> t.who().equals(Finds.Trade.WANDERER) && fits(t, o)), "the wandering trader offers " + o.getResult() + " for " + o.getBaseCostA());
    }

    /** As the game picks from a list: so many different ones, those that come to nothing do not count. */
    private static List<net.minecraft.world.item.trading.MerchantOffer> picked(GameTestHelper h, net.minecraft.world.entity.Entity who, net.minecraft.world.entity.npc.VillagerTrades.ItemListing[] from, int picks) {
        var left = new java.util.ArrayList<>(List.of(from));
        List<net.minecraft.world.item.trading.MerchantOffer> all = new java.util.ArrayList<>();
        while (all.size() < picks && !left.isEmpty()) {
            var o = left.remove(who.getRandom().nextInt(left.size())).getOffer(who, who.getRandom());
            if (o != null) all.add(o);
        }
        return all;
    }

    /** Has someone make up offers 60 times: we must know each one, and how often it comes if named. */
    private static int offered(GameTestHelper h, List<Finds.Trade> ours, ResourceLocation who, int level, ResourceLocation origin, @org.jspecify.annotations.Nullable String named, java.util.function.Supplier<? extends List<net.minecraft.world.item.trading.MerchantOffer>> make) {
        List<Finds.Trade> can = ours.stream().filter(t -> t.who().equals(who) && t.level() == level && (t.origins().isEmpty() || t.origins().contains(origin))).toList();
        Map<Finds.Trade, Integer> seen = new HashMap<>();
        int offers = 0, times = 60;
        for (int i = 0; i < times; i++) {
            java.util.Set<Finds.Trade> here = new java.util.HashSet<>();
            for (var o : make.get()) {
                Finds.Trade t = can.stream().filter(x -> (!here.contains(x) || (x.with() & Finds.Trade.RANDOM) != 0) && fits(x, o)).findFirst().orElse(null);   // a stew with another effect is the same offer to us
                check(h, t != null, (named == null ? who.getPath() : named) + " offers " + o.getResult() + " for " + o.getBaseCostA() + ", which we do not know of: " + can.stream().filter(x -> x.gives().is(o.getResult().getItem())).toList());
                here.add(t);
                offers++;
            }
            here.forEach(t -> seen.merge(t, 1, Integer::sum));
        }
        if (named != null) for (Finds.Trade t : can) {
            double real = seen.getOrDefault(t, 0) / (double) times, spread = Math.sqrt(0.25 / times);
            long alike = can.stream().filter(x -> x.gives().getItem() == t.gives().getItem()).count();
            if (alike == 1) check(h, real >= t.from() - 5.5 * spread && real <= t.to() + 5.5 * spread, named + ": " + t.gives() + " from " + real + " of them, we say " + t.from() + " to " + t.to());
        }
        return offers;
    }

    /** What this version of the game has only in its code: does it for real and compares. */
    static void inCode(GameTestHelper h) {
        LootReader r = loot(h);
        var level = h.getLevel();
        var known = level.getServer().reloadableRegistries().getKeys(Registries.LOOT_TABLE);
        java.util.Set<String> left = new java.util.TreeSet<>(r.tables(Finds.Where.GIFT).stream().filter(id -> !known.contains(id)).map(ResourceLocation::getPath).toList());
        BlockPos at = h.absolutePos(new BlockPos(1, 2, 1));
        var box = new net.minecraft.world.phys.AABB(at).inflate(4);
        for (var colour : net.minecraft.world.item.DyeColor.values()) done(h, left, box, "shearing/sheep/" + colour.getName(), 40, () -> {
            var sheep = EntityType.SHEEP.create(level);
            sheep.moveTo(Vec3.atBottomCenterOf(at));
            sheep.setColor(colour);
            sheep.shear(net.minecraft.sounds.SoundSource.PLAYERS);
        });
        for (var kind : net.minecraft.world.entity.animal.MushroomCow.MushroomType.values()) done(h, left, box, "shearing/mooshroom/" + kind.getSerializedName(), 5, () -> {
            var cow = EntityType.MOOSHROOM.create(level);
            cow.setVariant(kind);
            cow.moveTo(Vec3.atBottomCenterOf(at));
            level.addFreshEntity(cow);
            cow.shear(net.minecraft.sounds.SoundSource.PLAYERS);
            level.getEntitiesOfClass(net.minecraft.world.entity.animal.Cow.class, box).forEach(net.minecraft.world.entity.Entity::discard);
        });
        done(h, left, box, "shearing/snow_golem", 5, () -> {
            var golem = EntityType.SNOW_GOLEM.create(level);
            golem.moveTo(Vec3.atBottomCenterOf(at));
            golem.shear(net.minecraft.sounds.SoundSource.PLAYERS);
        });
        done(h, left, box, "brush/armadillo", 5, () -> {
            var armadillo = EntityType.ARMADILLO.create(level);
            armadillo.moveTo(Vec3.atBottomCenterOf(at));
            check(h, armadillo.brushOffScute(), "an armadillo can not be brushed");
        });
        // these come with time: that the game drops them at all is read in its code
        for (String waits : List.of("gameplay/armadillo_shed", "gameplay/chicken_lay", "gameplay/turtle_grow")) check(h, left.remove(waits), waits + " is not known");
        same(h, left, java.util.Set.of(), "gifts nobody tried");
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        done(h, null, box, "carve/pumpkin", 5, () -> cut(level, player, at, Blocks.PUMPKIN.defaultBlockState()));
        done(h, null, box, "harvest/beehive", 5, () -> cut(level, player, at, Blocks.BEEHIVE.defaultBlockState().setValue(net.minecraft.world.level.block.BeehiveBlock.HONEY_LEVEL, 5)));
        level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
    }

    private static void cut(net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.player.Player player, BlockPos at, net.minecraft.world.level.block.state.BlockState state) {
        level.setBlock(at, state, 2);
        ItemStack shears = new ItemStack(Items.SHEARS);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, shears);
        state.useItemOn(shears, level, player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at), net.minecraft.core.Direction.NORTH, at, false));
    }

    /** Does something some times and compares the items that lie there with what we say. */
    private static void done(GameTestHelper h, java.util.@org.jspecify.annotations.Nullable Set<String> left, net.minecraft.world.phys.AABB box, String table, int times, Runnable what) {
        Item seen = table.equals("carve/pumpkin") ? Items.PUMPKIN_SEEDS : table.equals("harvest/beehive") ? Items.HONEYCOMB : null;   // these two are among what the block drops
        List<Finds.Loot> ours = finds(h).sources().stream().filter(s -> seen == null ? s.where() == Finds.Where.GIFT && s.id().getPath().equals(table) : s.where() == Finds.Where.BLOCK && s.id().equals(BuiltInRegistries.BLOCK.getKey(seen == Items.HONEYCOMB ? Blocks.BEEHIVE : Blocks.PUMPKIN)))
                .flatMap(s -> s.loot().stream()).filter(l -> seen == null || l.item().is(seen)).toList();
        same(h, ours.size(), 1, "things in " + table);
        Finds.Level says = ours.getFirst().levels().getFirst();
        int low = Integer.MAX_VALUE, high = 0;
        for (int i = 0; i < times; i++) {
            what.run();
            int n = 0;
            for (var e : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box)) {
                check(h, e.getItem().is(ours.getFirst().item().getItem()), table + " gives " + e.getItem());
                n += e.getItem().getCount();
                e.discard();
            }
            low = Math.min(low, n);
            high = Math.max(high, n);
        }
        same(h, low + "-" + high, says.low() + "-" + says.high(), "what " + table + " gives");
        if (left != null) check(h, left.remove(table), table + " is not among the gifts");
    }

    private static boolean fits(Finds.Trade t, net.minecraft.world.item.trading.MerchantOffer o) {
        return o.getResult().is(t.gives().getItem()) && o.getResult().getCount() == t.gives().getCount() && o.getBaseCostA().is(t.wants().getFirst().getItem()) && o.getBaseCostA().getCount() >= t.low() && o.getBaseCostA().getCount() <= t.high()
                && (t.wants().size() > 1 ? o.getCostB().is(t.wants().get(1).getItem()) && o.getCostB().getCount() == t.wants().get(1).getCount() : o.getCostB().isEmpty());
    }

    /** What mods add while a table is rolled, in the forms their files have. */
    static void changes(GameTestHelper h) {
        List<com.google.gson.JsonObject> all = java.util.stream.Stream.of(
                "{'type':'occultism:add_item','item':'minecraft:beetroot_seeds','count':2,'conditions':[{'condition':'minecraft:random_chance','chance':0.02},{'condition':'minecraft:block_state_property','block':'minecraft:dead_bush'},{'condition':'minecraft:inverted','term':{'condition':'minecraft:match_tool','predicate':{'items':'#c:tools/shear'}}}]}",
                "{'type':'neoforge:add_table','table':'minecraft:chests/igloo_chest','conditions':[{'condition':'neoforge:loot_table_id','loot_table_id':'minecraft:entities/bat'}]}",
                "{'type':'some:swap','item':'minecraft:dirt','conditions':[{'condition':'neoforge:loot_table_id','loot_table_id':'minecraft:entities/cow'}]}",
                "{'type':'some:add_item','item':'minecraft:dirt','conditions':[]}", "{'type':'some:add_item','item':'minecraft:dirt','conditions':[{'condition':'neoforge:loot_table_id'}]}"
        ).map(s -> com.google.gson.JsonParser.parseString(s.replace('\'', '"')).getAsJsonObject()).toList();
        LootReader r = new LootReader(h.getLevel().getServer().reloadableRegistries().get(), all);
        Finds.Loot seeds = one(h, r.block(Blocks.DEAD_BUSH), Items.BEETROOT_SEEDS);
        same(h, percents(seeds).getFirst() + " " + seeds.levels().getFirst().high(), "20 2", "seeds a mod adds to dead bushes, in thousandths");
        check(h, r.mob(EntityType.BAT).stream().anyMatch(l -> l.item().is(Items.GOLDEN_APPLE)), "a table a mod adds to bats");
        check(h, r.mob(EntityType.COW).stream().noneMatch(l -> l.item().is(Items.DIRT)), "a change nobody knows is shown");
        same(h, r.unread(), 1, "changes that can not be read");
    }

    static void sent(GameTestHelper h) {
        Finds f = finds(h);
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        Finds.STREAM_CODEC.encode(buffer, f);
        int size = buffer.readableBytes();
        Viewer.LOG.info("Finds: {} bytes to send", size);
        Finds back = Finds.STREAM_CODEC.decode(buffer);
        same(h, buffer.readableBytes(), 0, "bytes left over");
        same(h, back.size(), f.size(), "facts that arrive");
        for (int i = 0; i < f.ores().size(); i++) check(h, back.ores().get(i).amounts().equals(f.ores().get(i).amounts()) && back.ores().get(i).blocks().equals(f.ores().get(i).blocks()), "an ore arrives changed");
        for (int i = 0; i < f.sources().size(); i++) for (int l = 0; l < f.sources().get(i).loot().size(); l++) {
            Finds.Loot a = f.sources().get(i).loot().get(l), c = back.sources().get(i).loot().get(l);
            check(h, ItemStack.isSameItemSameComponents(a.item(), c.item()) && a.levels().equals(c.levels()) && a.only() == c.only(), "loot arrives changed");
        }
        for (int i = 0; i < f.trades().size(); i++) {
            Finds.Trade a = f.trades().get(i), c = back.trades().get(i);
            check(h, ItemStack.matches(a.gives(), c.gives()) && ItemStack.listMatches(a.wants(), c.wants()) && a.equals(new Finds.Trade(c.who(), c.level(), a.wants(), c.low(), c.high(), a.gives(), c.from(), c.to(), c.uses(), c.with(), c.origins())), "a trade arrives changed");
        }
        check(h, size < 1_000_000, "too much to send: " + size);
    }
}
