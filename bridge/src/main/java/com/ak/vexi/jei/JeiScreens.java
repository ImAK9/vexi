package com.ak.vexi.jei;

import com.ak.vexi.book.Ask;
import com.ak.vexi.book.Places;
import com.ak.vexi.client.Source;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IScreenHelper;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

/** What other mods told JEI about their screens: what stands beside them, and which of their slots take a thing from the item list. */
final class JeiScreens {
    private static final Places.Taken NOWHERE = new Places.Taken(0, 0, 0, 0);
    private final IScreenHelper screens;
    private final IIngredientManager ingredients;
    /** What failed for which screen: said once, not asked again. */
    private final Set<String> broken = new HashSet<>();

    JeiScreens(IScreenHelper screens, IIngredientManager ingredients) {
        this.screens = screens;
        this.ingredients = ingredients;
    }

    List<Places.Taken> taken(Screen screen) {
        return guard("what is beside", screen, List.of(), () -> screens.getGuiExclusionAreas(screen).map(JeiScreens::area).filter(a -> a.w() > 0 && a.h() > 0).distinct().toList());
    }

    /** The window of a screen without slots that has JEI's list beside it; not JEI's own. */
    Places.@Nullable Taken window(Screen screen) {
        if (screen.getClass().getName().startsWith("mezz.jei.")) return null;
        return guard("where the window is of", screen, null, () -> screens.getGuiProperties(screen).map(p -> new Places.Taken(p.guiLeft(), p.guiTop(), p.guiXSize(), p.guiYSize())).orElse(null));
    }

    Source.@Nullable Drops drops(Screen screen, Ask thing) {
        return guard("where to drop on", screen, null, () -> typed(thing).map(t -> drops(screen, t)).filter(d -> !d.places().isEmpty()).findFirst().orElse(null));
    }

    boolean send(Screen screen, Ask thing) {
        return guard("a click with shift on", screen, false, () -> typed(thing).limit(1).anyMatch(t -> handlers(screen).stream().anyMatch(h -> h.quickMove(screen, t))));
    }

    /** The item, and after it the liquid in it: a slot for liquids takes that from a bucket, as the list has no liquids. */
    private Stream<ITypedIngredient<?>> typed(Ask thing) {
        Optional<? extends ITypedIngredient<?>> item = thing.stack().isEmpty() ? Optional.empty() : ingredients.createTypedIngredient(VanillaTypes.ITEM_STACK, thing.stack().copy(), false);
        Optional<? extends ITypedIngredient<?>> fluid = thing.fluid().isSame(Fluids.EMPTY) ? Optional.empty() : ingredients.createTypedIngredient(NeoForgeTypes.FLUID_STACK, new FluidStack(thing.fluid(), FluidType.BUCKET_VOLUME), false);
        return Stream.concat(item.stream(), fluid.stream());
    }

    /** JEI names one twice if it is for exactly this screen. */
    private List<IGhostIngredientHandler<Screen>> handlers(Screen screen) {
        return screens.getGhostIngredientHandlers(screen).stream().distinct().toList();
    }

    private <T> Source.Drops drops(Screen screen, ITypedIngredient<T> thing) {
        List<Source.Drop> places = new ArrayList<>();
        List<IGhostIngredientHandler<Screen>> asked = new ArrayList<>();
        for (IGhostIngredientHandler<Screen> h : handlers(screen)) {
            List<IGhostIngredientHandler.Target<T>> targets = h.getTargetsTyped(screen, thing, true);
            if (targets.isEmpty()) continue;
            asked.add(h);
            for (IGhostIngredientHandler.Target<T> t : targets) places.add(new Place<>(this, screen, h.shouldHighlightTargets(), t, thing.getIngredient()));
        }
        return new Source.Drops(places, () -> asked.forEach(h -> guard("the end of a drop on", screen, null, () -> {
            h.onComplete();
            return null;
        })));
    }

    private record Place<T>(JeiScreens of, Screen screen, boolean marked, IGhostIngredientHandler.Target<T> target, T thing) implements Source.Drop {
        @Override
        public Places.Taken area() {
            return of.guard("where to drop on", screen, NOWHERE, () -> JeiScreens.area(target.getArea()));
        }

        @Override
        public void take() {
            of.guard("a drop on", screen, null, () -> {
                target.accept(thing);
                return null;
            });
        }
    }

    private static Places.Taken area(Rect2i r) {
        return new Places.Taken(r.getX(), r.getY(), r.getWidth(), r.getHeight());
    }

    private <T> T guard(String what, Screen screen, T otherwise, Supplier<T> ask) {
        String name = what + " " + screen.getClass().getName();
        if (broken.contains(name)) return otherwise;
        try {
            return ask.get();
        } catch (RuntimeException | LinkageError e) {
            broken.add(name);
            Bridge.LOG.error("JEI could not say {}", name, e);
            return otherwise;
        }
    }
}
