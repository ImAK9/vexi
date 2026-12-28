package com.ak.vexi.api;

/** A rectangle, either on the whole window or on a page, counted from the page's top left corner. */
public record Area(int x, int y, int w, int h) {
    /** Is this point inside? */
    public boolean has(double px, double py) {
        return px >= x && py >= y && px < x + w && py < y + h;
    }

    /** Does it overlap a square of this size at this position? */
    public boolean meets(int cx, int cy, int size) {
        return cx < x + w && cx + size > x && cy < y + h && cy + size > y;
    }
}
