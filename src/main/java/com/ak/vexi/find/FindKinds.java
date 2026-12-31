package com.ak.vexi.find;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.Stuff;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The pages about where things are found: ores by height, drops, chests. Made from what the server sent. */
public final class FindKinds {
    private static final Set<String> PLACES = Set.of("ores", "blocks", "mobs", "gifts", "fishing", "trades", "barter", "brushing", "chests"), OTHER_PLACES = Set.of("worldgen", "plant", "mob", "dungeon", "villager");

    /** One thing that one block, mob or chest gives. */
    private record Given(Finds.Source source, Finds.Loot loot) {
        float chance() {
            return loot.levels().getFirst().chance();
        }
    }

    /** The likeliest first, those without a number last. */
    private static final Comparator<Given> BEST = Comparator.comparing((Given g) -> g.loot.is(Finds.UNSURE)).thenComparing(g -> -g.chance());

    /** Above this height the overworld is only mountains. */
    private static final int PLAINS = 128;

    private FindKinds() {}

    /** Whether a tab says where a thing is found, not how it is made. Two other mods have such tabs too. */
    public static boolean isPlace(ResourceLocation tab) {
        return switch (tab.getNamespace()) {
            case Viewer.ID -> PLACES.contains(tab.getPath());
            case "jeresources" -> OTHER_PLACES.contains(tab.getPath());
            case "jei_biome" -> true;
            default -> false;
        };
    }

    /** Where a tab stands: how a thing is made, then where it is found, then JEI's lists of the tags it is in. */
    public static int rank(ResourceLocation tab) {
        return isPlace(tab) ? 1 : tab.getPath().startsWith("tag_recipes/") ? 2 : 0;
    }

    public static List<Kind<?>> of(Finds finds) {
        List<Kind<?>> kinds = new ArrayList<>();
        if (!finds.ores().isEmpty()) kinds.add(new Kind<>(Viewer.id("ores"), Component.translatable("vexi.found_anywhere"), new ItemStack(Items.GRASS_BLOCK), List.of(), finds.ores(), FindKinds::ore, o -> null));
        add(kinds, finds, Finds.Where.BLOCK, "blocks", "vexi.dropped_by_blocks", new ItemStack(Items.IRON_PICKAXE));
        add(kinds, finds, Finds.Where.MOB, "mobs", "vexi.dropped_by_mobs", new ItemStack(Items.ZOMBIE_HEAD));
        add(kinds, finds, Finds.Where.GIFT, "gifts", "vexi.given_by_mobs", new ItemStack(Items.SHEARS));
        add(kinds, finds, Finds.Where.FISHING, "fishing", "vexi.fishing", new ItemStack(Items.FISHING_ROD));
        if (!finds.trades().isEmpty()) kinds.add(new Kind<>(Viewer.id("trades"), Component.translatable("vexi.trading"), new ItemStack(Items.EMERALD), List.of(), offers(finds.trades()), FindKinds::trade, o -> null));
        add(kinds, finds, Finds.Where.BARTER, "barter", "vexi.bartering", new ItemStack(Items.GOLD_INGOT));
        add(kinds, finds, Finds.Where.BRUSH, "brushing", "vexi.brushing", new ItemStack(Items.BRUSH));
        add(kinds, finds, Finds.Where.CHEST, "chests", "vexi.in_chests", new ItemStack(Items.CHEST));
        return kinds;
    }

    private static void add(List<Kind<?>> kinds, Finds finds, Finds.Where where, String id, String title, ItemStack icon) {
        List<Given> all = new ArrayList<>();
        for (Finds.Source s : finds.sources()) if (s.where() == where && (where != Finds.Where.GIFT || giver(s.id()).known())) for (Finds.Loot l : s.loot()) all.add(new Given(s, l));
        if (all.isEmpty()) return;
        all.sort(BEST);
        kinds.add(new Kind<>(Viewer.id(id), Component.translatable(title), icon, List.of(), all, where == Finds.Where.CHEST ? FindKinds::chest : FindKinds::drop, g -> null));
    }

    // ---- ores ----

    /** In a few words where a thing comes from: an ore, a block, a mob or a chest. at: "Most at Y 16", for an ore. dimension: null if it does not matter. */
    public record Hint(Component from, @Nullable Component at, @Nullable ResourceLocation dimension) {}

