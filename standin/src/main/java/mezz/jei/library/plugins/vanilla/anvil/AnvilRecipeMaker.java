package mezz.jei.library.plugins.vanilla.anvil;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.advanced.ISimpleRecipeManagerPlugin;
import mezz.jei.api.recipe.vanilla.IJeiAnvilRecipe;
import mezz.jei.api.recipe.vanilla.IVanillaRecipeFactory;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.common.platform.IPlatformItemStackHelper;
import mezz.jei.common.platform.Services;
import mezz.jei.common.util.ErrorUtil;
import mezz.jei.common.util.RegistryUtil;
import mezz.jei.library.util.ResourceLocationUtil;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.enchantment.Repairable;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * JEI's own, changed for VEXI. In a big pack the anvil has 60,000 recipes, and trying every item with every book was most of the time JEI took to start.
 * So nothing is worked out while a world is joined: {@link Asked} finds the recipes of one item or book when someone looks it up.
 * The class and {@link EnchantmentData} keep their names, as Apothic Enchanting puts its own highest levels in here.
 */
public final class AnvilRecipeMaker {
	private static final Logger LOGGER = LogManager.getLogger();
	private static final ItemStack ENCHANTED_BOOK = new ItemStack(Items.ENCHANTED_BOOK);

	private final IVanillaRecipeFactory vanillaRecipeFactory;
	private final IIngredientManager ingredientManager;
	private final IIngredientHelper<ItemStack> ingredientHelper;
	private final IPlatformItemStackHelper itemStackHelper;
	private final ContextMap contextMap;
	private final AnvilMenu anvilMenu;

	public static List<IJeiAnvilRecipe> getAnvilRecipes(IVanillaRecipeFactory vanillaRecipeFactory, IIngredientManager ingredientManager, ContextMap contextMap) {
		return List.of();
	}

	public static List<IJeiAnvilRecipe> getAnvilRecipes(IVanillaRecipeFactory vanillaRecipeFactory, IIngredientManager ingredientManager, ContextMap contextMap, AnvilMenu anvilMenu) {
		AnvilRecipeMaker anvilRecipeMaker = new AnvilRecipeMaker(vanillaRecipeFactory, ingredientManager, contextMap, anvilMenu);
		return anvilRecipeMaker.getAnvilRecipes();
	}

	/** The same recipes, each when it is asked for. */
	public static ISimpleRecipeManagerPlugin<IJeiAnvilRecipe> asked(IVanillaRecipeFactory vanillaRecipeFactory, IIngredientManager ingredientManager, ContextMap contextMap, Supplier<AnvilMenu> anvilMenu) {
		return new Asked(vanillaRecipeFactory, ingredientManager, contextMap, anvilMenu);
	}

	private static final class Asked implements ISimpleRecipeManagerPlugin<IJeiAnvilRecipe> {
		private static final int KEEP = 16;
		private final Supplier<AnvilRecipeMaker> maker;
		private final IIngredientHelper<ItemStack> helper;
		private @Nullable Known known;
		/** JEI asks the same several times in a row. */
		private final Map<Object, List<IJeiAnvilRecipe>> last = new LinkedHashMap<>(KEEP, 0.75F, true) {
			@Override
			protected boolean removeEldestEntry(Map.Entry<Object, List<IJeiAnvilRecipe>> eldest) {
				return size() > KEEP;
			}
		};

		/** What there is to put in an anvil, found at the first look: quick, as nothing is tried yet. */
		private record Known(
			List<IJeiAnvilRecipe> repairs,
			Map<Object, List<IJeiAnvilRecipe>> repairsOf,
			Map<Object, List<IJeiAnvilRecipe>> repairsTo,
			List<ItemStack> items,
			Map<Object, List<ItemStack>> itemsByUid,
			Map<Item, List<ItemStack>> itemsByItem,
			List<EnchantmentData> enchantments,
			Map<Object, List<EnchantmentData>> books
		) {}

		private Asked(IVanillaRecipeFactory vanillaRecipeFactory, IIngredientManager ingredientManager, ContextMap contextMap, Supplier<AnvilMenu> anvilMenu) {
			this.maker = () -> new AnvilRecipeMaker(vanillaRecipeFactory, ingredientManager, contextMap, anvilMenu.get());
			this.helper = ingredientManager.getIngredientHelper(VanillaTypes.ITEM_STACK);
		}

