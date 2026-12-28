package com.ak.vexi.jei;

import com.ak.vexi.api.Area;
import com.ak.vexi.api.Ask;
import com.ak.vexi.book.Places;
import com.ak.vexi.client.Drag;
import com.ak.vexi.api.client.Source;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.handlers.IGuiProperties;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static com.ak.vexi.jei.BridgeTests.all;
import static com.ak.vexi.jei.BridgeTests.ask;
import static com.ak.vexi.jei.BridgeTests.check;

/** What mods told JEI about their screens, through JEI's own helper. */
final class ScreenTests {
    private ScreenTests() {}

    /** A slot for an item at 10, 10 and one for a liquid at 40, 10. Does not take dirt; a click with shift only takes stone. */
    private static final class Filter<S extends Screen> implements IGhostIngredientHandler<S> {
        final List<String> heard = new ArrayList<>();

        @Override
        public <I> List<Target<I>> getTargetsTyped(S screen, ITypedIngredient<I> thing, boolean start) {
            heard.add("asked " + start);
            boolean item = thing.getType() == VanillaTypes.ITEM_STACK;
            if (item && thing.getItemStack().orElseThrow().is(Items.DIRT)) return List.of();
            if (item && thing.getItemStack().orElseThrow().is(Items.LAVA_BUCKET)) return List.of();
            if (!item && thing.getType() != NeoForgeTypes.FLUID_STACK) return List.of();
            return List.of(new Target<>() {
                @Override
                public Rect2i getArea() {
                    return new Rect2i(item ? 10 : 40, 10, 16, 16);
                }

                @Override
                public void accept(I got) {
                    heard.add("got " + (got instanceof ItemStack s ? s.getItem() : net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(((net.neoforged.neoforge.fluids.FluidStack) got).getFluid())));
                }
            });
        }

        @Override
        public void onComplete() {
            heard.add("done");
        }

        @Override
        public <I> boolean quickMove(S screen, ITypedIngredient<I> thing) {
            boolean takes = thing.getItemStack().filter(s -> s.is(Items.STONE)).isPresent();
            if (takes) heard.add("sent");
            return takes;
        }
    }

    static void drops(GameTestHelper h) {
        Core jei = new Core(h, all(h));
        Filter<Fakes.BenchScreen> filter = new Filter<>();
        jei.screens.addGhostIngredientHandler(Fakes.BenchScreen.class, filter);
        jei.ready();
        var screen = Fakes.bench(null);
        Source.Drops d = jei.source.drops(screen, ask(Items.CLOCK));
        check(h, d != null && d.places().size() == 1 && d.places().getFirst().area().equals(new Area(10, 10, 16, 16)) && d.places().getFirst().marked(), "one place, not twice");
        d.places().getFirst().take();
        d.done().run();
        check(h, filter.heard.equals(List.of("asked true", "got minecraft:clock", "done")), "taken, then done: " + filter.heard);
        check(h, jei.source.drops(screen, ask(Items.DIRT)) == null, "nowhere for dirt");
        filter.heard.clear();
        d = jei.source.drops(screen, ask(Items.LAVA_BUCKET));
        check(h, d != null && d.places().getFirst().area().x() == 40, "what is in a bucket goes into a liquid's slot");
        d.places().getFirst().take();
        check(h, filter.heard.getLast().equals("got minecraft:lava"), "lava, not the bucket: " + filter.heard);
        check(h, jei.source.send(screen, ask(Items.STONE)) && filter.heard.getLast().equals("sent") && !jei.source.send(screen, ask(Items.CLOCK)), "a click with shift, if the mod takes it");
        check(h, jei.source.drops(Fakes.make(Fakes.FilterScreen.class), ask(Items.CLOCK)) == null, "another screen has none");
    }

