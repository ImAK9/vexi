package com.ak.vexi.jei;

import com.google.common.collect.ImmutableListMultimap;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.helpers.IJeiHelpers;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.recipe.vanilla.IJeiBrewingRecipe;
import mezz.jei.api.registration.IModIngredientRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.common.Internal;
import mezz.jei.common.config.IClientConfigs;
import mezz.jei.common.config.IClientToggleState;
import mezz.jei.common.gui.textures.Textures;
import mezz.jei.common.input.IInternalKeyMappings;
import mezz.jei.common.network.IConnectionToServer;
import mezz.jei.common.platform.Services;
import mezz.jei.common.recipes.BrewingExtensionHelper;
import mezz.jei.common.util.RegistryUtil;
import mezz.jei.common.util.StackHelper;
import mezz.jei.library.config.EditModeConfig;
import mezz.jei.library.config.RecipeCategorySortingConfig;
import mezz.jei.library.focus.FocusFactory;
import mezz.jei.library.gui.helpers.GuiHelper;
import mezz.jei.library.ingredients.IngredientBlacklistInternal;
import mezz.jei.library.ingredients.IngredientManager;
import mezz.jei.library.ingredients.IngredientVisibility;
import mezz.jei.library.ingredients.subtypes.SubtypeInterpreters;
import mezz.jei.library.ingredients.subtypes.SubtypeManager;
import mezz.jei.library.load.registration.GuiHandlerRegistration;
import mezz.jei.library.load.registration.IngredientManagerBuilder;
import mezz.jei.library.load.registration.RecipeTransferRegistration;
import mezz.jei.library.plugins.vanilla.anvil.AnvilRecipeCategory;
import mezz.jei.library.plugins.vanilla.anvil.AnvilRecipeMaker;
import mezz.jei.library.plugins.vanilla.compostable.CompostableRecipeCategory;
import mezz.jei.library.plugins.vanilla.compostable.CompostingRecipeMaker;
import mezz.jei.library.plugins.vanilla.crafting.CraftingCategoryExtension;
import mezz.jei.library.plugins.vanilla.crafting.CraftingRecipeCategory;
import mezz.jei.library.plugins.vanilla.ingredients.ItemStackHelper;
import mezz.jei.library.plugins.vanilla.ingredients.fluid.FluidIngredientHelper;
import mezz.jei.library.plugins.vanilla.VanillaRecipeFactory;
import mezz.jei.library.plugins.vanilla.crafting.FireworkRocketRecipeCategoryExtension;
import mezz.jei.library.plugins.vanilla.crafting.FireworkStarRecipeCategoryExtension;
import mezz.jei.library.plugins.vanilla.crafting.VanillaRecipes;
import mezz.jei.library.plugins.vanilla.crafting.replacers.IRecipeReplacer;
import mezz.jei.library.plugins.vanilla.crafting.replacers.ShieldDecorationRecipeMaker;
import mezz.jei.library.plugins.vanilla.crafting.replacers.TippedArrowRecipeMaker;
import mezz.jei.library.recipes.RecipeManager;
import mezz.jei.library.recipes.RecipeManagerInternal;
import mezz.jei.library.transfer.RecipeTransferHandlerHelper;
import net.mezzdev.config.api.sorting.ISortingConfig;
import net.mezzdev.config.api.sorting.ISortingSnapshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.FireworkRocketRecipe;
import net.minecraft.world.item.crafting.FireworkStarFadeRecipe;
import net.minecraft.world.item.crafting.FireworkStarRecipe;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.StonecutterRecipeDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * JEI's own core with a small mod's pages in it, put together the way JEI does when a world is joined, only without a client: so the
 * tests ask the real thing. Only drawing needs the game's window.
 */
final class Core {
    /** One recipe of the mod: a machine that presses. */
    record Press(ItemStack in, FluidStack with, ItemStack out) {}

    static final IRecipeType<Press> PRESS = IRecipeType.create("testmod", "press", Press.class);

    /** A gas as a mod has it: neither item nor liquid, and it does not tell JEI how much there is. */
    record Gas(String name, long amount) {
        public long getAmount() {
            return amount;
        }
    }

