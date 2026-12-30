package com.ak.vexi.find;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.IntProviders;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.AbstractOreFeature;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Works out how much of each ore lies at which height, from what each biome places in the ground after mods changed it. The
 * heights are worked out, not tried, for every way of the game's own.
 */
public final class OreReader {
    /** At most this many pages for one ore in one dimension, those of the most biomes. */
    private static final int MOST = 4;

    /** One ore feature as it is placed. veins: how often a chunk tries, 0 if not known. size: blocks a vein, 0 if not known. y: the chance of each height, or null if it does not say. */
    private record Placed(List<Block> blocks, double veins, double size, Dist y) {}

    private final DynamicOps<JsonElement> ops;
    /** What a block drops if not itself. */
    private final Function<Block, List<ItemStack>> drops;
    private final Map<Integer, Double> sizes = new HashMap<>();

    /** The game's dimensions as a player gets to them, then those of mods. */
    public static final Comparator<Identifier> ORDER = Comparator.<Identifier>comparingInt(d -> {
        int at = List.of(LevelStem.OVERWORLD.identifier(), LevelStem.NETHER.identifier(), LevelStem.END.identifier()).indexOf(d);
        return at < 0 ? 3 : at;
    }).thenComparing(Identifier::toString);

    public OreReader(HolderLookup.Provider registries, Function<Block, List<ItemStack>> drops) {
        ops = registries.createSerializationContext(JsonOps.INSTANCE);
        this.drops = drops;
    }

    public List<Finds.Ore> all(Map<ResourceKey<LevelStem>, LevelStem> dimensions) {
        List<Finds.Ore> all = new ArrayList<>();
        dimensions.entrySet().stream().sorted(Map.Entry.comparingByKey(Comparator.comparing(ResourceKey::identifier, ORDER))).forEach(e -> {
            Identifier id = e.getKey().identifier();
            try {
                all.addAll(dimension(id, e.getValue()));
            } catch (RuntimeException | LinkageError problem) {
                com.ak.vexi.Viewer.LOG.warn("The ores of {} can not be read", id, problem);
            }
        });
        return all;
    }

    private List<Finds.Ore> dimension(Identifier id, LevelStem stem) {
        var type = stem.type().value();
        VerticalAnchor.Context context = VerticalAnchor.Context.from(stem.generator(), LevelHeightAccessor.create(type.minY(), type.height()));
        int bottom = context.minY(), top = bottom + context.height();
        Map<PlacedFeature, Placed> read = new IdentityHashMap<>();
        // each ore, with the biomes that have it, by exactly what they place of it
        Map<Set<Block>, Map<List<Placed>, List<Identifier>>> ores = new LinkedHashMap<>();
        List<Holder<Biome>> biomes = stem.generator().getBiomeSource().possibleBiomes().stream().filter(b -> b.unwrapKey().isPresent()).sorted(Comparator.comparing(b -> b.unwrapKey().get().identifier())).toList();
        for (Holder<Biome> biome : biomes) {
            Map<Set<Block>, List<Placed>> here = new LinkedHashMap<>();
            Set<PlacedFeature> once = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
            for (var step : stem.generator().getBiomeGenerationSettings(biome).features())
                for (Holder<PlacedFeature> f : step) {
                    if (!f.isBound() || !once.add(f.value())) continue;
                    Placed p = read.computeIfAbsent(f.value(), x -> read(x, context));
                    if (p != NOT) here.computeIfAbsent(new LinkedHashSet<>(p.blocks), k -> new ArrayList<>()).add(p);
                }
            here.forEach((blocks, placed) -> {
                placed.sort(Comparator.comparingInt(System::identityHashCode));   // the order biomes name them in does not matter
                ores.computeIfAbsent(blocks, k -> new LinkedHashMap<>()).computeIfAbsent(placed, k -> new ArrayList<>()).add(biome.unwrapKey().get().identifier());
            });
        }
        List<Finds.Ore> all = new ArrayList<>();
        ores.forEach((blocks, ways) -> {
            List<Item> items = blocks.stream().map(Block::asItem).filter(i -> i != Items.AIR).distinct().toList();
            if (items.isEmpty()) return;
            List<ItemStack> gives = new ArrayList<>();
            for (Block b : blocks) for (ItemStack s : drops.apply(b)) if (gives.stream().noneMatch(o -> ItemStack.isSameItemSameComponents(o, s))) gives.add(s);
            ways.entrySet().stream().sorted(Comparator.comparingInt(e -> -e.getValue().size())).limit(MOST).forEach(e -> {
                boolean most = e.getValue().size() * 2 > biomes.size();
                Finds.Ore ore = ore(id, items, gives, bottom, top, type.hasSkyLight() ? stem.generator().getSeaLevel() : top, e.getKey(), most ? List.of() : List.copyOf(e.getValue()));
                if (ore != null) all.add(ore);
            });
        });
        return all;
    }

    private static final Placed NOT = new Placed(List.of(), 0, 0, Dist.ZERO);

