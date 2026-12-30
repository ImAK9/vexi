package com.ak.vexi.compat;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Upgrade;
import com.ak.vexi.api.Work;
import com.ak.vexi.loader.Loader;
import com.ak.vexi.tree.Look;
import com.ak.vexi.tree.Machines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How fast Modern Industrialization's machines are. A recipe says how much power it takes and for how long; a machine that runs without a pause gets faster until
 * it is at the most power it can take, which its upgrades raise. The machines are asked themselves, so those a pack adds are there too. MI Tweaks changes these
 * rules if a pack wants it: what its settings say is followed.
 */
public final class ModernIndustrialization {
    public static final String MOD = "modern_industrialization", TWEAKS = "mi_tweaks";
    private static final String CODE = "aztech.modern_industrialization.", EU = "EU", SMELTING = "minecraft:smelting";
    /** What stands before a machine's name in the tabs of its recipes. */
    private static final List<String> TABS = List.of("", "bronze_", "steel_", "steam_", "electric_");
    /** One of these in a steam multiblock makes it as strong as steel. */
    private static final String STEEL = MOD + ":steel_fluid_input_hatch";
    /** What the upgrades add if the game can not say it yet. */
    private static final Map<String, Long> KNOWN = Map.of("basic_upgrade", 2L, "advanced_upgrade", 16L, "turbo_upgrade", 64L, "highly_advanced_upgrade", 512L, "quantum_upgrade", 999_999_999L);

    /**
     * What a machine is, without anything in it.
     *
     * @param base the power it starts with
     * @param most the most power it can take
     */
    public record Machine(Item item, @Nullable Component name, long base, long most, boolean steam, boolean multi) {}

    /**
     * What a pack changed.
     *
     * @param steady it never gets faster by itself: "ALWAYS_BASE"
     * @param casing the most power of a machine with a plain casing or hatch, or 0 if the machine itself says so
     */
    public record Rules(boolean steady, long casing) {
        public static final Rules NONE = new Rules(false, 0);
    }

    private ModernIndustrialization() {}

    // ---- the numbers ----

    /** The power it takes after so much time without a pause. */
    private static long after(long base, long most, long eu, long total, long time) {
        return Math.min(total, Math.min(Math.max(base, eu) + time * total / 600, most));
    }

    /**
     * The power a recipe runs with in the end.
     *
     * @param eu    of the recipe, each tick
     * @param total of the whole recipe
     * @param add   what the upgrades add
     */
    public static long power(Machine m, Rules rules, long eu, long total, long add) {
        long own = Math.max(eu, m.most + add);   // one that needs more does not run without upgrades: as if there were just enough
        long most = m.steam || rules.casing <= 0 ? own : Math.max(eu, rules.casing + add);
        if (!rules.steady) return Math.min(total, most);
        long wanted = eu > own - add ? own : Math.max(eu, m.base) + add;
        long time = 0;
        while (time < 600 && after(m.base, own, eu, total, time) < Math.min(wanted, total)) time++;   // it can only be set in steps, so it may be a bit more
        return after(m.base, most, eu, total, time);
    }

    /** tier: 1 bronze, 2 steel, 3 with power. */
    public static Work work(Machine m, Rules rules, long eu, long ticks, long add) {
        long total = Math.max(1, eu * ticks), power = Math.max(1, power(m, rules, eu, total, add));
        return new Work(new ItemStack(m.item), m.name, !m.steam ? 3 : m.most > 2 ? 2 : 1, Math.ceilDiv(total, power), m.steam ? 0 : total, m.steam ? "" : EU, m.steam ? steam(total) : FluidStack.EMPTY, List.of());
    }

    private static FluidStack steam(long amount) {
        Fluid steam = BuiltInRegistries.FLUID.getOptional(ResourceLocation.fromNamespaceAndPath(MOD, "steam")).orElse(Fluids.EMPTY);
        return steam == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(steam, (int) Math.min(Integer.MAX_VALUE, amount));
    }

    // ---- asking the mod ----

    private static Class<?> code(String name) throws ClassNotFoundException {
        return Class.forName(name, true, ModernIndustrialization.class.getClassLoader());
    }

    /** A number that has to be there: without it no machine is better than a wrong one. */
    private static long number(Object of, String name) {
        double n = Look.number(of, name);
        if (Double.isNaN(n)) throw new IllegalStateException(of.getClass().getName() + " has no number " + name);
        return (long) n;
    }

    public static void addTo(Machines.Files to) {
        if (!Loader.has(MOD)) return;
        try {
            Mod mod = new Mod();
            mod.addTo(to);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Viewer.LOG.warn("Modern Industrialization's machines can not say how fast they are", e);
        }
    }