    /** null if nobody knows, or if the thing is a block that only has to be dug up. here: the dimension the player is in, whose ores come first. */
    public static @Nullable Hint hint(Finds finds, ItemStack thing, ResourceLocation here) {
        Finds.Ore ore = null;
        for (Finds.Ore o : finds.ores())
            if ((ore == null || !ore.dimension().equals(here) && o.dimension().equals(here)) && (o.blocks().contains(thing.getItem()) || o.gives().stream().anyMatch(g -> g.is(thing.getItem())))) ore = o;
        if (ore != null) {
            float[] amounts = amounts(ore);
            List<int[]> tops = tops(amounts);
            return new Hint(new ItemStack(ore.blocks().getFirst()).getHoverName(), most(ore, amounts, tops.size() > 1 && isMountains(ore, tops) ? List.of(tops.getFirst()) : tops), ore.dimension());
        }
        for (Finds.Where where : List.of(Finds.Where.BLOCK, Finds.Where.MOB, Finds.Where.CHEST)) {
            if (where == Finds.Where.CHEST && thing.getItem() instanceof BlockItem) return null;   // some chest has a log too
            Given best = null;
            for (Finds.Source s : finds.sources()) if (s.where() == where) for (Finds.Loot l : s.loot()) {
                if (!l.item().is(thing.getItem())) continue;
                if (where == Finds.Where.BLOCK && BuiltInRegistries.BLOCK.get(s.id()).asItem() == thing.getItem()) return null;
                Given g = new Given(s, l);
                if (best == null || BEST.compare(g, best) < 0) best = g;
            }
            if (best != null) return new Hint(switch (where) {
                case BLOCK -> BuiltInRegistries.BLOCK.get(best.source.id()).getName();
                case MOB -> BuiltInRegistries.ENTITY_TYPE.get(best.source.id()).getDescription();
                default -> chest(best.source.id());
            }, null, null);
        }
        return null;
    }

    private static float[] amounts(Finds.Ore o) {
        float[] amounts = new float[o.amounts().size()];
        for (int i = 0; i < amounts.length; i++) amounts[i] = o.amounts().get(i) / 65535F;
        return amounts;
    }

    /** The game tries there everywhere, but there is stone only in mountains. */
    private static boolean isMountains(Finds.Ore o, List<int[]> tops) {
        return o.dimension().getPath().equals("overworld") && o.from() + tops.getLast()[0] > PLAINS;
    }

    private static Page ore(Finds.Ore o) {
        List<Slot> unseen = new ArrayList<>();
        for (var i : o.blocks()) unseen.add(Slot.item(Slot.Role.OUT, new ItemStack(i)));
        for (ItemStack s : o.gives()) unseen.add(Slot.item(Slot.Role.OUT, s));
        float[] amounts = amounts(o);

        List<Component> lines = new ArrayList<>(), tip = new ArrayList<>();
        List<int[]> tops = tops(amounts);
        if (isMountains(o, tops)) {
            if (tops.size() == 1) lines.add(Component.translatable("vexi.only_mountains"));
            else {
                lines.add(Component.translatable("vexi.also_mountains", mid(o, tops.getLast())));
                tops = List.of(tops.getFirst());
            }
        }
        if (o.veins() > 0) {
            int apart = Math.round(1 / o.veins());
            String many = o.veins() < 10 ? number(o.veins()) : String.valueOf(Math.round(o.veins()));
            Component veins = apart > 1 ? Component.translatable("vexi.vein_in", String.valueOf(apart)) : o.veins() < 1 || many.equals("1") ? Component.translatable("vexi.vein") : Component.translatable("vexi.veins", many);
            lines.add(o.size() < 1 ? veins : Component.translatable("vexi.vein_size", veins, String.valueOf(Math.round(o.size()))));
        } else if (o.size() >= 1) lines.add(Component.translatable("vexi.size", String.valueOf(Math.round(o.size()))));
        List<Component> biomes = o.biomes().stream().map(FindKinds::biome).toList();
        if (biomes.size() == 1) lines.add(Component.translatable("vexi.only_in", biomes.getFirst()));
        else if (!biomes.isEmpty()) {
            lines.add(Component.translatable("vexi.only_in_biomes", biomes.size()));
            tip.addAll(biomes);
        }
        // the picture goes to round heights around the ore
        int end = o.from() + amounts.length, step = end - o.from() > 96 || o.top() - o.bottom() > 256 ? 64 : 32;
        int bottom = Math.max(o.bottom(), Math.floorDiv(o.from(), step) * step), top = Math.min(o.top(), -Math.floorDiv(-end, step) * step);
        return Page.charted(new Page.Chart(bottom, top, o.from(), amounts, most(o, amounts, tops), tip), new Page.From(dimension(o.dimension(), true), dimension(o.dimension(), false)), unseen, lines);
    }

