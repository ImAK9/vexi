package com.ak.vexi.tree;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Upgrade;
import com.ak.vexi.api.Work;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What files say about machines and the upgrades that go into them, and how that goes together with what plugins say. */
public final class Machines {
    /** What several files say, the later one first if two name the same machine. */
    public static final class Files {
        private final Map<ResourceLocation, List<Work.Worker>> machines = new LinkedHashMap<>();
        private final Map<Item, Upgrade.Slots> upgrades = new LinkedHashMap<>();
        private final Map<ResourceLocation, Set<Item>> keeps = new HashMap<>();

        /** The machines of a tab. */
        public void add(ResourceLocation tab, Work.Worker worker) {
            machines.computeIfAbsent(tab, k -> new ArrayList<>()).add(worker);
        }

        /** What goes into a machine. */
        public void fit(Item machine, Upgrade.Slots slots) {
            upgrades.put(machine, slots);
        }
    }

    private Machines() {}

    // ---- a file ----

    /** name: of the file, for the log. What is of a mod that is not there is left out; one machine that is wrong does not stop the others. */
    public static void read(JsonObject j, String name, Files to) {
        Map<String, JsonObject> known = new HashMap<>();
        Map<Upgrade, Cycle> cycles = new HashMap<>();
        if (j.has("upgrades")) j.getAsJsonObject("upgrades").entrySet().forEach(e -> known.put(e.getKey(), e.getValue().getAsJsonObject()));
        Map<ResourceLocation, List<Work.Worker>> machines = new LinkedHashMap<>();
        for (JsonElement e : j.getAsJsonArray("machines")) {
            try {
                JsonObject m = e.getAsJsonObject();
                Item item = item(m.get("item").getAsString(), name);
                if (item == null) continue;
                List<Upgrade> fit = new ArrayList<>();
                if (m.has("upgrades")) for (JsonElement u : m.getAsJsonArray("upgrades")) {
                    JsonObject said = known.get(u.getAsString());
                    if (said == null) throw new IllegalArgumentException("nothing is said about the upgrade " + u.getAsString());
                    Item upgrade = item(u.getAsString(), name);
                    if (upgrade == null) continue;
                    Upgrade made = said.has("place") ? upgrade(upgrade, said).in(said.get("place").getAsString()) : upgrade(upgrade, said);
                    cycles.put(made, cycle(upgrade, said));
                    fit.add(made);
                }
                Work.Worker worker = worker(item, m, name, cycles);
                if (m.has("keeps")) for (String id : strings(m.get("keeps"))) {
                    Item kept = item(id, name);
                    if (kept != null) for (String tab : strings(m.get("tabs"))) to.keeps.computeIfAbsent(new ResourceLocation(tab), k -> new HashSet<>()).add(kept);
                }
                for (String tab : strings(m.get("tabs"))) machines.computeIfAbsent(new ResourceLocation(tab), k -> new ArrayList<>()).add(worker);
                if (!fit.isEmpty()) to.fit(item, new Upgrade.Slots(m.has("slots") ? m.get("slots").getAsInt() : 0, fit));
            } catch (RuntimeException problem) {
                Viewer.LOG.error("A machine in {} can not be read: {}", name, e, problem);
            }
        }
        machines.forEach((tab, all) -> to.add(tab, (recipe, page) -> {
            List<Work> works = new ArrayList<>();
            for (Work.Worker w : all) {
                List<Work> some = w.of(recipe, page);
                if (some != null) works.addAll(some);
            }
            return works;
        }));
    }

    private static List<String> strings(JsonElement e) {
        return e.isJsonArray() ? e.getAsJsonArray().asList().stream().map(JsonElement::getAsString).toList() : List.of(e.getAsString());
    }

    private static @Nullable Item item(String id, String file) {
        ResourceLocation at = new ResourceLocation(id);
        Item item = BuiltInRegistries.ITEM.getOptional(at).orElse(null);
        if (item == null && BuiltInRegistries.ITEM.keySet().stream().anyMatch(k -> k.getNamespace().equals(at.getNamespace()))) Viewer.LOG.warn("{} names an item that does not exist: {}", file, id);
        return item;
    }