    private Placed read(PlacedFeature feature, VerticalAnchor.Context context) {
        try {
            var configured = feature.feature().value();
            if (!(configured instanceof AbstractOreFeature ore) || ore.targetStates().isEmpty()) return NOT;
            double veins = 1;
            boolean sure = true;
            Dist y = null;
            for (PlacementModifier m : feature.placement()) {
                JsonObject o = PlacementModifier.CODEC.encodeStart(ops, m).getOrThrow().getAsJsonObject();
                switch (Dist.type(o, "")) {
                    case "count" -> veins *= mean(o.get("count"));
                    case "rarity_filter" -> veins /= o.get("chance").getAsInt();
                    case "in_square", "biome" -> {}
                    case "height_range" -> y = heights(o.get("height"), context);
                    default -> sure = false;
                }
            }
            if (y == null) return NOT;   // on the surface, or somewhere only its mod knows
            return new Placed(ore.targetStates().stream().map(t -> t.state().getBlock()).distinct().toList(), sure ? veins : 0, configured.getClass() == OreFeature.class ? sizes.computeIfAbsent(ore.size(), OreReader::size) : 0, y);
        } catch (RuntimeException | LinkageError e) {
            return NOT;
        }
    }

    private static Finds.@Nullable Ore ore(Identifier dimension, List<Item> items, List<ItemStack> gives, int bottom, int top, int ground, List<Placed> placed, List<Identifier> biomes) {
        boolean veinsKnown = placed.stream().allMatch(p -> p.veins > 0), sizesKnown = placed.stream().allMatch(p -> p.size > 0);
        double[] much = new double[top - bottom];
        double veins = 0, blocks = 0, above = 0;
        for (Placed p : placed) {
            double inside = 0, each = (veinsKnown ? p.veins : 1) * (sizesKnown ? p.size : 1);
            for (int i = 0; i < much.length; i++) {
                double here = p.y.at(bottom + i);
                inside += here;
                if (bottom + i > ground) above += here * p.veins;
                much[i] += here * each;
            }
            veins += p.veins * inside;   // those above or below the world are never there
            blocks += p.veins * inside * p.size;
        }
        int from = 0, to = much.length;
        while (from < to && much[from] <= 0) from++;
        while (to > from && much[to - 1] <= 0) to--;
        if (from == to) return null;
        double most = 0;
        for (double m : much) most = Math.max(most, m);
        List<Integer> amounts = new ArrayList<>(to - from);
        for (int i = from; i < to; i++) amounts.add((int) Math.round(much[i] / most * 65535));
        return new Finds.Ore(dimension, items, gives, bottom, top, bottom + from, amounts, veinsKnown && above * 2 <= veins ? (float) veins : 0, veinsKnown && sizesKnown ? (float) (blocks / veins) : 0, biomes);
    }

    private double mean(JsonElement count) {
        IntProvider n = IntProviders.CODEC.parse(ops, count).getOrThrow();
        if (n.minInclusive() == n.maxInclusive()) return n.minInclusive();
        if (count.isJsonObject() && Dist.type(count.getAsJsonObject(), "").equals("uniform")) return (n.minInclusive() + n.maxInclusive()) / 2.0;
        RandomSource random = RandomSource.create(1);
        double sum = 0;
        for (int i = 0; i < 20_000; i++) sum += n.sample(random);
        return sum / 20_000;
    }

    // ---- heights ----

    private Dist heights(JsonElement e, VerticalAnchor.Context context) {
        if (!e.isJsonObject() || !e.getAsJsonObject().has("type")) return Dist.of(anchor(e, context));
        JsonObject o = e.getAsJsonObject();
        int min = o.has("min_inclusive") ? anchor(o.get("min_inclusive"), context) : 0, max = o.has("max_inclusive") ? anchor(o.get("max_inclusive"), context) : 0;
        int inner = o.has("inner") ? o.get("inner").getAsInt() : 1;
        switch (Dist.type(o, "")) {
            case "constant" -> {
                return Dist.of(anchor(o.get("value"), context));
            }
            case "uniform" -> {
                return Dist.even(min, max);
            }
            case "trapezoid" -> {
                int range = max - min, plateau = o.has("plateau") ? o.get("plateau").getAsInt() : 0;
                if (range <= 0 || plateau >= range) return Dist.even(min, max);
                int start = (range - plateau) / 2;
                return Dist.even(0, range - start).plus(Dist.even(min, min + start));
            }
            case "biased_to_bottom" -> {
                if (max - min - inner + 1 <= 0) return Dist.of(min);
                return Dist.even(0, max - min - inner).then(limit -> Dist.even(min, min + limit + inner - 1));
            }
            case "very_biased_to_bottom" -> {
                if (max - min - inner + 1 <= 0) return Dist.of(min);
                return Dist.even(min + inner, max).then(up -> Dist.even(min, up - 1)).then(up -> Dist.even(min, up - 1 + inner));
            }
            case "weighted_list" -> {
                Dist all = null;
                double sum = 0;
                for (JsonElement x : o.getAsJsonArray("distribution")) {
                    double weight = x.getAsJsonObject().get("weight").getAsDouble();
                    if (weight <= 0) continue;
                    sum += weight;
                    Dist d = heights(x.getAsJsonObject().get("data"), context);
                    all = all == null ? d : d.or(weight / sum, all);
                }
                return all == null ? Dist.of(context.minY()) : all;
            }
            default -> {
                return tried(HeightProvider.CODEC.parse(ops, e).getOrThrow(), context);
            }
        }
    }

