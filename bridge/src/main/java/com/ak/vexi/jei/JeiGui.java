package com.ak.vexi.jei;

import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.buttons.ButtonSnapshot;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import com.ak.vexi.api.Area;
import com.ak.vexi.api.Ask;
import com.ak.vexi.api.client.Vexi;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGuiProperties;
import mezz.jei.api.gui.handlers.IScreenHandler;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.registration.IRuntimeRegistration;
import mezz.jei.api.runtime.IBookmarkOverlay;
import mezz.jei.api.runtime.IIngredientFilter;
import mezz.jei.api.runtime.IIngredientListOverlay;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidInstance;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/** VEXI in the places of JEI's own screens: a mod that asks JEI to show recipes, for the thing under the mouse or for what is typed in the search box gets VEXI's. */
final class JeiGui implements IRecipesGui, IIngredientFilter {
    /** JEI's own arrows and buttons are not there. */
    private static final ButtonSnapshot NO_BUTTON = new ButtonSnapshot(ScreenRectangle.empty(), false, false);
    private final JeiSource source;
    private final IIngredientManager ingredients;

    private JeiGui(JeiSource source, IIngredientManager ingredients) {
        this.source = source;
        this.ingredients = ingredients;
    }

    static JeiGui into(IRuntimeRegistration to, JeiSource source) {
        JeiGui gui = new JeiGui(source, to.getIngredientManager());
        to.setRecipesGui(gui);
        to.setIngredientListOverlay(gui.new Overlay());
        to.setIngredientFilter(gui);
        to.setBookmarkOverlay(new IBookmarkOverlay() {   // VEXI's favourites are a part of its list
            @Override
            public Optional<ITypedIngredient<?>> getIngredientUnderMouse() {
                return Optional.empty();
            }

            @Override
            public <T> @Nullable T getIngredientUnderMouse(IIngredientType<T> type) {
                return null;
            }

            @Override
            public boolean isListDisplayed() {
                return false;
            }

            @Override
            public boolean hasRoom() {
                return false;
            }

            @Override
            public ScreenRectangle getBounds() {
                return ScreenRectangle.empty();
            }

            @Override
            public ScreenRectangle getGridBounds() {
                return ScreenRectangle.empty();
            }

            @Override
            public int getPageIndex() {
                return 0;
            }

            @Override
            public int getPageCount() {
                return 1;
            }

            @Override
            public ButtonSnapshot getNextButton() {
                return NO_BUTTON;
            }

            @Override
            public ButtonSnapshot getBackButton() {
                return NO_BUTTON;
            }
        });
        return gui;
    }

    // ---- the recipe window ----

    @Override
    public void show(List<IFocus<?>> focuses) {
        if (!focuses.isEmpty()) source.open(focuses.getFirst());
    }

    @Override
    public void showTypes(List<IRecipeType<?>> types) {
        source.open(types);
    }

    @Override
    public <T> void showRecipes(IRecipeCategory<T> category, List<T> recipes, List<IFocus<?>> focuses) {
        source.open(category, recipes, focuses);
    }

    /** In the recipe window. */
    @Override
    public <T> Optional<T> getIngredientUnderMouse(IIngredientType<T> type) {
        return Optional.ofNullable(as(Vexi.underInWindow(), type));
    }

    @Override
    public Optional<Screen> getParentScreen() {
        return Optional.ofNullable(Vexi.behind());
    }

    @Override
    public boolean isOpen() {
        return Vexi.behind() != null;
    }

    // VEXI's window has no pages of JEI's to tell of

    @Override
    public List<IFocus<?>> getFocuses() {
        return List.of();
    }

    @Override
    public List<IRecipeCategory<?>> getRecipeCategories() {
        return List.of();
    }

    @Override
    public Optional<IRecipeCategory<?>> getSelectedRecipeCategory() {
        return Optional.empty();
    }

    @Override
    public boolean setRecipeCategory(IRecipeType<?> type) {
        return false;
    }

    @Override
    public int getPageIndex() {
        return 0;
    }

    @Override
    public int getPageCount() {
        return 1;
    }