		private Known known(AnvilRecipeMaker maker) {
			if (known == null) {
				// some mods list a tool twice, empty and charged: one for the anvil
				Map<Object, ItemStack> once = new LinkedHashMap<>();
				maker.ingredientManager.getAllItemStacks().stream().filter(ItemStack::isEnchantable).forEach(i -> once.putIfAbsent(uid(i), i));
				List<ItemStack> items = List.copyOf(once.values());
				List<IJeiAnvilRecipe> repairs = maker.getRepairRecipes().toList();
				List<EnchantmentData> enchantments = enchantments();
				known = new Known(
					repairs,
					byUid(repairs, r -> Stream.concat(r.getLeftInputs().stream(), r.getRightInputs().stream())),
					byUid(repairs, r -> r.getOutputs().stream()),
					items,
					byUid(items, Stream::of),
					items.stream().collect(Collectors.groupingBy(ItemStack::getItem)),
					enchantments,
					byUid(enchantments, e -> e.getEnchantedBooks().stream())
				);
			}
			return known;
		}

		private Object uid(ItemStack stack) {
			return helper.getUid(stack, UidContext.Recipe);
		}

		private <T> Map<Object, List<T>> byUid(List<T> all, Function<T, Stream<ItemStack>> stacks) {
			Map<Object, List<T>> map = new HashMap<>();
			for (T t : all) {
				stacks.apply(t).map(this::uid).distinct().forEach(uid -> map.computeIfAbsent(uid, k -> new ArrayList<>()).add(t));
			}
			return map;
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
		public List<IJeiAnvilRecipe> getRecipesForInput(ITypedIngredient<?> input) {
			return find(input, true);
		}

		@Override
		public List<IJeiAnvilRecipe> getRecipesForOutput(ITypedIngredient<?> output) {
			return find(output, false);
		}

		private List<IJeiAnvilRecipe> find(ITypedIngredient<?> of, boolean uses) {
			ItemStack stack = of.getItemStack().orElse(ItemStack.EMPTY);
			if (stack.isEmpty()) return List.of();
			Object uid = uid(stack);
			Object key = List.of(uses, uid);
			List<IJeiAnvilRecipe> all = last.get(key);
			if (all == null) {
				all = uses ? uses(uid) : makes(uid, stack);
				last.put(key, all);
			}
			return all;
		}

		private List<IJeiAnvilRecipe> uses(Object uid) {
			AnvilRecipeMaker maker = this.maker.get();
			Known known = known(maker);
			List<ItemStack> as = known.itemsByUid.getOrDefault(uid, List.of());
			List<EnchantmentData> books = known.books.getOrDefault(uid, List.of());
			return Stream.of(
					known.repairsOf.getOrDefault(uid, List.<IJeiAnvilRecipe>of()).stream(),
					as.stream().flatMap(i -> maker.getBookEnchantmentRecipes(known.enchantments, i)),
					books.isEmpty() ? Stream.<IJeiAnvilRecipe>empty() : known.items.stream().filter(i -> !as.contains(i)).flatMap(i -> maker.getBookEnchantmentRecipes(books, i))
				)
				.flatMap(r -> r)
				.toList();
		}

		private List<IJeiAnvilRecipe> makes(Object uid, ItemStack stack) {
			AnvilRecipeMaker maker = this.maker.get();
			Known known = known(maker);
			List<ItemStack> items = known.itemsByItem.getOrDefault(stack.getItem(), List.of());
			List<EnchantmentData> enchantments = known.enchantments;
			if (stack.is(Items.ENCHANTED_BOOK)) {
				// a pack can let books be joined, hundreds of them, each with all others: only those that hold nothing else can become this one
				Set<Holder<Enchantment>> in = EnchantmentHelper.getEnchantmentsForCrafting(stack).keySet();
				items = items.stream().filter(i -> in.containsAll(EnchantmentHelper.getEnchantmentsForCrafting(i).keySet())).toList();
				enchantments = enchantments.stream().filter(e -> in.contains(e.enchantment)).toList();
			}
			List<EnchantmentData> with = enchantments;
			return Stream.concat(
					known.repairsTo.getOrDefault(uid, List.<IJeiAnvilRecipe>of()).stream(),
					items.stream()
						.flatMap(i -> maker.getBookEnchantmentRecipes(with, i))
						.filter(r -> r.getOutputs().stream().anyMatch(s -> uid(s).equals(uid)))
				)
				.toList();
		}

		/** For who asks the anvil itself: every repair, and every enchantment once, on the first item that takes it. All of them would be too many to look through. */
		@Override
		public List<IJeiAnvilRecipe> getAllRecipes() {
			return last.computeIfAbsent("all", k -> {
				AnvilRecipeMaker maker = this.maker.get();
				Known known = known(maker);
				return Stream.concat(known.repairs.stream(), known.enchantments.stream().flatMap(e -> known.items.stream().flatMap(i -> maker.getBookEnchantmentRecipes(List.of(e), i)).limit(1))).toList();
			});
		}
	}

