package com.ak.vexi.client;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.AddItems;
import com.ak.vexi.api.AddRecipes;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Upgrade;
import com.ak.vexi.api.Work;
import com.ak.vexi.book.Abouts;
import com.ak.vexi.book.Book;
import com.ak.vexi.book.Builds;
import com.ak.vexi.book.ByHand;
import com.ak.vexi.book.Fuels;
import com.ak.vexi.book.GameKinds;
import com.ak.vexi.book.Own;
import com.ak.vexi.book.Tabs;
import com.ak.vexi.find.FindKinds;
import com.ak.vexi.find.Finds;
import com.ak.vexi.loader.ClientLoader;
import com.ak.vexi.loader.Loader;
import com.ak.vexi.tree.Machines;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * Keeps the book of recipes up to date: a new one is made when the server's recipes, the tags or the language change. The game's
 * thread only gathers what goes in; the reading and sorting is done beside it, and the old book stays until the new one is ready.
 */
public final class ClientBook {
    private static Book book = Book.EMPTY;
    private static @Nullable RecipeMap recipes;
    /** What the server says about where things are found; nothing if it has no viewer. */
    private static Finds finds = Finds.NONE;
    /** stale: a new one is needed. busy: one is being made, so the next waits for it. */
    private static boolean stale, busy;
    /** Mods that add their recipes to the viewer themselves: what a source has of theirs is not needed. */
    private static Set<String> direct = Set.of();
    private static Map<Item, List<ItemStack>> builds = Map.of();
    private static Map<Identifier, Work.Worker> works = Map.of();
    private static Map<Item, Upgrade.Slots> upgrades = Map.of();
    private static Map<Identifier, Set<Item>> keeps = Map.of();
    private static List<Kind<?>> planned = List.of();
    /** Which making is the newest: one from before the player left is thrown away. */
    private static int making;

    private ClientBook() {}

    static void register() {
        ClientLoader.recipes(sent -> {
            recipes = sent;
            stale = true;
        });
        Finds.listener = f -> {
            finds = f;
            stale = true;
        };
        Crafts.register();
        ClientLoader.tags(() -> stale = true);
        ClientLoader.left(() -> {
            Chests.close();
            recipes = null;
            finds = Finds.NONE;
            book = Book.EMPTY;
            stale = false;
            busy = false;
            making++;
        });
        ClientLoader.tick(() -> {
            if (stale && !busy && recipes != null && Minecraft.getInstance().player != null) {
                stale = false;
                try {
                    start(recipes);
                } catch (RuntimeException | LinkageError problem) {
                    Viewer.LOG.error("The recipes could not be gathered", problem);
                }
            }
        });
    }

    public static Book book() {
        return book;
    }

    /** Whether the mod of this id shows its recipes here itself. */
    static boolean isDirect(String mod) {
        return direct.contains(mod);
    }

    static Finds finds() {
        return finds;
    }

    /** What multiblocks take besides their controller, by it. */
    static Map<Item, List<ItemStack>> builds() {
        return builds;
    }

    /** How fast machines are, by the kind they do. */
    static Map<Identifier, Work.Worker> works() {
        return works;
    }

    /** What goes into machines, by the machine. */
    static Map<Item, Upgrade.Slots> upgrades() {
        return upgrades;
    }

    /** What machines do not use up, by the kind. */
    static Map<Identifier, Set<Item>> keeps() {
        return keeps;
    }

    /** Ways only the factory planner knows. */
    static List<Kind<?>> planned() {
        return planned;
    }

    /** The recipes as the server sent them. */
    static @Nullable RecipeMap recipes() {
        return recipes;
    }

    /** Names are in the new language, or the resources changed. */
    static void refresh() {
        stale = true;
    }

    private static void start(RecipeMap map) {
        Minecraft mc = Minecraft.getInstance();
        int mine = ++making;
        AddItems told = new AddItems(mc.level.registryAccess(), items(mc));
        Plugins.each("items", p -> p.items(told));
        List<ItemStack> items = ViewerClient.listed(told.finish());
        java.util.Set<String> off = new java.util.HashSet<>();
        ViewerClient.OVERLAY.saved().own.tell(groups(mc, off), off);
        AddRecipes event = new AddRecipes(mc.level.registryAccess(), map);
        Plugins.each("recipes", p -> p.recipes(event));
        Set<String> mods = event.finish().stream().map(k -> k.id().getNamespace()).filter(m -> !m.equals(Identifier.DEFAULT_NAMESPACE)).collect(Collectors.toSet());
        Machines.Files ours = new Machines.Files(), files = new Machines.Files();
        machines(mc, ours, files);
        ContextMap context = SlotDisplayContext.fromLevel(mc.level);
        Finds found = finds;
        var vanilla = mc.getVanillaPackResources().fullResources();
        busy = true;
        CompletableFuture.supplyAsync(() -> {
            long from = System.nanoTime();
            List<Kind<?>> kinds = new ArrayList<>(GameKinds.addTo(event, context, i -> found.burns().isEmpty() ? Fuels.usual(i, id -> file(vanilla, id)) : found.burns().get(i),
                    i -> found.composts().isEmpty() ? ByHand.composts(i, id -> file(vanilla, id.withPath(p -> "context_int_provider/" + p + ".json"))) : found.composts().getOrDefault(i, 0F), items));
            Builds.of(event.builds()).forEach(k -> kinds.add(event.finished(k)));
            FindKinds.of(found).forEach(k -> kinds.add(event.finished(k)));
            kinds.addAll(Abouts.of(event.abouts()));
            Book made = Book.make(items, told.words(), told.families(), event.sorted(kinds), ClientBook::modName);
            Viewer.LOG.info("{} items and {} recipes of {} kinds ready in {} ms", items.size(), made.size(), made.kinds().size(), (System.nanoTime() - from) / 1_000_000);
            return made;
        }, Util.backgroundExecutor()).whenCompleteAsync((made, problem) -> {
            if (mine != making) return;
            busy = false;
            if (problem != null) Viewer.LOG.error("The recipes could not be read", problem);
            else {
                book = made;
                direct = mods;
                builds = event.builds();
                Map<Identifier, ItemStack> stations = new HashMap<>();
                for (Kind<?> k : made.kinds()) if (!k.stations().isEmpty()) stations.put(k.id(), k.stations().getFirst());
                com.ak.vexi.compat.ModernIndustrialization.addTo(ours);
                works = Machines.workers(event.works(), event.machines(), ours, files, stations);
                upgrades = Machines.upgrades(event.upgrades(), ours, files);
                keeps = Machines.keeps(ours, files);
                planned = event.planned();
                ViewerClient.tips(told.tips());
                MyTrees.bookChanged();
                ViewerClient.OVERLAY.bookChanged();
                Plugins.each("ready", p -> p.ready(made));
            }
        }, mc);
    }