    @Override
    public List<IRecipeLayoutDrawable<?>> getVisibleRecipeLayouts() {
        return List.of();
    }

    /** The item list. A class of its own, as JEI has a method for the thing under the mouse twice, with different answers. */
    private final class Overlay implements IIngredientListOverlay {
        @Override
        public Optional<ITypedIngredient<?>> getIngredientUnderMouse() {
            Ask ask = Vexi.underInList();
            return ask == null || ask.isEmpty() ? Optional.empty() : typed(ingredients, ask);
        }

        @Override
        public <T> @Nullable T getIngredientUnderMouse(IIngredientType<T> type) {
            return as(Vexi.underInList(), type);
        }

        @Override
        public boolean isListDisplayed() {
            return Vexi.isListed();
        }

        @Override
        public boolean hasKeyboardFocus() {
            return Vexi.isTyping();
        }

        @Override
        public boolean hasRoom() {
            return Vexi.isListed();
        }

        @Override
        public ScreenRectangle getBounds() {
            return ScreenRectangle.empty();
        }

        @Override
        public ScreenRectangle getGridBounds() {
            return ScreenRectangle.empty();
        }

        @Override
        public int getPageIndex() {
            return 0;
        }

        @Override
        public int getPageCount() {
            return 1;
        }

        @Override
        public ButtonSnapshot getNextButton() {
            return NO_BUTTON;
        }

        @Override
        public ButtonSnapshot getBackButton() {
            return NO_BUTTON;
        }

        @Override
        public <T> List<T> getVisibleIngredients(IIngredientType<T> type) {
            return Vexi.visible().stream().flatMap(s -> type.castIngredient(s).stream()).toList();
        }
    }

    // ---- the search box ----

    @Override
    public void setFilterText(String text) {
        Vexi.search(text);
    }

    @Override
    public String getFilterText() {
        return Vexi.search();
    }

    @Override
    public <T> List<T> getFilteredIngredients(IIngredientType<T> type) {
        if (type.equals(VanillaTypes.ITEM_STACK)) return Vexi.found().stream().flatMap(s -> type.castIngredient(s).stream()).toList();
        return Vexi.search().isBlank() ? List.copyOf(ingredients.getAllIngredients(type)) : List.of();   // the list has only items
    }

    // ---- both ----

    static <T> @Nullable T as(@Nullable Ask ask, IIngredientType<T> type) {
        if (ask == null || ask.isEmpty()) return null;
        if (type.equals(NeoForgeTypes.FLUID_STACK)) return ask.fluid() == Fluids.EMPTY ? null : type.getCastIngredient(new FluidStack(ask.fluid(), FluidInstance.BUCKET_VOLUME));
        return ask.stack().isEmpty() ? null : type.getCastIngredient(ask.stack());
    }

    private static Optional<ITypedIngredient<?>> typed(IIngredientManager all, Ask ask) {
        if (ask.stuff() != null) return Optional.empty();   // JEI does not know it
        return (ask.stack().isEmpty() ? all.createTypedIngredient(NeoForgeTypes.FLUID_STACK, new FluidStack(ask.fluid(), FluidInstance.BUCKET_VOLUME), false) : all.createTypedIngredient(VanillaTypes.ITEM_STACK, ask.stack().copy(), false)).map(t -> t);
    }

    /** Where the window of a screen with slots is: other mods' places are told from its corner. */
    static final class Window implements IScreenHandler<AbstractContainerScreen<?>> {
        private record Area(Class<? extends Screen> screenClass, int guiLeft, int guiTop, int guiXSize, int guiYSize, int screenWidth, int screenHeight) implements IGuiProperties {}

        @Override
        public @Nullable IGuiProperties apply(AbstractContainerScreen<?> s) {
            int x = Math.max(0, s.getLeftPos()), y = Math.max(0, s.getTopPos()), w = s.getLeftPos() + s.getImageWidth() - x, h = s.getTopPos() + s.getImageHeight() - y;
            return s.width <= 0 || s.height <= 0 || w <= 0 || h <= 0 ? null : new Area(s.getClass(), x, y, w, h, s.width, s.height);
        }
    }
}
