package com.ak.vexi;

/** What Java's own Math only has from 18 and 21 on. */
public final class Nums {
    private Nums() {}

    public static int clamp(long n, int least, int most) {
        return (int) Math.min(most, Math.max(n, least));
    }

    public static long clamp(long n, long least, long most) {
        return Math.min(most, Math.max(n, least));
    }

    public static float clamp(float n, float least, float most) {
        return Math.min(most, Math.max(n, least));
    }

    public static double clamp(double n, double least, double most) {
        return Math.min(most, Math.max(n, least));
    }

    /** Divided and rounded up. */
    public static long ceilDiv(long a, long b) {
        return -Math.floorDiv(-a, b);
    }
}
