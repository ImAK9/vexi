package com.ak.vexi.api.client;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Put this on your plugin class. It has to implement {@link Plugin} and have a public constructor with no parameters. On NeoForge VEXI finds it on its own, on
 * Fabric you also list it in fabric.mod.json. Only VEXI loads this class, so your mod still works without VEXI as long as you don't use the class anywhere
 * else.
 */
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.TYPE)
public @interface VexiPlugin {
    /** Mod ids that have to be installed, otherwise the plugin is skipped. Use it for plugins about another mod. */
    String[] needs() default {};
}
