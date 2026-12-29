package com.ak.vexi.loader;

import com.ak.vexi.test.ForgeTests;
import com.ak.vexi.Viewer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;


/** Where Forge starts the viewer. */
@Mod(Viewer.ID)
public final class VexiMod {
    public VexiMod() {
        Net.register();
        Viewer.start();
        // not in the jar, which other mods' dev runs load
        if (!FMLEnvironment.production && Viewer.class.getResource("/data/vexi/structures/test/floor.nbt") != null) ForgeTests.register(FMLJavaModLoadingContext.get().getModEventBus());
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> VexiClient.start(FMLJavaModLoadingContext.get().getModEventBus()));
    }
}
