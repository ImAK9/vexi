package com.ak.vexi.jei;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.book.Book;
import com.ak.vexi.api.client.Filler;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferContext;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferListener;
import mezz.jei.api.recipe.transfer.IUniversalRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.RecipeTransferResult;
import mezz.jei.common.network.packets.PacketRecipeTransferResult;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.ak.vexi.jei.BridgeTests.all;
import static com.ak.vexi.jei.BridgeTests.ask;
import static com.ak.vexi.jei.BridgeTests.book;
import static com.ak.vexi.jei.BridgeTests.check;
import static com.ak.vexi.jei.BridgeTests.crafting;
import static com.ak.vexi.jei.BridgeTests.key;
import static com.ak.vexi.jei.BridgeTests.recipe;
import static com.ak.vexi.jei.BridgeTests.tab;

/** The + that other mods gave to JEI, through JEI's own handlers. */
final class PlusTests {
    private PlusTests() {}

    private static Kind<?> kind(Book book, String id) {
        return book.kinds().stream().filter(k -> k.id().toString().equals(id)).findFirst().orElseThrow();
    }

    private static Page page(GameTestHelper h, Book book, String recipe) {
        for (Book.Tab t : book.all(kind(book, "minecraft:crafting"))) for (int r : t.recipes()) if (key(recipe).equals(book.key(r))) return book.page(r);
        throw new GameTestAssertException("no page of " + recipe);
    }

    /** Where the marks of an offer go: slot by slot, as x, y, right, bottom. */
    private static List<String> marks(Filler.Offer offer, int x, int y) {
        Fakes.Marks g = Fakes.marks();
        offer.own().marks().draw(g, 0, 0, x, y);
        return g.all;
    }

    /** VEXI's own crafting page in a mod's menu: JEI's basic way, which reads the chest beside the grid too and sends the recipe through JEI. */
    static void grid(GameTestHelper h) {
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        Core jei = new Core(h, all(h), player);
        Book book = book(h);
        Kind<?> crafting = kind(book, "minecraft:crafting");
        jei.recipes.addRecipes(RecipeTypes.CRAFTING, crafting(h));
        Fakes.Bench menu = new Fakes.Bench(player.getInventory());
        player.containerMenu = menu;
        var screen = Fakes.bench(menu);
        Page piston = page(h, book, "minecraft:piston");
        check(h, jei.source.offer(screen, crafting, key("minecraft:piston"), piston) == null, "no + while no mod said how");

        List<String> heard = new ArrayList<>();
        jei.transfers.addRecipeTransferHandler(Fakes.Bench.class, null, RecipeTypes.CRAFTING, 0, 9, 9, 45);
        jei.transfers.addRecipeTransferListener(new IRecipeTransferListener() {
            @Override
            public void beforeRecipeTransfer(IRecipeTransferContext<?, ?> c) {
                heard.add("before " + c.isMaxTransfer() + " " + (c.getScreen() == screen) + (c.getPlayer() == player));
            }

            @Override
            public void afterRecipeTransfer(IRecipeTransferContext<?, ?> c, RecipeTransferResult result) {
                heard.add("after " + result);
            }
        });
        jei.ready();
        menu.chest.setItem(0, new ItemStack(Items.OAK_PLANKS, 3));
        player.getInventory().setItem(4, new ItemStack(Items.COBBLESTONE, 4));
        player.getInventory().setItem(5, new ItemStack(Items.REDSTONE, 1));
        Filler.Offer offer = jei.source.offer(screen, crafting, key("minecraft:piston"), piston);
        check(h, offer != null && !offer.can(), "no iron yet: the + is there but grey");
        check(h, offer.own().more().size() == 1, "it says why: " + offer.tip().getString() + offer.own().more());
        check(h, marks(offer, 40, 30).equals(List.of("59 49 75 65")), "the iron's slot is marked where VEXI has it: " + marks(offer, 40, 30));

        player.getInventory().setItem(6, new ItemStack(Items.IRON_INGOT, 1));
        offer = jei.source.offer(screen, crafting, key("minecraft:piston"), piston);
        check(h, offer != null && offer.can() && jei.sent.isEmpty(), "with the wood from the chest it works, and only asking sends nothing");
        offer.run().accept(true);
        check(h, jei.sent.size() == 1 && heard.equals(List.of("before true truetrue")), "sent through JEI, as many as fit: " + jei.sent + heard);
        int id = transferId(jei.sent.getFirst());
        check(h, id < 0, "a number JEI does not use itself: " + id);
        new PacketRecipeTransferResult(id, true).completePendingRecipeTransfer();
        check(h, heard.getLast().equals("after SUCCESS"), "the server's answer reaches who listens");

        // one without a shape, one narrower than the grid, which JEI has in the middle and VEXI on the left
        for (String r : List.of("minecraft:ender_eye", "minecraft:stick")) {
            offer = jei.source.offer(screen, crafting, key(r), page(h, book, r));
            check(h, offer != null, "a + for " + r);
        }
        menu.chest.clearContent();
        offer = jei.source.offer(screen, crafting, key("minecraft:stick"), page(h, book, "minecraft:stick"));
        List<String> wood = page(h, book, "minecraft:stick").slots().stream().filter(s -> s.role() == Slot.Role.IN && !s.isEmpty()).map(s -> s.x() + 1 + " " + (s.y() + 1) + " " + (s.x() + 17) + " " + (s.y() + 17)).toList();
        check(h, wood.size() == 2 && marks(offer, 0, 0).equals(wood), "both planks are marked: " + marks(offer, 0, 0) + wood);
        jei.onServer = false;
        offer = jei.source.offer(screen, crafting, key("minecraft:piston"), piston);
        check(h, offer != null && !offer.can(), "without JEI on the server it says so");
        check(h, jei.source.offer(screen, crafting, key("testmod:nothing"), piston) == null, "a recipe JEI does not know has no +");
    }