    private static double number(JsonObject j, String name, double other) {
        if (!j.has(name)) return other;
        double n = j.get(name).getAsDouble();
        if (!(n >= 0) || n > 1e12) throw new IllegalArgumentException(name + " can not be " + n);
        return n;
    }

    private static double above(JsonObject j, String name, double other) {
        double n = number(j, name, other);
        if (j.has(name) && n <= 0) throw new IllegalArgumentException(name + " can not be 0");
        return n;
    }

    /** One number for each that is in, or null if it is one for all. */
    private static double @Nullable [] steps(JsonObject j, String name) {
        if (!j.has(name) || !j.get(name).isJsonArray()) return null;
        double[] all = j.getAsJsonArray(name).asList().stream().mapToDouble(JsonElement::getAsDouble).toArray();
        for (double n : all) if (!(n > 0) || n > 1e12) throw new IllegalArgumentException(name + " can not be " + n);
        return all;
    }

    private static boolean isZero(JsonObject j, String name) {
        return !j.get(name).getAsJsonPrimitive().isString() && j.get(name).getAsDouble() == 0;
    }

    /** What an upgrade does to one run of the machine, and how many recipes a run does with so many of it in. */
    private record Cycle(Upgrade.Effect effect, double @Nullable [] once) {}

    private static Cycle cycle(Item item, JsonObject j) {
        double[] once = steps(j, "at_once");
        if (once == null && j.has("at_once")) once = new double[]{above(j, "at_once", 1)};
        return new Cycle(plain(item, j, once == null ? 1 : once.length).effect(), once);
    }

    private static Upgrade upgrade(Item item, JsonObject j) {
        double[] once = cycle(item, j).once;
        Upgrade plain = plain(item, j, once == null ? 1 : once.length);
        if (once == null) return plain;
        if (once.length < plain.most()) throw new IllegalArgumentException("a number is missing: " + plain.most() + " fit in");
        return Upgrade.of(item, plain.most(), (work, n) -> plain.effect().with(work, n).with(once[n - 1], 1));
    }

    private static Upgrade plain(Item item, JsonObject j, int least) {
        double[] speeds = steps(j, "speed"), powers = steps(j, "power");
        int most = j.has("most") ? j.get("most").getAsInt() : speeds != null ? speeds.length : powers != null ? powers.length : least;
        if (speeds != null || powers != null) {
            if (speeds != null && speeds.length < most || powers != null && powers.length < most) throw new IllegalArgumentException("a number is missing: " + most + " fit in");
            double speed = speeds == null ? above(j, "speed", 1) : 1, power = powers == null ? number(j, "power", 1) : 1;
            return Upgrade.of(item, most, (work, n) -> work.with(speeds == null ? Math.pow(speed, n / (double) most) : speeds[n - 1], powers == null ? Math.pow(power, n / (double) most) : powers[n - 1]));
        }
        double speed = above(j, "speed", 1), power = number(j, "power", 1);
        return j.has("even") && j.get("even").getAsBoolean() ? Upgrade.even(item, most, speed, power) : Upgrade.of(item, most, speed, power);
    }

    /** A number that stands there, or one of the recipe's by its name. */
    private interface Number {
        /** NaN if the recipe has none. */
        double of(Object recipe);
    }

    private static @Nullable Number said(JsonObject j, String name, boolean zero) {
        if (!j.has(name)) return null;
        if (j.get(name).getAsJsonPrimitive().isString()) {
            String path = j.get(name).getAsString();
            return recipe -> Look.number(recipe, path);
        }
        double n = zero ? number(j, name, 0) : above(j, name, 0);
        return recipe -> n;
    }

