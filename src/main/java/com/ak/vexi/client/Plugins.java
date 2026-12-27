package com.ak.vexi.client;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.client.AddScreens;
import com.ak.vexi.api.client.Plugin;
import com.ak.vexi.api.client.VexiPlugin;
import net.neoforged.fml.ModList;
import org.objectweb.asm.Type;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/** Finds the mods' plugins and calls them. One that fails is named in the log and stops nobody else. Public only for the tests. */
public final class Plugins {
    private static final String MARK = Type.getDescriptor(VexiPlugin.class);
    private static List<Plugin> all = List.of();

    private Plugins() {}

    /** Those that were found. */
    public static List<Plugin> all() {
        return all;
    }

    /** Once, when every mod is there. */
    public static void load() {
        List<Plugin> found = new ArrayList<>();
        ModList.get().getAllScanData().stream().flatMap(d -> d.getAnnotations().stream()).filter(a -> a.annotationType().getDescriptor().equals(MARK))
                .sorted(Comparator.comparing(a -> a.clazz().getClassName())).forEach(a -> {
                    if (a.annotationData().get("needs") instanceof Collection<?> needs && !needs.stream().allMatch(n -> ModList.get().isLoaded(n.toString()))) return;
                    try {
                        found.add((Plugin) Class.forName(a.clazz().getClassName(), true, Plugins.class.getClassLoader()).getDeclaredConstructor().newInstance());
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                        Viewer.LOG.error("The plugin {} could not be made", a.clazz().getClassName(), e);
                    }
                });
        all = List.copyOf(found);
        if (!all.isEmpty()) Viewer.LOG.info("Plugins: {}", String.join(", ", all.stream().map(p -> p.getClass().getName()).toList()));
        each("screens", p -> p.screens(new AddScreens()));
    }

    public static void each(String what, Consumer<Plugin> call) {
        each(all, what, call);
    }

    public static void each(List<Plugin> plugins, String what, Consumer<Plugin> call) {
        for (Plugin p : plugins) try {
            call.accept(p);
        } catch (RuntimeException | LinkageError e) {
            Viewer.LOG.error("The plugin {} failed at \"{}\"", p.getClass().getName(), what, e);
        }
    }
}