    /** The mouse, from the press to the release. */
    static void drag(GameTestHelper h) {
        Core jei = new Core(h, all(h));
        Filter<Fakes.BenchScreen> filter = new Filter<>();
        jei.screens.addGhostIngredientHandler(Fakes.BenchScreen.class, filter);
        jei.ready();
        var screen = Fakes.bench(null);
        List<String> heard = filter.heard;
        Supplier<Source.Drops> pick = () -> jei.source.drops(screen, ask(Items.CLOCK));
        int[] clicks = {0};
        Drag d = new Drag(300, 100, 1000, pick.get(), () -> clicks[0]++);
        check(h, !d.lit(1100) && d.lit(1300), "a short click lights nothing up");
        d.release(303, 102);
        check(h, clicks[0] == 1 && heard.equals(List.of("asked true", "done")), "it was a click: " + heard);

        heard.clear();
        d = new Drag(300, 100, 1000, pick.get(), () -> clicks[0]++);
        d.move(200, 60);
        check(h, d.isMoving() && d.lit(1001), "on its way");
        d.release(12, 12);
        d.end();
        check(h, clicks[0] == 1 && heard.equals(List.of("asked true", "got minecraft:clock", "done")), "dropped, and done only once: " + heard);

        heard.clear();
        d = new Drag(300, 100, 1000, pick.get(), () -> clicks[0]++);
        d.release(200, 200);
        check(h, clicks[0] == 1 && heard.equals(List.of("asked true", "done")), "beside it: nothing happens");

        heard.clear();
        d = new Drag(300, 100, 1000, pick.get(), () -> clicks[0]++);
        d.end();
        d.release(12, 12);
        check(h, clicks[0] == 1 && heard.equals(List.of("asked true", "done")), "the screen closed before: nothing is taken any more");
    }