    static final mezz.jei.api.ingredients.IIngredientType<Gas> GAS = new mezz.jei.api.ingredients.IIngredientType<>() {
        @Override
        public Class<? extends Gas> getIngredientClass() {
            return Gas.class;
        }

        @Override
        public String getUid() {
            return "testmod.GasStack";
        }
    };

    /** One recipe of the mod with gas in or out, null for none. */
    record Infuse(@Nullable ItemStack in, @Nullable Gas with, @Nullable ItemStack out, @Nullable Gas gas) {}

    static final IRecipeType<Infuse> INFUSE = IRecipeType.create("testmod", "infuse", Infuse.class);

    private static final class Gases implements mezz.jei.api.ingredients.IIngredientHelper<Gas> {
        @Override
        public mezz.jei.api.ingredients.IIngredientType<Gas> getIngredientType() {
            return GAS;
        }

        @Override
        public String getDisplayName(Gas gas) {
            return gas.name;
        }

        @Override
        public Object getUid(Gas gas, mezz.jei.api.ingredients.subtypes.UidContext use) {
            return gas.name;
        }

        @Override
        public Identifier getIdentifier(Gas gas) {
            return Identifier.fromNamespaceAndPath("testmod", gas.name);
        }

        @Override
        public Gas copyIngredient(Gas gas) {
            return gas;
        }

        @Override
        public Gas normalizeIngredient(Gas gas) {
            return new Gas(gas.name, 1000);
        }

        @Override
        public String getErrorInfo(@Nullable Gas gas) {
            return String.valueOf(gas);
        }
    }
    /** A mod's recipe that comes with the game's others, from a file. */
    record Squash(ItemStack in, ItemStack out) implements Recipe<SingleRecipeInput> {
        @Override
        public boolean matches(SingleRecipeInput input, Level level) {
            return false;
        }

        @Override
        public ItemStack assemble(SingleRecipeInput input) {
            return out.copy();
        }

        @Override
        public boolean showNotification() {
            return false;
        }

        @Override
        public String group() {
            return "";
        }

        /** Any will do: Fabric sorts recipes by it, but none is read or sent here. */
        @Override
        @SuppressWarnings("unchecked")
        public RecipeSerializer<Squash> getSerializer() {
            return (RecipeSerializer<Squash>) (RecipeSerializer<?>) net.minecraft.world.item.crafting.StonecutterRecipe.SERIALIZER;
        }

        @Override
        public RecipeType<Squash> getType() {
            return Here.SQUASHING.get();
        }

        @Override
        public PlacementInfo placementInfo() {
            return PlacementInfo.NOT_PLACEABLE;
        }

        @Override
        public RecipeBookCategory recipeBookCategory() {
            return RecipeBookCategories.CRAFTING_MISC;
        }

