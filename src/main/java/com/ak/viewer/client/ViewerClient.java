package com.ak.viewer.client;

import com.ak.viewer.Viewer;
import com.ak.viewer.book.Places;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** The client side, and what other mods may ask of it. */
@Mod(value = Viewer.ID, dist = Dist.CLIENT)
public final class ViewerClient {
    private static final KeyMapping.Category KEYS = new KeyMapping.Category(Viewer.id("keys"));
    static final KeyMapping RECIPES = key("recipes", KeyModifier.NONE, GLFW.GLFW_KEY_R), USES = key("uses", KeyModifier.NONE, GLFW.GLFW_KEY_U), FAVOURITE = key("favourite", KeyModifier.NONE, GLFW.GLFW_KEY_A),
            SEARCH = key("search", KeyModifier.CONTROL, GLFW.GLFW_KEY_F), TOGGLE = key("toggle", KeyModifier.CONTROL, GLFW.GLFW_KEY_O);
    static final Overlay OVERLAY = new Overlay();
    static final List<Filler> FILLERS = new ArrayList<>(List.of(new GridFiller()));
    private static final Map<Class<?>, Function<Screen, List<Places.Taken>>> TAKEN = new LinkedHashMap<>();

    private static KeyMapping key(String name, KeyModifier modifier, int code) {
        return new KeyMapping("key." + Viewer.ID + "." + name, KeyConflictContext.GUI, modifier, InputConstants.Type.KEYSYM, code, KEYS);
    }

    public ViewerClient(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.registerCategory(KEYS);
            for (KeyMapping k : List.of(RECIPES, USES, FAVOURITE, SEARCH, TOGGLE)) e.register(k);
        });
        modBus.addListener((AddClientReloadListenersEvent e) -> e.addListener(Viewer.id("book"), (ResourceManagerReloadListener) manager -> ClientBook.refresh()));
        ClientBook.register();
        OVERLAY.register();
    }

    /** Parts beside a screen's window that the item list must keep clear of. */
    @SuppressWarnings("unchecked")
    public static <S extends Screen> void addTaken(Class<S> screen, Function<S, List<Places.Taken>> taken) {
        TAKEN.put(screen, (Function<Screen, List<Places.Taken>>) (Function<?, ?>) taken);
    }

    static List<Places.Taken> taken(Screen screen) {
        List<Places.Taken> all = new ArrayList<>();
        TAKEN.forEach((type, areas) -> {
            if (type.isInstance(screen)) all.addAll(areas.apply(screen));
        });
        return all;
    }

    /** Another menu's own + on recipes; asked before those added earlier. */
    public static void addFiller(Filler filler) {
        FILLERS.addFirst(filler);
    }

    /** Opens the recipes of these kinds, as a click on a machine's arrow does. False if there are none, or the viewer is off. */
    public static boolean show(Identifier... kinds) {
        if (!OVERLAY.isOn()) return false;
        for (Identifier id : kinds)
            for (var k : ClientBook.book().kinds()) if (k.id().equals(id)) {
                RecipeScreen.open(k);
                return true;
            }
        return false;
    }
}
