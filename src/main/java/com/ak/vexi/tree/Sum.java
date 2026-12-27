package com.ak.vexi.tree;

/** An amount as it is typed: 64, 32*4, 3*64+16, (2+3)*4. */
public final class Sum {
    public static final long MOST = 1_000_000;
    private final String text;
    private int at;

    private Sum(String text) {
        this.text = text;
    }

    /** From 1 to a million, rounded up; -1 if it is no number. */
    public static long of(String text) {
        double n = exact(text);
        return n < 0 ? -1 : (long) Math.ceil(n - 1e-9);
    }

    /** Up to a million, 0.5 too; -1 if it is no number. */
    public static double exact(String text) {
        Sum s = new Sum(text.replace(" ", "").replace('x', '*').replace('X', '*').replace(',', '.'));
        try {
            double n = s.sum();
            return s.at < s.text.length() || Double.isNaN(n) || n <= 0 ? -1 : Math.min(MOST, n);
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private boolean next(char c) {
        if (at >= text.length() || text.charAt(at) != c) return false;
        at++;
        return true;
    }

    private double sum() {
        double n = product();
        while (true) {
            if (next('+')) n += product();
            else if (next('-')) n -= product();
            else return n;
        }
    }

    private double product() {
        double n = number();
        while (true) {
            if (next('*')) n *= number();
            else if (next('/')) n /= number();
            else return n;
        }
    }

    private double number() {
        if (next('(')) {
            double n = sum();
            if (!next(')')) throw new IllegalArgumentException("no )");
            return n;
        }
        int from = at;
        while (at < text.length() && (Character.isDigit(text.charAt(at)) || text.charAt(at) == '.')) at++;
        return Double.parseDouble(text.substring(from, at));
    }
}
