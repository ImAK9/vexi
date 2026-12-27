package com.ak.vexi.client;

import com.ak.vexi.api.client.Source;


/** A thing from the item list on its way to where it may be dropped. Until the mouse has moved it is still a click. Public only for the bridge's tests. */
public final class Drag {
    /** How far the mouse must go, and how long the button must be down before the places light up. */
    static final int FAR = 8, HELD = 200;
    private final double x, y;
    private final long since;
    private final Source.Drops drops;
    private final Runnable click;
    private boolean moving, over;

    public Drag(double x, double y, long now, Source.Drops drops, Runnable click) {
        this.x = x;
        this.y = y;
        since = now;
        this.drops = drops;
        this.click = click;
    }

    public void move(double mx, double my) {
        moving |= (mx - x) * (mx - x) + (my - y) * (my - y) > FAR * FAR;
    }

    public boolean isMoving() {
        return moving;
    }

    /** Whether the places are lit: not for a short click. */
    public boolean lit(long now) {
        return moving || now - since > HELD;
    }

    Iterable<Source.Drop> places() {
        return drops.places();
    }

    /** The button comes up here: it is dropped, or it was a click after all. */
    public void release(double mx, double my) {
        if (over) return;
        move(mx, my);
        try {
            if (moving) for (Source.Drop d : drops.places()) if (d.area().has(mx, my)) {
                d.take();
                break;
            }
        } finally {
            end();
        }
        if (!moving) click.run();
    }

    /** Given up, as the screen closed. */
    public void end() {
        if (over) return;
        over = true;
        drops.done().run();
    }
}
