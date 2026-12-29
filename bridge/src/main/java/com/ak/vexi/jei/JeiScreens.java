package com.ak.vexi.jei;

import com.ak.vexi.api.Area;
import com.ak.vexi.api.Ask;
import com.ak.vexi.api.client.Source;
import com.ak.vexi.book.Places;
import com.mojang.datafixers.util.Either;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocusFactory;
import mezz.jei.api.runtime.IClickableIngredient;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IJeiKeyMapping;
import mezz.jei.api.runtime.IRecipesGui;
import mezz.jei.api.runtime.IScreenHelper;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.function.Supplier;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/** What other mods told JEI about their screens: what stands beside them, and which of their slots take a thing from the item list. */
final class JeiScreens {
    private static final Area NOWHERE = new Area(0, 0, 0, 0);
    private final IScreenHelper screens;
    private final IIngredientManager ingredients;
    /** What failed for which screen: said once, not asked again. */
    private final Set<String> broken = new HashSet<>();

    JeiScreens(IScreenHelper screens, IIngredientManager ingredients) {
        this.screens = screens;
        this.ingredients = ingredients;
    }

    List<Area> taken(Screen screen) {
        return guard("what is beside", screen, List.of(), () -> screens.getGuiExclusionAreas(screen).map(JeiScreens::area).filter(a -> a.w() > 0 && a.h() > 0).distinct().toList());
    }

    /** The window of a screen without slots that has JEI's list beside it; not JEI's own. */
    @Nullable Area window(Screen screen) {
        if (screen.getClass().getName().startsWith("mezz.jei.")) return null;
        return guard("where the window is of", screen, null, () -> screens.getGuiProperties(screen).map(p -> new Area(p.getGuiLeft(), p.getGuiTop(), p.getGuiXSize(), p.getGuiYSize())).orElse(null));
    }

    Source.@Nullable Drops drops(Screen screen, Ask thing) {
        return guard("where to drop on", screen, null, () -> typed(thing).map(t -> drops(screen, t)).filter(d -> !d.places().isEmpty()).findFirst().orElse(null));
    }

    // ---- places that show recipes ----

    /** The place under the mouse, as a machine's arrow. JEI tells them from the window's corner. */
    private Optional<IGuiClickableArea> area(AbstractContainerScreen<?> screen, double mx, double my) {
        return screens.getGuiProperties(screen).flatMap(p -> screens.getGuiClickableArea(screen, mx - p.getGuiLeft(), my - p.getGuiTop()).findFirst());
    }

    boolean click(AbstractContainerScreen<?> screen, double mx, double my, IFocusFactory focuses, IRecipesGui gui) {
        return guard("where to click on", screen, false, () -> area(screen, mx, my).map(a -> {
            a.onClick(focuses, gui);
            return true;
        }).orElse(false));
    }

    List<Component> hint(AbstractContainerScreen<?> screen, double mx, double my) {
        return guard("what a place says on", screen, List.of(), () -> area(screen, mx, my).filter(IGuiClickableArea::isTooltipEnabled).map(a -> {
            Tip tip = new Tip();
            a.getTooltip(tip);
            List<Component> text = tip.lines.stream().flatMap(l -> l.left().stream()).map(t -> t instanceof Component c ? c : Component.literal(t.getString())).toList();
            return text.isEmpty() ? List.<Component>of(Component.translatable("vexi.recipes")) : text;
        }).orElse(List.of()));
    }

    /** What is under the mouse and no slot: a liquid in a tank, say. */
    Optional<ITypedIngredient<?>> under(Screen screen, double mx, double my) {
        return guard("what is under the mouse on", screen, Optional.empty(), () -> screens.getClickableIngredientUnderMouse(screen, mx, my).findFirst().map(IClickableIngredient::getTypedIngredient));
    }

    /** Only its text is used. */
    private static final class Tip implements ITooltipBuilder {
        final List<Either<FormattedText, TooltipComponent>> lines = new ArrayList<>();

        @Override
        public void add(FormattedText text) {
            lines.add(Either.left(text));
        }

        @Override
        public void addAll(Collection<? extends FormattedText> texts) {
            texts.forEach(this::add);
        }

        @Override
        public void add(TooltipComponent component) {
            lines.add(Either.right(component));
        }

        @Override
        public void addKeyUsageComponent(String text, IJeiKeyMapping key) {
            add(Component.translatable(text, key.getTranslatedKeyMessage()));
        }

        @Override
        public void setIngredient(ITypedIngredient<?> thing) {}

        @Override
        public void clear() {
            lines.clear();
        }

        @Override
        public void clearIngredient() {}

        @Override
        public List<Either<FormattedText, TooltipComponent>> getLines() {
            return lines;
        }

        @Override
        @SuppressWarnings("removal")
        public List<Component> toLegacyToComponents() {
            return lines.stream().flatMap(l -> l.left().stream()).map(t -> t instanceof Component c ? c : (Component) Component.literal(t.getString())).toList();
        }

        @Override
        @SuppressWarnings("removal")
        public void removeAll(List<Component> gone) {
            lines.removeIf(l -> l.left().filter(gone::contains).isPresent());
        }
    }

    boolean send(Screen screen, Ask thing) {
        return guard("a click with shift on", screen, false, () -> typed(thing).limit(1).anyMatch(t -> handlers(screen).stream().anyMatch(h -> h.quickMove(screen, t))));
    }

    /** The item, and after it the liquid in it: a slot for liquids takes that from a bucket, as the list has no liquids. */
    private Stream<ITypedIngredient<?>> typed(Ask thing) {
        Optional<? extends ITypedIngredient<?>> item = thing.stack().isEmpty() ? Optional.empty() : ingredients.createTypedIngredient(VanillaTypes.ITEM_STACK, thing.stack().copy(), false);
        Optional<? extends ITypedIngredient<?>> fluid = thing.fluid().isSame(Fluids.EMPTY) ? Optional.empty() : ingredients.createTypedIngredient(Liquids.TYPE, Liquids.theirs(new FluidStack(thing.fluid(), Liquids.BUCKET)), false);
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
        public Area area() {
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

    private static Area area(Rect2i r) {
        return new Area(r.getX(), r.getY(), r.getWidth(), r.getHeight());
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