    private static Work.Worker worker(Item item, JsonObject j, String file, Map<Upgrade, Cycle> cycles) {
        Number ticks = said(j, "ticks", false), power = said(j, "power", true), energy = said(j, "energy", true);
        if (power != null && energy != null) throw new IllegalArgumentException("power is for each tick and energy for the whole recipe: only one of them can be there");
        double speed = above(j, "speed", 1), once = above(j, "at_once", 1);
        boolean whole = j.has("whole") && j.get("whole").getAsBoolean();
        boolean none = power == null && energy == null, runsFree = !none && isZero(j, power == null ? "energy" : "power");
        String unit = none ? null : runsFree ? "" : j.has("unit") ? j.get("unit").getAsString() : "FE";
        int tier = j.has("tier") ? j.get("tier").getAsInt() : none || runsFree ? 0 : 1;
        Component name = j.has("name") ? Component.literal(j.get("name").getAsString()) : null;
        Fluid fluid = j.has("fluid") ? BuiltInRegistries.FLUID.getOptional(new ResourceLocation(j.get("fluid").getAsString())).orElse(Fluids.EMPTY) : Fluids.EMPTY;
        double runs = fluid == Fluids.EMPTY ? 0 : above(j, "amount", 1);
        return (recipe, page) -> {
            double takes = (ticks != null ? ticks.of(recipe) : page.ticks()) / speed;
            double all = power != null ? power.of(recipe) * takes : energy != null ? energy.of(recipe) * once : 0;
            if (Double.isNaN(takes) || Double.isNaN(all)) {
                if (WRONG.add(file + " " + j)) Viewer.LOG.warn("{} asks for a number that a recipe does not have: {}, the recipe is {}", file, j, recipe instanceof net.minecraft.world.item.crafting.Recipe<?> h ? h.getClass() : recipe.getClass());
                return null;
            }
            if (takes <= 0) return null;
            if (!whole) return List.of(new Work(new ItemStack(item), name, tier, takes / once, Math.max(0, all) / once, unit, runs > 0 ? new FluidStack(fluid, Math.max(1, (int) Math.round(runs * takes / once))) : FluidStack.EMPTY, List.of()));
            Work run = new Work(new ItemStack(item), name, tier, takes, Math.max(0, all), unit, runs > 0 ? new FluidStack(fluid, Math.max(1, (int) Math.round(runs * takes))) : FluidStack.EMPTY, List.of());
            return List.of(whole(run, once, power != null).upgraded(in -> {
                Work now = run;
                double does = once;
                for (var e : in.entrySet()) {
                    Cycle c = cycles.get(e.getKey());
                    now = (c == null ? e.getKey().effect() : c.effect).with(now, e.getValue());
                    if (c != null && c.once != null) does *= c.once[e.getValue() - 1];
                }
                return whole(now, does, power != null);
            }));
        };
    }

    /** One recipe of a run that takes whole ticks. power: it is used in each tick, so also in the part of the last one that is not needed. */
    private static Work whole(Work run, double once, boolean power) {
        double ticks = Math.max(1, Math.ceil(run.ticks() - 1e-6)), longer = ticks / run.ticks();
        return run.with(once / longer, power ? 1 : 1 / longer);
    }

    // ---- all together ----