    private static int transferId(Object packet) {
        try {
            for (var f : packet.getClass().getDeclaredFields()) if (f.getName().equals("transferId")) {
                f.setAccessible(true);
                return f.getInt(packet);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalStateException("no id in " + packet);
    }

    /** What a handler was asked, and what it says. */
    private static final class Machine implements IRecipeTransferHandler<Fakes.Bench, Core.Press> {
        @Nullable IRecipeTransferError says;
        final List<String> done = new ArrayList<>();

        @Override
        public Class<? extends Fakes.Bench> getContainerClass() {
            return Fakes.Bench.class;
        }

        @Override
        public Optional<MenuType<Fakes.Bench>> getMenuType() {
            return Optional.empty();
        }

        @Override
        public RecipeType<Core.Press> getRecipeType() {
            return Core.PRESS;
        }

        @Override
        @SuppressWarnings("removal")
        public @Nullable IRecipeTransferError transferRecipe(Fakes.Bench menu, Core.Press recipe, IRecipeSlotsView slots, Player player, boolean all, boolean really) {
            if (really) done.add(recipe.out().getItem() + " " + all + " " + slots.getSlotViews(RecipeIngredientRole.INPUT).size());
            return says;
        }
    }

    /** A mod's machine: each thing its handler may say. */
    static void live(GameTestHelper h) {
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        Core jei = new Core(h, all(h), player);
        Book book = book(h);
        jei.recipes.addRecipes(Core.PRESS, List.of(new Core.Press(new ItemStack(Items.IRON_INGOT), new FluidStack(Fluids.LAVA, 250), new ItemStack(Items.HEAVY_CORE))));
        Machine machine = new Machine();
        jei.transfers.addRecipeTransferHandler(machine, Core.PRESS);
        jei.ready();
        var screen = Fakes.bench(new Fakes.Bench(player.getInventory()));
        var made = tab(h, jei.source.find(ask(Items.HEAVY_CORE), false, book), "testmod:press").recipe().apply(0);
        Filler.Offer offer = made.plus().offer(screen);
        check(h, offer != null && offer.can() && offer.own() == null, "it works");
        offer.run().accept(false);
        check(h, machine.done.equals(List.of("minecraft:heavy_core false 2")), "and did it once: " + machine.done);

        machine.says = jei.transfers.getTransferHelper().createInternalError();
        check(h, made.plus().offer(screen) == null, "not for this menu: no +");
        machine.says = new IRecipeTransferError() {
            @Override
            public Type getType() {
                return Type.COSMETIC;
            }

            @Override
            public int getButtonHighlightColor() {
                return 0x80112233;
            }

            @Override
            public void getTooltip(mezz.jei.api.gui.builder.ITooltipBuilder tip) {
                tip.add(Component.literal("one"));
                tip.addAll(List.of(Component.literal("two"), net.minecraft.network.chat.FormattedText.of("three")));
            }

            @Override
            public void showError(GuiGraphics g, int mx, int my, IRecipeSlotsView slots, int x, int y) {
                g.fill(x, y, x + slots.getSlotViews().size(), y + 1, 0);
            }
        };
        offer = made.plus().offer(screen);
        check(h, offer.can() && offer.own().tint() == 0x80112233 && offer.tip().getString().equals("one") && offer.own().more().stream().map(Component::getString).toList().equals(List.of("two", "three")), "it works, with the mod's colour and words");
        check(h, marks(offer, 100, 50).equals(List.of("100 50 103 51")), "the mod draws where its recipe is: " + marks(offer, 100, 50));
        check(h, new Core(h, all(h)).source.find(ask(Items.HEAVY_CORE), false, book).isEmpty(), "nothing is left over in the next world");
    }

    private record Terminal<C extends Fakes.Bench>(Class<C> getContainerClass, List<Object> got) implements IUniversalRecipeTransferHandler<C> {
        @Override
        public Optional<MenuType<C>> getMenuType() {
            return Optional.empty();
        }

        @Override
        public @Nullable IRecipeTransferError transferRecipe(C menu, Object recipe, IRecipeSlotsView slots, Player player, boolean all, boolean really) {
            if (really) {
                got.add(recipe);
                for (var role : List.of(RecipeIngredientRole.INPUT, RecipeIngredientRole.OUTPUT)) for (IRecipeSlotView s : slots.getSlotViews(role))
                    s.getDisplayedItemStack().ifPresentOrElse(i -> got.add(i.getCount() + " " + i.getItem()), () -> s.getDisplayedIngredient(Liquids.TYPE).map(Liquids::ours).ifPresent(f -> got.add(f.getAmount() + " " + net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(f.getFluid()))));
            }
            return null;
        }
    }

    /** A terminal that writes patterns: VEXI's own page is what goes into it, without what is not used up; the game's crafting by its name. */
    static void any(GameTestHelper h) {
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        Core jei = new Core(h, all(h), player);
        Book book = book(h);
        jei.recipes.addRecipes(RecipeTypes.CRAFTING, crafting(h));
        Terminal<Fakes.Bench> terminal = new Terminal<>(Fakes.Bench.class, new ArrayList<>());
        jei.transfers.addUniversalRecipeTransferHandler(terminal);
        jei.ready();
        var screen = Fakes.bench(new Fakes.Bench(player.getInventory()));
        Page page = Page.flow(List.of(Slot.item(Slot.Role.IN, new ItemStack(Items.IRON_INGOT, 3)), Slot.item(Slot.Role.KEPT, new ItemStack(Items.BOWL)), Slot.fluid(Slot.Role.IN, new FluidStack(Fluids.WATER, 250))), List.of(Slot.item(Slot.Role.OUT, new ItemStack(Items.CLOCK))), 20, List.of());
        Kind<Page> press = new Kind<>(ResourceLocation.parse("testmod:press"), Component.empty(), new ItemStack(Items.PISTON), List.of(), List.of(page), p -> p, p -> null);
        Filler.Offer offer = jei.source.offer(screen, press, null, page);
        check(h, offer != null && offer.can(), "it takes a page JEI does not have");
        offer.run().accept(false);
        check(h, terminal.got.get(0) == page && terminal.got.subList(1, terminal.got.size()).equals(List.of("3 minecraft:iron_ingot", "250 minecraft:water", "1 minecraft:clock")), "all that goes in and comes out: " + terminal.got);
        terminal.got.clear();
        jei.source.offer(screen, kind(book, "minecraft:crafting"), key("minecraft:piston"), page(h, book, "minecraft:piston")).run().accept(false);
        check(h, terminal.got.getFirst().equals(recipe(h, "minecraft:piston")), "the game's recipe itself");
        Kind<Page> unknown = new Kind<>(ResourceLocation.parse("testmod:unknown"), Component.empty(), new ItemStack(Items.PISTON), List.of(), List.of(page), p -> p, p -> null);
        check(h, jei.source.offer(screen, unknown, null, page) == null, "what JEI has no tab for, as what a chest holds, has no +");
    }

    /** A mod's handler that breaks takes nothing down with it. */
    static void broken(GameTestHelper h) {
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        Core jei = new Core(h, all(h), player);
        jei.recipes.addRecipes(Core.PRESS, List.of(new Core.Press(new ItemStack(Items.IRON_INGOT), new FluidStack(Fluids.LAVA, 250), new ItemStack(Items.HEAVY_CORE))));
        int[] asked = {0};
        jei.transfers.addUniversalRecipeTransferHandler(new IUniversalRecipeTransferHandler<Fakes.Bench>() {
            @Override
            public Class<? extends Fakes.Bench> getContainerClass() {
                return Fakes.Bench.class;
            }

            @Override
            public Optional<MenuType<Fakes.Bench>> getMenuType() {
                return Optional.empty();
            }

            @Override
            public @Nullable IRecipeTransferError transferRecipe(Fakes.Bench menu, Object recipe, IRecipeSlotsView slots, Player p, boolean all, boolean really) {
                asked[0]++;
                throw new NoSuchMethodError("made for another JEI");
            }
        });
        jei.ready();
        var made = tab(h, jei.source.find(ask(Items.HEAVY_CORE), false, book(h)), "testmod:press").recipe().apply(0);
        var screen = Fakes.bench(new Fakes.Bench(player.getInventory()));
        check(h, made.plus().offer(screen) == null && made.plus().offer(screen) == null, "no +");
        check(h, asked[0] == 1, "asked once, not every second");

        jei.transfers.addUniversalRecipeTransferHandler(new Terminal<>(Fakes.OtherBench.class, new ArrayList<>()));
        jei.ready();
        check(h, made.plus().offer(Fakes.bench(new Fakes.OtherBench(player.getInventory()))) != null, "another mod's still works, though JEI wraps both alike");
    }

    /** A full page of recipes, asked every second while the window is open, in a pack with 20,000. */
    static void quick(GameTestHelper h) {
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        Core jei = new Core(h, all(h), player);
        Book book = book(h);
        List<RecipeHolder<CraftingRecipe>> game = crafting(h), many = new ArrayList<>(game);
        for (int i = 0; many.size() < 20_000; i++) many.add(new RecipeHolder<>(key("testmod:r" + i), game.get(i % game.size()).value()));
        jei.recipes.addRecipes(RecipeTypes.CRAFTING, many);
        jei.sorted();
        jei.transfers.addRecipeTransferHandler(Fakes.Bench.class, null, RecipeTypes.CRAFTING, 0, 9, 9, 45);
        jei.ready();
        for (int i = 0; i < 36; i++) player.getInventory().setItem(i, new ItemStack(Items.OAK_PLANKS, 64));
        Fakes.Bench menu = new Fakes.Bench(player.getInventory());
        player.containerMenu = menu;
        var screen = Fakes.bench(menu);
        Kind<?> crafting = kind(book, "minecraft:crafting");
        List<String> names = List.of("piston", "stick", "chest", "crafting_table", "ender_eye", "clock", "hopper", "dispenser");
        List<Page> pages = names.stream().map(n -> page(h, book, "minecraft:" + n)).toList();
        for (int round = 0; round < 4; round++) {
            long from = System.nanoTime();
            for (int i = 0; i < pages.size(); i++) check(h, jei.source.offer(screen, crafting, key("minecraft:" + names.get(i)), pages.get(i)) != null, "a + for " + names.get(i));
            long took = System.nanoTime() - from;
            Viewer.LOG.info("20,000 recipes: the + of {} recipes in {} ms, round {}", pages.size(), took / 1e6, round);
            check(h, took < (round == 0 ? 500_000_000L : 50_000_000L), "it must not be felt: see the log");
        }
    }
}
