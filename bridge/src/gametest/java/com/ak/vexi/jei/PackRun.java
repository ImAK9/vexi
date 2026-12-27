package com.ak.vexi.jei;

import com.ak.vexi.api.AddKindsEvent;
import com.ak.vexi.book.Book;
import com.ak.vexi.book.GameKinds;
import com.ak.vexi.client.Source;
import com.ak.vexi.tree.Plan;
import com.ak.vexi.tree.Pool;
import com.ak.vexi.tree.Thing;
import com.ak.vexi.tree.Trees;
import com.ak.vexi.tree.Ways;
import com.mojang.logging.LogUtils;
import io.netty.channel.embedded.EmbeddedChannel;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.common.Internal;
import mezz.jei.common.gui.textures.Textures;
import mezz.jei.common.input.IInternalKeyMappings;
import mezz.jei.common.network.IConnectionToServer;
import mezz.jei.library.config.JeiConfigRegistration;
import mezz.jei.library.plugins.vanilla.anvil.AnvilHelper;
import mezz.jei.library.startup.JeiStarter;
import mezz.jei.library.startup.StartData;
import mezz.jei.neoforge.startup.ForgePluginFinder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.User;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import org.slf4j.Logger;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Starts JEI's core with the plugins of all mods that are there, the way it starts when a world is joined, and times it: gradlew :bridge:runPack, with the mods to try in bridge/run/pack/mods.
 * There is no game window, so the client is a puppet with a world, a player and nothing else; what a plugin does with pictures while it starts fails here and not in the game.
 */
final class PackRun {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Unsafe UNSAFE;