    /** A mod's own way: tried many times, and smoothed. */
    private static Dist tried(HeightProvider heights, VerticalAnchor.Context context) {
        RandomSource random = RandomSource.create(1);
        int bottom = context.minY(), near = 4;
        double[] p = new double[context.height()];
        int times = 50_000;
        for (int i = 0; i < times; i++) {
            int at = heights.sample(random, context) - bottom;
            for (int j = at - near; j <= at + near; j++) if (j >= 0 && j < p.length) p[j] += 1.0 / times / (2 * near + 1);
        }
        return new Dist(bottom, p);
    }

    private static int anchor(JsonElement e, VerticalAnchor.Context context) {
        JsonObject o = e.getAsJsonObject();
        if (o.has("absolute")) return o.get("absolute").getAsInt();
        if (o.has("above_bottom")) return context.minY() + o.get("above_bottom").getAsInt();
        if (o.has("relative_to_sea_level")) return context.seaLevel() + o.get("relative_to_sea_level").getAsInt();
        return context.minY() + context.height() - 1 - o.get("below_top").getAsInt();
    }

    // ---- how big a vein is ----

    /** How many blocks a vein of this size has on average in solid stone: the game's own balls along a line, counted. */
    static double size(int size) {
        RandomSource random = RandomSource.create(size);
        int times = Math.max(20, 2000 / size);
        long blocks = 0;
        for (int n = 0; n < times; n++) blocks += vein(size, random);
        return (double) blocks / times;
    }

    private static int vein(int size, RandomSource random) {
        double turn = random.nextFloat() * Math.PI, half = size / 8.0;
        double x0 = Math.sin(turn) * half, x1 = -x0, z0 = Math.cos(turn) * half, z1 = -z0;
        double y0 = random.nextInt(3) - 2, y1 = random.nextInt(3) - 2;
        double[][] balls = new double[size][];
        for (int i = 0; i < size; i++) {
            double step = (double) i / size;
            balls[i] = new double[]{Mth.lerp(step, x0, x1), Mth.lerp(step, y0, y1), Mth.lerp(step, z0, z1), ((Math.sin(Math.PI * step) + 1) * random.nextDouble() * size / 16 + 1) / 2};
        }
        Set<Long> all = new java.util.HashSet<>();
        for (double[] b : balls) {
            double r = b[3];
            for (int x = Mth.floor(b[0] - r); x <= Mth.floor(b[0] + r); x++)
                for (int y = Mth.floor(b[1] - r); y <= Mth.floor(b[1] + r); y++)
                    for (int z = Mth.floor(b[2] - r); z <= Mth.floor(b[2] + r); z++)
                        if (Mth.square((x + 0.5 - b[0]) / r) + Mth.square((y + 0.5 - b[1]) / r) + Mth.square((z + 0.5 - b[2]) / r) < 1) all.add(net.minecraft.core.BlockPos.asLong(x, y, z));
        }
        return all.size();
    }

    // ---- for the tests ----

    public static double veinSize(int size) {
        return size(size);
    }

    /** Rolls every placed ore's height the game's way and names those that differ from ours. */
    public static List<String> compareHeights(HolderLookup.Provider registries, LevelStem stem, int times) {
        OreReader reader = new OreReader(registries, b -> List.of());
        var type = stem.type().value();
        VerticalAnchor.Context context = VerticalAnchor.Context.from(stem.generator(), LevelHeightAccessor.create(type.minY(), type.height()));
        List<String> bad = new ArrayList<>();
        int[] seen = {0};
        registries.lookupOrThrow(Registries.PLACED_FEATURE).listElements().forEach(f -> {
            for (PlacementModifier m : f.value().placement()) {
                JsonObject o = PlacementModifier.CODEC.encodeStart(reader.ops, m).getOrThrow().getAsJsonObject();
                if (!Dist.type(o, "").equals("height_range")) continue;
                seen[0]++;
                Dist ours = reader.heights(o.get("height"), context);
                HeightProvider theirs = HeightProvider.CODEC.parse(reader.ops, o.get("height")).getOrThrow();
                RandomSource random = RandomSource.create(3);
                Map<Integer, Integer> counts = new java.util.TreeMap<>();
                for (int i = 0; i < times; i++) counts.merge(theirs.sample(random, context), 1, Integer::sum);
                double real = 0, mine = 0, off = 0;
                for (int y = ours.min() - 1; y <= ours.min() + ours.p().length; y++) {
                    real += counts.getOrDefault(y, 0) / (double) times;
                    mine += ours.at(y);
                    off = Math.max(off, Math.abs(real - mine));
                }
                if (off > 2.2 / Math.sqrt(times) || Math.abs(real - 1) > 1e-9) bad.add(f.key().identifier() + " by " + off + " " + o.get("height"));
            }
        });
        if (seen[0] < 40) bad.add("only " + seen[0] + " looked at");
        return bad;
    }
}
