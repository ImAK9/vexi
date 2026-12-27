package com.ak.vexi.api.client;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Put this on a class that implements {@link Plugin} and has a constructor without parameters. VEXI finds it by itself. Nobody else loads the class, so your
 * mod runs without VEXI too, and on a server, as long as nothing else in it names the class.
 */
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.TYPE)
public @interface VexiPlugin {
    /** Ids of mods that must be there too, or the class is not loaded: for a plugin about another mod's things. */
    String[] needs() default {};
}
