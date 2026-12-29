package com.ak.vexi.jei;

import com.ak.vexi.api.client.Filler;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.mojang.datafixers.util.Either;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferContext;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferListener;
import mezz.jei.api.recipe.transfer.IRecipeTransferManager;
import mezz.jei.api.recipe.transfer.RecipeTransferResult;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IJeiKeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import java.util.WeakHashMap;

/** The + other mods gave JEI for their machines and storage, as VEXI's. Their code does the work, asked the way JEI asks it. */
final class JeiPlus {
    /** Those that failed: said once, not asked again. Each by itself, as JEI puts most mods' into the same class of its own. */
    private static final Set<Object> BROKEN = Collections.newSetFromMap(new WeakHashMap<>());
    /** JEI counts its own from 1 up, and the server's answer finds its recipe by this. */
    private static int next = -1;

    private JeiPlus() {}

    /** recipe: one of the category's, or, for a handler that takes any recipe, whatever there is. slots: where the marks go too. */
    @SuppressWarnings("unchecked")
    static <R, C extends AbstractContainerMenu> Filler.@Nullable Offer offer(IRecipeTransferManager transfers, IRecipeCategory<R> category, Object recipe, IRecipeSlotsView slots, AbstractContainerScreen<C> screen, Player player) {
        IRecipeTransferHandler<C, R> handler = transfers.getRecipeTransferHandler(screen.getMenu(), category).orElse(null);
        if (handler == null || BROKEN.contains(handler)) return null;
        List<IRecipeTransferListener> listeners = transfers.getRecipeTransferListeners();
        RecipeType<R> type = category.getRecipeType();
        R what = (R) recipe;
        try {
            IRecipeTransferError error = handler.transferRecipe(new Transfer<>(next(), what, type, screen, slots, player, false, listeners), false);
            if (error != null && error.getType() == IRecipeTransferError.Type.INTERNAL) return null;
            boolean can = error == null || error.getType().allowsTransfer;
            List<Component> says = error == null ? List.of() : lines(error);
            Component first = says.isEmpty() ? Component.translatable("vexi.put_in") : says.get(0);
            Filler.Own own = error == null ? null : new Filler.Own(says.stream().skip(1).toList(), can ? tint(error.getButtonHighlightColor()) : 0, (g, mx, my, x, y) -> error.showError(g, mx, my, slots, x, y));
            return new Filler.Offer(can, first, all -> {
                var transfer = new Transfer<>(next(), what, type, screen, slots, player, all, listeners);
                for (IRecipeTransferListener l : listeners) guard(l, () -> l.beforeRecipeTransfer(transfer));
                guard(handler, () -> handler.transferRecipe(transfer, true));
            }, null, own);
        } catch (RuntimeException | LinkageError e) {
            failed(handler, e);
            return null;
        }
    }

    private static int next() {
        if (next == Integer.MIN_VALUE) next = -1;
        return next--;
    }

    /** JEI has its own colour in place of the usual. */
    private static int tint(int colour) {
        return colour == IRecipeTransferError.DEFAULT_BUTTON_HIGHLIGHT_COLOR ? 0x80FFA500 : colour;
    }

    private static void guard(Object who, Runnable does) {
        try {
            does.run();
        } catch (RuntimeException | LinkageError e) {
            failed(who, e);
        }
    }

    private static void failed(Object who, Throwable e) {
        if (BROKEN.add(who)) Bridge.LOG.error("The + of {} failed", who instanceof IRecipeTransferHandler<?, ?> h ? h.getContainerClass().getName() : who.getClass().getName(), e);
    }

    private static List<Component> lines(IRecipeTransferError error) {
        Tip tip = new Tip(new ArrayList<>());
        error.getTooltip(tip);
        return tip.lines.stream().flatMap(l -> l.left().stream()).map(t -> t instanceof Component c ? c : (Component) Component.literal(t.getString())).toList();
    }

    /** What a mod writes into JEI's tooltip. */
    private record Tip(List<Either<FormattedText, TooltipComponent>> lines) implements ITooltipBuilder {
        @Override
        public void add(FormattedText text) {
            lines.add(Either.left(text));
        }

        @Override
        public void addAll(Collection<? extends FormattedText> texts) {
            texts.forEach(this::add);
        }

        @Override
        public void add(TooltipComponent picture) {
            lines.add(Either.right(picture));
        }