    /** Where to dig: "Most at Y 48", two heights if there are two good ones, or from where to where if it is all the same. */
    private static Component most(Finds.Ore o, float[] amounts, List<int[]> tops) {
        int[] first = tops.getFirst();
        int from = o.from() + first[0], to = o.from() + first[1];
        if (tops.size() == 1 && to - from > 2) return Component.translatable(to - from + 1 >= amounts.length * 0.9 ? "vexi.between" : "vexi.most_between", from, to);
        if (from == o.bottom()) return tops.size() == 1 ? Component.translatable("vexi.most_bottom") : Component.translatable("vexi.most_bottom_and", mid(o, tops.get(1)));
        return tops.size() == 1 ? Component.translatable("vexi.most_at", mid(o, first)) : Component.translatable("vexi.most_at_two", mid(o, first), mid(o, tops.get(1)));
    }

    private static int mid(Finds.Ore o, int[] top) {
        return o.from() + (top[0] + top[1]) / 2;
    }

    /** The one or two highest hills, from and to, the lower down first. A second one counts if there is at least a quarter as much, and a dip between them. */
    static List<int[]> tops(float[] a) {
        List<int[]> hills = new ArrayList<>();
        for (int i = 0; i < a.length; ) {
            int from = i;
            while (i < a.length && Math.abs(a[i] - a[from]) < 0.0005F) i++;
            if ((from == 0 || a[from - 1] < a[from]) && (i == a.length || a[i] < a[from]) && a[from] >= 0.25F) hills.add(new int[]{from, i - 1});
        }
        if (hills.isEmpty()) return List.of(new int[]{0, a.length - 1});
        hills.sort(Comparator.comparingDouble(h -> -a[h[0]]));
        int[] best = hills.getFirst();
        for (int[] h : hills.subList(1, hills.size())) {
            float dip = 1;
            for (int i = Math.min(h[0], best[0]); i <= Math.max(h[1], best[1]); i++) dip = Math.min(dip, a[i]);
            if (dip <= a[h[0]] * 0.8F) return h[0] < best[0] ? List.of(h, best) : List.of(best, h);
        }
        return List.of(best);
    }

    /** "Only in Desert", or how many if they are too many to name. */
    private static Component places(List<ResourceLocation> biomes) {
        if (biomes.size() > 1 && biomes.stream().allMatch(b -> b.getPath().endsWith("jungle"))) return Component.translatable("vexi.only_jungles");
        return biomes.size() > 3 ? Component.translatable("vexi.only_in_biomes", biomes.size()) : Component.translatable("vexi.only_in", joined(biomes.stream().map(FindKinds::biome).toList()));
    }

    private static Component joined(List<Component> names) {
        MutableComponent all = Component.empty();
        for (Component n : names) all.append(all.getSiblings().isEmpty() ? "" : ", ").append(n);
        return all;
    }

    private static Component biome(ResourceLocation id) {
        return Component.translatableWithFallback(id.toLanguageKey("biome"), words(id.getPath()));
    }

    /** "Found in the Nether", or only its name. */
    public static Component dimension(ResourceLocation id, boolean found) {
        if (found && id.getNamespace().equals("minecraft") && List.of("overworld", "the_nether", "the_end").contains(id.getPath())) return Component.translatable("vexi.found_in." + id.getPath());
        Component name = Component.translatableWithFallback(id.toLanguageKey("dimension"), words(id.getPath()));
        return found ? Component.translatable("vexi.found_in", name) : name;
    }

    // ---- drops ----

