package mezz.jei.forge.platform;

import mezz.jei.common.platform.IPlatformFluidHelperInternal;
import mezz.jei.common.platform.IPlatformHelper;
import mezz.jei.common.platform.IPlatformRegistry;
import mezz.jei.common.util.function.LazySupplier;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.FireworkStarFadeRecipe;
import net.minecraft.world.item.crafting.FireworkStarRecipe;

import java.util.function.Supplier;

/** JEI's own, changed for VEXI: only the helper for recipes is another one. */
public class PlatformHelper implements IPlatformHelper {
	private final Supplier<ItemStackHelper> itemStackHelper = new LazySupplier<>(ItemStackHelper::new);
	private final Supplier<FluidHelper> fluidHelper = new LazySupplier<>(FluidHelper::new);
	private final Supplier<RenderHelper> renderHelper = new LazySupplier<>(RenderHelper::new);
	private final Supplier<RecipeHelper> recipeHelper = new LazySupplier<>(KnownDyes::new);
	private final Supplier<BrewingHelper> brewingHelper = new LazySupplier<>(BrewingHelper::new);
	private final Supplier<ConfigHelper> configHelper = new LazySupplier<>(ConfigHelper::new);
	private final Supplier<InputHelper> inputHelper = new LazySupplier<>(InputHelper::new);
	private final Supplier<ScreenHelper> screenHelper = new LazySupplier<>(ScreenHelper::new);
	private final Supplier<IngredientHelper> ingredientHelper = new LazySupplier<>(IngredientHelper::new);
	private final Supplier<ModHelper> modHelper = new LazySupplier<>(ModHelper::new);
	private final Supplier<ServerHelper> serverHelper = new LazySupplier<>(ServerHelper::new);

	@Override
	public <T> IPlatformRegistry<T> getRegistry(ResourceKey<? extends Registry<T>> key) {
		return RegistryWrapper.getRegistry(key);
	}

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
	public ServerHelper getServerHelper() {
		return serverHelper.get();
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
}
