package mezz.jei.library.plugins.vanilla.crafting;

import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.advanced.ISimpleRecipeManagerPlugin;
import mezz.jei.common.platform.IPlatformRecipeHelper;
import mezz.jei.common.platform.Services;
import mezz.jei.library.focus.Focus;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.FireworkStarFadeRecipe;
import net.minecraft.world.item.crafting.FireworkStarRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * JEI's own, changed for VEXI. For every item someone looks up JEI searches all items of the game for dyes, several times.
 * In a big pack that was nearly all the time a look took, so what has nothing to do with firework stars is sent away first.
 */
public final class FireworkStarRecipeManagerPlugin implements ISimpleRecipeManagerPlugin<RecipeHolder<CraftingRecipe>> {
	private final List<RecipeHolder<CraftingRecipe>> recipes;
	private final List<RecipeHolder<CraftingRecipe>> sampleRecipes;
	private final FireworkStarRecipeCategoryExtension extension;
	private final Set<Item> inputs = new HashSet<>();
	private final Set<Item> outputs = new HashSet<>();

	public FireworkStarRecipeManagerPlugin(RecipeManager recipes, FireworkStarRecipeCategoryExtension extension) {
		this.extension = extension;
		this.recipes = recipes.getAllRecipesFor(RecipeType.CRAFTING).stream()
			.filter(holder -> holder.value() instanceof FireworkStarRecipe || holder.value() instanceof FireworkStarFadeRecipe)
			.filter(extension::isHandled)
			.toList();
		this.sampleRecipes = this.recipes.stream()
			.flatMap(recipe -> extension.createSampleRecipes(recipe).stream())
			.toList();
		IPlatformRecipeHelper helper = Services.PLATFORM.getRecipeHelper();
		for (RecipeHolder<CraftingRecipe> holder : this.recipes) {
			if (holder.value() instanceof FireworkStarRecipe star) {
				var data = helper.getFireworkStarRecipeData(star);
				data.shapes().values().forEach(this::addInputs);
				addInputs(data.trail());
				addInputs(data.twinkle());
				addInputs(data.fuel());
				addInputs(data.dye());
				outputs.add(data.result().getItem());
			} else if (holder.value() instanceof FireworkStarFadeRecipe fade) {
				var data = helper.getFireworkStarFadeRecipeData(fade);
				addInputs(data.target());
				addInputs(data.dye());
				outputs.add(data.result().getItem());
			}
		}
	}

	private void addInputs(Ingredient ingredient) {
		for (ItemStack stack : ingredient.getItems()) {
			inputs.add(stack.getItem());
		}
	}

	private static boolean isOne(Set<Item> items, ITypedIngredient<?> ingredient) {
		return ingredient.getItemStack().filter(stack -> items.contains(stack.getItem())).isPresent();
	}

	@Override
	public boolean isHandledInput(ITypedIngredient<?> input) {
		return !getRecipesForInput(input).isEmpty();
	}

	@Override
	public boolean isHandledOutput(ITypedIngredient<?> output) {
		return !getRecipesForOutput(output).isEmpty();
	}

	@Override
	public List<RecipeHolder<CraftingRecipe>> getRecipesForInput(ITypedIngredient<?> input) {
		if (!isOne(inputs, input)) {
			return List.of();
		}
		Focus<?> focus = new Focus<>(RecipeIngredientRole.INPUT, input);
		return sampleRecipes.stream()
			.filter(recipe -> !extension.getRepresentativeRecipes(recipe, focus).isEmpty())
			.toList();
	}

	@Override
	public List<RecipeHolder<CraftingRecipe>> getRecipesForOutput(ITypedIngredient<?> output) {
		if (!isOne(outputs, output)) {
			return List.of();
		}
		Focus<?> focus = new Focus<>(RecipeIngredientRole.OUTPUT, output);
		return recipes.stream()
			.filter(recipe -> extension.getRecipe(recipe, focus).isPresent())
			.toList();
	}

	@Override
	public List<RecipeHolder<CraftingRecipe>> getAllRecipes() {
		return sampleRecipes;
	}
}