    private static Page drop(Given g) {
        Finds.Loot l = g.loot;
        boolean unsure = l.is(Finds.UNSURE);
        Finds.Level plain = l.levels().getFirst();
        List<Slot> unseen = new ArrayList<>(), in = new ArrayList<>();
        Component name, title = null, when = null;
        switch (g.source.where()) {
            case MOB -> {
                EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(g.source.id());
                name = type.getDescription();
                egg(type, in, unseen);
            }
            case GIFT -> {
                Giver giver = giver(g.source.id());
                name = giver.name;
                title = Component.translatable("vexi.given_by", name);
                when = giver.when;
                if (giver.type != null) egg(giver.type, in, unseen);
                if (giver.tool != null) in.add(Slot.item(Slot.Role.KEPT, new ItemStack(giver.tool)));
            }
            case FISHING -> {
                name = part("vexi.fishing.", g.source.id());
                title = name;
                in.add(Slot.item(Slot.Role.KEPT, new ItemStack(Items.FISHING_ROD)));
            }
            case BARTER -> {
                name = g.source.id().equals(BARTER) ? EntityType.PIGLIN.getDescription() : chest(g.source.id());
                title = name;
                in.add(Slot.item(Slot.Role.IN, new ItemStack(Items.GOLD_INGOT)));
                egg(EntityType.PIGLIN, new ArrayList<>(), unseen);
            }
            case BRUSH -> {
                name = part("vexi.brush.", g.source.id());
                title = name;
                in.add(Slot.items(Slot.Role.IN, suspicious(g.source.id())));
                in.add(Slot.item(Slot.Role.KEPT, new ItemStack(Items.BRUSH)));
            }
            default -> {
                Block block = BuiltInRegistries.BLOCK.get(g.source.id());
                name = block.getName();
                Slot item = Slot.item(Slot.Role.IN, new ItemStack(block));
                if (isPlant(block)) {
                    in.add(Slot.stuff(Slot.Role.IN, new Plant(block), 0));
                    unseen.add(item);
                } else in.add(item);
            }
        }
        if (title == null) title = Component.translatable("vexi.dropped_by", name);

        String count = count(plain);
        List<Component> lines = new ArrayList<>();
        List<Page.Row> rows = new ArrayList<>();
        Component mark = count != null ? Component.literal(count) : !unsure && plain.chance() < 1 ? Component.literal(percent(plain.chance())) : null;
        if (count != null && !unsure && plain.chance() < 1) lines.add(Component.translatable("vexi.chance", percent(plain.chance())));
        if (when != null) lines.add(when);
        if (unsure) lines.add(Component.translatable("vexi.sometimes"));
        if (l.is(Finds.KIND)) lines.add(Component.translatable("vexi.only_kind"));
        if (l.is(Finds.PLAYER)) lines.add(Component.translatable(g.source.where() == Finds.Where.FISHING ? "vexi.only_open_water" : "vexi.only_player"));
        if (l.is(Finds.SILK)) lines.add(Component.translatable(l.is(Finds.SHEARS) ? "vexi.only_silk_or_shears" : "vexi.only_silk"));
        else if (l.is(Finds.SHEARS)) lines.add(Component.translatable("vexi.only_shears"));
        if (l.is(Finds.TOOL)) lines.add(Component.translatable("vexi.only_tool"));
        if (l.is(Finds.GROWN)) lines.add(Component.translatable("vexi.only_grown"));
        if (l.is(Finds.STATE)) lines.add(Component.translatable("vexi.only_state"));
        if (!l.biomes().isEmpty()) lines.add(places(l.biomes()));
        if (l.levels().size() > 1) levels(g, unsure, lines, rows);
        Component note = !unsure && plain.low() == 0 && l.any() < 1 ? Component.translatable("vexi.at_least_one", percent(l.any())) : null;
        return Page.flow(in, List.of(Slot.item(Slot.Role.OUT, l.item()).marked(mark, note)), 0, lines).with(new Page.From(title, name), unseen, rows);
    }

    /** A block whose item is something else, as wheat's is its seeds: it stands there as it grows. */
    public record Plant(Block block) implements Stuff {
        @Override
        public ResourceLocation id() {
            return BuiltInRegistries.BLOCK.getKey(block).withPrefix("block/");
        }

        @Override
        public Component name() {
            return block.getName();
        }

        @Override
        public Icon icon() {
            return new Icon.OfBlock(block);
        }

        @Override
        public String unit() {
            return "";
        }
    }

    /** An item that is the block in the hand has the block's name; seeds, carrots and nether wart have their own. */
    static boolean isPlant(Block block) {
        return !block.asItem().getDescriptionId().equals(block.getDescriptionId());
    }

    /** A mob stands there as its egg, which finds what it drops. */
    private static void egg(EntityType<?> type, List<Slot> in, List<Slot> unseen) {
        SpawnEggItem spawns = SpawnEggItem.byId(type);
        ItemStack egg = spawns == null ? ItemStack.EMPTY : new ItemStack(spawns);
        in.add(Slot.item(Slot.Role.SHOWN, egg));
        unseen.add(Slot.item(Slot.Role.IN, egg));
    }

    private static final ResourceLocation BARTER = ResourceLocation.withDefaultNamespace("gameplay/piglin_bartering");

    /** Who gives what a table holds, with which tool, and when it is by itself. */
    private record Giver(@Nullable EntityType<?> type, Component name, @Nullable Item tool, @Nullable Component when) {
        /** Mods have such tables for other things too: rewards, what falls into a machine. */
        boolean known() {
            return type != null || tool != null;
        }
    }

