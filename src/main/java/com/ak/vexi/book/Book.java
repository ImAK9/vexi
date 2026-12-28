package com.ak.vexi.book;

import com.ak.vexi.api.Ask;
import com.ak.vexi.Viewer;
import com.ak.vexi.api.AddItems;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Known;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.UnaryOperator;

/**
 * Every recipe, found by what it makes and what it takes. Made once, away from the game's thread, and never changed after, so
 * the screens read it without locks. Each recipe is drawn once here to learn what is in it and only its number is kept; a page is
 * made again when someone looks at it.
 */
public final class Book implements Known {
    public static final Book EMPTY = make(List.of(), List.of(), UnaryOperator.identity());

    /** The recipes of one kind that answer a question, by number. */
    public record Tab(Kind<?> kind, int[] recipes) {}

    public final Shelf shelf;
    private final List<Kind<?>> kinds;
    /** Every recipe, kind after kind; start[k] is where kind k begins, and one more for the end. */
    private final Object[] recipes;
    private final int[] start;
    /** How high each recipe's page is, how many texts are under it, how much room it leaves at its left, and whether it is a row of a list: known without making the page again. */
    private final int[] size;
    /** The slots all recipes of a kind have. */
    private final Even[] even;
    /** By item or liquid. */
    private final Reference2ObjectOpenHashMap<Object, int[]> makes, uses;
    /** The kinds an item is a station of. */
    private final Reference2ObjectOpenHashMap<Item, int[]> works;
    private final Set<ResourceKey<Recipe<?>>> keys;
    /** The names of recipes that are left out because this one is the same, by its number. */
    private final Int2ObjectOpenHashMap<List<ResourceKey<Recipe<?>>>> twins;
    /** What they are kept by, to what the one shown is kept by. */
    private final Map<String, String> shown;

    private Book(Shelf shelf, List<Kind<?>> kinds, Object[] recipes, int[] start, int[] size, Even[] even, Reference2ObjectOpenHashMap<Object, int[]> makes,
                 Reference2ObjectOpenHashMap<Object, int[]> uses, Reference2ObjectOpenHashMap<Item, int[]> works, Set<ResourceKey<Recipe<?>>> keys,
                 Int2ObjectOpenHashMap<List<ResourceKey<Recipe<?>>>> twins, Map<String, String> shown) {
        this.shelf = shelf;
        this.kinds = kinds;
        this.recipes = recipes;
        this.start = start;
        this.size = size;
        this.even = even;
        this.makes = makes;
        this.uses = uses;
        this.works = works;
        this.keys = keys;
        this.twins = twins;
        this.shown = shown;
    }

    /** What one recipe holds, until its number is known. */
    private record Entry(Object recipe, Object[] in, Object[] out, int order, int size, boolean flows, List<ResourceKey<Recipe<?>>> twins) {}

    /** items: everything in the item list, in order. modName: a mod's id to its name. */
    public static Book make(List<ItemStack> items, List<Kind<?>> kinds, UnaryOperator<String> modName) {
        return make(items, java.util.Map.of(), List.of(), kinds, modName);
    }

