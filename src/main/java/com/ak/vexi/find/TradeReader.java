package com.ak.vexi.find;

import com.ak.vexi.Viewer;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * What villagers and the wandering trader offer. The game has this only in code, so each offer is made up many times for a villager
 * from every biome, as the game does it, and what comes out is compared. Made on the game's thread, read beside it.
 */
public final class TradeReader {
    /** So often an offer is made up if it comes out the same, and if it does not. */
    private static final int SAME = 12, MANY = 1500;
    /** More kinds of things than this from one offer are left out. */
    private static final int KINDS = 64;
    /** Where the made up villagers stand: far from every chunk that is loaded. */
    private static final double AWAY = 29_000_000;
    private static volatile Thread reading;

    /** Offers of which a villager picks so many. */
    private record Pool(ResourceLocation who, int level, VillagerTrades.ItemListing[] from, int picks) {}

    private final List<Pool> pools = new ArrayList<>();
    private final Map<ResourceLocation, Entity> villagers = new LinkedHashMap<>();
    private final Entity wanderer;
    private int unread;

    /** trial: with the trades by biome, an experiment of the game that a world can switch on. */
    public TradeReader(ServerLevel level, boolean trial) {
        for (var type : BuiltInRegistries.VILLAGER_TYPE.entrySet()) villagers.put(type.getKey().location(), villager(level, type.getValue()));
        wanderer = new WanderingTrader(EntityType.WANDERING_TRADER, level);
        wanderer.setPos(AWAY, 0, AWAY);
        for (var job : BuiltInRegistries.VILLAGER_PROFESSION.entrySet()) {
            var trades = trial ? VillagerTrades.EXPERIMENTAL_TRADES.get(job.getValue()) : null;
            if (trades == null) trades = VillagerTrades.TRADES.get(job.getValue());
            if (trades != null) for (int l = 1; l <= 5; l++) if (trades.get(l) != null) pools.add(new Pool(job.getKey().location(), l, trades.get(l).clone(), 2));
        }
        if (trial) {
            VillagerTrades.EXPERIMENTAL_WANDERING_TRADER_TRADES.forEach(p -> pools.add(new Pool(Finds.Trade.WANDERER, 0, p.getLeft().clone(), p.getRight())));
        } else {
            var common = VillagerTrades.WANDERING_TRADER_TRADES.get(1);
            var rare = VillagerTrades.WANDERING_TRADER_TRADES.get(2);
            if (common != null) pools.add(new Pool(Finds.Trade.WANDERER, 0, common.clone(), 5));
            if (rare != null) pools.add(new Pool(Finds.Trade.WANDERER, 0, rare.clone(), 1));
        }
    }

    private static Villager villager(ServerLevel level, VillagerType type) {
        Villager v = new Villager(EntityType.VILLAGER, level, type);
        v.setPos(AWAY, 0, AWAY);
        return v;
    }

    /** Whether offers are being made up on this thread: then nobody searches for the place a map leads to, as that takes seconds. */
    public static boolean reading() {
        return Thread.currentThread() == reading;
    }

    /** By profession and level, the wandering trader last. */
    public List<Finds.Trade> all() {
        List<Finds.Trade> all = new ArrayList<>();
        reading = Thread.currentThread();
        try {
            for (Pool pool : pools) add(all, pool);
        } finally {
            reading = null;
        }
        if (unread > 0) Viewer.LOG.warn("{} trades can not be read; they are left out", unread);
        return all;
    }

    /** What makes two offers the same, whatever the price. */
    private record Key(Item price, ItemStack second, Item gives, int count, @Nullable Component name) {
        static Key of(MerchantOffer o) {
            return new Key(o.getBaseCostA().getItem(), o.getCostB(), o.getResult().getItem(), o.getResult().getCount(), o.getResult().get(DataComponents.ITEM_NAME));
        }

        static Key of(Seen s) {
            return new Key(s.price.getItem(), s.second, s.gives.getItem(), s.gives.getCount(), s.gives.get(DataComponents.ITEM_NAME));
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key k && k.price == price && k.gives == gives && k.count == count && Objects.equals(k.name, name) && ItemStack.matches(k.second, second);
        }

