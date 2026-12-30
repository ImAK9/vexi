package com.ak.vexi.test;

import com.ak.vexi.Viewer;
import com.ak.vexi.client.Disk;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTestHelper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static com.ak.vexi.test.BookTests.check;

/** A class that can not be loaded before a world is there takes the game down on the title screen. */
final class EarlyTests {
    private static final List<String> WRONG = new ArrayList<>();
    private static int loaded;

    private EarlyTests() {}

    /** Loads those of these classes that are ours; called once the mods are there and before the world is. */
    static void load(Collection<String> classes) {
        for (String name : classes) {
            if (!name.startsWith("com.ak.vexi.") || name.contains(".test.") || name.contains(".jei.") || name.contains(".mixin.")) continue;   // the bridge's tests have classes that need the pack
            try {
                Class.forName(name, true, EarlyTests.class.getClassLoader());
                loaded++;
            } catch (Throwable e) {
                Throwable why = e;
                while (why.getCause() != null) why = why.getCause();
                WRONG.add(name + ": " + why);
            }
        }
        Viewer.LOG.info("{} classes loaded before there is a world", loaded);
    }

    static void classes(GameTestHelper h) {
        check(h, loaded > 100, "only " + loaded + " classes were loaded");
        check(h, WRONG.isEmpty(), "can not be loaded before there is a world: " + WRONG);
    }

    /** Files are written beside the game: the last one counts, and all are there once it waited. */
    static void saves(GameTestHelper h) {
        try {
            Path dir = Files.createTempDirectory("vexi");
            for (int i = 0; i < 200; i++) for (String name : List.of("a.json", "b.json")) {
                JsonObject j = new JsonObject();
                j.addProperty("n", i);
                Disk.write(dir.resolve(name), j);
            }
            Disk.finish();
            for (String name : List.of("a.json", "b.json")) {
                check(h, JsonParser.parseString(Files.readString(dir.resolve(name))).getAsJsonObject().get("n").getAsInt() == 199, name + " is not the newest");
                Files.delete(dir.resolve(name));
            }
            Files.delete(dir);   // fails if anything else is left
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