        @Override
        public void addKeyUsageComponent(String key, IJeiKeyMapping mapping) {
            add(Component.translatable(key, mapping.getTranslatedKeyMessage()));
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

    /** One recipe on its way into one menu. */
    private record Transfer<R, C extends AbstractContainerMenu>(int getTransferId, R getRecipe, RecipeType<R> getRecipeType, AbstractContainerScreen<C> getScreen, IRecipeSlotsView getRecipeSlots,
                                                                Player getPlayer, boolean isMaxTransfer, List<IRecipeTransferListener> listeners) implements IRecipeTransferContext<R, C> {
        @Override
        public C getContainer() {
            return getScreen.getMenu();
        }

        @Override
        public void completeRecipeTransfer(RecipeTransferResult result) {
            for (IRecipeTransferListener l : listeners) guard(l, () -> l.afterRecipeTransfer(this, result));
        }
    }

    // ---- JEI's slots where VEXI's page has them ----

    /** The same slots, but what marks one marks VEXI's slot with the same thing in it. */
    static IRecipeSlotsView on(IRecipeSlotsView view, Page page) {
        boolean[] used = new boolean[page.slots().size()];
        List<IRecipeSlotView> all = new ArrayList<>();
        for (IRecipeSlotView s : view.getSlotViews()) {
            Slot at = null;
            for (int i = 0; i < used.length && at == null && !s.isEmpty(); i++) if (!used[i] && same(s, page.slots().get(i))) {
                used[i] = true;
                at = page.slots().get(i);
            }
            all.add(new Placed(s, at));
        }
        List<IRecipeSlotView> fixed = List.copyOf(all);
        return () -> fixed;
    }

    private static boolean same(IRecipeSlotView theirs, Slot ours) {
        if ((theirs.getRole() == RecipeIngredientRole.OUTPUT) != (ours.role() == Slot.Role.OUT)) return false;
        if (!ours.fluid().isEmpty()) return theirs.getIngredients(Liquids.TYPE).anyMatch(f -> Liquids.ours(f).getFluid() == ours.fluid().getFluid());
        ItemStack first = theirs.getItemStacks().filter(s -> !s.isEmpty()).findFirst().orElse(ItemStack.EMPTY);
        return !first.isEmpty() && ours.items().stream().anyMatch(s -> s.is(first.getItem()));
    }

    private record Placed(IRecipeSlotView view, @Nullable Slot at) implements IRecipeSlotView {
        @Override
        public Stream<ITypedIngredient<?>> getAllIngredients() {
            return view.getAllIngredients();
        }

        @Override
        public List<@Nullable ITypedIngredient<?>> getAllIngredientsList() {
            return view.getAllIngredientsList();
        }

        @Override
        public Optional<ITypedIngredient<?>> getDisplayedIngredient() {
            return view.getDisplayedIngredient();
        }

        @Override
        public Stream<ITypedIngredient<?>> getDisplayedIngredients() {
            return view.getDisplayedIngredients();
        }

        @Override
        public Optional<TagKey<?>> getTagKey() {
            return view.getTagKey();
        }

        @Override
        public RecipeIngredientRole getRole() {
            return view.getRole();
        }

        @Override
        public Optional<String> getSlotName() {
            return view.getSlotName();
        }

        @Override
        public void drawHighlight(GuiGraphics g, int colour) {
            mark(g, at, colour);
        }
    }

    /** VEXI's own page as JEI's slots, for a mod that takes any recipe: Industry's pages for JEI also list the steam a machine runs on. */
    static IRecipeSlotsView of(Page page, IIngredientManager ingredients) {
        List<IRecipeSlotView> all = new ArrayList<>();
        for (Slot s : page.slots()) {
            List<ITypedIngredient<?>> things = new ArrayList<>();
            if (!s.fluid().isEmpty()) ingredients.createTypedIngredient(Liquids.TYPE, Liquids.theirs(s.fluid()), false).ifPresent(things::add);
            else for (ItemStack i : s.items()) ingredients.createTypedIngredient(VanillaTypes.ITEM_STACK, i, false).ifPresent(things::add);
            all.add(new Own(things, switch (s.role()) {
                case IN -> RecipeIngredientRole.INPUT;
                case KEPT -> RecipeIngredientRole.CATALYST;
                case OUT -> RecipeIngredientRole.OUTPUT;
                case SHOWN -> RecipeIngredientRole.RENDER_ONLY;
            }, s));
        }
        List<IRecipeSlotView> fixed = List.copyOf(all);
        return () -> fixed;
    }

    private record Own(List<ITypedIngredient<?>> things, RecipeIngredientRole getRole, Slot at) implements IRecipeSlotView {
        @Override
        public Stream<ITypedIngredient<?>> getAllIngredients() {
            return things.stream();
        }

        @Override
        public List<@Nullable ITypedIngredient<?>> getAllIngredientsList() {
            return List.copyOf(things);
        }

        @Override
        public Optional<ITypedIngredient<?>> getDisplayedIngredient() {
            return things.stream().findFirst();
        }

        @Override
        public Stream<ITypedIngredient<?>> getDisplayedIngredients() {
            return things.stream();
        }

        @Override
        public Optional<TagKey<?>> getTagKey() {
            return Optional.empty();
        }

        @Override
        public Optional<String> getSlotName() {
            return Optional.empty();
        }

        @Override
        public void drawHighlight(GuiGraphics g, int colour) {
            mark(g, at, colour);
        }
    }

    private static void mark(GuiGraphics g, @Nullable Slot at, int colour) {
        if (at != null) g.fill(at.x() + 1, at.y() + 1, at.x() + at.size() - 1, at.y() + at.size() - 1, colour);
    }
}