    static void beside(GameTestHelper h) {
        Core jei = new Core(h, all(h));
        int[] asked = {0};
        jei.screens.addGuiContainerHandler(Fakes.BenchScreen.class, new IGuiContainerHandler<Fakes.BenchScreen>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(Fakes.BenchScreen s) {
                if (++asked[0] > 2) throw new IllegalStateException("broken");
                return List.of(new Rect2i(200, 20, 30, 40), new Rect2i(0, 0, 0, 0));
            }
        });
        jei.screens.addGuiScreenHandler(Fakes.FilterScreen.class, s -> (IGuiProperties) Proxy.newProxyInstance(ScreenTests.class.getClassLoader(), new Class<?>[]{IGuiProperties.class}, (self, m, args) -> switch (m.getName()) {
            case "guiLeft" -> 100;
            case "guiTop" -> 50;
            case "guiXSize" -> 180;
            case "guiYSize" -> 120;
            default -> 0;
        }));
        jei.ready();
        var screen = Fakes.bench(null);
        var taken = jei.source.taken(screen);
        check(h, taken.equals(List.of(new Area(200, 20, 30, 40))), "the panel, and not the empty one: " + taken);
        check(h, taken.equals(jei.source.taken(screen)), "the same again, so nothing is laid out anew every tick");
        Places list = Places.list(196, 427, 240, taken);
        for (int i = 0; i < list.size(); i++) check(h, list.xs()[i] >= 230 || list.xs()[i] + 18 <= 200 || list.ys()[i] >= 60 || list.ys()[i] + 18 <= 20, "no cell on the panel");
        check(h, jei.source.taken(screen).isEmpty() && jei.source.taken(screen).isEmpty() && asked[0] == 3, "one that breaks is not asked again");
        check(h, jei.source.window(Fakes.make(Fakes.FilterScreen.class)).equals(new Area(100, 50, 180, 120)), "a window without slots has the list beside it");
        check(h, jei.source.window(Fakes.make(Other.class)) == null, "any other has not");
        check(h, jei.source.drops(Fakes.make(Fakes.FilterScreen.class), Ask.of(new ItemStack(Items.CLOCK))) == null, "nor does it take anything");
    }

    private static final class Other extends Screen {
        private Other() {
            super(null);
        }
    }

    /** JEI's list makes room for VEXI's, through a setting JEI really has. */
    @SuppressWarnings({"removal", "deprecation"})
    /** Another mod's arrow: what it says, and that a click asks VEXI for its tabs. */
    static void arrows(GameTestHelper h) {
        Core jei = new Core(h, all(h));
        jei.screens.addGenericGuiScreenHandler(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class, new JeiGui.Window());
        jei.screens.addRecipeClickArea(Fakes.BenchScreen.class, 80, 30, 24, 16, Core.PRESS);
        jei.ready();
        var screen = Fakes.bench(null);
        List<Object> asked = new ArrayList<>();
        jei.source.gui(proxy(mezz.jei.api.runtime.IRecipesGui.class, (m, args) -> {
            asked.add(m.getName());
            asked.add(args[0]);
            return null;
        }));
        check(h, jei.source.hint(screen, 185, 85).size() == 1 && jei.source.hint(screen, 85, 35).isEmpty(), "told from the window's corner, not the screen's");
        check(h, jei.source.click(screen, 185, 85) && asked.equals(List.of("showTypes", List.of(Core.PRESS))), "a click asks for its recipes: " + asked);
        check(h, !jei.source.click(screen, 205, 85) && asked.size() == 2, "beside it nothing happens");
        screen.width = 0;
        check(h, jei.source.hint(screen, 185, 85).isEmpty(), "a screen that is not laid out yet has no places");
    }

    /** What another mod may ask to be shown. */
    static void topics(GameTestHelper h) {
        Core jei = new Core(h, all(h));
        jei.ready();
        var book = com.ak.vexi.client.ViewerClient.book();
        jei.recipes.addRecipes(Core.PRESS, List.of(new Core.Press(new ItemStack(Items.IRON_INGOT), new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA, 250), new ItemStack(Items.HEAVY_CORE)),
                new Core.Press(new ItemStack(Items.COPPER_INGOT), new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 250), new ItemStack(Items.CLOCK))));
        var press = jei.source.topic(List.of(Core.PRESS), book);
        check(h, press != null && !press.both(), "a mod's tab, which is only a list");
        var found = press.find().find(true);
        int all = (int) jei.recipes.createRecipeLookup(Core.PRESS).get().count();
        check(h, found.size() == 1 && found.getFirst().count() == all && all > 0, "with all its recipes: " + all);
        check(h, jei.source.topic(List.of(), book) == null && jei.source.topic(List.of(mezz.jei.api.recipe.types.IRecipeType.create("testmod", "nothing", String.class)), book) == null, "none for a tab that is not there");
        check(h, press.equals(press) && press.key().equals(jei.source.topic(List.of(Core.PRESS), book).key()), "asked twice it is the same one");

        Core.Press one = jei.recipes.createRecipeLookup(Core.PRESS).get().findFirst().orElseThrow();
        var thing = jei.ingredients.createTypedIngredient(VanillaTypes.ITEM_STACK, one.out(), false).orElseThrow();
        var topic = jei.source.topic(thing);
        check(h, topic != null && topic.both() && topic.title() != null && topic.title().getString().equals(one.out().getHoverName().getString()), "a thing by its own name");
        check(h, topic.find().find(false).stream().anyMatch(f -> f.id().equals(Core.PRESS.getUid()) && f.count() > 0), "with what makes it");
    }

    /** JEI starts without its screens, and what mods ask of them is VEXI's to answer. */
    static void instead(GameTestHelper h) {
        List<String> told = new ArrayList<>();
        new Bridge.Plugin().configureJei(proxy(mezz.jei.api.runtime.IJeiFeatures.class, (m, args) -> {
            told.add(m.getName());
            return null;
        }));
        check(h, told.equals(List.of("disableJeiGui")), "JEI's screens are off: " + told);
        told.clear();
        Core jei = new Core(h, all(h));
        JeiGui.into(proxy(mezz.jei.api.registration.IRuntimeRegistration.class, (m, args) -> {
            if (m.getName().equals("getIngredientManager")) return jei.ingredients;
            told.add(m.getName());
            return null;
        }), jei.source);
        check(h, told.containsAll(List.of("setRecipesGui", "setIngredientListOverlay", "setIngredientFilter", "setBookmarkOverlay")) && told.size() == 4, "all of them are VEXI's: " + told);
        check(h, JeiGui.as(ask(Items.CLOCK), VanillaTypes.ITEM_STACK).is(Items.CLOCK) && JeiGui.as(ask(Items.CLOCK), NeoForgeTypes.FLUID_STACK) == null && JeiGui.as(null, VanillaTypes.ITEM_STACK) == null, "an item is an item");
        check(h, JeiGui.as(ask(Items.LAVA_BUCKET), NeoForgeTypes.FLUID_STACK).getAmount() == 1000, "a bucket is a liquid too");
    }

    static void list(GameTestHelper h) {
        List<String> names = new java.util.ArrayList<>();
        try {
            new mezz.jei.common.config.ClientConfigs(recorder(net.mezzdev.config.api.schema.builder.IConfigSchemaBuilder.class, names), false, null);
        } catch (NullPointerException e) {}   // the recorder has no values to give; by then the names are known
        check(h, names.contains("addBoolean " + JeiList.NAME), "JEI has the setting: " + names);

        Object[] on = {true};
        int[] writes = {0};
        var value = (mezz.jei.api.runtime.config.IJeiConfigValue<?>) proxy(mezz.jei.api.runtime.config.IJeiConfigValue.class, (m, args) -> switch (m.getName()) {
            case "getName" -> JeiList.NAME;
            case "getValue" -> on[0];
            case "set" -> {
                on[0] = args[0];
                writes[0]++;
                yield true;
            }
            default -> null;
        });
        var part = proxy(mezz.jei.api.runtime.config.IJeiConfigCategory.class, (m, args) -> List.of(value));
        var file = proxy(mezz.jei.api.runtime.config.IJeiConfigFile.class, (m, args) -> List.of(part));
        List<Boolean> told = new java.util.ArrayList<>();
        JeiList list = new JeiList(proxy(mezz.jei.api.runtime.config.IJeiConfigManager.class, (m, args) -> List.of(file)), told::add);
        JeiSource source = new JeiSource(() -> null);
        source.shown(true);   // JEI has not started yet
        source.list(list);
        for (int i = 0; i < 3; i++) source.shown(true);
        check(h, on[0].equals(true) && writes[0] == 0 && told.isEmpty(), "both on: nothing to do");
        source.shown(false);
        check(h, on[0].equals(false) && writes[0] == 1 && told.isEmpty(), "VEXI's key switches both, once");
        on[0] = true;
        source.shown(false);
        check(h, told.equals(List.of(true)) && writes[0] == 1, "another mod's button switches VEXI's list");
        source.shown(true);
        on[0] = false;
        source.shown(true);
        check(h, told.equals(List.of(true, false)) && on[0].equals(false), "and back: " + told);
        JeiList none = new JeiList(proxy(mezz.jei.api.runtime.config.IJeiConfigManager.class, (m, args) -> List.of()), told::add);
        none.follow(false);
        none.follow(true);   // a JEI without the setting: said once, nothing breaks
    }

    private interface Answer {
        Object to(java.lang.reflect.Method m, Object[] args);
    }

    private static <T> T proxy(Class<T> type, Answer answer) {
        return type.cast(java.lang.reflect.Proxy.newProxyInstance(ScreenTests.class.getClassLoader(), new Class<?>[]{type}, (self, m, args) -> answer.to(m, args)));
    }

    /** A builder that only writes down what is added to it. */
    private static <T> T recorder(Class<T> type, List<String> names) {
        return proxy(type, (m, args) -> {
            if (m.getName().startsWith("add") && args != null && args[0] instanceof String name) names.add(m.getName() + " " + name);
            Class<?> r = m.getReturnType();
            return r.isInterface() ? recorder(r, names) : r == boolean.class ? (Object) false : r == int.class ? (Object) 0 : null;
        });
    }
}