    /** The game only says it by the tables' names: "shearing/sheep/white", "brush/armadillo", "gameplay/chicken_lay". */
    private static Giver giver(ResourceLocation table) {
        String[] parts = table.getPath().split("/");
        String last = parts[parts.length - 1];
        if (parts.length > 2 && parts[1].equals("hero_of_the_village")) {
            String job = last.replaceAll("_gifts?$", "");
            Component name = job.equals("baby") ? Component.translatable("vexi.baby_villager") : isJob(table.withPath(job)) ? job(table.withPath(job)) : EntityType.VILLAGER.getDescription();
            return new Giver(EntityType.VILLAGER, name, null, Component.translatable("vexi.gift.raid"));
        }
        Item tool = parts[0].equals("shearing") ? Items.SHEARS : parts[0].equals("brush") ? Items.BRUSH : null;
        String name = parts.length > 1 ? parts[1] : last;
        for (String mob = name; ; mob = mob.substring(0, mob.lastIndexOf('_'))) {
            var type = BuiltInRegistries.ENTITY_TYPE.getOptional(table.withPath(mob));
            if (type.isPresent()) return new Giver(type.get(), type.get().getDescription(), tool, !table.getNamespace().equals("minecraft") || !GIFTS.contains(last) ? null : Component.translatable("vexi.gift." + last));
            if (mob.lastIndexOf('_') <= 0) return new Giver(null, Component.literal(words(name)), tool, null);
        }
    }

    private static final Set<String> GIFTS = Set.of("chicken_lay", "armadillo_shed", "cat_morning_gift", "sniffer_digging", "panda_sneeze", "turtle_grow");

    /** Ours for the game's tables, else the last word of the table's own name. */
    private static Component part(String key, ResourceLocation table) {
        String last = table.getPath().substring(table.getPath().lastIndexOf('/') + 1);
        return table.getNamespace().equals("minecraft") ? Component.translatableWithFallback(key + last, words(last)) : Component.literal(words(last));
    }

    /** The sand or gravel these lie in; another mod only says it if the name does. */
    private static List<ItemStack> suspicious(ResourceLocation table) {
        ItemStack sand = new ItemStack(Items.SUSPICIOUS_SAND), gravel = new ItemStack(Items.SUSPICIOUS_GRAVEL);
        String path = table.getPath();
        if (!table.getNamespace().equals("minecraft")) return path.contains("gravel") ? List.of(gravel) : path.contains("sand") ? List.of(sand) : List.of(sand, gravel);
        return path.contains("desert") || path.endsWith("_warm") ? List.of(sand) : path.contains("trail_ruins") || path.endsWith("_cold") ? List.of(gravel) : List.of(sand, gravel);
    }

    // ---- trades ----

    /** A trade with the levels that offer it alike, and all that this villager trades. */
    private record Offer(List<Finds.Trade> levels, List<Finds.Trade> all) {
        Finds.Trade trade() {
            return levels.getFirst();
        }
    }

    private static List<Offer> offers(List<Finds.Trade> trades) {
        Map<ResourceLocation, List<Finds.Trade>> by = new LinkedHashMap<>();
        for (Finds.Trade t : trades) by.computeIfAbsent(t.who(), w -> new ArrayList<>()).add(t);
        List<Offer> offers = new ArrayList<>();
        for (List<Finds.Trade> all : by.values()) {
            int from = offers.size();
            for (Finds.Trade t : all) {
                Offer same = null;
                for (int i = from; i < offers.size() && same == null; i++) if (alike(offers.get(i).trade(), t) && offers.get(i).levels.getLast().level() < t.level()) same = offers.get(i);
                if (same != null) same.levels.add(t);
                else offers.add(new Offer(new ArrayList<>(List.of(t)), all));
            }
        }
        return offers;
    }

    private static boolean alike(Finds.Trade a, Finds.Trade b) {
        if (a.wants().size() != b.wants().size() || a.low() != b.low() || a.high() != b.high() || a.with() != b.with() || a.uses() != b.uses() || !a.origins().equals(b.origins()) || !ItemStack.matches(a.gives(), b.gives())) return false;
        for (int i = 0; i < a.wants().size(); i++) if (!ItemStack.matches(a.wants().get(i), b.wants().get(i))) return false;
        return true;
    }

    private static boolean wanders(Finds.Trade t) {
        return t.level() == 0;
    }

    private static Component trader(Finds.Trade t) {
        return wanders(t) ? EntityType.WANDERING_TRADER.getDescription() : job(t.who());
    }

    private static boolean isJob(ResourceLocation id) {
        return BuiltInRegistries.VILLAGER_PROFESSION.containsKey(id);
    }

    /** As the game names a villager with this job. */
    private static Component job(ResourceLocation id) {
        return Component.translatableWithFallback(EntityType.VILLAGER.getDescriptionId() + "." + (id.getNamespace().equals("minecraft") ? "" : id.getNamespace() + ".") + id.getPath(), words(id.getPath()));
    }

