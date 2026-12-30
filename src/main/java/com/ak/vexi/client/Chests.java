package com.ak.vexi.client;

import com.ak.vexi.Viewer;
import com.ak.vexi.tree.Pool;
import com.ak.vexi.tree.Stores;
import com.ak.vexi.tree.Stores.Store;
import com.ak.vexi.tree.Stores.Where;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.loader.ClientLoader;
import com.ak.vexi.loader.Loader;
import com.ak.vexi.loader.ScreenListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Remembers what lies in the chests the player opens, a file for each world in config/vexi_chests. A chest is known by the block that was clicked before it opened. */
final class Chests {
    /** Milliseconds from the click to the window, and between two times of writing. */
    private static final long OPENS = 5000, WRITES = 60_000;
    /** Places a tooltip names. */
    private static final int NAMED = 4;

    private static Stores stores = new Stores();
    private static HolderLookup.@Nullable Provider registries;
    /** null: this world is not kept. */
    private static @Nullable Path file;
    private static boolean unsaved;
    private static long saved, order, written;

    private static @Nullable Where clicked;
    /** The block that was clicked, if it is a chest or not. */
    private static @Nullable Where clickedBlock;
    private static @Nullable Block block;
    private static long clickedAt;
    /** The menu that is open and where its chest is. */
    private static @Nullable AbstractContainerMenu menu;
    private static @Nullable Where where;
    private static String name = "";

    private Chests() {}