        @Override
        public List<RecipeDisplay> display() {
            return List.of(new StonecutterRecipeDisplay(new SlotDisplay.ItemSlotDisplay(in.getItem()), new SlotDisplay.ItemSlotDisplay(out.getItem()), new SlotDisplay.ItemSlotDisplay(Items.PISTON)));
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static final IRecipeType<RecipeHolder<Squash>> SQUASH = (IRecipeType) IRecipeType.create("testmod", "squash", RecipeHolder.class);
    static final IRecipeType<String> TEXT = IRecipeType.create("jei", "information", String.class);

    final IngredientManager ingredients;
    final IngredientVisibility visible;
    final RecipeManager recipes;
    final FocusFactory focuses;
    final CraftingRecipeCategory crafting;
    final ContextMap context;
    final JeiSource source;
    /** What a mod's plugin fills in while JEI starts; {@link #ready} ends that. */
    final RecipeTransferRegistration transfers;
    final GuiHandlerRegistration screens;
    /** What JEI would have sent to the server. */
    final List<Object> sent = new ArrayList<>();
    boolean onServer = true;

    /** A page with slots and nothing else. */
    private record Plain<T>(IRecipeType<T> type, int width, int height, Fill<T> fill) implements IRecipeCategory<T> {
        interface Fill<T> {
            void set(IRecipeLayoutBuilder builder, T recipe);
        }

        @Override
        public IRecipeType<T> getRecipeType() {
            return type;
        }

        @Override
        public Component getTitle() {
            return Component.literal(type.getUid().getPath());
        }

        @Override
        public int getWidth() {
            return width;
        }

        @Override
        public int getHeight() {
            return height;
        }

        @Override
        public @Nullable IDrawable getIcon() {
            return null;
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, T recipe, IFocusGroup focuses) {
            fill.set(builder, recipe);
        }

        @Override
        public @Nullable Identifier getIdentifier(T recipe) {
            return null;
        }
    }

    private static final class NoPicture<T> implements IIngredientRenderer<T> {
        @Override
        @SuppressWarnings("removal")
        public void render(GuiGraphicsExtractor g, T thing) {}

        @Override
        @SuppressWarnings("removal")
        public List<Component> getTooltip(T thing, net.minecraft.world.item.Item.TooltipContext context, net.minecraft.world.entity.player.@org.jspecify.annotations.Nullable Player player, TooltipFlag flag) {
            return List.of();
        }
    }

    Core(GameTestHelper h, List<ItemStack> items) {
        this(h, items, null);
    }

    Core(GameTestHelper h, List<ItemStack> items, @Nullable Player player) {
        source = new JeiSource(() -> player);
        var level = h.getLevel();
        context = SlotDisplayContext.fromLevel(level);
        RegistryUtil.setRegistryAccess(level.registryAccess());
        Internal.setClientConfigs(settings(IClientConfigs.class));
        Internal.setKeyMappings((IInternalKeyMappings) Proxy.newProxyInstance(Core.class.getClassLoader(), new Class<?>[]{IInternalKeyMappings.class}, (self, m, args) -> m.getReturnType().isInterface() ? none(m.getReturnType()) : null));   // no key is down
        try {
            var textures = Internal.class.getDeclaredField("textures");
            textures.setAccessible(true);
            textures.set(null, new Textures(null));   // its pictures are only looked up when drawn
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        SubtypeInterpreters kinds = new SubtypeInterpreters();
        for (var potion : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION, Items.TIPPED_ARROW)) kinds.addInterpreter(VanillaTypes.ITEM_STACK, potion, Identifier.withDefaultNamespace("potion"), (stack, use) -> stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).potion().orElse(null));
        SubtypeManager subtypes = new SubtypeManager(kinds);
        IngredientManagerBuilder builder = new IngredientManagerBuilder(subtypes, none(mezz.jei.api.helpers.IColorHelper.class), context);
        builder.registerIngredients(new IModPlugin() {
            @Override
            public Identifier getPluginUid() {
                return Identifier.fromNamespaceAndPath("testmod", "plugin");
            }

            @Override
            @SuppressWarnings("removal")
            public void registerIngredients(IModIngredientRegistration to) {
                to.register(VanillaTypes.ITEM_STACK, items, new ItemStackHelper(new StackHelper(subtypes), to.getColorHelper()), new NoPicture<>(), ItemStack.CODEC);
                to.register(Liquids.TYPE, List.of(Liquids.theirs(new FluidStack(Fluids.WATER, 1000)), Liquids.theirs(new FluidStack(Fluids.LAVA, 1000))), new FluidIngredientHelper<>(subtypes, to.getColorHelper(), Here.LIQUIDS), new NoPicture<>(), Here.LIQUIDS.getCodec());
                to.register(GAS, List.of(new Gas("redness", 1000), new Gas("blueness", 1000)), new Gases(), new NoPicture<>(), com.mojang.serialization.Codec.STRING.xmap(n -> new Gas(n, 1000), Gas::name));
            }
        });
        ingredients = builder.build();
        focuses = new FocusFactory(ingredients);
        IngredientBlacklistInternal blacklist = new IngredientBlacklistInternal(ingredients);
        ingredients.registerIngredientListener(blacklist);
        visible = new IngredientVisibility(blacklist, none(IClientToggleState.class), new EditModeConfig(new EditModeConfig.ISerializer() {
            @Override
            public void initialize(EditModeConfig config) {}

            @Override
            public void save(EditModeConfig config) {}

            @Override
            public void load(EditModeConfig config) {}
        }, ingredients), ingredients);
        GuiHelper gui = new GuiHelper(ingredients, context);
        IJeiHelpers helpers = answers(IJeiHelpers.class, Map.of("getIngredientVisibility", visible, "getGuiHelper", gui));
        Internal.setRuntime(answers(IJeiRuntime.class, Map.of("getJeiHelpers", helpers)));   // JEI's pages ask for it

        crafting = new CraftingRecipeCategory(gui);
        var platform = Services.PLATFORM.getRecipeHelper();
        crafting.addExtension(FireworkRocketRecipe.class, new FireworkRocketRecipeCategoryExtension(platform));
        FireworkStarRecipeCategoryExtension stars = new FireworkStarRecipeCategoryExtension(platform);
        crafting.addExtension(FireworkStarRecipe.class, stars);
        crafting.addExtension(FireworkStarFadeRecipe.class, stars);
        crafting.addExtension(CraftingRecipe.class, new CraftingCategoryExtension());
        List<IRecipeCategory<?>> categories = List.of(crafting, new AnvilRecipeCategory(gui), new CompostableRecipeCategory(gui), new mezz.jei.library.plugins.vanilla.cooking.FurnaceSmeltingCategory(gui),
                new Plain<>(RecipeTypes.BREWING, 100, 60, (b, r) -> {
                    b.addSlot(RecipeIngredientRole.INPUT, 0, 0).addItemStacks(r.getPotionInputs());
                    b.addSlot(RecipeIngredientRole.INPUT, 20, 0).addItemStacks(r.getIngredients());
                    b.addSlot(RecipeIngredientRole.OUTPUT, 40, 0).add(r.getPotionOutput());
                }),
                new Plain<>(PRESS, 150, 40, (b, r) -> {
                    b.addSlot(RecipeIngredientRole.INPUT, 1, 1).add(r.in);
                    b.addSlot(RecipeIngredientRole.INPUT, 21, 1).add(Liquids.TYPE, Liquids.theirs(r.with));
                    b.addSlot(RecipeIngredientRole.OUTPUT, 101, 1).add(r.out);
                }),
                new Plain<>(INFUSE, 90, 30, (b, r) -> {
                    if (r.in != null) b.addSlot(RecipeIngredientRole.INPUT, 1, 1).add(r.in);
                    if (r.with != null) b.addSlot(RecipeIngredientRole.INPUT, 21, 1).add(GAS, r.with);
                    if (r.with != null) b.addSlot(RecipeIngredientRole.CRAFTING_STATION, 21, 21).add(new ItemStack(Items.REDSTONE_BLOCK));   // what the gas is made of, as Mekanism draws it
                    if (r.out != null) b.addSlot(RecipeIngredientRole.OUTPUT, 41, 1).add(r.out);
                    if (r.gas != null) b.addSlot(RecipeIngredientRole.OUTPUT, 61, 1).add(GAS, r.gas);
                }),
                new Plain<>(SQUASH, 80, 20, (b, r) -> {
                    b.addSlot(RecipeIngredientRole.INPUT, 1, 1).add(r.value().in);
                    b.addSlot(RecipeIngredientRole.OUTPUT, 41, 1).add(r.value().out);
                }),
                new Plain<>(TEXT, 170, 125, (b, r) -> {
                    b.addSlot(RecipeIngredientRole.INPUT, 77, 1).add(new ItemStack(Items.IRON_INGOT));
                    b.addInvisibleIngredients(RecipeIngredientRole.OUTPUT).add(new ItemStack(Items.IRON_INGOT));
                }));
        ImmutableListMultimap.Builder<IRecipeType<?>, Consumer<IIngredientAcceptor<?>>> stations = ImmutableListMultimap.builder();
        stations.put(RecipeTypes.ANVIL, a -> a.add(new ItemStack(Items.ANVIL)));
        stations.put(RecipeTypes.COMPOSTING, a -> a.add(new ItemStack(Items.COMPOSTER)));
        stations.put(PRESS, a -> a.add(new ItemStack(Items.PISTON)));
        stations.put(INFUSE, a -> a.add(new ItemStack(Items.BLAST_FURNACE)));
        stations.put(RecipeTypes.CRAFTING, a -> a.add(new ItemStack(Items.CRAFTING_TABLE)));
        stations.put(RecipeTypes.CRAFTING, a -> a.add(new ItemStack(Items.CARTOGRAPHY_TABLE)));
        recipes = new RecipeManager(new RecipeManagerInternal(categories, stations.build(), ingredients, context, new RecipeCategorySortingConfig(new Unsorted()), visible), ingredients, ImmutableListMultimap.of(), List.of(), context);
        IConnectionToServer server = (IConnectionToServer) Proxy.newProxyInstance(Core.class.getClassLoader(), new Class<?>[]{IConnectionToServer.class}, (self, m, args) -> {
            if (m.getName().equals("sendPacketToServer")) sent.add(args[0]);
            return m.getReturnType() == boolean.class ? (Object) onServer : null;
        });
        StackHelper stacks = new StackHelper(subtypes);
        transfers = new RecipeTransferRegistration(stacks, new RecipeTransferHandlerHelper(stacks, ingredients, crafting, server), helpers, server);
        screens = new GuiHandlerRegistration(helpers, ingredients);
        ready();
    }

