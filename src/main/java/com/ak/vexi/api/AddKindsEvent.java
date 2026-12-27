package com.ak.vexi.api;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.Event;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * How a mod adds its recipes: listen to this on NeoForge.EVENT_BUS, only while the viewer is loaded. Sent on the client each time
 * the server's recipes arrive. A mod whose recipes answer Recipe.display() with one of the game's displays needs nothing: they
 * are shown by themselves, as long as the mod sends them to the client (OnDatapackSyncEvent.sendRecipes).
 */
public final class AddKindsEvent extends Event {
    private final RegistryAccess registries;
    private final RecipeMap recipes;
    private final Map<Identifier, Kind<?>> kinds = new LinkedHashMap<>();
    private final Map<Identifier, List<ItemStack>> stations = new HashMap<>();
    private final Set<RecipeType<?>> claimed = new HashSet<>();
    private final Map<Item, List<ItemStack>> builds = new HashMap<>();
    private final Map<Identifier, Work.Worker> works = new HashMap<>();
    private final List<Kind<?>> planned = new ArrayList<>();

    public AddKindsEvent(RegistryAccess registries, RecipeMap recipes) {
        this.registries = registries;
        this.recipes = recipes;
    }

    public RegistryAccess registries() {
        return registries;
    }

    /** Every recipe the server sent. */
    public RecipeMap recipes() {
        return recipes;
    }

    /** Adds one, after those already there. One of the same id takes the other's place. */
    public void add(Kind<?> kind) {
        kinds.put(kind.id(), kind);
    }

    /** More blocks that do an existing kind: another mod's furnace. The game's are named after their recipe type (minecraft:smelting). */
    public void addStations(Identifier kind, ItemLike... blocks) {
        for (ItemLike b : blocks) stations.computeIfAbsent(kind, k -> new ArrayList<>()).add(new ItemStack(b));
    }

    /** The blocks a multiblock takes besides its controller. The controller's recipe tree gets a branch with them. */
    public void addBuild(ItemLike controller, List<ItemStack> blocks) {
        builds.put(controller.asItem(), List.copyOf(blocks));
    }

    public Map<Item, List<ItemStack>> builds() {
        return Map.copyOf(builds);
    }

    /** For the factory planner: how fast each machine does a kind's recipes and what it runs on. Without it a page's own time and the kind's first station count. The last to say it for a kind counts. */
    public void addWork(Identifier kind, Work.Worker worker) {
        works.put(kind, worker);
    }

    public Map<Identifier, Work.Worker> works() {
        return Map.copyOf(works);
    }

    /**
     * Ways only the factory planner knows, without pages in the recipe window: what drips from a tree tap, what a turbine makes of steam. They need
     * {@link #addWork} too. Of a kind that has pages as well the planner takes these instead. The first way for a thing is the usual one; more of
     * the same kind are for what is left over, as another fuel.
     */
    public void addPlanned(Kind<?> kind) {
        planned.add(kind);
    }

    public List<Kind<?>> planned() {
        return List.copyOf(planned);
    }

    /** Says that this mod shows a recipe type itself, so the viewer does not add a plain page for it. */
    public void claim(RecipeType<?> type) {
        claimed.add(type);
    }

    public boolean isClaimed(RecipeType<?> type) {
        return claimed.contains(type);
    }

    /** The kinds with their added stations, those with no recipes left out. */
    public List<Kind<?>> finish() {
        List<Kind<?>> all = new ArrayList<>();
        for (Kind<?> k : kinds.values()) if (!k.recipes().isEmpty()) all.add(withStations(k));
        return all;
    }

    /** The kind with the stations other mods added to it. */
    public <R> Kind<R> withStations(Kind<R> k) {
        List<ItemStack> more = stations.get(k.id());
        if (more == null) return k;
        List<ItemStack> all = new ArrayList<>(k.stations());
        for (ItemStack s : more) if (all.stream().noneMatch(o -> o.is(s.getItem()))) all.add(s);
        return new Kind<>(k.id(), k.title(), k.icon(), all, k.recipes(), k.page(), k.key());
    }
}