    private static Component level(Finds.Trade t) {
        return Component.translatable("merchant.level." + t.level());
    }

    private static List<Slot> wants(Finds.Trade t) {
        List<Slot> in = new ArrayList<>();
        for (int i = 0; i < t.wants().size(); i++) {
            ItemStack s = t.wants().get(i);
            in.add(i == 0 && t.low() != t.high() ? Slot.item(Slot.Role.IN, s.copyWithCount(1)).marked(Component.literal(t.low() + "-" + t.high()), null) : Slot.item(Slot.Role.IN, s));
        }
        return in;
    }

    /** How many of these villagers offer it: "67%", "50-67%" if that hangs on where they are from, or null if it is not known. */
    private static @Nullable String offered(Finds.Trade t) {
        return t.to() <= 0 ? null : range(t.from(), t.to());
    }

    private static String range(float least, float most) {
        String from = percent(least), to = percent(most);
        return from.equals(to) ? to : from.replace("%", "") + "-" + to;
    }

    /** What is not certain about what is given, and who only offers it. */
    private static List<Component> notes(Finds.Trade t) {
        List<Component> lines = new ArrayList<>();
        if ((t.with() & Finds.Trade.ENCHANTED) != 0) lines.add(Component.translatable("vexi.trade.enchanted"));
        if ((t.with() & Finds.Trade.RANDOM) != 0) lines.add(Component.translatable("vexi.trade.random"));
        if (!t.origins().isEmpty()) lines.add(Component.translatable("vexi.trade.only_from", joined(t.origins().stream()
                .map(o -> o.getNamespace().equals("minecraft") ? biome(o.getPath().equals("snow") ? o.withPath("snowy_plains") : o) : Component.literal(words(o.getPath()))).toList())));
        return lines;
    }

    private static Page trade(Offer o) {
        Finds.Trade t = o.trade();
        Component who = trader(t);
        List<Component> lines = notes(t);
        if (t.uses() > 0) lines.add(Component.translatable(wanders(t) ? "vexi.trade.once" : "vexi.trade.restocks", t.uses()));
        List<Page.Row> rows = new ArrayList<>();
        String some = offered(t);
        if (o.levels.size() > 1) {
            lines.add(Component.translatable("vexi.trade.how_many"));
            for (Finds.Trade l : o.levels) rows.add(new Page.Row(level(l), null, Component.literal(offered(l) == null ? "?" : offered(l)), List.of()));
        } else if (!wanders(t)) lines.add(some == null ? level(t) : Component.translatable("vexi.trade.offered_at", level(t), some));
        else if (some != null) lines.add(Component.translatable("vexi.trade.offered", some));
        List<Slot> unseen = new ArrayList<>();
        egg(wanders(t) ? EntityType.WANDERING_TRADER : EntityType.VILLAGER, new ArrayList<>(), unseen);   // the egg finds all they offer
        return Page.flow(wants(t), List.of(Slot.item(Slot.Role.OUT, t.gives())), 0, lines).with(new Page.From(who, who), unseen, rows);
    }