    /** Waits until all recipes are sorted in, which the game does in small pieces after a world is joined. */
    void sorted() {
        long from = System.nanoTime();
        recipes.createRecipeCategoryLookup().limitFocus(List.of(focuses.createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, new ItemStack(Items.PISTON)))).get().findAny();
        com.ak.vexi.Viewer.LOG.info("Sorted in after {} ms", (System.nanoTime() - from) / 1e6);
    }

    void ready() {
        source.ready(new JeiSource.Jei(recipes, ingredients, visible, focuses, transfers.createRecipeTransferManager(), screens.createGuiScreenHelper()));
    }

    /** All that JEI itself puts in for the game: crafting with what it takes apart, brewing, and a sponge dried with a bucket. */
    void fill(GameTestHelper h) {
        var level = h.getLevel();
        var factory = new VanillaRecipeFactory(ingredients.getIngredientHelper(VanillaTypes.ITEM_STACK), context);
        var found = new VanillaRecipes(com.ak.vexi.loader.Loader.map(level.recipeAccess().getRecipes())).getCraftingRecipes(crafting);
        recipes.addRecipes(RecipeTypes.CRAFTING, found.getHandled());
        List<RecipeHolder<CraftingRecipe>> parts = new ArrayList<>();
        for (IRecipeReplacer r : List.of(new TippedArrowRecipeMaker(factory), new ShieldDecorationRecipeMaker(Services.PLATFORM.getRecipeHelper())))
            for (RecipeHolder<CraftingRecipe> whole : found.getUnhandled()) r.replace(whole, part -> {
                crafting.addReplacementSource(part, whole);
                parts.add(part);
            });
        recipes.addRecipes(RecipeTypes.CRAFTING, parts);
        recipes.addRecipes(RecipeTypes.SMELTING, mezz.jei.library.plugins.vanilla.cooking.FurnaceRecipeMaker.getRecipes(factory, com.ak.vexi.loader.Loader.map(level.recipeAccess().getRecipes())));
        recipes.addRecipes(RecipeTypes.BREWING, Services.PLATFORM.getBrewingHelper().getBrewingRecipes(ingredients, factory, com.ak.vexi.loader.Loader.map(level.recipeAccess().getRecipes()).byType(net.minecraft.world.item.crafting.RecipeType.BREWING), context, new BrewingExtensionHelper()));
    }