    /** Everything that is asked of it once. */
    private static final class Mod {
        /** A coil of the electric blast furnace. */
        private record Coil(long most, Component name) {}

        /** What a casing or hatch lets a machine take. */
        private record Voltage(Item item, long most) {}

        private final Class<?> block = code(CODE + "machines.MachineBlock"), holder = code(CODE + "api.machine.holder.CrafterComponentHolder"),
                crafter = code(CODE + "machines.components.CrafterComponent"), upgrade = code(CODE + "machines.components.UpgradeComponent"),
                steamOne = code(CODE + "machines.blockentities.SteamCraftingMachineBlockEntity"), steamMany = code(CODE + "machines.blockentities.multiblocks.SteamCraftingMultiblockBlockEntity"),
                many = code(CODE + "machines.multiblocks.MultiblockMachineBlockEntity"), furnace = code(CODE + "machines.blockentities.multiblocks.ElectricBlastFurnaceBlockEntity");
        private final Map<Item, Long> adds = new LinkedHashMap<>();
        private final List<Coil> coils = new ArrayList<>();
        private final List<Voltage> hulls = new ArrayList<>(), hatches = new ArrayList<>();
        private final Rules rules;

        Mod() throws ReflectiveOperationException {
            Map<Item, Long> found = new LinkedHashMap<>();
            try {
                Method extra = upgrade.getMethod("getExtraEu", ItemLike.class);
                for (Item i : BuiltInRegistries.ITEM) if (extra.invoke(null, i) instanceof Long n && n > 0) found.put(i, n);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                Viewer.LOG.warn("Modern Industrialization does not say what its upgrades do, the usual numbers are taken", e);
                found.clear();
            }
            if (found.isEmpty()) KNOWN.forEach((id, n) -> BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath(MOD, id)).ifPresent(i -> found.put(i, n)));
            found.entrySet().stream().sorted(Map.Entry.comparingByValue()).forEach(e -> adds.put(e.getKey(), e.getValue()));
            try {
                if (furnace.getField("tiers").get(null) instanceof List<?> all) for (Object t : all)
                    coils.add(new Coil(number(t, "maxBaseEu"), Look.get(t, "getDisplayName") instanceof Component c ? c : Component.empty()));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                Viewer.LOG.warn("The coils of the electric blast furnace are not known", e);
                coils.clear();
            }
            coils.sort(Comparator.comparingLong(Coil::most));
            rules = rules();
        }

        private Rules rules() {
            if (!Loader.has(TWEAKS)) return Rules.NONE;
            try {
                Object said = Look.get(code("net.swedz.mi_tweaks.MITweaks").getMethod("config").invoke(null), "efficiency");
                String hack = String.valueOf(Look.get(said, "hack"));
                boolean steady = hack.equals("ALWAYS_BASE");
                if (!steady && !hack.equals("DISABLED") && !hack.equals("ALWAYS_MAX")) Viewer.LOG.warn("MI Tweaks' efficiency hack {} is not known, factories are planned without it", hack);
                return new Rules(steady, Look.get(said, "useCasingMaxOverclockOverrides") == Boolean.TRUE ? casings(said) : 0);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                Viewer.LOG.warn("MI Tweaks' settings can not be read, factories are planned without them", e);
                hulls.clear();
                hatches.clear();
                return Rules.NONE;
            }
        }