        @Override
        public int hashCode() {
            return Objects.hash(price, second.getItem(), second.getCount(), gives, count);
        }
    }

    /** What one offer turned out to be, in all the times it was made up. */
    private static final class Seen {
        final ItemStack price, second, gives;
        final Set<ResourceLocation> origins = new LinkedHashSet<>();
        final Set<DataComponentType<?>> differ = new HashSet<>();
        int low, high, uses;

        Seen(MerchantOffer o) {
            price = o.getBaseCostA().copyWithCount(1);
            second = o.getCostB().copy();
            gives = o.getResult().copy();
            low = high = o.getBaseCostA().getCount();
            uses = o.getMaxUses();
        }

        boolean add(MerchantOffer o) {
            int before = Objects.hash(low, high, uses, differ.size());
            low = Math.min(low, o.getBaseCostA().getCount());
            high = Math.max(high, o.getBaseCostA().getCount());
            if (o.getMaxUses() != uses) uses = 0;
            differences(o.getResult());
            return before != Objects.hash(low, high, uses, differ.size());
        }

        void differences(ItemStack other) {
            if (ItemStack.isSameItemSameComponents(gives, other)) return;
            Set<DataComponentType<?>> all = new HashSet<>(gives.getComponents().keySet());
            all.addAll(other.getComponents().keySet());
            for (var type : all) if (!Objects.equals(gives.get(type), other.get(type))) differ.add(type);
        }
    }

    /** One entry of a pool: what it gives, and which villagers have it. */
    private static final class Entry {
        final List<Seen> seen = new ArrayList<>();
        final Set<ResourceLocation> origins = new LinkedHashSet<>();
        /** How many entries stand behind it. */
        int like = 1;
        /** Whether these villagers always have something to offer from it. */
        boolean sure = true;
        /** Whether it is not the same each time, a price for one. */
        boolean differs;
    }

    private void add(List<Finds.Trade> all, Pool pool) {
        Map<ResourceLocation, Entity> who = pool.who.equals(Finds.Trade.WANDERER) ? Map.of(Finds.Trade.WANDERER, wanderer) : villagers;
        List<Entry> entries = new ArrayList<>();
        boolean known = true;
        for (VillagerTrades.ItemListing listing : pool.from) {
            Entry e = null;
            try {
                e = roll(listing, who);
            } catch (RuntimeException | LinkageError problem) {
                Viewer.LOG.warn("A trade of {} can not be read", pool.who, problem);
            }
            if (e == null) unread++;   // it may still come up in the game and take the place of another
            else entries.add(e);
            known &= e != null && e.sure;
        }
        stews(entries);
        for (Entry e : entries) for (Seen s : e.seen) {
            float from = 1, to = 0;
            // what gives now this and now that says nothing about how often
            boolean alone = e.seen.stream().allMatch(x -> x == s || x.origins.stream().noneMatch(s.origins::contains));
            if (known && alone) for (ResourceLocation origin : s.origins) {
                int among = entries.stream().filter(x -> x.origins.contains(origin)).mapToInt(x -> x.like).sum();
                float chance = (float) (1 - none(among, e.like, pool.picks));
                from = Math.min(from, chance);
                to = Math.max(to, chance);
            }
            all.add(trade(pool, s, to == 0 ? 0 : from, to, s.origins.size() == who.size() ? List.of() : List.copyOf(s.origins)));
        }
    }

    /** The chance that none of these (like) is among so many picked of all. */
    private static double none(int all, int like, int picks) {
        double chance = 1;
        for (int i = 0; i < picks && i < all; i++) chance *= Math.max(0, all - like - i) / (double) (all - i);
        return chance;
    }

