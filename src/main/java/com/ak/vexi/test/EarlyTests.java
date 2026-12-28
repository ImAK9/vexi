package com.ak.vexi.test;

import com.ak.vexi.Viewer;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.List;

import static com.ak.vexi.test.BookTests.check;

/** A class that can not be loaded before a world is there takes the game down on the title screen. */
final class EarlyTests {
    private static final List<String> WRONG = new ArrayList<>();
    private static int loaded;

    private EarlyTests() {}

    /** Loads every class of ours; called once the mods are there and before the world is. */
    static void load() {
        for (var scan : ModList.get().getAllScanData()) for (var c : scan.getClasses()) {
            String name = c.clazz().getClassName();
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
}
