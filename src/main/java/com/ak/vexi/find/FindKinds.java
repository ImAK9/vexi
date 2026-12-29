package com.ak.vexi.find;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The pages about where things are found: ores by height, drops, chests. Made from what the server sent. */
public final class FindKinds {
    private static final Set<String> PLACES = Set.of("ores", "blocks", "mobs", "chests"), OTHER_PLACES = Set.of("worldgen", "plant", "mob", "dungeon");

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
    public static boolean isPlace(Identifier tab) {
        return switch (tab.getNamespace()) {
            case Viewer.ID -> PLACES.contains(tab.getPath());
            case "jeresources" -> OTHER_PLACES.contains(tab.getPath());
            case "jei_biome" -> true;
            default -> false;
        };
    }

    /** Where a tab stands: how a thing is made, then where it is found, then JEI's lists of the tags it is in. */
    public static int rank(Identifier tab) {
        return isPlace(tab) ? 1 : tab.getPath().startsWith("tag_recipes/") ? 2 : 0;
    }

    public static List<Kind<?>> of(Finds finds) {
        List<Kind<?>> kinds = new ArrayList<>();
        if (!finds.ores().isEmpty()) kinds.add(new Kind<>(Viewer.id("ores"), Component.translatable("vexi.found_anywhere"), new ItemStack(Items.GRASS_BLOCK), List.of(), finds.ores(), FindKinds::ore, o -> null));
        add(kinds, finds, Finds.Where.BLOCK, "blocks", "vexi.dropped_by_blocks", new ItemStack(Items.IRON_PICKAXE));
        add(kinds, finds, Finds.Where.MOB, "mobs", "vexi.dropped_by_mobs", new ItemStack(Items.ZOMBIE_HEAD));
        add(kinds, finds, Finds.Where.CHEST, "chests", "vexi.in_chests", new ItemStack(Items.CHEST));
        return kinds;
    }

    private static void add(List<Kind<?>> kinds, Finds finds, Finds.Where where, String id, String title, ItemStack icon) {
        List<Given> all = new ArrayList<>();
        for (Finds.Source s : finds.sources()) if (s.where() == where) for (Finds.Loot l : s.loot()) all.add(new Given(s, l));
        if (all.isEmpty()) return;
        all.sort(BEST);
        kinds.add(new Kind<>(Viewer.id(id), Component.translatable(title), icon, List.of(), all, where == Finds.Where.CHEST ? FindKinds::chest : FindKinds::drop, g -> null));
    }

    // ---- ores ----

