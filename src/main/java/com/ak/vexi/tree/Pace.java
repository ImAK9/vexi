package com.ak.vexi.tree;

import com.ak.vexi.api.Page;
import com.ak.vexi.api.Work;
import com.ak.vexi.Nums;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * How fast a recipe is made and what that takes, for its page.
 *
 * @param power what it uses a tick in the time the page says, under that time; null if its machines run on different things or nobody knows
 * @param rows  what each machine gets to at full speed; empty if that says nothing more
 */
public record Pace(@Nullable Component power, List<Row> rows) {
    /** One machine. takes: what it uses a tick, empty for nothing or not known. */
    public record Row(ItemStack machine, Component name, Component time, Component takes) {}

    /** What this machine gets to; null if nothing is known of it, or if it stands for several. */
    public @Nullable Row of(ItemStack machine) {
        List<Row> its = rows.stream().filter(r -> r.machine.is(machine.getItem())).toList();
        return its.size() == 1 ? its.get(0) : null;
    }

    /** How much of an arrow is full, from 0 to all of it: in the time the recipe takes, but a second at least, so it does not flicker, and ten at most, so it does not seem to stand. */
    public static int fill(long millis, int ticks, int all) {
        long takes = Nums.clamp(ticks * 50L, 1000, 10_000);
        return (int) (Math.max(0, millis) % takes * (all + 1) / takes);
    }

    public static final Pace NONE = new Pace(null, List.of());

    /** works: the machines that can do it, the first a player has first. */
    public static Pace of(Page page, List<Work> works) {
        if (works.isEmpty() || page.ticks() <= 0) return NONE;
        Work first = works.get(0);
        boolean same = first.energy() > 0 && works.stream().allMatch(w -> w.energy() > 0 && w.fluid().isEmpty() && first.unit() != null && first.unit().equals(w.unit()));
        Component power = same ? power(first.energy() / page.ticks(), first.unit()) : null;
        if (works.size() == 1 && Math.abs(first.ticks() - page.ticks()) < 0.5 && (power != null || first.energy() == 0 && first.fluid().isEmpty())) return new Pace(power, List.of());
        List<Row> rows = new ArrayList<>();
        for (Work w : works) {
            MutableComponent takes = Component.empty();
            if (w.energy() > 0 && w.unit() != null) takes.append(power(w.energy() / w.ticks(), w.unit()));
            if (!w.fluid().isEmpty()) takes.append(takes.getSiblings().isEmpty() ? "" : " + ").append(power(w.fluid().getAmount() / w.ticks(), w.fluid().getDisplayName().getString().toLowerCase(Locale.ROOT)));
            rows.add(new Row(w.machine(), w.title(), time(w.ticks()), takes));
        }
        return new Pace(power, List.copyOf(rows));
    }

    private static Component power(double each, String unit) {
        return isStress(unit) ? Component.literal(number(each) + " " + unit) : Component.translatable("vexi.pace.power", number(each), unit);
    }

    /** Create's stress: a machine takes it all the time it turns, so there is none "each tick" and no average. */
    public static boolean isStress(@Nullable String unit) {
        return "SU".equals(unit);
    }

    private static String number(double n) {
        return n >= 10 || Math.abs(n - Math.round(n)) < 0.05 && n >= 1 ? String.format(Locale.ROOT, "%,d", Math.round(n)) : String.format(Locale.ROOT, n < 0.1 ? "%.2f" : "%.1f", n);
    }

    /** "2.5 s", from two minutes on "3 min". */
    public static Component time(double ticks) {
        return ticks < 2400 ? Component.translatable("vexi.seconds", brief(ticks / 20)) : Component.translatable("vexi.minutes", brief(ticks / 1200));
    }

    private static String brief(double n) {
        return Math.abs(n - Math.round(n)) < 1e-6 ? String.valueOf(Math.round(n)) : String.format(Locale.ROOT, n < 0.1 ? "%.2f" : "%.1f", n);
    }
}