    /** One of the game's own data files. */
    private static com.google.gson.@Nullable JsonElement file(net.minecraft.server.packs.PackResources files, Identifier id) {
        var file = files.getResource(net.minecraft.server.packs.PackType.SERVER_DATA, id);
        if (file == null) return null;
        try (var in = new java.io.InputStreamReader(file.get(), java.nio.charset.StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in);
        } catch (java.io.IOException | com.google.gson.JsonParseException e) {
            return null;
        }
    }

    /** The groups of the item list that packs and mods have in their resources: vexi_groups/anything.json. off: takes the names of those they turn off. */
    private static List<Own.Group> groups(Minecraft mc, java.util.Set<String> off) {
        List<Own.Group> all = new ArrayList<>();
        var ops = mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        mc.getResourceManager().listResources(Viewer.ID + "_groups", id -> id.getPath().endsWith(".json")).forEach((id, file) -> {
            try (var in = file.openAsReader()) {
                var read = JsonParser.parseReader(in).getAsJsonObject();
                all.addAll(Own.read(read, id.toString(), ops));
                off.addAll(Own.names(read, "off"));
            } catch (java.io.IOException | RuntimeException e) {
                Viewer.LOG.error("The groups in {} of {} can not be read", id, file.sourcePackId(), e);
            }
        });
        return all;
    }

    /** What files say about machines: vexi_machines/anything.json. Those of mods come before those of packs, which know better; ours only count where nobody else says anything. */
    private static void machines(Minecraft mc, Machines.Files ours, Machines.Files files) {
        var all = new ArrayList<>(mc.getResourceManager().listResources(Viewer.ID + "_machines", id -> id.getPath().endsWith(".json")).entrySet());
        all.sort(java.util.Comparator.comparing((Map.Entry<Identifier, net.minecraft.server.packs.resources.Resource> e) -> !Loader.has(e.getKey().getNamespace())).thenComparing(Map.Entry::getKey));
        for (var e : all) {
            try (var in = e.getValue().openAsReader()) {
                Machines.read(JsonParser.parseReader(in).getAsJsonObject(), e.getKey().toString(), e.getKey().getNamespace().equals(Viewer.ID) ? ours : files);
            } catch (java.io.IOException | RuntimeException problem) {
                Viewer.LOG.error("The machines in {} of {} can not be read", e.getKey(), e.getValue().sourcePackId(), problem);
            }
        }
    }

    /** What the creative search shows, in its order. */
    private static List<ItemStack> items(Minecraft mc) {
        try {
            // the same question the creative screen asks, so the two never make each other build the tabs again
            HolderLookup.Provider registries = mc.player.level().registryAccess();
            boolean operator = mc.player.canUseGameMasterBlocks() && mc.options.operatorItemsTab().get(), built;
            try { built = CreativeModeTabs.tryRebuildTabContents(mc.player.connection.enabledFeatures(), operator, registries); }
            catch (RuntimeException | LinkageError e) {
                Tabs.fill(CreativeModeTabs.allTabs(), new CreativeModeTab.ItemDisplayParameters(mc.player.connection.enabledFeatures(), operator, registries));
                built = true;
            }
            if (built) {
                // the creative screen fills its search only when it built the tabs itself, so it is done here for it
                var search = mc.player.connection.searchTrees();
                CreativeModeTabs.allTabs().stream().filter(ClientLoader::searched).forEach(tab -> ClientLoader.search(search, registries, tab, List.copyOf(tab.getDisplayItems())));
            }
        } catch (RuntimeException | LinkageError e) {
            Viewer.LOG.error("The creative tabs could not be read, so the item list may lack items", e);
        }
        return CreativeModeTabs.searchTab().getDisplayItems().stream().filter(s -> !s.isEmpty()).map(ItemStack::copy).toList();
    }

    static String modName(String id) {
        return Loader.name(id);
    }
}
