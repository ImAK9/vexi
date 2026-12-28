package com.ak.vexi.standin;

import com.mojang.blaze3d.platform.InputConstants;
import mezz.jei.common.input.IInternalKeyMappings;
import mezz.jei.common.input.keys.IJeiKeyMappingInternal;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** JEI's keys: none of them does anything, as VEXI has its own, but for the few that never could be changed and that pages of other mods ask for. */
public final class Keys {
    private Keys() {}

    public static IInternalKeyMappings make() {
        Map<String, Key> fixed = Map.of(
                "getLeftClick", new Key(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_LEFT)),
                "getRightClick", new Key(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_RIGHT)),
                "getEscapeKey", new Key(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_ESCAPE)),
                "getEnterKey", new Key(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_RETURN)),
                "getTabKey", new Key(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_TAB)),
                "getPauseRecipeCycling", new Key(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_LSHIFT)));
        Key none = new Key(InputConstants.UNKNOWN);
        return (IInternalKeyMappings) Proxy.newProxyInstance(Keys.class.getClassLoader(), new Class<?>[]{IInternalKeyMappings.class}, (self, method, args) -> switch (method.getName()) {
            case "equals" -> self == args[0];
            case "hashCode" -> System.identityHashCode(self);
            case "toString" -> "VEXI's stand-in for JEI's keys";
            case "getConfigKeyMappings" -> List.of();
            default -> fixed.getOrDefault(method.getName(), none);
        });
    }

    private record Key(InputConstants.Key key) implements IJeiKeyMappingInternal {
        @Override
        public boolean isActiveAndMatches(InputConstants.Key pressed) {
            return !isUnbound() && key.equals(pressed);
        }

        @Override
        public boolean isActiveAndMatchesAllowingExtraModifiers(InputConstants.Key pressed) {
            return isActiveAndMatches(pressed);
        }

        @Override
        public boolean isUnbound() {
            return key.equals(InputConstants.UNKNOWN);
        }

        @Override
        public Component getTranslatedKeyMessage() {
            return key.getDisplayName();
        }

        @Override
        public boolean isDown() {
            return IJeiKeyMappingInternal.isKeyDown(key);
        }

        @Override
        public KeyMapping getKeyMapping() {
            throw new UnsupportedOperationException("JEI's keys are not there, VEXI has its own");
        }

        @Override
        public IJeiKeyMappingInternal register(Consumer<KeyMapping> to) {
            return this;
        }
    }
}
