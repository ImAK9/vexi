package com.ak.vexi.loader;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;

/** Keys that may need Ctrl, Shift or Alt held. There is one class of this name for each loader, with the same methods. */
public final class Keys {
    public enum Held {
        NONE(KeyModifier.NONE), CONTROL(KeyModifier.CONTROL), SHIFT(KeyModifier.SHIFT), ALT(KeyModifier.ALT);

        private final KeyModifier theirs;

        Held(KeyModifier theirs) {
            this.theirs = theirs;
        }
    }

    private Keys() {}

    /** playing: it works while no window is open, else only while one is. */
    public static KeyMapping make(String name, boolean playing, Held with, InputConstants.Key key, KeyMapping.Category in) {
        return new KeyMapping(name, playing ? KeyConflictContext.IN_GAME : KeyConflictContext.GUI, with.theirs, key, in);
    }

    /** Whether this is the key, with what must be held, where it works. */
    public static boolean is(KeyMapping mapping, InputConstants.Key key) {
        return mapping.isActiveAndMatches(key);
    }

    public static void set(KeyMapping mapping, Held with, InputConstants.Key key) {
        mapping.setKeyModifierAndCode(with.theirs, key);
        KeyMapping.resetMapping();
    }

    /** Whether it is Ctrl, Shift or Alt. */
    public static boolean isHeld(InputConstants.Key key) {
        return KeyModifier.isKeyCodeModifier(key);
    }

    public static boolean sameHeld(KeyMapping a, KeyMapping b) {
        return a.getKeyModifier() == b.getKeyModifier();
    }

    /** Whether it only works while a window is open. */
    public static boolean onlyInWindows(KeyMapping mapping) {
        return mapping.getKeyConflictContext() == KeyConflictContext.GUI;
    }

    /** Whether it says that it works while a window is open and not everywhere else too: another mod's key for its windows. */
    public static boolean forWindows(KeyMapping mapping) {
        return mapping.getKeyConflictContext() != KeyConflictContext.UNIVERSAL && mapping.getKeyConflictContext() != KeyConflictContext.IN_GAME;
    }

    public static void reset(KeyMapping mapping) {
        mapping.setToDefault();
        KeyMapping.resetMapping();
    }
}
