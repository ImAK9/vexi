package mezz.jei.fabric.platform;

import mezz.jei.common.platform.IPlatformFluidHelperInternal;
import mezz.jei.common.platform.IPlatformHelper;
import mezz.jei.common.util.function.LazySupplier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.crafting.FireworkStarFadeRecipe;
import net.minecraft.world.item.crafting.FireworkStarRecipe;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.function.Supplier;

/** JEI's own, changed for VEXI: only the helpers for recipes and for settings are others. */
public class PlatformHelper implements IPlatformHelper {
	private final Supplier<ItemStackHelper> itemStackHelper = new LazySupplier<>(ItemStackHelper::new);
	private final Supplier<FluidHelper> fluidHelper = new LazySupplier<>(FluidHelper::new);
	private final Supplier<RenderHelper> renderHelper = new LazySupplier<>(RenderHelper::new);
	private final Supplier<RecipeHelper> recipeHelper = new LazySupplier<>(KnownDyes::new);
	private final Supplier<BrewingHelper> brewingHelper = new LazySupplier<>(BrewingHelper::new);
	private final Supplier<ConfigHelper> configHelper = new LazySupplier<>(NoSettings::new);
	private final Supplier<InputHelper> inputHelper = new LazySupplier<>(InputHelper::new);
	private final Supplier<ScreenHelper> screenHelper = new LazySupplier<>(ScreenHelper::new);
	private final Supplier<IngredientHelper> ingredientHelper = new LazySupplier<>(IngredientHelper::new);
	private final Supplier<ModHelper> modHelper = new LazySupplier<>(ModHelper::new);
	private final Supplier<WorldHelper> worldHelper = new LazySupplier<>(WorldHelper::new);

	@Override
	public ItemStackHelper getItemStackHelper() {
		return itemStackHelper.get();
	}

	@Override
	public IPlatformFluidHelperInternal<?> getFluidHelper() {
		return fluidHelper.get();
	}

	@Override
	public RenderHelper getRenderHelper() {
		return renderHelper.get();
	}

	@Override
	public RecipeHelper getRecipeHelper() {
		return recipeHelper.get();
	}

	@Override
	public BrewingHelper getBrewingHelper() {
		return brewingHelper.get();
	}

	@Override
	public ConfigHelper getConfigHelper() {
		return configHelper.get();
	}

	@Override
	public InputHelper getInputHelper() {
		return inputHelper.get();
	}

	@Override
	public ScreenHelper getScreenHelper() {
		return screenHelper.get();
	}

	@Override
	public IngredientHelper getIngredientHelper() {
		return ingredientHelper.get();
	}

	@Override
	public ModHelper getModHelper() {
		return modHelper.get();
	}

	@Override
	public WorldHelper getWorldHelper() {
		return worldHelper.get();
	}

	/** JEI searches all items of the game for dyes each time it looks at a firework star. They never change, so once is enough. */
	private static final class KnownDyes extends RecipeHelper {
		private FireworkStarRecipeData star;
		private FireworkStarFadeRecipeData fade;

		@Override
		public FireworkStarRecipeData getFireworkStarRecipeData(FireworkStarRecipe recipe) {
			if (star == null) star = super.getFireworkStarRecipeData(recipe);
			return star;
		}

		@Override
		public FireworkStarFadeRecipeData getFireworkStarFadeRecipeData(FireworkStarFadeRecipe recipe) {
			if (fade == null) fade = super.getFireworkStarFadeRecipeData(recipe);
			return fade;
		}
	}

	/** JEI's settings screen is not there. */
	private static final class NoSettings extends ConfigHelper {
		@Override
		public Optional<Screen> getConfigScreen(String mod, @Nullable Screen parent) {
			return mod.equals("jei") ? Optional.empty() : super.getConfigScreen(mod, parent);
		}
	}
}
