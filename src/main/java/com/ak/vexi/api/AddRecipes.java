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
 * Add your recipes here, or change the ones from vanilla and other mods. You get a new one every time the server's recipes arrive. This runs on the main
 * thread, the pages are created in the background. If your recipes return a vanilla display from Recipe.display() you don't have to add them, just send them
 * to the client.
 *
 * <p>Everything you do to a tab here works on vanilla tabs and tabs from any plugin, no matter which one was added first. It doesn't work on tabs that come
 * from JEI plugins.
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
    private final Map<Identifier, List<Work.Worker>> machines = new HashMap<>();
    private final Map<Item, Upgrade.Slots> upgrades = new LinkedHashMap<>();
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

    /** All registries, including what data packs added. */
    public RegistryAccess registries() {
        return registries;
    }

    /** Every recipe the server sent. */
    public RecipeMap recipes() {
        return recipes;
    }

    // ---- adding ----

    /** Adds a tab after the existing ones. If the id is already taken it replaces that tab, vanilla ones too. */
    public void add(Kind<?> kind) {
        kinds.put(kind.id(), kind);
    }

    /** Adds more machines to an existing tab, like another furnace. */
    public void addStations(Identifier kind, ItemLike... blocks) {
        for (ItemLike b : blocks) stations.computeIfAbsent(kind, k -> new ArrayList<>()).add(new ItemStack(b));
    }

    /** The blocks a multiblock needs, without the controller. The controller gets a tab that shows them, and they're added to its recipe tree. */
    public void addBuild(ItemLike controller, List<ItemStack> blocks) {
        builds.put(controller.asItem(), List.copyOf(blocks));
    }

    /**
     * Adds an info page with its own tab. Every call makes one page, and long lines wrap.
     *
     * @param thing what the page is about, can also be a fluid or {@link Stuff}
     */
    public void addAbout(Ask thing, Component... text) {
        if (!thing.isEmpty() && text.length > 0) abouts.add(new About(List.of(thing), List.of(text)));
    }

    public void addAbout(ItemLike item, Component... text) {
        addAbout(Ask.of(item), text);
    }

    /** One info page for several things. */
    public void addAbout(List<Ask> things, Component... text) {
        List<Ask> all = things.stream().filter(t -> !t.isEmpty()).toList();
        if (!all.isEmpty() && text.length > 0) abouts.add(new About(all, List.of(text)));
    }

    // ---- for the factory planner ----

    /**
     * Sets how fast each machine is and what it runs on. Without it the planner uses the page's time and the first station. If two plugins set it for the
     * same tab, the last one wins. The recipe window shows it too: the power under the time if every machine uses the same, and each machine's speed when
     * you hover the arrow.
     */
    public void addWork(Identifier kind, Work.Worker worker) {
        works.put(kind, worker);
    }

    /**
     * Adds your machines to a tab without touching the ones it already has. Use this if your machine does recipes of vanilla or another mod, like a powered
     * furnace. If one of the items is already there, yours is used.
     */
    public void addMachines(Identifier kind, Work.Worker worker) {
        machines.computeIfAbsent(kind, k -> new ArrayList<>()).add(worker);
    }

    /** Sets which upgrades fit into a machine, in all its tabs. Players pick how many they use, and the planner counts them in and adds them to what the factory costs. */
    public void addUpgrades(ItemLike machine, Upgrade... upgrades) {
        addUpgrades(machine, 0, upgrades);
    }

    /**
     * The same for a machine where all upgrades share the slots.
     *
     * @param slots how many upgrades fit in total
     */
    public void addUpgrades(ItemLike machine, int slots, Upgrade... upgrades) {
        this.upgrades.merge(machine.asItem(), new Upgrade.Slots(slots, List.of(upgrades)), (a, b) -> {
            List<Upgrade> all = new ArrayList<>(a.upgrades());
            all.removeIf(u -> b.upgrades().stream().anyMatch(n -> n.item().is(u.item().getItem())));
            all.addAll(b.upgrades());
            return new Upgrade.Slots(b.slots() > 0 ? b.slots() : a.slots(), all);
        });
    }

    /**
     * Adds ways to make something that only the planner knows about, like a tree tap or a turbine. They need {@link #addWork} too. If the tab also has
     * normal pages, the planner uses these instead. The first way to make something is the default, more of the same kind are used for leftovers, like a
     * second fuel.
     */
    public void addPlanned(Kind<?> kind) {
        planned.add(kind);
    }

    // ---- changing what is there ----

    /** Tells VEXI that you show this recipe type yourself, so it doesn't add its own tab for it. You don't need this if your tab has the recipe type's id. */
    public void claim(RecipeType<?> type) {
        claimed.add(type);
    }

    /** Hides a whole tab. */
    public void hideKind(Identifier kind) {
        hiddenKinds.add(kind);
    }

    /** Hides one recipe everywhere. */
    public void hide(ResourceKey<Recipe<?>> recipe) {
        hidden.add(recipe);
    }

    /**
     * Edits the pages of a tab, for example to add a line or a picture. If several plugins do it they run one after the other. This doesn't run on the main
     * thread, and it runs again whenever a page is opened, so only read data and keep it fast.
     */
    public void change(Identifier kind, Change change) {
        changes.computeIfAbsent(kind, k -> new ArrayList<>()).add(change);
    }

    /** Moves a tab in front of another one. */
    public void putBefore(Identifier kind, Identifier other) {
        before.put(kind, other);
    }

    /** Edits a page. */
    @FunctionalInterface
    public interface Change {
        /**
         * @param recipe the object the tab was made with. For vanilla tabs use the key instead
         * @param key    the recipe's id, or null
         * @return the page to show, or null to hide this recipe
         */
        @Nullable Page change(Page page, Object recipe, @Nullable ResourceKey<Recipe<?>> key);
    }

    /** One info page from {@link #addAbout}. */
    public record About(List<Ask> things, List<Component> text) {}

    /** All added tabs with their stations and edits, without the empty ones. Useful in your tests. */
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

    public Map<Identifier, List<Work.Worker>> machines() {
        return java.util.Collections.unmodifiableMap(machines);
    }

    public Map<Item, Upgrade.Slots> upgrades() {
        return java.util.Collections.unmodifiableMap(upgrades);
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