    private static Page ore(Finds.Ore o) {
        List<Slot> unseen = new ArrayList<>();
        for (var i : o.blocks()) unseen.add(Slot.item(Slot.Role.OUT, new ItemStack(i)));
        for (ItemStack s : o.gives()) unseen.add(Slot.item(Slot.Role.OUT, s));
        float[] amounts = new float[o.amounts().size()];
        for (int i = 0; i < amounts.length; i++) amounts[i] = o.amounts().get(i) / 65535F;

        List<Component> lines = new ArrayList<>(), tip = new ArrayList<>();
        List<int[]> tops = tops(amounts);
        if (o.dimension().getPath().equals("overworld") && o.from() + tops.getLast()[0] > PLAINS) {   // the game tries there everywhere, but there is stone only in mountains
            if (tops.size() == 1) lines.add(Component.translatable("vexi.only_mountains"));
            else {
                lines.add(Component.translatable("vexi.also_mountains", mid(o, tops.getLast())));
                tops = List.of(tops.getFirst());
            }
        }
        if (o.veins() > 0) {
            Component veins = o.veins() < 0.95F ? Component.translatable("vexi.vein_in", String.valueOf(Math.round(1 / o.veins()))) : Component.translatable("vexi.veins", o.veins() < 10 ? number(o.veins()) : String.valueOf(Math.round(o.veins())));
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

    private static Component biome(Identifier id) {
        return Component.translatableWithFallback(id.toLanguageKey("biome"), words(id.getPath()));
    }

    /** "Found in the Nether", or only its name. */
    public static Component dimension(Identifier id, boolean found) {
        if (found && id.getNamespace().equals("minecraft") && List.of("overworld", "the_nether", "the_end").contains(id.getPath())) return Component.translatable("vexi.found_in." + id.getPath());
        Component name = Component.translatableWithFallback(id.toLanguageKey("dimension"), words(id.getPath()));
        return found ? Component.translatable("vexi.found_in", name) : name;
    }

    // ---- drops ----

    private static Page drop(Given g) {
        Finds.Loot l = g.loot;
        boolean unsure = l.is(Finds.UNSURE);
        Finds.Level plain = l.levels().getFirst();
        List<Slot> unseen = new ArrayList<>();
        Slot in;
        Component name;
        ItemStack icon;
        if (g.source.where() == Finds.Where.MOB) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(g.source.id());
            name = type.getDescription();
            icon = SpawnEggItem.byId(type).map(ItemStack::new).orElse(ItemStack.EMPTY);
            in = Slot.item(Slot.Role.SHOWN, icon);
            unseen.add(Slot.item(Slot.Role.IN, icon));   // its egg finds what it drops
        } else {
            var block = BuiltInRegistries.BLOCK.getValue(g.source.id());
            name = block.getName();
            icon = new ItemStack(block);
            in = Slot.item(Slot.Role.IN, icon);
        }

        String count = count(plain);
        List<Component> lines = new ArrayList<>();
        List<Page.Row> rows = new ArrayList<>();
        Component mark = count != null ? Component.literal(count) : !unsure && plain.chance() < 1 ? Component.literal(percent(plain.chance())) : null;
        if (count != null && !unsure && plain.chance() < 1) lines.add(Component.translatable("vexi.chance", percent(plain.chance())));
        if (unsure) lines.add(Component.translatable("vexi.sometimes"));
        if (l.is(Finds.PLAYER)) lines.add(Component.translatable("vexi.only_player"));
        if (l.is(Finds.SILK)) lines.add(Component.translatable(l.is(Finds.SHEARS) ? "vexi.only_silk_or_shears" : "vexi.only_silk"));
        else if (l.is(Finds.SHEARS)) lines.add(Component.translatable("vexi.only_shears"));
        if (l.is(Finds.TOOL)) lines.add(Component.translatable("vexi.only_tool"));
        if (l.is(Finds.GROWN)) lines.add(Component.translatable("vexi.only_grown"));
        if (l.is(Finds.STATE)) lines.add(Component.translatable("vexi.only_state"));
        if (l.levels().size() > 1) levels(g, unsure, lines, rows);
        Component note = !unsure && plain.low() == 0 && l.any() < 1 ? Component.translatable("vexi.at_least_one", percent(l.any())) : null;
        return Page.flow(List.of(in), List.of(Slot.item(Slot.Role.OUT, l.item()).marked(mark, note)), 0, lines).with(new Page.From(Component.translatable("vexi.dropped_by", name), name), unseen, rows);
    }

    /** What Fortune or Looting does: a table if the chances change, a line if there are only more. */
    private static void levels(Given g, boolean unsure, List<Component> lines, List<Page.Row> rows) {
        Component enchantment = Component.translatable(g.source.where() == Finds.Where.MOB ? "enchantment.minecraft.looting" : "enchantment.minecraft.fortune");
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

    /** One thing in a chest. count: null for one, chance: "?" if it is not known, note: a line for its tooltip. */
    public record Thing(ItemStack item, @Nullable String count, String chance, @Nullable Component note) {}

    /** All that can lie in one chest, the likeliest first. */
    public record Inside(Identifier id, Component name, List<Thing> things) {}

    /** What else lies in the chest this recipe is about, or null if it is about something else. */
    public static @Nullable Inside inside(@Nullable Object recipe) {
        if (!(recipe instanceof Given g) || g.source.where() != Finds.Where.CHEST) return null;
        List<Thing> things = g.source.loot().stream().map(l -> new Given(g.source, l)).sorted(BEST).map(o -> {
            boolean unsure = o.loot.is(Finds.UNSURE);
            String count = count(o.loot.levels().getFirst());
            return new Thing(o.loot.item(), count, unsure ? "?" : percent(o.chance()), unsure ? Component.translatable("vexi.sometimes") : count == null ? null : Component.translatable("vexi.in_a_stack", count));
        }).toList();
        return new Inside(g.source.id(), chest(g.source.id()), things);
    }

    /** The game has no names for its chests: ours for some, else the words of the loot table's own name. */
    static Component chest(Identifier table) {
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
