package com.ak.vexi.book;

import com.ak.vexi.Viewer;
import net.minecraft.world.item.CreativeModeTab;

import java.util.Collection;

/** The creative tabs, for when the game gives up at one that is broken. */
public final class Tabs {
    private Tabs() {}

    /** Fills each tab by itself, so a broken one costs only its own items. The search tab takes from the others and comes last. */
    public static void fill(Collection<CreativeModeTab> tabs, CreativeModeTab.ItemDisplayParameters asked) {
        for (boolean plain : new boolean[] {true, false}) for (CreativeModeTab tab : tabs) {
            if ((tab.getType() == CreativeModeTab.Type.CATEGORY) != plain) continue;
            try { tab.buildContents(asked); }
            catch (RuntimeException | LinkageError e) { Viewer.LOG.error("The creative tab \"{}\" could not be read, so the item list may lack its items", tab.getDisplayName().getString(), e); }
        }
    }
}
