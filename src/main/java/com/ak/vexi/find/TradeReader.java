package com.ak.vexi.find;

import com.ak.vexi.Viewer;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.trading.TradeSet;
import net.minecraft.world.item.trading.TradeSets;
import net.minecraft.world.item.trading.VillagerTrade;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** What villagers and the wandering trader offer, read from the trades' files as the game has them. */
final class TradeReader {
    private final HolderLookup.Provider registries;
    private final DynamicOps<JsonElement> ops;
    private final LootReader loot;
    private int unread;

    TradeReader(HolderLookup.Provider registries, LootReader loot) {
        this.loot = loot;
        this.registries = registries;
        ops = registries.createSerializationContext(JsonOps.INSTANCE);
    }

    /** By profession and level, the wandering trader last. */
    List<Finds.Trade> all() {
        List<Finds.Trade> all = new ArrayList<>();
        List<Identifier> origins = List.copyOf(BuiltInRegistries.VILLAGER_TYPE.keySet());
        for (VillagerProfession p : BuiltInRegistries.VILLAGER_PROFESSION)
            for (int level = 1; level <= 5; level++) add(all, BuiltInRegistries.VILLAGER_PROFESSION.getKey(p), level, p.getTrades(level), origins);
        for (ResourceKey<TradeSet> set : List.of(TradeSets.WANDERING_TRADER_BUYING, TradeSets.WANDERING_TRADER_COMMON, TradeSets.WANDERING_TRADER_UNCOMMON)) add(all, Finds.Trade.WANDERER, 0, set, List.of());
        if (unread > 0) Viewer.LOG.warn("{} trades can not be read; they are left out", unread);
        return all;
    }

    /** A trade and which villagers may offer it: null for all, none if that is not known. */
    private record Offer(JsonObject trade, @Nullable Set<Identifier> origins) {}

    private void add(List<Finds.Trade> all, Identifier who, int level, @Nullable ResourceKey<TradeSet> key, List<Identifier> origins) {
        TradeSet set = key == null ? null : registries.lookup(Registries.TRADE_SET).flatMap(l -> l.get(key)).map(Holder::value).orElse(null);
        if (set == null) return;
        List<Offer> offers = new ArrayList<>();
        for (Holder<VillagerTrade> h : set.trades()) {
            try {
                JsonObject json = VillagerTrade.CODEC.encodeStart(ops, h.value()).getOrThrow().getAsJsonObject();
                offers.add(new Offer(json, json.has("merchant_predicate") ? origins(loot.conditions(json.get("merchant_predicate"))) : null));
            } catch (RuntimeException | LinkageError e) {
                unread++;
            }
        }
        Dist amount = Dist.whole(TradeSet.CODEC.encodeStart(ops, set).getOrThrow().getAsJsonObject().get("amount"));
        boolean known = amount != null && offers.stream().noneMatch(o -> o.origins != null && o.origins.isEmpty());
        for (Offer o : offers) {
            float from = 1, to = 0;
            if (known) for (Identifier origin : origins.isEmpty() ? List.of(Finds.Trade.WANDERER) : origins) {
                if (o.origins != null && !o.origins.contains(origin)) continue;
                long others = offers.stream().filter(x -> x.origins == null || x.origins.contains(origin)).count();
                double chance = set.allowDuplicates() ? 1 - Math.pow(1 - 1.0 / others, amount.mean()) : Math.min(1, amount.mean() / others);
                from = Math.min(from, (float) chance);
                to = Math.max(to, (float) chance);
            }
            try {
                all.add(trade(who, level, o, to == 0 ? 0 : from, to));
            } catch (RuntimeException | LinkageError e) {
                unread++;
            }
        }
    }

    /** Which kinds of villagers a condition lets through; none if it asks something else. */
    private static Set<Identifier> origins(JsonArray conditions) {
        Set<Identifier> all = new LinkedHashSet<>();
        if (conditions.size() == 1 && conditions.get(0) instanceof JsonObject condition && Dist.bare(condition.get("condition").getAsString()).equals("entity_properties") && condition.get("predicate") instanceof JsonObject p && p.size() == 1
                && p.get("minecraft:predicates") instanceof JsonObject c && c.size() == 1 && c.has("minecraft:villager/variant")) {
            JsonElement v = c.get("minecraft:villager/variant");
            for (JsonElement one : v instanceof JsonArray a ? a : List.of(v)) {
                if (one.getAsString().startsWith("#")) return Set.of();
                all.add(Identifier.parse(one.getAsString()));
            }
        }
        return all;
    }

