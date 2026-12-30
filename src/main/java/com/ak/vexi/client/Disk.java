package com.ak.vexi.client;

import com.ak.vexi.Viewer;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

/** Writes files beside the game, as a disk now and then takes most of a second. Of a file saved again before it was written only the newest is. */
public final class Disk {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Map<Path, JsonObject> WAITING = new LinkedHashMap<>();
    private static boolean busy;

    private Disk() {}

    /** j must not be changed any more. */
    public static void write(Path file, JsonObject j) {
        synchronized (WAITING) {
            WAITING.put(file, j);
            if (busy) return;
            busy = true;
        }
        try {
            Util.ioPool().execute(Disk::work);
        } catch (RuntimeException e) {   // the game is closing
            work();
        }
    }

    private static void work() {
        while (true) {
            Map.Entry<Path, JsonObject> next;
            synchronized (WAITING) {
                var all = WAITING.entrySet().iterator();
                if (!all.hasNext()) {
                    busy = false;
                    WAITING.notifyAll();
                    return;
                }
                next = Map.entry(all.next().getKey(), WAITING.values().iterator().next());
                all.remove();
            }
            try {
                Path to = next.getKey().resolveSibling(next.getKey().getFileName() + ".new");   // whole or not at all
                Files.writeString(to, GSON.toJson(next.getValue()));
                Files.move(to, next.getKey(), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException | RuntimeException e) {
                Viewer.LOG.error("{} can not be written", next.getKey(), e);
            }
        }
    }

    /** Waits until all is written, before a file is read again. */
    public static void finish() {
        boolean stopped = false;
        synchronized (WAITING) {
            while (busy) try {
                WAITING.wait();
            } catch (InterruptedException e) {
                stopped = true;
            }
        }
        if (stopped) Thread.currentThread().interrupt();
    }
}
