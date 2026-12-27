package com.ak.vexi.jei;

import mezz.jei.api.runtime.config.IJeiConfigManager;
import mezz.jei.api.runtime.config.IJeiConfigValue;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * JEI's setting for whether its item list shows, now for VEXI's: a mod that switches it, as one that puts a button there for it, switches VEXI's list. The two are kept the same.
 */
@SuppressWarnings({"removal", "deprecation"})
final class JeiList {
    static final String NAME = "overlaysEnabled";
    private final IJeiConfigManager settings;
    private final Consumer<Boolean> list;
    private @Nullable IJeiConfigValue<Boolean> on;
    /** What it was when last looked at. */
    private @Nullable Boolean before;
    private boolean failed;

    JeiList(IJeiConfigManager settings, Consumer<Boolean> list) {
        this.settings = settings;
        this.list = list;
    }

    /** Called every tick with whether VEXI's list is on. */
    void follow(boolean shown) {
        if (failed) return;
        try {
            if (on == null) on = find();
            if (on == null) {
                failed = true;
                Bridge.LOG.error("JEI has no setting {} any more, so other mods can not switch the item list", NAME);
                return;
            }
            boolean now = on.getValue();
            if (before != null && now != before && now != shown) {
                before = now;
                list.accept(now);
                return;
            }
            if (now != shown) on.set(shown);
            before = shown;
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            Bridge.LOG.error("JEI's setting for the item list failed", e);
        }
    }

    @SuppressWarnings("unchecked")
    private @Nullable IJeiConfigValue<Boolean> find() {
        for (var file : settings.getConfigFiles()) for (var part : file.getCategories()) for (IJeiConfigValue<?> v : part.getConfigValues())
            if (v.getName().equals(NAME) && v.getValue() instanceof Boolean) return (IJeiConfigValue<Boolean>) v;
        return null;
    }
}
