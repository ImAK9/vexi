package com.ak.vexi.api;

/** A rectangle on the screen, in the whole window's pixels, or on a page, from the page's corner. */
public record Area(int x, int y, int w, int h) {
    /** Whether this point is in it. */
    public boolean has(double px, double py) {
        return px >= x && py >= y && px < x + w && py < y + h;
    }

    /** Whether it touches a square of this size at this place. */
    public boolean meets(int cx, int cy, int size) {
        return cx < x + w && cx + size > x && cy < y + h && cy + size > y;
    }
}