        /** What each casing and hatch allows. Returns it for the plainest. */
        private long casings(Object said) throws ReflectiveOperationException {
            Class<?> cable = code(CODE + "api.energy.CableTier");
            Object most = Look.get(said, "casingMaxOverclockOverrides");
            Method get = most.getClass().getMethod("get", cable), of = code(CODE + "machines.components.CasingComponent").getMethod("getCasingTier", Item.class);
            Object plain = cable.getField("LV").get(null);
            for (Item i : BuiltInRegistries.ITEM) if (of.invoke(null, i) instanceof Object t && t != plain) hulls.add(new Voltage(i, (long) get.invoke(most, t)));
            if (cable.getMethod("allTiers").invoke(null) instanceof List<?> all) for (Object t : all) {
                Item i = t == plain ? null : BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath(MOD, Look.get(t, "name") + "_energy_input_hatch")).orElse(null);
                if (i != null) hatches.add(new Voltage(i, (long) get.invoke(most, t)));
            }
            hulls.sort(Comparator.comparingLong(Voltage::most));
            hatches.sort(Comparator.comparingLong(Voltage::most));
            return (long) get.invoke(most, plain);
        }

        void addTo(Machines.Files to) {
            Map<ResourceLocation, List<Machine>> all = new LinkedHashMap<>();
            for (Block b : BuiltInRegistries.BLOCK) {
                if (!block.isInstance(b)) continue;
                try {
                    Object machine = Look.get(b, "getBlockEntityInstance"), parts = holder.isInstance(machine) ? Look.get(machine, "getCrafterComponent") : null;
                    if (!crafter.isInstance(parts)) continue;
                    Object does = Look.get(parts, "getBehavior");
                    if (!(Look.get(does, "recipeType.getId") instanceof ResourceLocation type)) continue;
                    boolean steam = steamOne.isInstance(machine) || steamMany.isInstance(machine), multi = many.isInstance(machine);
                    Machine m = new Machine(b.asItem(), null, number(does, "getBaseRecipeEu"), number(does, "getMaxRecipeEu"), steam, multi);
                    all.computeIfAbsent(type, k -> new ArrayList<>()).add(m);
                    List<Upgrade> fit = fit(m, machine);
                    if (!fit.isEmpty()) to.fit(m.item, new Upgrade.Slots(0, fit));
                } catch (RuntimeException | LinkageError e) {
                    Viewer.LOG.warn("{} can not say how fast it is", BuiltInRegistries.BLOCK.getKey(b), e);
                }
            }
            all.forEach((type, machines) -> {
                Work.Worker worker = (recipe, page) -> works(machines, recipe, page);
                for (String before : TABS) to.add(type.withPrefix(before), worker);
                if (type.getPath().equals("furnace")) to.add(ResourceLocation.parse(SMELTING), worker);
                if (type.getPath().equals("blast_furnace")) coilTabs(to, type, worker);
            });
        }

        private void coilTabs(Machines.Files to, ResourceLocation type, Work.Worker worker) {
            try {
                if (furnace.getField("tiers").get(null) instanceof List<?> tiers) for (Object t : tiers)
                    if (Look.get(t, "coilBlockId") instanceof ResourceLocation coil) to.add(type.withPath("electric_blast_furnace_" + coil.getPath()), worker);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                Viewer.LOG.warn("The coils of the electric blast furnace are not known", e);
            }
        }

        private List<Upgrade> fit(Machine m, Object machine) {
            List<Upgrade> all = new ArrayList<>();
            if (m.steam) {
                if (m.multi && m.most == 2) BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(STEEL)).ifPresent(i -> all.add(Upgrade.of(i, 1).in("hatch")));
                return all;
            }
            for (Voltage v : m.multi ? hatches : hulls) all.add(Upgrade.of(v.item, 1).in("casing"));
            if (has(machine.getClass())) adds.forEach((item, n) -> all.add(Upgrade.of(item, n > 1_000_000 ? 1 : new ItemStack(item).getMaxStackSize()).in("upgrade")));
            return all;
        }

        /** Whether upgrades go into it. */
        private boolean has(Class<?> machine) {
            for (Class<?> c = machine; c != null; c = c.getSuperclass()) for (var f : c.getDeclaredFields()) if (f.getType() == upgrade) return true;
            return false;
        }

        private @Nullable List<Work> works(List<Machine> machines, Object recipe, Page page) {
            double eu = Look.number(recipe, "eu"), ticks = Look.number(recipe, "duration");
            if (Double.isNaN(eu) || Double.isNaN(ticks)) {   // one of the game's own, smelted in here
                eu = 2;
                ticks = page.ticks();
            }
            if (eu < 0 || ticks < 1) return null;
            List<Work> all = new ArrayList<>();
            for (Machine m : machines) {
                if (m.steam && eu > (m.multi ? 4 : m.most)) continue;
                all.add(work(named(m, eu), (long) eu, (long) ticks));
            }
            return all;
        }

        /** The electric blast furnace needs a coil that is good enough. */
        private Machine named(Machine m, double eu) {
            if (!BuiltInRegistries.ITEM.getKey(m.item).getPath().equals("electric_blast_furnace")) return m;
            for (Coil c : coils) if (eu <= c.most) return new Machine(m.item, new ItemStack(m.item).getHoverName().copy().append(" (").append(c.name).append(")"), m.base, m.most, m.steam, m.multi);
            return m;
        }

        private Work work(Machine m, long eu, long ticks) {
            return ModernIndustrialization.work(m, rules, eu, ticks, 0).upgraded(in -> {
                Machine now = m;
                Rules by = rules;
                long add = 0;
                for (var e : in.entrySet()) {
                    Item i = e.getKey().item().getItem();
                    add += adds.getOrDefault(i, 0L) * e.getValue();
                    for (Voltage v : m.multi ? hatches : hulls) if (v.item == i) by = new Rules(rules.steady, v.most);
                    if (m.steam) now = new Machine(m.item, m.name, 4, 4, true, m.multi);
                }
                return ModernIndustrialization.work(now, by, eu, ticks, add);
            });
        }
    }
}