    /** words: more to find items by. families: which share a cell, before the viewer's own. */
    public static Book make(List<ItemStack> items, java.util.Map<Item, String> words, List<AddItems.Family> families, List<Kind<?>> kinds, UnaryOperator<String> modName) {
        Shelf shelf = Shelf.of(items, words, families, modName);
        Reference2IntOpenHashMap<Item> place = new Reference2IntOpenHashMap<>();
        place.defaultReturnValue(Integer.MAX_VALUE);
        for (int i = 0; i < items.size(); i++) place.putIfAbsent(items.get(i).getItem(), i);

        int total = 0;
        for (Kind<?> k : kinds) total += k.recipes().size();
        List<Object> all = new ArrayList<>(total);
        List<Kind<?>> kept = new ArrayList<>();
        IntArrayList start = new IntArrayList();
        start.add(0);
        IntArrayList size = new IntArrayList();
        List<Even> even = new ArrayList<>();
        Reference2ObjectOpenHashMap<Object, IntArrayList> makes = new Reference2ObjectOpenHashMap<>(), uses = new Reference2ObjectOpenHashMap<>();
        Reference2ObjectOpenHashMap<Item, IntArrayList> works = new Reference2ObjectOpenHashMap<>();
        Set<ResourceKey<Recipe<?>>> keys = new HashSet<>();
        Int2ObjectOpenHashMap<List<ResourceKey<Recipe<?>>>> twins = new Int2ObjectOpenHashMap<>();
        Map<String, String> shown = new HashMap<>();
        for (Kind<?> k : kinds) {
            Even.Count slots = new Even.Count();
            List<Entry> entries = read(k, place, slots);
            if (entries.isEmpty()) continue;
            Even same = slots.done();
            even.add(same);
            entries.sort(java.util.Comparator.comparingInt(Entry::order));   // what stands together in the item list stands together here; the sort keeps the rest in order
            for (Entry e : entries) {
                int number = all.size();
                all.add(e.recipe);
                size.add(e.flows && !same.equals(Even.NONE) ? same.height() | e.size & 0xFF0000 | same.empty() << 24 : e.size);
                ResourceKey<Recipe<?>> key = key(k, e.recipe);
                if (key != null) keys.add(key);
                if (!e.twins.isEmpty()) {
                    keys.addAll(e.twins);
                    twins.put(number, List.copyOf(e.twins));
                    for (ResourceKey<Recipe<?>> t : e.twins) shown.put(k.id() + "|" + t.identifier(), k.id() + "|" + key.identifier());
                }
                for (Object o : e.in) put(uses, o, number);
                for (Object o : e.out) put(makes, o, number);
            }
            for (ItemStack s : k.stations()) put(works, s.getItem(), kept.size());
            kept.add(k);
            start.add(all.size());
        }
        return new Book(shelf, List.copyOf(kept), all.toArray(), start.toIntArray(), size.toIntArray(), even.toArray(Even[]::new), pack(makes), pack(uses), pack(works), keys, twins, shown);
    }

    /** A recipe that is shown in a way only its own mod knows. */
    static final class NoPage extends RuntimeException {
        NoPage(String way) {
            super(way, null, false, false);
        }
    }

    private static <R> List<Entry> read(Kind<R> kind, Reference2IntOpenHashMap<Item> place, Even.Count slots) {
        List<Entry> entries = new ArrayList<>(kind.recipes().size());
        Int2ObjectOpenHashMap<IntArrayList> looks = new Int2ObjectOpenHashMap<>();
        int bad = 0;
        Map<String, Integer> unknown = new TreeMap<>();
        for (R recipe : kind.recipes()) {
            try {
                List<Object> in = new ArrayList<>(), out = new ArrayList<>();
                int order = Integer.MAX_VALUE;
                Page page = kind.page().apply(recipe);
                if (page == null) continue;   // left out on purpose
                if (recipe instanceof GameKinds.Shown && isTwin(kind, recipe, page, entries, looks)) continue;   // of a mod's own kind only the mod knows what else there is to a recipe
                for (Slot s : all(page)) {
                    if (s.role() == Slot.Role.SHOWN || s.isEmpty()) continue;
                    List<Object> to = s.role() == Slot.Role.OUT ? out : in;
                    if (s.stuff() != null) to.add(Stuffs.key(s));
                    else if (!s.fluid().isEmpty()) to.add(s.fluid().getFluid());
                    Item last = null;
                    for (ItemStack stack : s.items()) if (stack.getItem() != last) to.add(last = stack.getItem());
                    if (s.role() == Slot.Role.OUT && order == Integer.MAX_VALUE && last != null) order = place.getInt(s.items().getFirst().getItem());
                }
                entries.add(new Entry(recipe, in.toArray(), out.toArray(), order, Math.clamp(page.height(), 0, 0xFFFF) | (page.isListed() ? 1 << 16 : 0) | Math.min(page.lines().size(), 99) << 17 | Math.min(Places.empty(page), 127) << 24, slots.add(page), new ArrayList<>(0)));
            } catch (NoPage e) {
                unknown.merge(e.getMessage(), 1, Integer::sum);
            } catch (RuntimeException | LinkageError e) {
                if (bad++ == 0) Viewer.LOG.warn("A recipe of {} can not be shown", kind.id(), e);
            }
        }
        if (bad > 1) Viewer.LOG.warn("{} recipes of {} can not be shown", bad, kind.id());
        if (!unknown.isEmpty()) Viewer.LOG.info("Recipes of {} only their own mod can show: {}", kind.id(), unknown);
        return entries;
    }

