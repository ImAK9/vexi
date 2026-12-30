package com.ak.vexi.compat;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.Work;
import com.ak.vexi.loader.Loader;
import com.ak.vexi.tree.Look;
import com.ak.vexi.tree.Machines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.fluids.FluidStack;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Create's machines: how fast they are depends on how fast they turn, so each stands there once for every speed. What is not here has no number: fans, crafters and
 * what is done by hand. None of its classes is touched, so a new version of it can only take away numbers.
 */
public final class Create {
    private static final String MOD = "create";
    private static final String STRESS = "SU";
    /** The speeds to pick from. */
    static final int[] SPEEDS = {16, 32, 64, 128, 256};

    /** What a machine does. stress: for each turn a minute, if Create does not say so. */
    public enum Does {
        MILL("millstone", 4, "milling"), CRUSH("crushing_wheel", 16, "crushing"), PRESS("mechanical_press", 8, "pressing"), PACK("mechanical_press", 8, "packing", "automatic_packing"),
        MIX("mechanical_mixer", 4, "mixing", "automatic_shapeless", "automatic_brewing"), SAW("mechanical_saw", 4, "sawing"), DEPLOY("deployer", 4, "deploying"), FILL("spout", 0, "spout_filling");

        private final String item;
        private final double stress;
        private final List<String> tabs;

        Does(String item, double stress, String... tabs) {
            this.item = item;
            this.stress = stress;
            this.tabs = List.of(tabs);
        }
    }

    private Create() {}

    /** The ticks from one item to the next, as measured with real machines. NaN if it does not work that slowly, or nobody knows. duration: what the recipe says. */
    public static double ticks(Does does, int rpm, double duration) {
        return switch (does) {
            case MILL -> Math.ceil(duration / Math.max(1, rpm / 16)) + 1;
            case CRUSH -> rpm == SPEEDS[0] ? Math.ceil(duration / 20) : Double.NaN;   // one at a time, which goes as fast at any speed
            case PRESS -> 120 / head(rpm) + Math.max(9, 120 / head(rpm) + 3);   // down, then up again, or until it looks for the next one
            case PACK -> 240 / head(rpm) + 2;
            case MIX -> rpm < 30 ? Double.NaN : (31 - Integer.numberOfLeadingZeros(512 / rpm)) * Math.ceil((duration > 0 ? duration : 100) * 0.15 - 1e-6) + 2;
            case SAW -> Math.ceil((duration + 15.5) / Math.max(1, rpm / 24.0));
            case DEPLOY -> Math.ceil(1000.0 / hand(rpm)) + Math.max(10, Math.ceil(1000.0 / hand(rpm)) + 2);
            case FILL -> rpm == SPEEDS[0] ? 25 : Double.NaN;
        };
    }

    /** How far a press goes each tick. */
    private static int head(int rpm) {
        return (int) (1 + 59 * Math.min(1, rpm / 512.0));
    }

    /** The same for a deployer. */
    private static int hand(int rpm) {
        return Math.clamp(rpm * 2, 8, 512);
    }

    public static void addTo(Machines.Files to) {
        if (!Loader.has(MOD)) return;
        for (Does does : Does.values()) {
            Item item = BuiltInRegistries.ITEM.getOptional(id(does.item)).orElse(null);
            if (item == null) continue;
            double stress = stress(does);
            for (String tab : does.tabs) to.add(id(tab), (recipe, page) -> works(does, item, stress, Look.number(recipe, "getProcessingDuration")));
        }
    }

    static List<Work> works(Does does, Item item, double stress, double duration) {
        List<Work> all = new ArrayList<>();
        for (int i = 0; i < SPEEDS.length; i++) {
            double ticks = ticks(does, SPEEDS[i], duration);
            if (!(ticks > 0) || Double.isInfinite(ticks)) continue;
            Component name = does == Does.FILL ? null : new ItemStack(item).getHoverName().copy().append((does == Does.CRUSH ? " (2x, " : " (") + SPEEDS[i] + " RPM)");
            all.add(new Work(new ItemStack(item), name, stress > 0 ? i + 1 : 0, ticks, stress * SPEEDS[i] * ticks, stress > 0 ? STRESS : "", FluidStack.EMPTY, does == Does.CRUSH ? List.of(new ItemStack(item, 2)) : List.of()));
        }
        return all;
    }

    /** What a pack set, else what it usually is. */
    private static double stress(Does does) {
        if (does.stress == 0) return 0;
        try {
            Method impact = Class.forName("com.simibubi.create.api.stress.BlockStressValues", true, Create.class.getClassLoader()).getMethod("getImpact", Block.class);
            Block block = BuiltInRegistries.BLOCK.getOptional(id(does.item)).orElse(null);
            if (block != null && impact.invoke(null, block) instanceof Double n && n > 0 && Double.isFinite(n)) return does == Does.CRUSH ? 2 * n : n;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Viewer.LOG.warn("Create does not say how much stress its {} takes, the usual number is taken", does.item, e);
        }
        return does.stress;
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD, path);
    }
}
