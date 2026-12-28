package com.ak.vexi.jei;

import com.ak.vexi.api.Area;
import com.ak.vexi.api.Ask;
import com.ak.vexi.api.client.Source;
import com.mojang.blaze3d.platform.InputConstants;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.inputs.IJeiUserInput;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.inputs.RecipeSlotUnderMouse;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.runtime.IJeiKeyMapping;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/** One recipe that is drawn by the mod it is from, with JEI's help. Their code runs here: what fails is said once and then left alone. */
final class JeiPage implements Source.Live {
    final IRecipeLayoutDrawable<?> layout;
    private final JeiSource source;
    private boolean failed;

    JeiPage(IRecipeLayoutDrawable<?> layout, JeiSource source) {
        this.layout = layout;
        this.source = source;
    }

    @Override
    public void place(int x, int y) {
        layout.setPosition(x, y);
    }

    @Override
    public void draw(GuiGraphicsExtractor g, int mx, int my) {
        layout.drawRecipe(g, mx, my);   // VEXI takes care of what goes wrong while drawing
    }

    @Override
    public List<Area> solid() {
        List<Area> all = new ArrayList<>();
        guard(() -> {
            var at = layout.getRect();
            for (IRecipeSlotView s : layout.getRecipeSlotsView().getSlotViews()) {
                if (s.isEmpty() || !(s instanceof IRecipeSlotDrawable d)) continue;
                var r = d.getAreaIncludingBackground();
                all.add(new Area(at.getX() + r.getX(), at.getY() + r.getY(), r.getWidth(), r.getHeight()));
            }
            return true;
        });
        return all;
    }

    @Override
    public void tip(GuiGraphicsExtractor g, int mx, int my) {
        layout.drawOverlays(g, mx, my);
    }

    @Override
    public @Nullable Ask under(double mx, double my) {
        return thing(mx, my).map(JeiPage::ask).orElse(null);
    }

    @Override
    public boolean look(double mx, double my, boolean uses) {
        return thing(mx, my).map(t -> source.open(t, uses)).orElse(false);
    }

    private Optional<ITypedIngredient<?>> thing(double mx, double my) {
        List<ITypedIngredient<?>> found = new ArrayList<>();
        guard(() -> {
            layout.getSlotUnderMouse(mx, my).map(RecipeSlotUnderMouse::slot).flatMap(s -> s.getDisplayedIngredient()).ifPresent(found::add);
            return true;
        });
        return found.stream().findFirst();
    }

    /** An item or a liquid; null for the other things some mods have. */
    static @Nullable Ask ask(ITypedIngredient<?> thing) {
        var item = thing.getIngredient(VanillaTypes.ITEM_STACK);
        if (item.isPresent()) return Ask.of(item.get());
        return thing.getIngredient(NeoForgeTypes.FLUID_STACK).map(Ask::of).orElse(null);
    }

    @Override
    public void tick() {
        guard(() -> {
            layout.tick();
            return true;
        });
    }

    @Override
    public boolean press(double mx, double my, InputConstants.Key key, InputWithModifiers with, boolean down) {
        // JEI calls it simulated when a button goes down, and real when it comes up; a key is real at once
        return guard(() -> layout.getInputHandler().handleInput(mx, my, new Input(key, with, down && key.getType() == InputConstants.Type.MOUSE)));
    }

    @Override
    public boolean drag(double mx, double my, InputConstants.Key button, double dx, double dy) {
        return guard(() -> layout.getInputHandler().handleMouseDragged(mx, my, button, dx, dy));
    }

    @Override
    public boolean scroll(double mx, double my, double dx, double dy) {
        return guard(() -> layout.getInputHandler().handleMouseScrolled(mx, my, dx, dy));
    }

    private boolean guard(BooleanSupplier does) {
        if (failed) return false;
        try {
            return does.getAsBoolean();
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            Bridge.LOG.error("A recipe of {} failed", layout.getRecipeCategory().getRecipeType().getUid(), e);
            return false;
        }
    }

    private record Input(InputConstants.Key key, InputWithModifiers with, boolean isSimulate) implements IJeiUserInput {
        @Override
        public InputConstants.Key getKey() {
            return key;
        }

        @Override
        public int getModifiers() {
            return with.modifiers();
        }

        @Override
        public InputWithModifiers getInputWithModifiers() {
            return with;
        }

        @Override
        public boolean is(KeyMapping mapping) {
            return mapping.isActiveAndMatches(key);
        }

        @Override
        public boolean is(IJeiKeyMapping mapping) {
            return mapping.isActiveAndMatches(key);
        }
    }
}