    /** Whether a recipe with this page is there already, which then stands for both. */
    private static <R> boolean isTwin(Kind<R> kind, R recipe, Page page, List<Entry> entries, Int2ObjectOpenHashMap<IntArrayList> looks) {
        ResourceKey<Recipe<?>> key = key(kind, recipe);
        if (key == null) return false;
        IntArrayList alike = looks.computeIfAbsent(Twins.hash(page), h -> new IntArrayList(1));
        for (int i : alike) {
            Entry e = entries.get(i);
            if (!(page(kind, e.recipe) instanceof Page there) || !Twins.same(page, there)) continue;
            ResourceKey<Recipe<?>> old = key(kind, e.recipe);
            boolean first = Twins.FIRST.compare(key.identifier(), old.identifier()) < 0;
            if (!key.equals(old)) e.twins.add(first ? old : key);
            if (first) entries.set(i, new Entry(recipe, e.in, e.out, e.order, e.size, e.flows, e.twins));
            return true;
        }
        alike.add(entries.size());   // where it is put now
        return false;
    }

    /** What a recipe is found by: its slots, and what it has no slot for. */
    private static List<Slot> all(Page p) {
        if (p.extra().unseen().isEmpty()) return p.slots();
        List<Slot> all = new ArrayList<>(p.slots());
        all.addAll(p.extra().unseen());
        return all;
    }

    private static <K> void put(Reference2ObjectOpenHashMap<K, IntArrayList> map, K key, int number) {
        IntArrayList list = map.get(key);
        if (list == null) map.put(key, list = new IntArrayList(4));
        if (list.isEmpty() || list.getInt(list.size() - 1) != number) list.add(number);   // numbers only grow, so this is enough to have each once
    }

    private static <K> Reference2ObjectOpenHashMap<K, int[]> pack(Reference2ObjectOpenHashMap<K, IntArrayList> map) {
        Reference2ObjectOpenHashMap<K, int[]> packed = new Reference2ObjectOpenHashMap<>(map.size());
        map.reference2ObjectEntrySet().fastForEach(e -> packed.put(e.getKey(), e.getValue().toIntArray()));
        packed.trim();
        return packed;
    }

    @Override
    public int size() {
        return recipes.length;
    }

    @Override
    public boolean has(ResourceKey<Recipe<?>> key) {
        return keys.contains(key);
    }

    @Override
    public List<Kind<?>> kinds() {
        return kinds;
    }

    @Override
    public List<Known.Entry> making(Ask thing) {
        return entries(recipes(thing));
    }

    @Override
    public List<Known.Entry> using(Ask thing) {
        return entries(uses(thing));
    }

    @Override
    public List<Known.Entry> all(Identifier kind) {
        for (int k = 0; k < kinds.size(); k++) if (kinds.get(k).id().equals(kind)) return entries(List.of(whole(k)));
        return List.of();
    }

    private List<Known.Entry> entries(List<Tab> tabs) {
        List<Known.Entry> all = new ArrayList<>();
        for (Tab t : tabs) for (int r : t.recipes) {
            Page p = page(r);
            if (p != null) all.add(new Known.Entry(t.kind, recipes[r], key(r), p));
        }
        return all;
    }

    private int kindOf(int recipe) {
        int k = Arrays.binarySearch(start, recipe);
        return k >= 0 ? k : -k - 2;
    }

    public Kind<?> kind(int recipe) {
        return kinds.get(kindOf(recipe));
    }

    /** The recipe itself, as its kind knows it. */
    public Object recipe(int recipe) {
        return recipes[recipe];
    }

    /** One recipe as it is drawn, or null if it can no longer say. */
    /** How high a recipe's page is without the texts under it. */
    public int height(int recipe) {
        return size[recipe] & 0xFFFF;
    }

    public boolean isListed(int recipe) {
        return (size[recipe] >> 16 & 1) != 0;
    }

    /** How many texts are under a recipe's page; each may take several lines. */
    public int texts(int recipe) {
        return size[recipe] >> 17 & 127;
    }

    /** These without those of these names. Many have no name, and most sets do not like to be asked for none. */
    public int[] without(int[] recipes, Set<ResourceKey<Recipe<?>>> gone) {
        return gone.isEmpty() ? recipes : java.util.Arrays.stream(recipes).filter(i -> !isGone(i, gone)).toArray();
    }

    /** Whether it and all that are the same are among these. */
    public boolean isGone(int recipe, Set<ResourceKey<Recipe<?>>> gone) {
        return key(recipe) instanceof ResourceKey<Recipe<?>> key && gone.contains(key) && gone.containsAll(twins.getOrDefault(recipe, List.of()));
    }

    /** What a recipe is kept by, in favourites and trees: if it is left out as another is the same, then that one's. */
    public String shown(String id) {
        return shown.getOrDefault(id, id);
    }

