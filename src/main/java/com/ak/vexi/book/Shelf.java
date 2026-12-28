package com.ak.vexi.book;

import com.ak.vexi.api.AddItems;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;

/**
 * The item list: every item with its name ready for searching, and which ones share a cell. Never changed once made.
 */
public final class Shelf {
    /** One place in the list: one item, or several under one +. members are numbers of items. */
    public record Cell(int[] members) {
        public int first() {
            return members[0];
        }

        public boolean many() {
            return members.length > 1;
        }
    }

    private final ItemStack[] items;
    private final String[] names;
    /** More words to find it by: an enchanted book's enchantments, and what mods say. Empty for most. */
    private final String[] extras;
    /** The first letter of each word of the name, or "" for a single word. */
    private final String[] initials;
    /** The mod's id and its name without spaces, so @ae2 and @appliedenergistics2 both find it. */
    private final String[] mods;
    private final int[] groups;
    /** The numbers of an item's stacks, made when first asked for. */
    private java.util.@Nullable Map<Item, IntArrayList> numbers;

    private Shelf(ItemStack[] items, String[] names, String[] extras, String[] initials, String[] mods, int[] groups) {
        this.items = items;
        this.names = names;
        this.extras = extras;
        this.initials = initials;
        this.mods = mods;
        this.groups = groups;
    }

    static Shelf of(List<ItemStack> list, java.util.Map<net.minecraft.world.item.Item, String> words, List<AddItems.Family> families, UnaryOperator<String> modName) {
        int n = list.size();
        ItemStack[] items = list.toArray(new ItemStack[0]);
        String[] names = new String[n], extras = new String[n], initials = new String[n], mods = new String[n];
        java.util.Map<String, String> modText = new java.util.HashMap<>();
        for (int i = 0; i < n; i++) {
            ItemStack s = items[i];
            extras[i] = words.getOrDefault(s.getItem(), "");
            String id = "";
            try {
                id = BuiltInRegistries.ITEM.getKey(s.getItem()).getNamespace();
                names[i] = s.getHoverName().getString().toLowerCase(Locale.ROOT);
                var enchantments = s.get(DataComponents.STORED_ENCHANTMENTS);
                if (enchantments != null) {
                    StringBuilder b = new StringBuilder();
                    for (var e : enchantments.keySet()) b.append(e.value().description().getString().toLowerCase(Locale.ROOT)).append(' ');
                    extras[i] = extras[i].isEmpty() ? b.toString() : b + extras[i];
                }
            } catch (RuntimeException | LinkageError e) {   // a mod's item that can not say its name: it is there without one
                if (names[i] == null) names[i] = "";
            }
            initials[i] = initials(names[i]);
            mods[i] = modText.computeIfAbsent(id, m -> m + " " + modName.apply(m).toLowerCase(Locale.ROOT).replace(" ", ""));
        }
        return new Shelf(items, names, extras, initials, mods, Groups.of(items, families));
    }

    private static String initials(String name) {
        StringBuilder b = new StringBuilder();
        boolean word = true;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (word && Character.isLetterOrDigit(c)) b.append(c);
            word = c == ' ' || c == '-';
        }
        return b.length() > 1 ? b.toString() : "";
    }

    public int size() {
        return items.length;
    }

    public ItemStack item(int i) {
        return items[i];
    }

    /** All that share a cell with this one, itself too. */
    public int[] alike(int i) {
        return groups[i] < 0 ? new int[]{i} : java.util.stream.IntStream.range(0, items.length).filter(n -> groups[n] == groups[i]).toArray();
    }

    /** The number of this thing, else of the first of its item, or -1. */
    int at(ItemStack stack) {
        if (numbers == null) {
            numbers = new java.util.IdentityHashMap<>();
            for (int i = 0; i < items.length; i++) numbers.computeIfAbsent(items[i].getItem(), k -> new IntArrayList(1)).add(i);
        }
        IntArrayList all = numbers.get(stack.getItem());
        if (all == null) return -1;
        if (all.size() > 1) for (int i : all) if (ItemStack.isSameItemSameComponents(items[i], stack)) return i;
        return all.getInt(0);
    }

    /**
     * The items that fit what is typed, best first. Every word must fit: a word is part of the name, @word the mod, #word a tag, and
     * -word leaves out what fits it. Names that begin with what is typed come first, then those with a word that does, then the
     * rest, last those whose first letters spell it (ebf: Electric Blast Furnace); alike ones keep the list's order.
     */
    public int[] find(String typed) {
        String query = typed.toLowerCase(Locale.ROOT).strip();
        if (query.isEmpty()) {
            int[] all = new int[items.length];
            for (int i = 0; i < all.length; i++) all[i] = i;
            return all;
        }
        String[] words = query.split("\\s+");
        IntArrayList[] ranks = {new IntArrayList(), new IntArrayList(), new IntArrayList(), new IntArrayList()};
        java.util.List<Word> tests = new ArrayList<>();
        StringBuilder plain = new StringBuilder();
        for (String w : words) {
            boolean not = w.length() > 1 && w.charAt(0) == '-';
            String t = not ? w.substring(1) : w;
            char c = t.charAt(0);
            if (c == '@' || c == '#') {
                if (t.length() > 1) tests.add(new Word(c, t.substring(1), not));
            } else {
                tests.add(new Word(' ', t, not));
                if (!not) plain.append(plain.isEmpty() ? "" : " ").append(t);
            }
        }
        String phrase = plain.toString();
        for (int i = 0; i < items.length; i++) {
            boolean fits = true, byInitials = false;
            for (Word w : tests) {
                boolean has = switch (w.kind) {
                    case '@' -> mods[i].contains(w.text);
                    case '#' -> tagged(items[i], w.text);
                    default -> names[i].contains(w.text) || extras[i].contains(w.text);
                };
                if (!has && w.kind == ' ' && !w.not && w.text.length() > 1 && initials[i].startsWith(w.text)) has = byInitials = true;
                if (has == w.not) {
                    fits = false;
                    break;
                }
            }
            if (!fits) continue;
            int at = phrase.isEmpty() ? 0 : names[i].indexOf(phrase);
            ranks[byInitials ? 3 : at == 0 ? 0 : at > 0 && names[i].charAt(at - 1) == ' ' ? 1 : 2].add(i);
        }
        IntArrayList found = ranks[0];
        for (int r = 1; r < 4; r++) found.addAll(ranks[r]);
        return found.toIntArray();
    }

    private record Word(char kind, String text, boolean not) {}

    private static boolean tagged(ItemStack stack, String text) {
        return stack.typeHolder().tags().anyMatch(t -> t.location().toString().contains(text));
    }

    /** These items as cells. together: those that belong together share the cell of the first one. */
    public List<Cell> cells(int[] found, boolean together) {
        List<Cell> cells = new ArrayList<>(found.length);
        if (!together) {
            for (int i : found) cells.add(new Cell(new int[]{i}));
            return cells;
        }
        Int2IntOpenHashMap at = new Int2IntOpenHashMap();
        at.defaultReturnValue(-1);
        List<IntArrayList> members = new ArrayList<>(found.length);
        for (int i : found) {
            int g = groups[i], c = g < 0 ? -1 : at.get(g);
            if (c < 0) {
                if (g >= 0) at.put(g, members.size());
                members.add(IntArrayList.of(i));
            } else members.get(c).add(i);
        }
        for (IntArrayList m : members) cells.add(new Cell(m.toIntArray()));
        return cells;
    }
}