    String anvilWhenAsked(Player player) {
        return AnvilCheck.compare(new VanillaRecipeFactory(ingredients.getIngredientHelper(VanillaTypes.ITEM_STACK), context), ingredients, context, new AnvilMenu(0, player.getInventory()), Integer.MAX_VALUE);
    }

    /** JEI's own pages for the game that VEXI has no tab for. */
    void anvilAndCompost(Player player) {
        recipes.addRecipes(RecipeTypes.ANVIL, AnvilRecipeMaker.getAnvilRecipes(new VanillaRecipeFactory(ingredients.getIngredientHelper(VanillaTypes.ITEM_STACK), context), ingredients, context, new AnvilMenu(0, player.getInventory())));
        recipes.addRecipes(RecipeTypes.COMPOSTING, CompostingRecipeMaker.getRecipes(ingredients));
    }

    static IJeiBrewingRecipe brew(ItemStack from, ItemStack with, ItemStack to) {
        return new IJeiBrewingRecipe() {
            @Override
            public List<ItemStack> getPotionInputs() {
                return List.of(from);
            }

            @Override
            public List<ItemStack> getIngredients() {
                return List.of(with);
            }

            @Override
            public ItemStack getPotionOutput() {
                return to;
            }

            @Override
            public int getBrewingSteps() {
                return 1;
            }

            @Override
            public Identifier getUid() {
                return Identifier.fromNamespaceAndPath("testmod", "brew");
            }
        };
    }