    /** The block a villager works at, which makes it one of these; none for the wandering trader. */
    public static ItemStack job(@Nullable Object recipe) {
        if (!(recipe instanceof Offer o)) return ItemStack.EMPTY;
        VillagerProfession job = wanders(o.trade()) ? null : BuiltInRegistries.VILLAGER_PROFESSION.getOptional(o.trade().who()).orElse(null);
        if (job == null) return ItemStack.EMPTY;
        return BuiltInRegistries.POINT_OF_INTEREST_TYPE.holders().filter(job.heldJobSite()).flatMap(p -> p.value().matchingStates().stream()).<Block>map(BlockBehaviour.BlockStateBase::getBlock).distinct()
                .filter(b -> b.asItem() != Items.AIR).min(Comparator.comparingInt(BuiltInRegistries.BLOCK::getId)).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    /** What Fortune or Looting does: a table if the chances change, a line if there are only more. */
    private static void levels(Given g, boolean unsure, List<Component> lines, List<Page.Row> rows) {
        Component enchantment = Component.translatable(switch (g.source.where()) {
            case MOB -> "enchantment.minecraft.looting";
            case FISHING -> "enchantment.minecraft.luck_of_the_sea";
            default -> "enchantment.minecraft.fortune";
        });
        List<Finds.Level> l = g.loot.levels();
        boolean chances = !unsure && l.stream().anyMatch(x -> !percent(x.chance()).equals(percent(l.getFirst().chance()))), counts = l.stream().anyMatch(x -> x.high() != l.getFirst().high() || x.low() != l.getFirst().low());
        int more = l.get(1).high() - l.getFirst().high();
        boolean even = more > 0;
        for (int i = 1; i < l.size(); i++) even &= l.get(i).high() - l.getFirst().high() == more * i;
        if (!chances && !counts) return;
        if (!chances && even) {
            lines.add(Component.translatable("vexi.more_a_level", enchantment, more));
            return;
        }
        for (int i = 1; i < l.size(); i++) {
            String count = l.get(i).low() + (l.get(i).low() == l.get(i).high() ? "" : "-" + l.get(i).high());
            rows.add(new Page.Row(Component.translatable("vexi.level", enchantment, Component.translatable("enchantment.level." + i)), chances && counts ? Component.literal(count) : null,
                    Component.literal(chances ? percent(l.get(i).chance()) : count), List.of()));
        }
    }

    // ---- chests ----

    private static Page chest(Given g) {
        boolean unsure = g.loot.is(Finds.UNSURE);
        Component name = chest(g.source.id());
        List<Component> tip = new ArrayList<>(List.of(name));
        if (unsure) tip.add(Component.translatable("vexi.sometimes"));
        String count = count(g.loot.levels().getFirst());
        if (count != null) tip.add(Component.translatable("vexi.in_a_stack", count));
        return Page.listed(new Page.Row(name, Component.literal(count == null ? "1" : count), Component.literal(unsure ? "?" : percent(g.chance())), tip),
                new Page.From(Component.translatable("vexi.in_chests"), name), List.of(Slot.item(Slot.Role.OUT, g.loot.item())));
    }

    /** A line of such a list. */
    public sealed interface Line permits Head, Thing, Deal {}

    /** A word over the lines below it. */
    public record Head(Component text) implements Line {}

    /** One thing that is given. count: null for one, chance: "?" if it is not known, note: a line for its tooltip. */
    public record Thing(ItemStack item, @Nullable String count, String chance, @Nullable Component note) implements Line {}

    /** One trade: the thing and what it costs, or (gain) what is paid for it. tip: more about it. */
    public record Deal(Slot item, Component name, List<Price> price, boolean gain, List<Component> tip) implements Line {}

    /** count: null for one of what is no emerald. */
    public record Price(@Nullable String count, ItemStack item) {}

    /** All that one chest, mob, catch or villager gives, the likeliest first; trades by level. */
    public record Inside(ResourceLocation id, Component name, ItemStack icon, List<Line> lines) {
        public List<Thing> things() {
            return lines.stream().filter(l -> l instanceof Thing).map(l -> (Thing) l).toList();
        }
    }

    /** Whether a click shows what else comes from the same place. What a block drops is found by the block itself. */
    public static boolean opens(@Nullable Object recipe) {
        return recipe instanceof Offer o ? o.all.size() > 1 : recipe instanceof Given g && (g.source.where() == Finds.Where.CHEST || g.source.where() != Finds.Where.BLOCK && g.source.loot().size() > 1);
    }

    /** All there is where this recipe's thing is from, or null if there is no such list. */
    public static @Nullable Inside inside(@Nullable Object recipe) {
        if (!opens(recipe)) return null;
        if (recipe instanceof Offer o) {
            List<Line> lines = new ArrayList<>();
            int level = 0;
            for (Finds.Trade t : o.all) {
                if (t.level() != level) lines.add(new Head(level(t)));
                level = t.level();
                lines.add(deal(t));
            }
            ItemStack job = job(o);
            return new Inside(o.trade().who().withPrefix("trades/"), trader(o.trade()), job.isEmpty() ? new ItemStack(Items.EMERALD) : job, lines);
        }
        Given g = (Given) recipe;
        boolean chest = g.source.where() == Finds.Where.CHEST;
        List<Line> things = new ArrayList<>();
        g.source.loot().stream().map(l -> new Given(g.source, l)).sorted(BEST).forEach(o -> things.add(thing(o, chest)));
        if (chest) return new Inside(g.source.id(), chest(g.source.id()), new ItemStack(Items.CHEST), things);
        Page page = drop(g);
        List<ItemStack> from = page.slots().getFirst().items();
        return new Inside(g.source.id(), page.extra().from().name(), from.isEmpty() ? new ItemStack(Items.ZOMBIE_HEAD) : from.getFirst(), things);
    }

    /** Nearly all trades have emeralds on one side: that is the price, the other side is the thing. */
    private static Deal deal(Finds.Trade t) {
        boolean gain = t.gives().is(Items.EMERALD);
        List<Price> wants = new ArrayList<>();
        for (int i = 0; i < t.wants().size(); i++) wants.add(price(t.wants().get(i), i == 0 ? t.low() : t.wants().get(i).getCount(), i == 0 ? t.high() : t.wants().get(i).getCount()));
        ItemStack thing = gain ? t.wants().getFirst() : t.gives();
        String count = gain ? wants.getFirst().count : thing.getCount() == 1 ? null : String.valueOf(thing.getCount());
        MutableComponent name = Component.literal(count == null ? "" : count + " ").append(thing.getHoverName());
        if (gain) for (Price also : wants.subList(1, wants.size())) name.append(" + ").append(said(also));
        List<Price> price = gain ? List.of(price(t.gives(), t.gives().getCount(), t.gives().getCount())) : wants;
        MutableComponent all = Component.literal(gain ? "+" : "");
        for (Price p : price) all.append(p == price.getFirst() ? "" : " + ").append(said(p));
        List<Component> tip = new ArrayList<>(List.of(all));
        tip.addAll(notes(t));
        String some = offered(t);
        if (some != null) tip.add(Component.translatable("vexi.trade.offered", some));
        if (t.uses() > 0) tip.add(Component.translatable(wanders(t) ? "vexi.trade.once" : "vexi.trade.restocks", t.uses()));
        List<Component> notes = notes(t);
        return new Deal(Slot.item(gain ? Slot.Role.IN : Slot.Role.OUT, thing.copyWithCount(1)).marked(null, notes.isEmpty() ? null : joined(notes)), name, price, gain, tip);
    }

    private static Price price(ItemStack item, int low, int high) {
        return new Price(low != high ? low + "-" + high : low == 1 && !item.is(Items.EMERALD) ? null : String.valueOf(low), item);
    }

    private static Component said(Price p) {
        return Component.literal(p.count == null ? "" : p.count + " ").append(p.item.getHoverName());
    }

    private static Thing thing(Given g, boolean chest) {
        Finds.Loot l = g.loot;
        Finds.Level plain = l.levels().getFirst();
        if (l.is(Finds.UNSURE)) return new Thing(l.item(), count(plain), "?", Component.translatable("vexi.sometimes"));
        if (chest) return new Thing(l.item(), count(plain), percent(g.chance()), count(plain) == null ? null : Component.translatable("vexi.in_a_stack", count(plain)));
        Component note = !l.biomes().isEmpty() ? places(l.biomes()) : l.is(Finds.KIND) ? Component.translatable("vexi.only_kind") : l.is(Finds.PLAYER) ? Component.translatable(g.source.where() == Finds.Where.FISHING ? "vexi.only_open_water" : "vexi.only_player") : null;
        // none at all counts as not given
        return new Thing(l.item(), count(new Finds.Level(1, Math.max(1, plain.low()), plain.high())), percent(plain.low() == 0 ? l.any() : plain.chance()), note);
    }

    /** The game has no names for its chests: ours for some, else the words of the loot table's own name. */
    static Component chest(ResourceLocation table) {
        String[] parts = table.getPath().split("/");
        String last = parts[parts.length - 1], folder = parts.length > 2 ? parts[parts.length - 2] : "";
        String name = folder.isEmpty() || last.contains(folder) ? last : folder + " " + last;
        if (parts.length > 1 && !parts[0].startsWith("chest")) name += " (" + parts[0].replaceAll("s$", "") + ")";
        return Component.translatableWithFallback("vexi.chest." + table.getNamespace() + "." + table.getPath().replace('/', '.'), words(name));
    }

    // ---- words and numbers ----

    /** "1-4", "3", or null for just one. */
    private static @Nullable String count(Finds.Level l) {
        return l.low() == l.high() ? l.low() == 1 ? null : String.valueOf(l.low()) : l.low() + "-" + l.high();
    }

    /** 54%, 2.5%, and never 100% for what is not certain or 0% for what can be. */
    static String percent(float chance) {
        double p = chance * 100;
        if (p >= 99.9999) return "100%";
        if (p >= 99) return "99%";
        if (p <= 0) return "0%";
        if (p < 0.1) return "<0.1%";
        return (p < 9.95 ? number(p) : String.valueOf(Math.round(p))) + "%";
    }

    /** One place after the point, if it is not 0. */
    private static String number(double n) {
        String s = String.format(Locale.ROOT, "%.1f", n);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    private static String words(String path) {
        StringBuilder b = new StringBuilder();
        for (String w : path.replace('/', ' ').replace('_', ' ').trim().split(" +")) {
            if (!b.isEmpty()) b.append(' ');
            int at = w.startsWith("(") && w.length() > 1 ? 1 : 0;
            b.append(w, 0, at).append(at == 1 ? w.charAt(1) : Character.toUpperCase(w.charAt(0))).append(w.substring(at + 1));
        }
        return b.toString();
    }
}
