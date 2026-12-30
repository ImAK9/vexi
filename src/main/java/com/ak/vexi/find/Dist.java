package com.ak.vexi.find;

import com.ak.vexi.Nums;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jspecify.annotations.Nullable;

/** How likely each whole number is: p[i] is the chance of min + i. Never changed after it is made. */
record Dist(int min, double[] p) {
    /** No count goes higher; what would is counted as this many. */
    private static final int MOST = 4096;
    static final Dist ZERO = of(0), ONE = of(1);

    static Dist of(int n) {
        return new Dist(n, new double[]{1});
    }

    static Dist even(int from, int to) {
        if (to <= from) return of(from);
        double[] p = new double[Math.min(MOST, to - from + 1)];
        java.util.Arrays.fill(p, 1.0 / p.length);
        return new Dist(from, p);
    }

    static Dist binomial(int n, double chance) {
        Dist d = ZERO, one = new Dist(0, new double[]{1 - chance, chance});
        for (int i = 0; i < Math.min(n, MOST); i++) d = d.plus(one);
        return d;
    }

    double at(int n) {
        return n < min || n >= min + p.length ? 0 : p[n - min];
    }

    /** The lowest and the highest that can really come. */
    int low() {
        for (int i = 0; i < p.length; i++) if (p[i] > 1e-12) return min + i;
        return min;
    }

    int high() {
        for (int i = p.length - 1; i >= 0; i--) if (p[i] > 1e-12) return min + i;
        return min;
    }

    double mean() {
        double m = 0;
        for (int i = 0; i < p.length; i++) m += p[i] * (min + i);
        return m;
    }

    /** Both together, neither knowing of the other. */
    Dist plus(Dist o) {
        if (p.length == 1 && p[0] == 1) return new Dist(o.min + min, o.p);
        if (o.p.length == 1 && o.p[0] == 1) return new Dist(o.min + min, p);
        double[] r = new double[Math.min(MOST, p.length + o.p.length - 1)];
        for (int i = 0; i < p.length; i++) if (p[i] != 0) for (int j = 0; j < o.p.length; j++) r[Math.min(r.length - 1, i + j)] += p[i] * o.p[j];
        return new Dist(min + o.min, r);
    }

    /** This one with a chance of share, else the other. */
    Dist or(double share, Dist other) {
        if (share >= 1) return this;
        if (share <= 0) return other;
        int from = Math.min(min, other.min), to = Math.max(min + p.length, other.min + other.p.length);
        double[] r = new double[to - from];
        for (int i = 0; i < p.length; i++) r[min - from + i] += share * p[i];
        for (int i = 0; i < other.p.length; i++) r[other.min - from + i] += (1 - share) * other.p[i];
        return new Dist(from, r);
    }

    interface Change {
        Dist of(int n);
    }

    /** What becomes of it when each number turns into others. */
    Dist then(Change change) {
        Dist all = null;
        double sum = 0;
        for (int i = 0; i < p.length; i++) {
            if (p[i] == 0) continue;
            sum += p[i];
            Dist d = change.of(min + i);
            all = all == null ? d : d.or(p[i] / sum, all);
        }
        return all == null ? this : all;
    }

    /** A number from a loot table's file as a whole one, or null for one that depends on more than luck. */
    static @Nullable Dist whole(@Nullable JsonElement e) {
        Double constant = constant(e);
        if (constant != null) return of((int) Math.floor(constant + 0.5));
        if (e == null || !e.isJsonObject()) return null;
        JsonObject o = e.getAsJsonObject();
        switch (type(o, o.has("min") && o.has("max") ? "uniform" : "")) {
            case "uniform" -> {
                Double min = constant(o.get("min")), max = constant(o.get("max"));
                return min == null || max == null ? null : even((int) Math.floor(min + 0.5), (int) Math.floor(max + 0.5));
            }
            case "binomial" -> {
                Double n = constant(o.get("n")), p = constant(o.get("p"));
                return n == null || p == null ? null : binomial((int) Math.floor(n + 0.5), Nums.clamp(p, 0, 1));
            }
            case "sum" -> {
                Dist all = ZERO;
                for (JsonElement s : o.getAsJsonArray("summands")) {   // each is rounded by itself, right for whole ones
                    Dist one = whole(s);
                    if (one == null) return null;
                    all = all.plus(one);
                }
                return all;
            }
            default -> {
                return null;
            }
        }
    }

    /** A number with a fraction, taken so many times and then rounded, as Looting does it. */
    static @Nullable Dist rounded(@Nullable JsonElement e, int times) {
        Double constant = constant(e);
        if (constant != null) return of((int) Math.floor(constant * times + 0.5));
        if (e == null || !e.isJsonObject()) return null;
        JsonObject o = e.getAsJsonObject();
        if (!type(o, o.has("min") && o.has("max") ? "uniform" : "").equals("uniform")) {
            Dist whole = whole(e);
            return whole == null ? null : whole.then(n -> of(n * times));
        }
        Double a = constant(o.get("min")), b = constant(o.get("max"));
        if (a == null || b == null) return null;
        double from = a * times, to = b * times;
        if (to <= from) return of((int) Math.floor(from + 0.5));
        int low = (int) Math.floor(from + 0.5), high = (int) Math.floor(to + 0.5);
        double[] p = new double[Math.min(MOST, high - low + 1)];
        for (int i = 0; i < p.length; i++) p[i] = Math.max(0, Math.min(to, low + i + 0.5) - Math.max(from, low + i - 0.5)) / (to - from);
        return new Dist(low, p);
    }

    static @Nullable Double constant(@Nullable JsonElement e) {
        if (e == null) return null;
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) return e.getAsDouble();
        return e.isJsonObject() && type(e.getAsJsonObject(), "").equals("constant") ? constant(e.getAsJsonObject().get("value")) : null;
    }

    static String type(JsonObject o, String otherwise) {
        return o.has("type") ? bare(o.get("type").getAsString()) : otherwise;
    }

    /** The game's own ids without their namespace. */
    static String bare(String id) {
        return id.startsWith("minecraft:") ? id.substring(10) : id;
    }
}
