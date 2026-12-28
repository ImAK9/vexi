package com.ak.vexi.api;

import com.mojang.logging.LogUtils;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Where a plugin adds its recipes and changes others'. Given to it each time the server's recipes arrive, on the game's thread; the pages themselves are
 * made beside it. A mod whose recipes answer Recipe.display() with one of the game's displays needs nothing: they are shown by themselves, as long as the
 * mod sends them to the client (OnDatapackSyncEvent.sendRecipes).
 *
 * <p>What is said here about a kind goes for any kind VEXI holds: the game's, named after their recipe types (minecraft:smelting), and any plugin's, added
 * before or after. It does not reach the tabs that come from JEI's plugins.
 */
public final class AddRecipes {
    private static final Logger LOG = LogUtils.getLogger();
    private final RegistryAccess registries;
    private final RecipeMap recipes;
    private final Map<Identifier, Kind<?>> kinds = new LinkedHashMap<>();
    private final Map<Identifier, List<ItemStack>> stations = new HashMap<>();
    private final Set<RecipeType<?>> claimed = new HashSet<>();
    private final Map<Item, List<ItemStack>> builds = new LinkedHashMap<>();
    private final Map<Identifier, Work.Worker> works = new HashMap<>();
    private final List<Kind<?>> planned = new ArrayList<>();
    private final List<About> abouts = new ArrayList<>();
    private final Set<Identifier> hiddenKinds = new HashSet<>();
    private final Set<ResourceKey<Recipe<?>>> hidden = new HashSet<>();
    private final Map<Identifier, List<Change>> changes = new HashMap<>();
    private final Map<Identifier, Identifier> before = new LinkedHashMap<>();

    public AddRecipes(RegistryAccess registries, RecipeMap recipes) {
        this.registries = registries;
        this.recipes = recipes;
    }

    /** Every registry, with what data packs added. */
    public RegistryAccess registries() {
        return registries;
    }

    /** Every recipe the server sent. */
    public RecipeMap recipes() {
        return recipes;
    }

    // ---- adding ----

    /** Adds one, after those already there. One of the same id takes the other's place, the game's too. */
    public void add(Kind<?> kind) {
        kinds.put(kind.id(), kind);
    }

    /** More blocks that do an existing kind: another furnace. */
    public void addStations(Identifier kind, ItemLike... blocks) {
        for (ItemLike b : blocks) stations.computeIfAbsent(kind, k -> new ArrayList<>()).add(new ItemStack(b));
    }

    /** The blocks a multiblock takes besides its controller. The controller gets a tab with them, and its recipe tree a branch. */
    public void addBuild(ItemLike controller, List<ItemStack> blocks) {
        builds.put(controller.asItem(), List.copyOf(blocks));
    }

    /**
     * A text about a thing, on a tab of its own: how it is found, what it is good for. Each call makes a page. Long lines are broken.
     *
     * @param thing what it is about: also a liquid or {@link Stuff}
     */
    public void addAbout(Ask thing, Component... text) {
        if (!thing.isEmpty() && text.length > 0) abouts.add(new About(List.of(thing), List.of(text)));
    }

    public void addAbout(ItemLike item, Component... text) {
        addAbout(Ask.of(item), text);
    }

    /** One text about several things. */
    public void addAbout(List<Ask> things, Component... text) {
        List<Ask> all = things.stream().filter(t -> !t.isEmpty()).toList();
        if (!all.isEmpty() && text.length > 0) abouts.add(new About(all, List.of(text)));
    }

    // ---- for the factory planner ----

    /**
     * How fast each machine does a kind's recipes and what it runs on. Without it a page's own time and the kind's first station count. The last to say it
     * for a kind counts. The recipe window shows it too: the power under the time if all machines run on the same, and each machine's speed over the arrow.
     */
    public void addWork(Identifier kind, Work.Worker worker) {
        works.put(kind, worker);
    }

    /**
     * Ways only the factory planner knows, without pages in the recipe window: what drips from a tree tap, what a turbine makes of steam. They need
     * {@link #addWork} too. Of a kind that has pages as well the planner takes these instead. The first way for a thing is the usual one; more of
     * the same kind are for what is left over, as another fuel.
     */
    public void addPlanned(Kind<?> kind) {
        planned.add(kind);
    }

    // ---- changing what is there ----

    /** Says that this mod shows a recipe type itself, so the viewer does not add a plain page for it. A kind with the type's id says so already. */
    public void claim(RecipeType<?> type) {
        claimed.add(type);
    }

