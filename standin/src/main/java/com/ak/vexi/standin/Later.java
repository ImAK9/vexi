package com.ak.vexi.standin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;

import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Work that can wait: done in small pieces between the frames, or all at once when somebody needs it. */
public final class Later {
    /** One piece after another; false once nothing is left. */
    public interface Work {
        boolean next();
    }

    /** So long the game may wait for a piece, in nanoseconds; and while it loads a world anyway. */
    private static final long PIECE = 4_000_000, LOADING = 40_000_000;

    private final ArrayDeque<Work> todo = new ArrayDeque<>();
    private final Runnable end;
    private boolean asked, busy;

    /** end: when all is done. */
    public Later(Runnable end) {
        this.end = end;
    }

    public void add(Work work) {
        todo.add(work);
        ask();
    }

    /** Does what is left now. Does nothing if that work itself asks for it. */
    public void finish() {
        if (!todo.isEmpty() && !busy) work(Long.MAX_VALUE);
    }

    public void clear() {
        todo.clear();
    }

    private void work(long most) {
        long from = System.nanoTime();
        busy = true;
        try {
            while (!todo.isEmpty() && System.nanoTime() - from < most) if (!todo.peek().next()) todo.poll();
        } finally {
            busy = false;
        }
        if (todo.isEmpty()) end.run();
    }

    private void ask() {
        Minecraft mc = Minecraft.getInstance();
        if (asked || mc == null) return;
        asked = true;
        CompletableFuture.delayedExecutor(10, TimeUnit.MILLISECONDS, mc).execute(() -> {
            asked = false;
            if (todo.isEmpty() || busy) return;
            work(mc.gui.screen() instanceof LevelLoadingScreen ? LOADING : PIECE);
            if (!todo.isEmpty()) ask();
        });
    }
}