    /** Stews with an effect each look all the same to who buys one, so they are one offer. */
    private static void stews(List<Entry> entries) {
        for (int i = 0; i < entries.size(); i++) {
            Entry a = entries.get(i);
            if (a.seen.size() != 1 || !a.seen.getFirst().gives.is(Items.SUSPICIOUS_STEW)) continue;
            Seen s = a.seen.getFirst();
            for (int j = entries.size() - 1; j > i; j--) {
                Entry b = entries.get(j);
                if (b.seen.size() != 1 || !b.origins.equals(a.origins) || !Key.of(s).equals(Key.of(b.seen.getFirst()))) continue;
                Seen t = b.seen.getFirst();
                s.low = Math.min(s.low, t.low);
                s.high = Math.max(s.high, t.high);
                if (s.uses != t.uses) s.uses = 0;
                s.differences(t.gives);
                a.like++;
                entries.remove(j);
            }
        }
    }

    /** Makes the offer up for each villager until nothing new comes out; null if nothing ever does. */
    private static @Nullable Entry roll(VillagerTrades.ItemListing listing, Map<ResourceLocation, Entity> who) {
        Entry e = new Entry();
        Map<Key, Seen> all = new LinkedHashMap<>();
        Edges random = new Edges(RandomSource.create(27));
        who.forEach((origin, entity) -> {
            int nothing = 0, times = e.differs ? MANY : SAME, i = 0;
            Set<Key> here = new HashSet<>();
            for (; i < times; i++) {
                MerchantOffer o = listing.getOffer(entity, random);
                if (o == null || o.getResult().isEmpty()) {
                    if (++nothing != i + 1) times = MANY;
                    continue;
                }
                if (nothing > 0) times = MANY;
                Key key = Key.of(o);
                here.add(key);
                Seen s = all.get(key);
                boolean more = s == null || s.add(o);
                if (s == null) all.put(key, new Seen(o));
                if (more && i > 0) {
                    e.differs = true;   // for the villagers after this one too
                    times = MANY;
                }
                if (all.size() > KINDS) throw new IllegalStateException("gives too many things");
            }
            here.forEach(k -> all.get(k).origins.add(origin));
            if (!here.isEmpty()) e.origins.add(origin);
            if (nothing > 0 && nothing < i) e.sure = false;
        });
        e.seen.addAll(all.values());
        return e.seen.isEmpty() ? null : e;
    }

    private static Finds.Trade trade(Pool pool, Seen s, float from, float to, List<ResourceLocation> origins) {
        ItemStack gives = s.gives.copy();
        int with = 0;
        for (var type : s.differ) {
            with |= type == DataComponents.ENCHANTMENTS || type == DataComponents.STORED_ENCHANTMENTS ? Finds.Trade.ENCHANTED : Finds.Trade.RANDOM;
            plain(gives, type);
        }
        List<ItemStack> wants = new ArrayList<>(List.of(s.price.copyWithCount(s.low)));
        if (!s.second.isEmpty()) wants.add(s.second);
        return new Finds.Trade(pool.who, pool.level, List.copyOf(wants), s.low, s.high, gives, from, to, s.uses, with, origins);
    }

    private static <T> void plain(ItemStack stack, DataComponentType<T> type) {
        stack.set(type, stack.getPrototype().get(type));
    }

    /** Luck that hits the lowest and the highest number of a dice more often than others, so that the ends of a price are found soon. */
    private record Edges(RandomSource luck) implements RandomSource {
        @Override
        public int nextInt(int most) {
            int n = luck.nextInt(most), edge = luck.nextInt(4);
            return edge == 0 ? 0 : edge == 1 ? most - 1 : n;
        }

        @Override
        public RandomSource fork() {
            return luck.fork();
        }

        @Override
        public PositionalRandomFactory forkPositional() {
            return luck.forkPositional();
        }

        @Override
        public void setSeed(long seed) {
            luck.setSeed(seed);
        }

        @Override
        public int nextInt() {
            return luck.nextInt();
        }

        @Override
        public long nextLong() {
            return luck.nextLong();
        }

        @Override
        public boolean nextBoolean() {
            return luck.nextBoolean();
        }

        @Override
        public float nextFloat() {
            return luck.nextFloat();
        }

        @Override
        public double nextDouble() {
            return luck.nextDouble();
        }

        @Override
        public double nextGaussian() {
            return luck.nextGaussian();
        }
    }
}
