package com.ak.vexi.loader;

import com.ak.vexi.Viewer;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

/** Keys that may need Ctrl, Shift or Alt held. There is one class of this name for each loader, with the same methods. */
public final class Keys {
    public enum Held {
        NONE, CONTROL, SHIFT, ALT;

        private boolean isDown() {
            Minecraft mc = Minecraft.getInstance();
            return switch (this) {
                case NONE -> true;
                case CONTROL -> mc.hasControlDown();
                case SHIFT -> mc.hasShiftDown();
                case ALT -> mc.hasAltDown();
            };
        }

        private static boolean any() {
            return CONTROL.isDown() || SHIFT.isDown() || ALT.isDown();
        }
    }

    /** What is held with which key: the game's own options only keep the key. */
    private static final Path FILE = Loader.config().resolve(Viewer.ID + "_keys.properties");
    private static final Properties KEPT = new Properties();

    static {
        if (Files.exists(FILE)) try (Reader in = Files.newBufferedReader(FILE)) {
            KEPT.load(in);
        } catch (IOException | IllegalArgumentException e) {
            Viewer.LOG.error("{} could not be read, so keys are without Ctrl, Shift and Alt", FILE, e);
        }
    }

    private Keys() {}

    /** A key of ours. */
    public static final class Ours extends KeyMapping {
        private final boolean playing;
        private final Held usual;
        private Held held;

        private Ours(String name, boolean playing, Held with, InputConstants.Key key, Category in) {
            super(name, key.getType(), key.getValue(), in);
            this.playing = playing;
            usual = with;
            held = kept(key);
        }

        /** What was held with this key when the player picked it; a key picked in the game's own screen has nothing. */
        private Held kept(InputConstants.Key key) {
            String[] was = KEPT.getProperty(getName(), "").split(" ");
            if (was.length == 2 && was[0].equals(key.getName())) try {
                return Held.valueOf(was[1].toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return Held.NONE;
            }
            return key.equals(getDefaultKey()) ? usual : Held.NONE;
        }

        private boolean isHeld() {
            return playing ? held.isDown() : held == Held.NONE ? !Held.any() : held.isDown();
        }

        private boolean isNow() {
            return playing == (Minecraft.getInstance().gui.screen() == null);
        }

        @Override
        public void setKey(InputConstants.Key key) {
            super.setKey(key);
            held = kept(key);
        }

        @Override
        public boolean consumeClick() {
            return super.consumeClick() && isHeld();
        }

        @Override
        public boolean isDefault() {
            return super.isDefault() && held == usual;
        }

        /** Only if both could do something at the same press. */
        @Override
        public boolean same(KeyMapping other) {
            return super.same(other) && playing == !onlyInWindows(other) && sameHeld(this, other);
        }

        @Override
        public Component getTranslatedKeyMessage() {
            Component name = super.getTranslatedKeyMessage();
            return switch (held) {
                case NONE -> name;
                case CONTROL -> Component.literal("Ctrl + ").append(name);
                case SHIFT -> Component.literal("Shift + ").append(name);
                case ALT -> Component.literal("Alt + ").append(name);
            };
        }
    }

    /** playing: it works while no window is open, else only while one is. */
    public static KeyMapping make(String name, boolean playing, Held with, InputConstants.Key key, KeyMapping.Category in) {
        return new Ours(name, playing, with, key, in);
    }

    /** Whether this is the key, with what must be held, where it works. */
    public static boolean is(KeyMapping mapping, InputConstants.Key key) {
        return key != InputConstants.UNKNOWN && key.equals(mapping.key) && (!(mapping instanceof Ours ours) || ours.isNow() && ours.isHeld());
    }

    public static void set(KeyMapping mapping, Held with, InputConstants.Key key) {
        if (mapping instanceof Ours ours) {
            if (key.equals(ours.getDefaultKey()) && with == ours.usual) KEPT.remove(ours.getName());
            else KEPT.setProperty(ours.getName(), key.getName() + " " + with.name().toLowerCase(Locale.ROOT));
            try (Writer out = Files.newBufferedWriter(FILE)) {
                KEPT.store(out, null);
            } catch (IOException e) {
                Viewer.LOG.error("{} could not be written", FILE, e);
            }
        }
        mapping.setKey(key);
        KeyMapping.resetMapping();
    }

    /** Whether it is Ctrl, Shift or Alt. */
    public static boolean isHeld(InputConstants.Key key) {
        return key.getType() == InputConstants.Type.KEYSYM && switch (key.getValue()) {
            case GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL, GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT, GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT -> true;
            default -> false;
        };
    }

    public static boolean sameHeld(KeyMapping a, KeyMapping b) {
        return held(a) == held(b);
    }

    private static Held held(KeyMapping mapping) {
        return mapping instanceof Ours ours ? ours.held : Held.NONE;
    }

    /** Whether it only works while a window is open. */
    public static boolean onlyInWindows(KeyMapping mapping) {
        return mapping instanceof Ours ours && !ours.playing;
    }

    /** Whether it says that it works while a window is open and not everywhere else too: nobody can say that here. */
    public static boolean forWindows(KeyMapping mapping) {
        return onlyInWindows(mapping);
    }

    public static void reset(KeyMapping mapping) {
        set(mapping, mapping instanceof Ours ours ? ours.usual : Held.NONE, mapping.getDefaultKey());
    }
}