    /**
     * The machines of each kind: what is known here, what a plugin says of a tab, then what plugins and files add. The same machine again takes the place of the one before.
     * A mod that tells about a tab of its own knows all of its machines, so ours of that mod are left out there.
     *
     * @param ours     the files that come with this mod: anybody else knows better
     * @param stations the first machine of each kind
     */
    public static Map<ResourceLocation, Work.Worker> workers(Map<ResourceLocation, Work.Worker> works, Map<ResourceLocation, List<Work.Worker>> added, Files ours, Files files, Map<ResourceLocation, ItemStack> stations) {
        Map<ResourceLocation, Work.Worker> all = new HashMap<>(works);
        Set<ResourceLocation> more = new HashSet<>(added.keySet());
        more.addAll(files.machines.keySet());
        more.addAll(ours.machines.keySet());
        for (ResourceLocation kind : more) {
            Work.Worker base = works.get(kind);
            List<Work.Worker> then = new ArrayList<>();
            for (Work.Worker w : ours.machines.getOrDefault(kind, List.of()))
                then.add(base == null ? w : (recipe, page) -> Ways.ask(w, kind, recipe, page).stream().filter(o -> !BuiltInRegistries.ITEM.getKey(o.machine().getItem()).getNamespace().equals(kind.getNamespace())).toList());
            if (base != null) then.add(base);
            then.addAll(added.getOrDefault(kind, List.of()));
            then.addAll(files.machines.getOrDefault(kind, List.of()));
            ItemStack station = stations.getOrDefault(kind, ItemStack.EMPTY);
            all.put(kind, (recipe, page) -> {
                List<Work> now = new ArrayList<>(base != null ? List.of() : Ways.plain(kind, station, page));
                for (Work.Worker w : then) {
                    List<Work> some = Ways.ask(w, kind, recipe, page);
                    now.removeIf(o -> some.stream().anyMatch(n -> n.machine().is(o.machine().getItem())));
                    now.addAll(some);
                }
                return now;
            });
        }
        return all;
    }

    public static Map<Item, Upgrade.Slots> upgrades(Map<Item, Upgrade.Slots> said, Files ours, Files files) {
        Map<Item, Upgrade.Slots> all = new HashMap<>(ours.upgrades);
        all.putAll(said);
        all.putAll(files.upgrades);
        return all;
    }

    /** What the machines of a kind do not use up, though its pages say nothing of it. */
    public static Map<ResourceLocation, Set<Item>> keeps(Files... files) {
        Map<ResourceLocation, Set<Item>> all = new HashMap<>();
        for (Files f : files) f.keeps.forEach((kind, items) -> all.computeIfAbsent(kind, k -> new HashSet<>()).addAll(items));
        return all;
    }

    // ---- in a machine ----

    /** How many of each go in, of what somebody chose by the item's name. */
    public static Map<Upgrade, Integer> in(Map<String, Integer> chosen, Upgrade.@Nullable Slots slots) {
        Map<Upgrade, Integer> all = new LinkedHashMap<>();
        if (slots == null || chosen.isEmpty()) return all;
        int left = slots.slots() > 0 ? slots.slots() : Integer.MAX_VALUE;
        Set<String> taken = new HashSet<>();
        for (Upgrade u : slots.upgrades()) {
            int n = Math.min(left, Math.min(u.most(), chosen.getOrDefault(id(u), 0)));
            if (n <= 0 || u.place() != null && !taken.add(u.place())) continue;
            all.put(u, n);
            left -= n;
        }
        return all;
    }

    public static String id(Upgrade u) {
        return BuiltInRegistries.ITEM.getKey(u.item().getItem()).toString();
    }

    private static final Set<String> WRONG = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** The machine with them in it. One that fails changes nothing. */
    public static Work with(Work work, Map<Upgrade, Integer> upgrades) {
        if (upgrades.isEmpty()) return work;
        Work now = work;
        if (work.upgraded() != null) {
            try {
                return same(work, work.upgraded().with(Map.copyOf(upgrades)));
            } catch (RuntimeException | LinkageError problem) {
                if (WRONG.add(work.id())) Viewer.LOG.warn("{} can not say what its upgrades do", work.id(), problem);
                return work;
            }
        }
        for (var e : upgrades.entrySet()) {
            try {
                now = same(now, e.getKey().effect().with(now, e.getValue()));
            } catch (RuntimeException | LinkageError problem) {
                if (WRONG.add(id(e.getKey()))) Viewer.LOG.warn("The upgrade {} can not say what it does", id(e.getKey()), problem);
            }
        }
        return now;
    }

    /** Only its time, energy and fluid are new, and only if they are numbers. */
    private static Work same(Work old, Work now) {
        if (!Double.isFinite(now.ticks()) || !Double.isFinite(now.energy())) return old;
        return new Work(old.machine(), old.name(), old.tier(), now.ticks(), now.energy(), now.unit(), now.fluid(), old.build(), old.upgraded());
    }
}