    static {
        try {
            Field f = Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            UNSAFE = (Unsafe) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private PackRun() {}

    static boolean isAsked() {
        return Boolean.getBoolean("vexi.pack");
    }

    /** As soon as the server is there; the game ends with it. */
    static void run(ServerLevel level) {
        int end = 0;
        try {
            start(level);
        } catch (RuntimeException | LinkageError e) {
            LOG.error("PACK failed", e);
            end = 1;
        }
        org.apache.logging.log4j.LogManager.shutdown();
        Runtime.getRuntime().halt(end);
    }

    private static void start(ServerLevel level) {
        client(level, FakePlayerFactory.getMinecraft(level));
        Internal.setKeyMappings((IInternalKeyMappings) Proxy.newProxyInstance(PackRun.class.getClassLoader(), new Class<?>[]{IInternalKeyMappings.class}, (self, m, args) -> !m.getReturnType().isInterface() || m.getReturnType() == List.class ? null
                : Proxy.newProxyInstance(PackRun.class.getClassLoader(), new Class<?>[]{m.getReturnType()}, (key, k, a) -> k.getReturnType() == boolean.class ? (Object) false : null)));
        set(Internal.class, null, "textures", new Textures(null));
        IConnectionToServer server = (IConnectionToServer) Proxy.newProxyInstance(PackRun.class.getClassLoader(), new Class<?>[]{IConnectionToServer.class}, (self, m, args) -> m.getReturnType() == boolean.class ? (Object) true : null);
        Internal.setClientSyncedRecipes(level.recipeAccess().recipeMap());
        List<IModPlugin> plugins = ForgePluginFinder.getModPlugins();
        LOG.info("PACK {} plugins", plugins.size());
        IJeiRuntime[] got = {null};
        plugins.add(new IModPlugin() {
            @Override
            public net.minecraft.resources.Identifier getPluginUid() {
                return net.minecraft.resources.Identifier.fromNamespaceAndPath("vexi_jei", "pack");
            }

            @Override
            public void onRuntimeAvailable(IJeiRuntime runtime) {
                got[0] = runtime;
            }
        });
        JeiStarter starter = new JeiStarter(new StartData(plugins, server, JeiConfigRegistration.register()));
        for (int i = 0; i < 3; i++) {   // the first time with everything still cold
            long from = System.nanoTime();
            Where where = Boolean.getBoolean("vexi.pack.where") ? new Where(Thread.currentThread()) : null;   // looking makes it slower
            starter.start();
            if (where != null) where.tell();
            LOG.info("PACK start {} took {} ms", i + 1, (System.nanoTime() - from) / 1_000_000);
            if (i == 0) count(got[0]);
            if (i == 1) {
                var jei = got[0].getJeiHelpers();
                String wrong = AnvilCheck.compare(jei.getVanillaRecipeFactory(), jei.getIngredientManager(), SlotDisplayContext.fromLevel(Minecraft.getInstance().level), AnvilHelper.getFakeAnvilMenu(), 1200);
                if (!wrong.isEmpty()) LOG.error("PACK failed: the anvil's {}", wrong);
            }
            if (i == 2) trees(got[0], level);
            starter.stop();
        }
    }

    /** A tree of every so many things, each with nothing known yet: how long the first look takes. */
    private static void trees(IJeiRuntime runtime, ServerLevel level) {
        JeiSource source = new JeiSource(() -> Minecraft.getInstance().player);
        source.ready(new JeiSource.Jei(runtime.getRecipeManager(), runtime.getIngredientManager(), runtime.getJeiHelpers().getIngredientVisibility(), runtime.getJeiHelpers().getFocusFactory(), runtime.getRecipeTransferManager(), runtime.getScreenHelper()));
        List<ItemStack> items = List.copyOf(runtime.getIngredientManager().getAllItemStacks());
        AddKindsEvent kinds = new AddKindsEvent(level.registryAccess(), level.recipeAccess().recipeMap());
        source.claim(kinds);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(kinds);
        try {   // Industry adds its kinds only in the game itself
            Class.forName("com.ak.newmod.compat.viewer.MachineKinds").getMethod("add", AddKindsEvent.class).invoke(null, kinds);
        } catch (ReflectiveOperationException e) {
            LOG.info("PACK without Industry's machines: {}", e.toString());
        }
        java.util.Set<String> direct = new java.util.HashSet<>();   // as in ClientBook
        kinds.finish().forEach(k -> direct.add(k.id().getNamespace()));
        direct.remove("minecraft");
        Book book = Book.make(items, GameKinds.addTo(kinds, SlotDisplayContext.fromLevel(level), level.potionBrewing(), level.fuelValues(), items), id -> id);
        Ways.More more = (t, to) -> Source.give(source.find(t.ask(), false, book).stream().filter(f -> !direct.contains(f.id().getNamespace())).toList(), t, book, to);
        List<String> slow = new ArrayList<>();
        List<Long> times = new ArrayList<>();
        java.util.Map<String, Integer> by = new java.util.TreeMap<>();
        int broken = 0;
        long until = System.nanoTime() + 40_000_000_000L;
        for (int i = 0; i < items.size() && System.nanoTime() < until; i += Math.max(1, items.size() / 600)) {
            Thing thing = Thing.of(items.get(i));
            long from = System.nanoTime();
            Ways ways = new Ways(book, more);
            Trees trees = new Trees();
            Trees.Tree tree = new Trees.Tree(thing);
            trees.groups.getFirst().trees.add(tree);
            Plan plan = new Plan(List.of(tree.goal()), trees.choices(List.of(tree), ways), new Pool());
            long ms = (System.nanoTime() - from) / 1_000_000;
            times.add(ms);
            if (plan.roots.getFirst().way != null) broken++;
            for (Plan.Make m : plan.makes) by.merge(m.way.kind().toString(), 1, Integer::sum);
            if (ms > 250) slow.add(ms + " ms " + thing + " " + plan.makes.size() + " steps");
        }
        times.sort(null);
        LOG.info("PACK {} trees, {} broken down; half in {} ms, nine of ten in {} ms, the slowest {} ms", times.size(), broken, times.get(times.size() / 2), times.get(times.size() * 9 / 10), times.getLast());
        LOG.info("PACK trees slow: {}", slow);
        LOG.info("PACK trees made in: {}", by);
    }

    private static void count(IJeiRuntime runtime) {
        int[] all = {0, 0, 0};
        runtime.getRecipeManager().createRecipeCategoryLookup().includeHidden().get().forEach(c -> {
            all[0]++;
            pages(runtime, c, all);
        });
        LOG.info("PACK {} tabs, {} recipes, {} pages could not be laid out, {} items", all[0], all[1], all[2], runtime.getIngredientManager().getAllItemStacks().size());
    }

    private static <T> void pages(IJeiRuntime runtime, IRecipeCategory<T> category, int[] all) {
        List<T> recipes = runtime.getRecipeManager().createRecipeLookup(category.getRecipeType()).includeHidden().get().toList();
        all[1] += recipes.size();
        String problem = "";
        if (!recipes.isEmpty()) try {
            Optional<?> page = runtime.getRecipeManager().createRecipeLayoutDrawable(category, recipes.getFirst(), runtime.getJeiHelpers().getFocusFactory().getEmptyFocusGroup());
            if (page.isEmpty()) problem = " NO PAGE";
        } catch (RuntimeException | LinkageError e) {
            problem = " " + e;
        }
        if (!problem.isEmpty()) all[2]++;
        LOG.info("PACK tab {}: {} recipes, {} machines{}", category.getRecipeType().getUid(), recipes.size(), runtime.getRecipeManager().createCraftingStationLookup(category.getRecipeType()).get().count(), problem);
    }

    /** Where the time goes: looks every 2 ms at what the plugins are doing. */
    private static final class Where extends Thread {
        private final java.util.Map<String, Integer> seen = new java.util.TreeMap<>();
        private final Thread of;
        private volatile boolean on = true;

        Where(Thread of) {
            this.of = of;
            setDaemon(true);
            start();
        }

        @Override
        public void run() {
            try {
                for (; on; sleep(2)) {
                    String at = null, in = "";
                    for (StackTraceElement e : of.getStackTrace()) {   // from the inside to the outside
                        if (e.getClassName().endsWith("RecipeManagerInternal") && e.getMethodName().equals("addRecipes")) in = " sorting in";
                        else if (e.getMethodName().startsWith("register") && e.getClassName().contains("lugin")) at = e.getClassName().substring(e.getClassName().lastIndexOf('.') + 1) + "." + e.getMethodName() + ":" + e.getLineNumber();
                    }
                    seen.merge((at == null ? "else" : at) + in, 1, Integer::sum);
                }
            } catch (InterruptedException ignored) {
            }
        }

        void tell() {
            on = false;
            int all = seen.values().stream().mapToInt(i -> i).sum();
            seen.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(24).forEach(e -> LOG.info("PACK time {} % {}", e.getValue() * 1000 / Math.max(1, all) / 10F, e.getKey()));
        }
    }

    // ---- the puppet ----

    private static void client(ServerLevel level, Player who) {
        ClientPacketListener net = make(ClientPacketListener.class);
        set(ClientPacketListener.class, net, "registryAccess", level.registryAccess());
        set(ClientPacketListener.class, net, "enabledFeatures", level.enabledFeatures());
        set(ClientPacketListener.class, net, "potionBrewing", level.potionBrewing());
        set(ClientPacketListener.class, net, "fuelValues", level.fuelValues());
        Connection wire = make(Connection.class);
        set(Connection.class, wire, "channel", new EmbeddedChannel());
        set(ClientCommonPacketListenerImpl.class, net, "connection", wire);
        ClientLevel world = make(ClientLevel.class);
        copy(level, world);
        set(net.minecraft.world.level.Level.class, world, "isClientSide", true);
        set(ClientLevel.class, world, "connection", net);
        LocalPlayer player = make(LocalPlayer.class);
        copy(who, player);
        set(net.minecraft.world.entity.Entity.class, player, "level", world);
        set(LocalPlayer.class, player, "connection", net);
        Options options = make(Options.class);
        set(Options.class, options, "operatorItemsTab", OptionInstance.createBoolean("options.operatorItemsTab", false));
        Font font = make(Font.class);
        set(Font.class, font, "splitter", new StringSplitter((point, style) -> 6));
        Minecraft mc = make(Minecraft.class);
        mc.level = world;
        mc.player = player;
        set(Minecraft.class, mc, "options", options);
        set(Minecraft.class, mc, "font", font);
        set(Minecraft.class, mc, "user", new User("Tester", new UUID(0, 1), "", Optional.empty(), Optional.empty()));
        set(Minecraft.class, mc, "gameThread", Thread.currentThread());
        set(Minecraft.class, null, "instance", mc);
    }

    private static <T> T make(Class<T> type) {
        try {
            return type.cast(UNSAFE.allocateInstance(type));
        } catch (InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Everything both have from the same parents. */
    @SuppressWarnings("removal")
    private static void copy(Object from, Object to) {
        for (Class<?> c = from.getClass(); c != Object.class; c = c.getSuperclass()) {
            if (!c.isInstance(to)) continue;
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                long at = UNSAFE.objectFieldOffset(f);
                Class<?> t = f.getType();
                if (!t.isPrimitive()) UNSAFE.putObject(to, at, UNSAFE.getObject(from, at));
                else if (t == int.class) UNSAFE.putInt(to, at, UNSAFE.getInt(from, at));
                else if (t == boolean.class) UNSAFE.putBoolean(to, at, UNSAFE.getBoolean(from, at));
                else if (t == float.class) UNSAFE.putFloat(to, at, UNSAFE.getFloat(from, at));
                else if (t == double.class) UNSAFE.putDouble(to, at, UNSAFE.getDouble(from, at));
                else if (t == long.class) UNSAFE.putLong(to, at, UNSAFE.getLong(from, at));
            }
        }
    }

    @SuppressWarnings("removal")
    private static void set(Class<?> type, Object on, String name, Object value) {
        try {
            Field f = type.getDeclaredField(name);
            boolean still = Modifier.isStatic(f.getModifiers());
            Object base = still ? UNSAFE.staticFieldBase(f) : on;
            long at = still ? UNSAFE.staticFieldOffset(f) : UNSAFE.objectFieldOffset(f);
            if (f.getType() == boolean.class) UNSAFE.putBoolean(base, at, (Boolean) value);
            else UNSAFE.putObject(base, at, value);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }
}