    static void register() {
        ClientLoader.clicks(new ClientLoader.Clicks() {
            @Override
            public void block(Player player, Level level, BlockPos pos) {
                if (player.isSecondaryUseActive() && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty())) clicked = clickedBlock = null;   // sneaking with something in the hand opens nothing
                else guarded(() -> click(level, pos));
            }

            @Override
            public void other() {   // a chest that moves, a backpack
                clicked = clickedBlock = null;
            }
        });
        ClientLoader.screens(new ScreenListener() {
            @Override
            public void opening(@Nullable Screen screen) {
                guarded(() -> opens(screen));
            }

            @Override
            public void closing(Screen screen) {
                guarded(() -> closes(screen));
            }
        });
    }

    /** It must never keep a chest from opening. */
    private static void guarded(Runnable what) {
        try {
            what.run();
        } catch (RuntimeException | LinkageError e) {
            Viewer.LOG.error("What lies in a chest could not be read", e);
        }
    }

    // ---- which chest it is ----

    private static void click(Level level, BlockPos pos) {
        clicked = Stores.where(level, pos);
        clickedBlock = new Where(level.dimension().identifier().toString(), pos.immutable());
        block = level.getBlockState(pos).getBlock();
        BlockPos other = Stores.half(pos, level.getBlockState(pos));
        if (other != null && clicked != null) {   // before they were joined each half may have been a chest of its own
            Where whole = clicked;
            for (BlockPos half : List.of(pos, other)) if (!half.equals(whole.pos())) stores.forget(new Where(whole.dimension(), half.immutable()));
        }
        clickedAt = Util.getMillis();
    }

    private static void opens(@Nullable Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?> c) || c.getMenu() == menu) return;
        menu = c.getMenu();
        name = c.getTitle().getString();
        where = Terminals.isOne(menu) ? Where.TERMINAL : Util.getMillis() - clickedAt < OPENS ? clicked : null;
        if (clickedBlock != null && block != null && Util.getMillis() - clickedAt < OPENS) {
            stores.use(BuiltInRegistries.BLOCK.getKey(block), clickedBlock);
            unsaved = true;
        }
        clicked = clickedBlock = null;
    }

    private static void closes(Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?> c) || c.getMenu() != menu) return;
        open(menu);
        if (unsaved && Util.getMillis() - saved > WRITES) save(true);
    }

    /** What lies now in the chest or machine of this menu; null if it is neither, or empty. */
    static @Nullable Store open(AbstractContainerMenu open) {
        var player = Minecraft.getInstance().player;
        if (open != menu || where == null || player == null) return null;
        if (look()) return stores.all().stream().filter(s -> s.where().equals(where)).findFirst().orElse(null);
        if (where == Where.TERMINAL || menu.getStateId() == 0) return null;
        Store machine = new Store(where, name, System.currentTimeMillis(), Stores.inside(menu, player));
        stores.putMachine(machine);
        unsaved = true;
        return machine.things().isEmpty() ? null : machine;
    }

    /** Whether something new was seen. */
    private static boolean look() {
        var player = Minecraft.getInstance().player;
        if (menu == null || where == null || player == null) return false;
        Map<Thing, Long> in = where == Where.TERMINAL ? Terminals.look(menu) : menu.getStateId() == 0 ? null : Stores.look(menu, player);   // 0: the server has not said what is in it
        if (in == null) return false;
        stores.put(new Store(where, name, System.currentTimeMillis(), in));
        return unsaved = true;
    }

    /** Whether this menu is a chest that is counted here; it is looked into again. */
    static boolean holds(AbstractContainerMenu open) {
        return open == menu && where != Where.TERMINAL && look();
    }

    // ---- what is asked ----

    static Collection<Store> all() {
        pool();   // without those that are gone
        return stores.all();
    }

    static Collection<Store> machines() {
        for (Store s : stores.machines()) if (isHere(s.where()) && Minecraft.getInstance().level.getBlockEntity(s.where().pos()) == null) {
            stores.putMachine(new Store(s.where(), s.name(), 0, Map.of()));
            unsaved = true;
        }
        return stores.machines();
    }

    /** Goes up when anything changes. */
    static int changes() {
        return stores.changes;
    }

    static boolean isInDimension(Where where) {
        var level = Minecraft.getInstance().level;
        return level != null && where.dimension().equals(level.dimension().identifier().toString());
    }

    /** Whether the block there can be seen by the game. */
    static boolean isHere(Where where) {
        return isInDimension(where) && isLoaded(Minecraft.getInstance().level, where.pos());
    }

    /** The nearest of these blocks the player used, in this dimension if there is one. */
    static @Nullable Where used(List<Block> blocks) {
        Where best = null;
        for (Block b : blocks) for (Where w : stores.used(BuiltInRegistries.BLOCK.getKey(b))) {
            if (isHere(w) && !Minecraft.getInstance().level.getBlockState(w.pos()).is(b)) {
                stores.lose(BuiltInRegistries.BLOCK.getKey(b), w);
                unsaved = true;
            } else if (best == null || far(w) < far(best)) best = w;
        }
        return best;
    }

    static double far(Store s) {
        return far(s.where());
    }

    /** In blocks; those that are no place come after all in this dimension. */
    private static double far(Where w) {
        return !w.isPlace() ? 1e9 : isInDimension(w) ? Math.sqrt(w.pos().distToCenterSqr(Minecraft.getInstance().player.position())) : Double.MAX_VALUE;
    }

    static boolean isEmpty() {
        return stores.isEmpty();
    }

    /** The same object until something changes. */
    static Pool pool() {
        Level level = Minecraft.getInstance().level;
        if (level != null) {
            String here = level.dimension().identifier().toString();
            for (Store s : stores.all())   // broken since
                if (s.where().dimension().equals(here) && isLoaded(level, s.where().pos()) && level.getBlockEntity(s.where().pos()) == null) {
                    stores.forget(s.where());
                    unsaved = true;
                }
        }
        return stores.pool();
    }

    /** On a client the level says that every chunk is there. */
    private static boolean isLoaded(Level level, BlockPos pos) {
        return level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false) != null;
    }

    /** Where so much of a thing lies. */
    record Lies(Component where, Component count) {}

    /** Where a thing lies: the nearest first, then the terminal and the ender chest, then other dimensions. */
    static List<Lies> lines(Thing thing) {
        var player = Minecraft.getInstance().player;
        if (player == null) return List.of();
        String here = player.level().dimension().identifier().toString();
        List<Stores.Lies> all = new ArrayList<>(stores.of(thing));
        all.sort(Comparator.comparingDouble(l -> far(l.store())));
        List<Lies> lines = new ArrayList<>();
        for (Stores.Lies l : all.subList(0, Math.min(NAMED, all.size()))) {
            Store s = l.store();
            Component n = TreeScreen.count(thing, l.count(), false);
            if (s.where().equals(Where.TERMINAL)) lines.add(new Lies(Component.translatable("vexi.chest_seen", s.name(), ago(System.currentTimeMillis() - s.seen())), n));
            else if (!s.where().isPlace()) lines.add(new Lies(Component.literal("").append(s.name()), n));
            else if (!s.where().dimension().equals(here)) lines.add(new Lies(Component.translatable("vexi.chest_seen", s.name(), com.ak.vexi.find.FindKinds.dimension(Identifier.parse(s.where().dimension()), false)), n));
            else if (far(s) < 2.5) lines.add(new Lies(Component.translatable("vexi.chest_here", s.name()), n));
            else lines.add(new Lies(Component.translatable("vexi.chest_at", s.name(), String.valueOf(Math.round(far(s)))), n));
        }
        if (all.size() > NAMED) lines.add(new Lies(Component.translatable("vexi.chest_more", all.size() - NAMED), Component.empty()));
        return lines;
    }

    static Component ago(long ms) {
        long m = ms / 60_000;
        return m < 2 ? Component.translatable("vexi.now") : m < 120 ? Component.translatable("vexi.minutes_ago", m) : m < 48 * 60 ? Component.translatable("vexi.hours_ago", m / 60) : Component.translatable("vexi.days_ago", m / 1440);
    }

    // ---- keeping them ----

    static void open(HolderLookup.Provider registries) {
        Chests.registries = registries;
        forget();
        file = file();
        Stores[] read = {new Stores()};
        if (file != null) Saved.read(file, j -> read[0] = Stores.read(j, registries));
        stores = read[0];
    }

    static void close() {
        var player = Minecraft.getInstance().player;
        if (menu != null && player != null && player.containerMenu == menu) guarded(() -> open(menu));   // it was open to the end
        save(false);
        forget();
        stores = new Stores();
        registries = null;
        file = null;
    }

    private static void forget() {
        menu = null;
        where = clicked = clickedBlock = null;
        unsaved = false;
        saved = Util.getMillis();
    }

    /** By the world's folder and seed, as another may come to have its name, or by the server's address. */
    private static @Nullable Path file() {
        Minecraft mc = Minecraft.getInstance();
        var own = mc.getSingleplayerServer();
        String id;
        if (own != null) id = own.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName() + "_" + Long.toHexString(own.overworld().getSeed());
        else if (mc.getCurrentServer() != null) id = mc.getCurrentServer().ip;
        else return null;
        String plain = id.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9.-]+", "_");   // two names may become one
        return Loader.config().resolve(Viewer.ID + "_chests").resolve(plain + "_" + Integer.toHexString(id.hashCode()) + ".json");
    }

    private static void save(boolean beside) {
        if (!unsaved || file == null || registries == null) return;
        unsaved = false;
        saved = Util.getMillis();
        Path to = file;
        Stores all = stores.copy();
        HolderLookup.Provider with = registries;
        long n = ++order;
        if (beside) Util.ioPool().execute(() -> guarded(() -> write(to, all, with, n)));
        else guarded(() -> write(to, all, with, n));
    }

    private static synchronized void write(Path to, Stores all, HolderLookup.Provider with, long n) {
        if (n < written) return;   // a newer one was quicker
        written = n;
        try {
            Files.createDirectories(to.getParent());
        } catch (IOException e) {
            Viewer.LOG.error("{} can not be made", to.getParent(), e);
            return;
        }
        Saved.write(to, all.write(with));
    }
}