    private Finds.Trade trade(Identifier who, int level, Offer offer, float from, float to) {
        JsonObject t = offer.trade;
        List<ItemStack> wants = new ArrayList<>();
        int[] price = {0, 0};
        for (String name : List.of("wants", "additional_wants")) if (t.get(name) instanceof JsonObject want) {
            Dist count = want.has("count") ? Dist.whole(want.get("count")) : Dist.ONE;
            if (count == null) throw new IllegalStateException("no known price");
            if (name.equals("wants")) {
                price[0] = count.low();
                price[1] = count.high();
            }
            JsonObject one = want.deepCopy();
            one.addProperty("count", 1);
            wants.add(ItemStackTemplate.CODEC.parse(ops, one).getOrThrow().create().copyWithCount(Math.max(1, count.low())));
        }
        ItemStack gives = ItemStackTemplate.CODEC.parse(ops, t.get("gives")).getOrThrow().create();
        int with = 0;
        if (t.has("given_item_modifier")) for (JsonElement e : loot.functions(t.get("given_item_modifier"))) {
            if (!(e instanceof JsonObject f) || !f.has("function")) continue;
            boolean dearer = f.has("include_additional_cost_component") && f.get("include_additional_cost_component").getAsBoolean();
            switch (Dist.bare(f.get("function").getAsString())) {
                case "enchant_randomly" -> {
                    with |= Finds.Trade.ENCHANTED;
                    if (gives.is(Items.BOOK)) gives = new ItemStack(Items.ENCHANTED_BOOK);
                    if (dearer) book(price, f, t);
                }
                case "enchant_with_levels" -> {
                    with |= Finds.Trade.ENCHANTED;
                    if (gives.is(Items.BOOK)) gives = new ItemStack(Items.ENCHANTED_BOOK);
                    Dist levels = dearer ? Dist.whole(f.get("levels")) : Dist.ZERO;
                    if (levels == null) throw new IllegalStateException("no known price");
                    price[0] += levels.low();
                    price[1] += levels.high();
                }
                case "set_enchantments" -> {
                    for (var one : f.getAsJsonObject("enchantments").entrySet()) {
                        Double strength = Dist.constant(one.getValue());
                        var enchantment = registries.lookupOrThrow(Registries.ENCHANTMENT).get(ResourceKey.create(Registries.ENCHANTMENT, Identifier.parse(one.getKey())));
                        if (strength != null && enchantment.isPresent()) gives.enchant(enchantment.get(), strength.intValue());
                    }
                }
                case "set_components" -> gives.applyComponents(DataComponentPatch.CODEC.parse(ops, f.get("components")).getOrThrow());
                case "set_random_dyes", "set_stew_effect", "set_random_potion" -> with |= Finds.Trade.RANDOM;
                case "exploration_map" -> gives = new ItemStack(Items.FILLED_MAP, gives.getCount());
                case "set_name" -> {
                    if (f.has("name")) gives.set(DataComponents.ITEM_NAME, ComponentSerialization.CODEC.parse(ops, f.get("name")).getOrThrow());
                }
                case "set_potion" -> {
                    var potion = registries.lookupOrThrow(Registries.POTION).get(ResourceKey.create(Registries.POTION, Identifier.parse(f.get("id").getAsString())));
                    if (potion.isPresent()) gives.set(DataComponents.POTION_CONTENTS, new PotionContents(potion.get()));
                }
                default -> {}
            }
        }
        int most = wants.getFirst().getItem().getDefaultMaxStackSize();
        price[0] = Math.clamp(price[0], 1, most);
        price[1] = Math.clamp(price[1], price[0], most);
        wants.set(0, wants.getFirst().copyWithCount(price[0]));
        Dist uses = t.has("max_uses") ? Dist.whole(t.get("max_uses")) : Dist.of(4);   // the game's own number if a file says none
        return new Finds.Trade(who, level, List.copyOf(wants), price[0], price[1], gives, from, to, uses == null || uses.low() != uses.high() ? 0 : Math.max(1, uses.low()), with, offer.origins == null ? List.of() : List.copyOf(offer.origins));
    }

    /** What one enchantment of any level adds to the price, as the game rolls it: 2 to 6 and up to 13 more a level, twice as much for some. */
    private void book(int[] price, JsonObject function, JsonObject trade) {
        var some = RegistryCodecs.holderSet(Registries.ENCHANTMENT);
        var any = registries.lookupOrThrow(Registries.ENCHANTMENT).listElements().toList();
        List<? extends Holder<net.minecraft.world.item.enchantment.Enchantment>> can = function.has("options") ? some.parse(ops, function.get("options")).getOrThrow().stream().toList() : any;
        var twice = trade.has("double_trade_price_enchantments") ? some.parse(ops, trade.get("double_trade_price_enchantments")).getOrThrow() : null;
        int low = Integer.MAX_VALUE, high = 0;
        for (var e : can) {
            int times = twice != null && twice.contains((Holder<net.minecraft.world.item.enchantment.Enchantment>) e) ? 2 : 1;
            low = Math.min(low, times * (2 + 3 * e.value().getMinLevel()));
            high = Math.max(high, times * (6 + 13 * e.value().getMaxLevel()));
        }
        if (high == 0) return;
        price[0] += low;
        price[1] += high;
    }
}
