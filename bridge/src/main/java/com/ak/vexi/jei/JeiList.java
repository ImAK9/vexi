package com.ak.vexi.jei;

import mezz.jei.api.runtime.config.IJeiConfigManager;
import mezz.jei.api.runtime.config.IJeiConfigValue;
import org.jspecify.annotations.Nullable;

/**
 * JEI's own list, bookmarks and search box: off while VEXI's list shows, on while it is hidden, so there is always one of the two. It is
 * JEI's own setting, the one its key switches too.
 */
@SuppressWarnings({"removal", "deprecation"})   // JEI's public part has no newer way to it than another library's
final class JeiList {
    static final String NAME = "overlaysEnabled";
    private final IJeiConfigManager settings;
    private @Nullable IJeiConfigValue<Boolean> on;
    private boolean failed;

    JeiList(IJeiConfigManager settings) {
        this.settings = settings;
    }

    /** Called every tick, as JEI's key or settings may have changed it. */
    void show(boolean shown) {
        if (failed) return;
        try {
            if (on == null) on = find();
            if (on == null) {
                failed = true;
                Bridge.LOG.error("JEI has no setting {} any more, so its list stays as it is", NAME);
            } else if (on.getValue() != shown) on.set(shown);
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            Bridge.LOG.error("JEI's list could not be switched", e);
        }
    }

    @SuppressWarnings("unchecked")
    private @Nullable IJeiConfigValue<Boolean> find() {
        for (var file : settings.getConfigFiles()) for (var part : file.getCategories()) for (IJeiConfigValue<?> v : part.getConfigValues())
            if (v.getName().equals(NAME) && v.getValue() instanceof Boolean) return (IJeiConfigValue<Boolean>) v;
        return null;
    }
}