	private AnvilRecipeMaker(
		IVanillaRecipeFactory vanillaRecipeFactory,
		IIngredientManager ingredientManager,
		ContextMap contextMap,
		AnvilMenu anvilMenu
	) {
		this.vanillaRecipeFactory = vanillaRecipeFactory;
		this.ingredientManager = ingredientManager;
		this.ingredientHelper = ingredientManager.getIngredientHelper(VanillaTypes.ITEM_STACK);
		this.itemStackHelper = Services.PLATFORM.getItemStackHelper();
		this.contextMap = contextMap;
		this.anvilMenu = anvilMenu;
	}

	public List<IJeiAnvilRecipe> getAnvilRecipes() {
		return Stream.concat(
				getRepairRecipes(),
				getBookEnchantmentRecipes()
			)
			.toList();
	}

	private static final class EnchantmentData {
		private final Holder<Enchantment> enchantment;
		@Unmodifiable
		private final List<ItemStack> enchantedBooks;

		private EnchantmentData(Holder<Enchantment> enchantment) {
			this.enchantment = enchantment;
			this.enchantedBooks = getEnchantedBooks(enchantment);
		}

		@Unmodifiable
		public List<ItemStack> getEnchantedBooks() {
			return enchantedBooks;
		}

		private boolean canEnchant(IPlatformItemStackHelper itemStackHelper, ItemStack ingredient) {
			try {
				return itemStackHelper.canEnchant(enchantment, ingredient);
			} catch (RuntimeException e) {
				String stackInfo = ErrorUtil.getItemStackInfo(ingredient);
				LOGGER.error("Failed to check if ingredient can be enchanted: {}", stackInfo, e);
				return false;
			}
		}

		private static List<ItemStack> getEnchantedBooks(Holder<Enchantment> enchantment) {
			return IntStream.rangeClosed(1, enchantment.value().getMaxLevel())
				.mapToObj(level -> {
					ItemStack bookEnchant = ENCHANTED_BOOK.copy();
					ItemEnchantments.Mutable itemEnchantments = new ItemEnchantments.Mutable(EnchantmentHelper.getEnchantmentsForCrafting(bookEnchant));
					itemEnchantments.set(enchantment, level);
					EnchantmentHelper.setEnchantments(bookEnchant, itemEnchantments.toImmutable());
					return bookEnchant;
				})
				.toList();
		}
	}

	private static List<EnchantmentData> enchantments() {
		Registry<Enchantment> registry = RegistryUtil.getRegistry(Registries.ENCHANTMENT);
		return registry.listElements()
			.map(EnchantmentData::new)
			.toList();
	}

	private Stream<IJeiAnvilRecipe> getBookEnchantmentRecipes() {
		List<EnchantmentData> enchantmentDatas = enchantments();

		return ingredientManager.getAllItemStacks()
			.stream()
			.filter(ItemStack::isEnchantable)
			.flatMap(ingredient -> getBookEnchantmentRecipes(enchantmentDatas, ingredient));
	}

	private Stream<IJeiAnvilRecipe> getBookEnchantmentRecipes(
		List<EnchantmentData> enchantmentDatas,
		ItemStack ingredient
	) {
		var ingredientSingletonList = List.of(ingredient);
		return enchantmentDatas.stream()
			.filter(data -> data.canEnchant(itemStackHelper, ingredient))
			.mapMulti((data, consumer) -> {
				List<ItemStack> enchantedBooks = data.getEnchantedBooks();
				List<ItemStack> outputs = getEnchantedIngredients(ingredient, enchantedBooks);
				if (outputs.isEmpty()) {
					return;
				}
				// All lists given here are immutable, so we call the AnvilRecipe constructor directly
				AnvilRecipe anvilRecipe = new AnvilRecipe(ingredientSingletonList, enchantedBooks, outputs, null);
				consumer.accept(anvilRecipe);
			});
	}

	private List<ItemStack> getEnchantedIngredients(ItemStack original, List<ItemStack> enchantedBooks) {
		ItemStack ingredient = original.copy(); // some mods change what lies in the anvil, and this one is in JEI's list
		return enchantedBooks.stream()
			.map(enchantedBook -> {
				AnvilMenu result = AnvilHelper.setAnvilMenu(anvilMenu, ingredient, enchantedBook);
				if (result == null) {
					return ItemStack.EMPTY;
				}
				Slot resultSlot = result.slots.get(result.getResultSlot());
				return resultSlot.getItem();
			})
			.filter(i -> !i.isEmpty())
			.toList();
	}