    /** {@link Places#empty} of a recipe's page. */
    public int empty(int recipe) {
        return size[recipe] >> 24;
    }

    public @Nullable Page page(int recipe) {
        int k = kindOf(recipe);
        Page p = page(kinds.get(k), recipes[recipe]);
        return p == null ? null : even[k].of(p);
    }

    @SuppressWarnings("unchecked")
    private static <R> @Nullable Page page(Kind<R> kind, Object recipe) {
        try {
            return kind.page().apply((R) recipe);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    public @Nullable ResourceKey<Recipe<?>> key(int recipe) {
        return key(kinds.get(kindOf(recipe)), recipes[recipe]);
    }

    @SuppressWarnings("unchecked")
    private static <R> @Nullable ResourceKey<Recipe<?>> key(Kind<R> kind, Object recipe) {
        try {
            return kind.key().apply((R) recipe);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Every way to make it. */
    public List<Tab> recipes(Ask ask) {
        return tabs(find(makes, ask, true), new int[0]);
    }

    /** Ways to make one thing in the order they are shown: the game's own, the usual one, the others; of the game's own the usual one first. usual: its number, or -1. */
    public int[] usualFirst(int[] recipes, int usual) {
        if (recipes.length < 2) return recipes;
        return Arrays.stream(recipes).boxed().sorted(java.util.Comparator.comparingInt(r -> {
            ResourceKey<Recipe<?>> key = key(r);
            return (key != null && key.identifier().getNamespace().equals("minecraft") ? 0 : 2) + (r == usual ? 0 : 1);
        })).mapToInt(Integer::intValue).toArray();
    }

    /** Everything it goes into, and everything made in it if it is a machine. */
    public List<Tab> uses(Ask ask) {
        int[] here = ask.stack().isEmpty() ? null : works.get(ask.stack().getItem());
        return tabs(find(uses, ask, false), here == null ? new int[0] : here);
    }

    /** Every recipe an item goes into, whatever is in it. */
    int[] usedIn(Item item) {
        return uses.getOrDefault(item, new int[0]);
    }

    /** All of one kind. */
    public List<Tab> all(Kind<?> kind) {
        int k = kinds.indexOf(kind);
        return k < 0 ? List.of() : List.of(whole(k));
    }

    private Tab whole(int k) {
        int[] all = new int[start[k + 1] - start[k]];
        for (int i = 0; i < all.length; i++) all[i] = start[k] + i;
        return new Tab(kinds.get(k), all);
    }

    private int[] find(Reference2ObjectOpenHashMap<Object, int[]> map, Ask ask, boolean out) {
        if (ask.stuff() != null) return map.getOrDefault(Stuffs.key(ask.stuff().id()), new int[0]);
        int[] byItem = ask.stack().isEmpty() ? null : map.get(ask.stack().getItem());
        if (byItem != null && (ask.strict() || !ask.stack().getComponentsPatch().isEmpty())) {   // many different things of one item: look inside
            IntArrayList exact = new IntArrayList();
            for (int r : byItem) {
                Page p = page(r);
                if (p == null) continue;
                for (Slot s : all(p)) if (s.role() != Slot.Role.SHOWN && (s.role() == Slot.Role.OUT) == out && !s.items().isEmpty() && ask.in(s)) {
                    exact.add(r);
                    break;
                }
            }
            if (!exact.isEmpty() || ask.strict()) byItem = exact.toIntArray();
        }
        int[] byFluid = ask.fluid().isSame(Fluids.EMPTY) ? null : map.get(ask.fluid());
        if (byItem == null) return byFluid == null ? new int[0] : byFluid;
        if (byFluid == null) return byItem;
        int[] both = Arrays.copyOf(byItem, byItem.length + byFluid.length);
        System.arraycopy(byFluid, 0, both, byItem.length, byFluid.length);
        return Arrays.stream(both).sorted().distinct().toArray();
    }

    /** recipes: sorted numbers. whole: kinds to show all of. */
    private List<Tab> tabs(int[] recipes, int[] whole) {
        List<Tab> tabs = new ArrayList<>();
        for (int k : whole) tabs.add(whole(k));   // what a machine makes comes before what the machine is a part of
        for (int i = 0; i < recipes.length; ) {
            int k = kindOf(recipes[i]), from = i;
            while (i < recipes.length && recipes[i] < start[k + 1]) i++;
            boolean there = false;
            for (int w : whole) there |= w == k;
            if (!there) tabs.add(new Tab(kinds.get(k), Arrays.copyOfRange(recipes, from, i)));
        }
        return tabs;
    }
}
