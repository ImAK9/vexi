package com.ak.vexi.jei;

import com.ak.vexi.api.AddKindsEvent;
import com.ak.vexi.client.ViewerClient;
import com.mojang.logging.LogUtils;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRuntimeRegistration;
import mezz.jei.api.runtime.IJeiFeatures;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IIngredientVisibility;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.api.runtime.config.IJeiConfigManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

import java.util.Collection;

/**
 * VEXI JEI Bridge: what other mods made for JEI, in VEXI: their recipe pages, their +, their slots that take a thing from the list. JEI's core reads the mods' plugins as always, the
 * stand-in's in this mod's jar or the real JEI's if that is there, but without JEI's screens; this only asks it. Uses nothing of JEI but its public part.
 */
@Mod(value = Bridge.ID, dist = Dist.CLIENT)
public final class Bridge {
    public static final String ID = "vexi_jei";
    static final Logger LOG = LogUtils.getLogger();
    private static final JeiSource SOURCE = new JeiSource(() -> Minecraft.getInstance().player);

    public Bridge() {
        ViewerClient.addSource(SOURCE);
        NeoForge.EVENT_BUS.addListener((AddKindsEvent e) -> SOURCE.claim(e));
    }

    /** How JEI tells us that it is ready. */
    @JeiPlugin
    public static final class Plugin implements IModPlugin {
        @Override
        public Identifier getPluginUid() {
            return Identifier.fromNamespaceAndPath(ID, "bridge");
        }

        /** JEI's own screens stay off, with all their work at the start: VEXI has better ones. */
        @Override
        public void configureJei(IJeiFeatures features) {
            features.disableJeiGui();
        }

        @Override
        @SuppressWarnings({"removal", "deprecation"})
        public void onConfigManagerAvailable(IJeiConfigManager settings) {
            SOURCE.list(new JeiList(settings, ViewerClient::list));
        }

        @Override
        public void registerGuiHandlers(IGuiHandlerRegistration to) {
            to.addGenericGuiScreenHandler(AbstractContainerScreen.class, new JeiGui.Window());
        }

        @Override
        public void registerRuntime(IRuntimeRegistration to) {
            SOURCE.gui(JeiGui.into(to, SOURCE));
        }

        @Override
        public void onRuntimeAvailable(IJeiRuntime runtime) {
            var helpers = runtime.getJeiHelpers();
            SOURCE.ready(new JeiSource.Jei(runtime.getRecipeManager(), runtime.getIngredientManager(), helpers.getIngredientVisibility(), helpers.getFocusFactory(), runtime.getRecipeTransferManager(), runtime.getScreenHelper()));
            // other plugins add and hide things right after this, and some while the game runs
            runtime.getIngredientManager().registerIngredientListener(new IIngredientManager.IIngredientListener() {
                @Override
                public <V> void onIngredientsAdded(IIngredientHelper<V> helper, Collection<ITypedIngredient<V>> ingredients) {
                    ViewerClient.refresh();
                }

                @Override
                public <V> void onIngredientsRemoved(IIngredientHelper<V> helper, Collection<ITypedIngredient<V>> ingredients) {
                    ViewerClient.refresh();
                }
            });
            helpers.getIngredientVisibility().registerListener(new IIngredientVisibility.IListener() {
                @Override
                public <V> void onIngredientVisibilityChanged(ITypedIngredient<V> ingredient, boolean visible) {
                    ViewerClient.refresh();
                }
            });
            ViewerClient.refresh();
        }

        @Override
        public void onRuntimeUnavailable() {
            SOURCE.ready(null);
        }
    }
}
