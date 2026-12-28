package com.ak.vexi.loader;

import com.ak.vexi.client.ViewerClient;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/** The settings in Mod Menu's list; only loaded if it is there. */
public final class VexiMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return ViewerClient::settings;
    }
}