    /** Leaves out a whole kind. */
    public void hideKind(Identifier kind) {
        hiddenKinds.add(kind);
    }

    /** Leaves out one recipe, wherever it is shown. */
    public void hide(ResourceKey<Recipe<?>> recipe) {
        hidden.add(recipe);
    }

    /**
     * Changes the pages of a kind, another mod's too: a line below, a note on a slot, a picture. Several change it one after another. Called away from the
     * game's thread and again each time a page is looked at, so it may only read, and must be quick.
     */
    public void change(Identifier kind, Change change) {
        changes.computeIfAbsent(kind, k -> new ArrayList<>()).add(change);
    }

    /** Puts a kind's tab before another's. */
    public void putBefore(Identifier kind, Identifier other) {
        before.put(kind, other);
    }

    /** What changes a page. */
    @FunctionalInterface
    public interface Change {
        /**
         * @param recipe as its kind knows it; for the game's kinds use the key
         * @param key    its name on the server, or null
         * @return the page to show, or null to leave this recipe out
         */
        @Nullable Page change(Page page, Object recipe, @Nullable ResourceKey<Recipe<?>> key);
    }

    /** What {@link #addAbout} was told. */
    public record About(List<Ask> things, List<Component> text) {}

    /** The kinds that were added, with their stations and changes; those without recipes are left out. For your tests, too. */
    public List<Kind<?>> finish() {
        List<Kind<?>> all = new ArrayList<>();
        for (Kind<?> k : kinds.values()) if (!k.recipes().isEmpty()) all.add(finished(k));
        return all;
    }

    // ---- for VEXI itself: what was said ----

    public List<About> abouts() {
        return List.copyOf(abouts);
    }

    public Map<Item, List<ItemStack>> builds() {
        return java.util.Collections.unmodifiableMap(new LinkedHashMap<>(builds));
    }

    public Map<Identifier, Work.Worker> works() {
        return Map.copyOf(works);
    }

    public List<Kind<?>> planned() {
        return List.copyOf(planned);
    }

    public boolean isClaimed(RecipeType<?> type) {
        return claimed.contains(type);
    }

    /** A kind with all that was said about it. */
    public <R> Kind<R> finished(Kind<R> k) {
        List<ItemStack> more = stations.get(k.id());
        List<Change> change = changes.getOrDefault(k.id(), List.of());
        if (more == null && change.isEmpty() && hidden.isEmpty()) return k;
        List<ItemStack> all = new ArrayList<>(k.stations());
        if (more != null) for (ItemStack s : more) if (all.stream().noneMatch(o -> o.is(s.getItem()))) all.add(s);
        return new Kind<>(k.id(), k.title(), k.icon(), all, k.recipes(), change.isEmpty() && hidden.isEmpty() ? k.page() : changed(k, List.copyOf(change), Set.copyOf(hidden)), k.key());
    }

    private static <R> Function<R, @Nullable Page> changed(Kind<R> k, List<Change> change, Set<ResourceKey<Recipe<?>>> hidden) {
        Set<Change> failed = java.util.concurrent.ConcurrentHashMap.newKeySet();
        return r -> {
            ResourceKey<Recipe<?>> key = k.key().apply(r);
            if (key != null && hidden.contains(key)) return null;
            Page p = k.page().apply(r);
            for (Change c : change) {
                if (p == null) return null;
                try {
                    p = c.change(p, r, key);
                } catch (RuntimeException | LinkageError e) {   // the page stays as it was
                    if (failed.add(c)) LOG.error("{} could not change a page of {}", c.getClass().getName(), k.id(), e);
                }
            }
            return p;
        };
    }

    /** All kinds, without the hidden ones and in the order that was asked for. */
    public List<Kind<?>> sorted(List<Kind<?>> all) {
        List<Kind<?>> sorted = new ArrayList<>(all);
        sorted.removeIf(k -> hiddenKinds.contains(k.id()));
        before.forEach((id, other) -> {
            Kind<?> kind = sorted.stream().filter(k -> k.id().equals(id)).findFirst().orElse(null);
            if (kind == null || id.equals(other) || sorted.stream().noneMatch(k -> k.id().equals(other))) return;
            sorted.remove(kind);
            int at = 0;
            while (!sorted.get(at).id().equals(other)) at++;
            sorted.add(at, kind);
        });
        return sorted;
    }
}