    /** An interface whose methods say false, null or nothing. */
    private static <T> T none(Class<T> type) {
        return answers(type, Map.of());
    }

    private static <T> T answers(Class<T> type, Map<String, Object> answers) {
        return type.cast(Proxy.newProxyInstance(Core.class.getClassLoader(), new Class<?>[]{type}, (self, m, args) -> answers.containsKey(m.getName()) ? answers.get(m.getName())
                : m.getReturnType() == boolean.class ? (Object) false : m.getName().equals("hashCode") ? (Object) 0 : m.getReturnType() == int.class ? (Object) 0 : m.getReturnType() == Runnable.class ? (Runnable) () -> {} : null));
    }

    /** JEI's settings, every one of them off, 0 or the first choice. */
    private static <T> T settings(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(Core.class.getClassLoader(), new Class<?>[]{type}, (self, m, args) -> {
            if (!(m.getGenericReturnType() instanceof ParameterizedType p) || !m.getReturnType().getSimpleName().equals("IConfigValue"))
                return m.getReturnType().isInterface() ? settings(m.getReturnType()) : null;
            Object value = p.getActualTypeArguments()[0] == Boolean.class ? (Object) false : p.getActualTypeArguments()[0] == Integer.class ? (Object) 0
                    : p.getActualTypeArguments()[0] instanceof Class<?> c && c.isEnum() ? c.getEnumConstants()[0] : List.of();
            return Proxy.newProxyInstance(Core.class.getClassLoader(), new Class<?>[]{m.getReturnType()}, (s, get, a) -> get.getReturnType() == Runnable.class ? (Runnable) () -> {} : value);
        }));
    }

    /** JEI's order of tabs: as they come, all of them shown. */
    private static final class Unsorted implements ISortingConfig<String> {
        @Override
        public ISortingSnapshot<String> getSnapshot(java.util.Collection<String> all) {
            return new ISortingSnapshot<>() {
                @Override
                public List<String> getSortedValues() {
                    return List.copyOf(all);
                }

                @Override
                public boolean isVisible(String value) {
                    return true;
                }

                @Override
                public Comparator<String> getComparator() {
                    return Unsorted.this.getComparator(all);
                }
            };
        }

        @Override
        public List<String> getSortedValues(java.util.Collection<String> all) {
            return List.copyOf(all);
        }

        @Override
        public List<String> getDefaultSortedValues(java.util.Collection<String> all) {
            return List.copyOf(all);
        }

        @Override
        public boolean setSortedValues(java.util.Collection<String> all, List<String> sorted) {
            return false;
        }

        @Override
        public Comparator<String> getComparator(java.util.Collection<String> all) {
            return Comparator.comparingInt(List.copyOf(all)::indexOf);
        }

        @Override
        public boolean isVisible(java.util.Collection<String> all, String value) {
            return true;
        }

        @Override
        public boolean allowsRemovingValues() {
            return false;
        }

        @Override
        public Runnable addChangeListener(Runnable listener) {
            return () -> {};
        }

        @Override
        public ISortingConfig<String> setLegacyMigration(List<java.nio.file.Path> paths, net.mezzdev.config.api.migration.ISortingConfigMigrator<String> migrator) {
            return this;
        }
    }
}