	private static final class RepairData {
		private final ItemStack baseStack;
		private final boolean selfRepair;
		private final HolderSet<Item> repairItems;

		private RepairData(ItemStack baseStack, boolean selfRepair, HolderSet<Item> repairItems) {
			this.baseStack = baseStack;
			this.selfRepair = selfRepair;
			this.repairItems = repairItems;
		}

		public ItemStack getBaseStack() {
			return baseStack.copy();
		}

		public boolean isSelfRepair() {
			return selfRepair;
		}

		public List<ItemStack> getRepairMaterials(ContextMap contextMap) {
			if (repairItems.size() == 0) {
				return List.of();
			}
			return Ingredient.of(repairItems)
				.display()
				.resolveForStacks(contextMap);
		}
	}

	private Stream<IJeiAnvilRecipe> getRepairRecipes() {
		return getRepairableItems()
			.mapMulti((repairData, consumer) -> {
				ItemStack itemStack = repairData.getBaseStack();
				Identifier itemId = ingredientHelper.getIdentifier(itemStack);
				String ingredientIdPath = ResourceLocationUtil.sanitizePath(itemId.toString());
				String itemModId = itemId.getNamespace();

				ItemStack damaged = itemStack.copy();
				damaged.setDamageValue(damaged.getMaxDamage() * 3 / 4);

				var damagedList = List.of(damaged);

				if (repairData.isSelfRepair()) {
					ItemStack sameItemRepairOutput = getSameItemRepairOutput(damaged, damaged);
					setAnvilResultRepairCost(sameItemRepairOutput);
					IJeiAnvilRecipe repairWithSame = vanillaRecipeFactory.createAnvilRecipe(
						damagedList,
						damagedList,
						List.of(sameItemRepairOutput),
						Identifier.fromNamespaceAndPath(itemModId, "/anvil.self_repair." + ingredientIdPath)
					);
					consumer.accept(repairWithSame);
				}

				List<ItemStack> repairMaterials = repairData.getRepairMaterials(contextMap);
				if (!repairMaterials.isEmpty()) {
					ItemStack damagedFully = itemStack.copy();
					damagedFully.setDamageValue(damagedFully.getMaxDamage());
					ItemStack output = getMaterialRepairOutput(damagedFully);
					setAnvilResultRepairCost(output);
					IJeiAnvilRecipe repairWithMaterial = vanillaRecipeFactory.createAnvilRecipe(
						List.of(damagedFully),
						repairMaterials,
						List.of(output),
						Identifier.fromNamespaceAndPath(itemModId, "/anvil.materials_repair." + ingredientIdPath)
					);
					consumer.accept(repairWithMaterial);
				}
			});
	}

	private static Stream<RepairData> getRepairableItems() {
		return RegistryUtil.getRegistry(Registries.ITEM)
			.listElements()
			.mapMulti((item, consumer) -> {
				ItemStack itemStack = new ItemStack(item);
				boolean selfRepair = itemStack.isDamageableItem() && EnchantmentHelper.canStoreEnchantments(itemStack);
				Repairable repairable = item.components().get(DataComponents.REPAIRABLE);
				HolderSet<Item> repairItems = HolderSet.empty();
				if (repairable != null) {
					repairItems = repairable.items();
				}
				if (selfRepair || repairItems.size() > 0) {
					RepairData repairData = new RepairData(itemStack, selfRepair, repairItems);
					consumer.accept(repairData);
				}
			});
	}

	private static ItemStack getSameItemRepairOutput(ItemStack input, ItemStack addition) {
		ItemStack result = input.copy();
		int remaining1 = input.getMaxDamage() - input.getDamageValue();
		int remaining2 = addition.getMaxDamage() - addition.getDamageValue();
		int additional = remaining2 + result.getMaxDamage() * 12 / 100;
		int remaining = remaining1 + additional;
		int resultDamage = Math.max(0, result.getMaxDamage() - remaining);
		result.setDamageValue(resultDamage);
		return result;
	}

	private static ItemStack getMaterialRepairOutput(ItemStack input) {
		ItemStack result = input.copy();
		int repairAmount = Math.min(result.getDamageValue(), result.getMaxDamage() / 4);
		result.setDamageValue(result.getDamageValue() - repairAmount);
		return result;
	}

	private static void setAnvilResultRepairCost(ItemStack stack) {
		int repairCost = stack.getOrDefault(DataComponents.REPAIR_COST, 0);
		stack.set(DataComponents.REPAIR_COST, AnvilMenu.calculateIncreasedRepairCost(repairCost));
	}

}
