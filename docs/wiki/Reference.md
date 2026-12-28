# Reference

Every public class and method of the API, with the notes from its source. This page is made from the code, so it is never behind.

`@Nullable` means that it may be null. Everything else never is.

## Your plugin

In `com.ak.vexi.api.client`.

### VexiPlugin

Put this on a class that implements `Plugin` and has a constructor without parameters. VEXI finds it by itself. Nobody else loads the class, so your mod runs without VEXI too, and on a server, as long as nothing else in it names the class.

- **`String[] needs()`**<br>Ids of mods that must be there too, or the class is not loaded: for a plugin about another mod's things.

### Plugin

What a mod tells VEXI. Mark the class with `VexiPlugin` and override what you need. All of it is called on the game's thread. If one of them throws, the log says so, and VEXI and the other plugins go on.

- **`void screens(AddScreens screens)`**<br>Once, when the game has loaded: what your screens have to do with the viewer.
- **`void items(AddItems items)`**<br>Each time the item list is read: when a world is joined, and when the tags, the language or the resources change.
- **`void recipes(AddRecipes recipes)`**<br>Each time the recipes are read, right after `items`.
- **`void ready(Known known)`**<br>The new recipes are there and can be asked.

### AddScreens

Where a plugin tells how its screens and the viewer go together. What is said about a screen's class goes for the classes made from it too. All places on a screen are the whole window's pixels: leftPos and topPos are part of them.

- **`<S extends Screen> void keepClear(Class<S> screen, Function<S, List<Area>> areas)`**<br>Asked every tick for parts beside the window, such as side panels and tabs. The item list and the favourites keep clear of them.
- **`<S extends Screen> void listBeside(Class<S> screen, Function<S, @Nullable Area> window)`**<br>Shows the item list beside a screen that has no slots. Where its window is, asked every tick; null for no list now.
- **`void noList(Class<? extends Screen> screen)`**<br>Never shows the item list beside this screen.
- **`<S extends Screen> void arrow(Class<S> screen, Function<S, @Nullable Arrow> arrow)`**<br>A machine's arrow: a click on it shows what the machine makes. null while there is none.
- **`<S extends Screen> void under(Class<S> screen, Under<S> under)`**<br>What lies in this screen without being a slot, as the liquid in a tank: the keys for recipes, uses and the tree work on it. Item slots work by themselves.
- **`<S extends Screen> void drops(Class<S> screen, BiFunction<S, Ask, List<Source.Drop>> places)`**<br>Where a thing from the item list may be dropped, as a filter's slots. Asked when the player picks one up; an empty list for nowhere. The places light up while it is dragged.
- **`<S extends Screen> void send(Class<S> screen, BiPredicate<S, Ask> taken)`**<br>Shift and a click on a thing in the item list: whether your screen took it, as into its first free filter slot.
- **`void plus(Class<? extends AbstractContainerMenu> menu, Identifier kind, int... slots)`**<br>The + for a machine's window: it lays a recipe of this kind into these slots from what the player carries, Shift as often as fits. Everything on the server is done as if the player had moved it by hand. Works if VEXI is on the server too.
  - `slots`: the numbers of the menu's slots that take what the page's IN and KEPT slots hold, in the page's order. Slots of the page with a liquid or stuff are passed over and need no number
- **`void plus(Filler filler)`**<br>A + that does whatever you like, as locking a machine to the recipe. Asked before all others.
- **`void paint(Identifier kind, Painter painter)`**<br>Draws on the pages of a kind, your own or another's.
- **`void source(Source source)`**<br>Recipes that are looked up only when asked for. Rarely needed: see `Source`.

#### AddScreens.Arrow

Where a click on a machine's screen shows its recipes, and the kinds it shows: the first of them there is.

Its parts:

- `area` (`Area`)
- `kinds` (`Identifier...`)

- **`Arrow(int x, int y, int w, int h, Identifier... kinds)`**

#### AddScreens.Under

What lies at a point of a screen.

- **`@Nullable Ask at(S screen, double mx, double my)`**<br>The thing at this point, or null for nothing.

### Painter

Draws on the pages of a kind with code, for what `Page.Part` can not say: a turning mob, a bar that follows the mouse. Added with `AddScreens.paint`. The page still says what the recipe takes and makes. One that throws is not asked again.

- **`void behind(GuiGraphicsExtractor g, Shown page)`**<br>Before anything else of the page.
- **`void over(GuiGraphicsExtractor g, Shown page)`**<br>After everything else of the page.
- **`boolean click(Shown page, int button)`**<br>A click on the page that hit no slot: whether it did something. button: 0 left, 1 right.

#### Painter.Shown

A page on screen.

Its parts:

- `recipe` (`Object`): as its kind knows it
- `page` (`Page`)
- `x` (`int`): the page's upper left corner in the window, with y
- `y` (`int`)
- `mouseX` (`int`)
- `mouseY` (`int`)

- **`boolean over(int px, int py, int w, int h)`**<br>Whether the mouse is in this rectangle of the page.

### Filler

What the + on a recipe does in a menu. A mod adds its own with `AddScreens.plus`.

- **`@Nullable Offer offer(AbstractContainerMenu menu, Kind<?> kind, @Nullable ResourceKey<Recipe<?>> recipe, Page page)`**<br>What it can do for this recipe in this menu, or null for nothing: then there is no +.

#### Filler.Offer

Its parts:

- `can` (`boolean`): whether it works now; if not, the + is grey and slots are marked red
- `tip` (`Component`): what the + says
- `run` (`Consumer<Boolean>`): does it, told whether shift is held
- `wrong` (`Predicate<Slot>`, or null): which slots are marked when it does not work, or null for those that lack something the player does not carry
- `own` (`Own`, or null): for one that marks and says things its own way, or null
- `times` (`Times`, or null): for one that can lay out so many at once, or null

- **`Offer(boolean can, Component tip, Consumer<Boolean> run, @Nullable Predicate<Slot> wrong, @Nullable Own own)`**
- **`Offer(boolean can, Component tip, Consumer<Boolean> run, @Nullable Predicate<Slot> wrong)`**
- **`Offer(boolean can, Component tip, Consumer<Boolean> run)`**
- **`static Offer no(Component why, Predicate<Slot> wrong)`**<br>It does not work, and these slots are why.

#### Filler.Own

more: lines under the tip. tint: laid over the +, 0 for nothing. marks: drawn on the recipe while the mouse is on the +; x and y are the recipe's place in the window.

Its parts:

- `more` (`List<Component>`)
- `tint` (`int`)
- `marks` (`Marks`)

#### Filler.Times

most: how often the recipe can be made of what is there. run: lays it out this often.

Its parts:

- `most` (`int`)
- `run` (`IntConsumer`)

#### Filler.Marks

- **`void draw(GuiGraphicsExtractor g, int mx, int my, int x, int y)`**

### Source

Recipes the viewer does not hold itself: they are looked up when someone asks, and may draw themselves. For another viewer's pages, or for so many recipes that they can not be listed; a mod with its own recipes is better off with `AddRecipes`, whose pages are looked up faster and look like all others. Added with `AddScreens.source`. Everything here is called on the game's thread.

- **`List<ItemStack> items(List<ItemStack> all)`**<br>The item list as it should be shown: some taken out, others added. Called each time the viewer reads its recipes.
- **`List<Found> find(Ask ask, boolean uses, Known known)`**<br>What makes the thing, or what it goes into. known: what the viewer holds itself, so nothing is shown twice.
- **`Filler.@Nullable Offer offer(AbstractContainerScreen<?> screen, Kind<?> kind, @Nullable ResourceKey<Recipe<?>> key, Page page)`**<br>What the + of one of the viewer's own recipes does in this menu, if no `Filler` knows it.
- **`boolean look(Screen screen, double mx, double my, boolean uses)`**<br>R or U on something in this screen that is no slot, as the liquid in a tank: whether its recipes are open now.
- **`boolean click(AbstractContainerScreen<?> screen, double mx, double my)`**<br>A click on something in this screen that shows recipes, as a machine's arrow: whether they are open now.
- **`List<Component> hint(AbstractContainerScreen<?> screen, double mx, double my)`**<br>What such a place says while the mouse is on it, or nothing.
- **`void shown(boolean on)`**<br>Whether the viewer's item list is switched on. Called every tick while a screen is open, so that another viewer's list can make room.
- **`@Nullable Area window(Screen screen)`**<br>Where the window of a screen without slots is, if the item list should stand beside it. Asked every tick, as the next.
- **`List<Area> taken(Screen screen)`**<br>What stands beside a screen's window: the item list keeps clear of it.
- **`@Nullable Drops drops(Screen screen, Ask thing)`**<br>A thing is picked up from the item list: where it may be dropped, or null for nowhere.
- **`boolean send(Screen screen, Ask thing)`**<br>A click with shift on a thing in the item list: whether it went somewhere.

#### Source.Found

A tab. One with the id of a kind the viewer has joins that kind's tab.

Its parts:

- `id` (`Identifier`)
- `title` (`Component`)
- `icon` (`Picture`, or null): on the tab, or null for the first station
- `stations` (`List<ItemStack>`)
- `count` (`int`): how many recipes
- `recipe` (`IntFunction<Made>`, or null): makes one of them; called when it comes on screen. null if it can not be shown
- `hidden` (`Set<ResourceKey<Recipe<?>>>`): the viewer's own recipes that should not be shown

#### Source.Topic

Something to look up that the viewer itself does not know: a gas, or a choice of tabs. Opened with `Vexi.showTopic`.

Its parts:

- `key` (`Object`): the same for the same thing
- `title` (`Component`, or null): null for the name of the tab that is open, as its picture then
- `picture` (`Picture`, or null)
- `kinds` (`List<Identifier>`): the viewer's own kinds that are shown whole with it
- `both` (`boolean`): whether it has recipes and uses; else the two words at the foot are left out
- `find` (`Lookup`)

#### Source.Topic.Lookup

- **`List<Found> find(boolean uses)`**

#### Source.Picture

16 by 16 pixels.

- **`void draw(GuiGraphicsExtractor g, int x, int y)`**

#### Source.Made

One recipe: a page like any other, or one that draws itself, then the page only says how large it is. plus: its +, or null for none. holds: the slots of one that draws itself, for the recipe tree; their places do not matter.

Its parts:

- `page` (`Page`)
- `live` (`Live`, or null)
- `plus` (`Plus`, or null)
- `holds` (`Supplier<Page>`, or null)

- **`static Made of(Page page)`**
- **`static Made of(Live live, int width, int height)`**
- **`Made with(Plus plus)`**
- **`Made holding(Supplier<@Nullable Page> holds)`**
- **`@Nullable Page contents()`**<br>What it takes and makes, or null if only its mod knows.

#### Source.Plus

What the + does in the menu of this screen, or null for no +. Asked again every second.

- **`Filler.@Nullable Offer offer(AbstractContainerScreen<?> screen)`**

#### Source.Drops

done: called once when it was dropped, anywhere.

Its parts:

- `places` (`List<Drop>`)
- `done` (`Runnable`)

#### Source.Drop

One place where a thing may be dropped.

- **`Area area()`**
- **`boolean marked()`**<br>Whether the viewer shows that it can be dropped here.
- **`void take()`**<br>It was dropped here.
- **`static Drop of(Area area, Runnable take)`**

#### Source.Live

A recipe on screen that draws itself and listens to the mouse. All places are the whole window's pixels.

- **`void place(int x, int y)`**
- **`void draw(GuiGraphicsExtractor g, int mx, int my)`**
- **`List<Area> solid()`**<br>Where its slots and pictures are on the screen. A long line of its text is made smaller to end before them.
- **`void tip(GuiGraphicsExtractor g, int mx, int my)`**<br>Its tooltip; only called while the mouse is on it.
- **`@Nullable Ask under(double mx, double my)`**<br>The thing under the mouse that can be looked up, or null.
- **`boolean look(double mx, double my, boolean uses)`**<br>R, U or a click on something that is neither item nor liquid: whether its recipes are open now.
- **`void tick()`**
- **`boolean press(double mx, double my, InputConstants.Key key, InputWithModifiers with, boolean down)`**<br>A mouse button or key goes down, or comes up again: whether that did something.
- **`boolean drag(double mx, double my, InputConstants.Key button, double dx, double dy)`**
- **`boolean scroll(double mx, double my, double dx, double dy)`**

### Vexi

What a mod may ask of the viewer, and have it do, at any time on the game's thread. From a mod that runs without VEXI too, ask if "vexi" is loaded first.

- **`static Known known()`**<br>All the viewer holds now; empty until a world's recipes are read.
- **`static void refresh()`**<br>Reads the items and recipes again beside the game, as a plugin would say something else now. The old ones stay until it is done.
- **`static void showRecipes(Ask thing)`**<br>Opens what makes a thing, whether or not anything does.
- **`static void showUses(Ask thing)`**<br>Opens what a thing goes into.
- **`static boolean showKind(Identifier... kinds)`**<br>Opens all recipes of the first of these kinds there is, as a click on a machine's arrow does. False if there are none, or the viewer is switched off.
- **`static void showTopic(Source.Topic topic, boolean uses)`**<br>Opens something the viewer does not know itself: see `Source.Topic`.
- **`static void showTree(Ask thing)`**<br>Opens the recipe tree of a thing; adds it to the player's trees if it is not among them.
- **`static @Nullable Screen behind()`**<br>The screen the recipe window or the trees were opened from, or null if neither is open.
- **`static boolean isListed()`**<br>Whether the item list stands beside the screen that is open now.
- **`static void showList(boolean on)`**<br>Switches the item list on or off, as its key does.
- **`static List<ItemStack> visible()`**<br>The items on the page of the list that shows.
- **`static List<ItemStack> found()`**<br>All items that fit what is typed.
- **`static String search()`**<br>What is typed in the search box.
- **`static void search(String text)`**<br>Types this into the search box.
- **`static boolean isTyping()`**<br>Whether the search box has the cursor, so that keys are letters.
- **`static @Nullable Ask underInList()`**<br>What the mouse is on in the item list or the favourites, or null.
- **`static @Nullable Ask underInWindow()`**<br>What the mouse is on in the recipe window, or null.

## Recipes and items

In `com.ak.vexi.api`.

### AddRecipes

Where a plugin adds its recipes and changes others'. Given to it each time the server's recipes arrive, on the game's thread; the pages themselves are made beside it. A mod whose recipes answer Recipe.display() with one of the game's displays needs nothing: they are shown by themselves, as long as the mod sends them to the client (OnDatapackSyncEvent.sendRecipes).

What is said here about a kind goes for any kind VEXI holds: the game's, named after their recipe types (minecraft:smelting), and any plugin's, added before or after. It does not reach the tabs that come from JEI's plugins.

- **`AddRecipes(RegistryAccess registries, RecipeMap recipes)`**
- **`RegistryAccess registries()`**<br>Every registry, with what data packs added.
- **`RecipeMap recipes()`**<br>Every recipe the server sent.
- **`void add(Kind<?> kind)`**<br>Adds one, after those already there. One of the same id takes the other's place, the game's too.
- **`void addStations(Identifier kind, ItemLike... blocks)`**<br>More blocks that do an existing kind: another furnace.
- **`void addBuild(ItemLike controller, List<ItemStack> blocks)`**<br>The blocks a multiblock takes besides its controller. The controller gets a tab with them, and its recipe tree a branch.
- **`void addAbout(Ask thing, Component... text)`**<br>A text about a thing, on a tab of its own: how it is found, what it is good for. Each call makes a page. Long lines are broken.
  - `thing`: what it is about: also a liquid or `Stuff`
- **`void addAbout(ItemLike item, Component... text)`**
- **`void addAbout(List<Ask> things, Component... text)`**<br>One text about several things.
- **`void addWork(Identifier kind, Work.Worker worker)`**<br>How fast each machine does a kind's recipes and what it runs on. Without it a page's own time and the kind's first station count. The last to say it for a kind counts. The recipe window shows it too: the power under the time if all machines run on the same, and each machine's speed over the arrow.
- **`void addPlanned(Kind<?> kind)`**<br>Ways only the factory planner knows, without pages in the recipe window: what drips from a tree tap, what a turbine makes of steam. They need `addWork` too. Of a kind that has pages as well the planner takes these instead. The first way for a thing is the usual one; more of the same kind are for what is left over, as another fuel.
- **`void claim(RecipeType<?> type)`**<br>Says that this mod shows a recipe type itself, so the viewer does not add a plain page for it. A kind with the type's id says so already.
- **`void hideKind(Identifier kind)`**<br>Leaves out a whole kind.
- **`void hide(ResourceKey<Recipe<?>> recipe)`**<br>Leaves out one recipe, wherever it is shown.
- **`void change(Identifier kind, Change change)`**<br>Changes the pages of a kind, another mod's too: a line below, a note on a slot, a picture. Several change it one after another. Called away from the game's thread and again each time a page is looked at, so it may only read, and must be quick.
- **`void putBefore(Identifier kind, Identifier other)`**<br>Puts a kind's tab before another's.
- **`List<Kind<?>> finish()`**<br>The kinds that were added, with their stations and changes; those without recipes are left out. For your tests, too.

#### AddRecipes.Change

What changes a page.

- **`@Nullable Page change(Page page, Object recipe, @Nullable ResourceKey<Recipe<?>> key)`**
  - `recipe`: as its kind knows it; for the game's kinds use the key
  - `key`: its name on the server, or null
  - gives the page to show, or null to leave this recipe out

#### AddRecipes.About

What `addAbout` was told.

Its parts:

- `things` (`List<Ask>`)
- `text` (`List<Component>`)

### AddItems

Where a plugin changes the item list and says things about items. Given to it each time the list is read, on the game's thread. The list begins with what the creative search shows, in its order.

- **`AddItems(RegistryAccess registries, List<ItemStack> items)`**
- **`RegistryAccess registries()`**<br>Every registry, with what data packs added.
- **`List<ItemStack> items()`**<br>The list as it is now, also with what will be hidden.
- **`void add(ItemStack... stacks)`**<br>Adds stacks at the end: something the creative tabs lack.
- **`void addAfter(ItemLike item, ItemStack... stacks)`**<br>Adds stacks behind the last one of this item, or at the end if it is not there.
- **`void hide(ItemLike... all)`**<br>Takes items out of the list. Their recipes stay: see `AddRecipes.hide`.
- **`void hide(Predicate<ItemStack> which)`**<br>Takes out every stack that fits, whoever added it.
- **`void addWords(ItemLike item, String... more)`**<br>More words to find an item by, besides its name: "ebf". Also in the player's language, with Component.translatable(...).getString().
- **`void addFamily(Identifier id, Predicate<ItemStack> has)`**<br>These share one cell with a + in the list. The first family that has an item takes it, before VEXI's own (colours, planks, pickaxes). May only read: it is asked away from the game's thread.
- **`void addFamily(TagKey<Item> tag)`**
- **`void alone(Predicate<ItemStack> which)`**<br>These have a cell of their own each, though VEXI would put them together.
- **`void variants(ItemLike item, Function<ItemStack, @Nullable Object> what)`**<br>Tells the stacks of one item apart by what is in them, so looking up one finds only its recipes: which gas a canister holds, but not how full it is. Potions and enchanted books are told apart already.
  - `what`: the part that matters, compared with equals; null for a plain one, which stands for all of them. May only read
- **`void addTip(Tip tip)`**<br>Lines under the name of things, wherever VEXI shows a tooltip, and only there.

#### AddItems.Tip

Lines under a thing's name.

- **`List<Component> of(Ask thing)`**<br>The lines for this thing, or an empty list. Asked on every frame while the mouse is on it, so it must be quick.

#### AddItems.Family

Which items share a cell: those of the same family. id: null for never together with others.

Its parts:

- `id` (`Identifier`, or null)
- `has` (`Predicate<ItemStack>`)

### Kind

One way of making things, a tab in the recipe window: crafting, smelting, one machine. Make one with `of` for recipe files or `of` for anything else, and give it to `AddRecipes.add`.

Its parts:

- `id` (`Identifier`)
- `title` (`Component`): the machine's name: "Made in ..."
- `icon` (`ItemStack`): what stands on its tab
- `stations` (`List<ItemStack>`): every block or tool that does it, the usual one first; none for what is no making in a machine, like fuel
- `recipes` (`List<R>`): what it makes, any objects
- `page` (`Function<R, Page>`, or null): draws one of them. Called away from the game's main thread, and again each time one is looked at, so it may only read; one that throws or gives null is left out
- `key` (`Function<R, ResourceKey<Recipe<?>>>`, or null): the recipe's own key, for the + button and for telling recipes apart, or null

- **`Kind(Identifier id, Component title, List<ItemStack> stations, List<R> recipes, Function<R, @Nullable Page> page, Function<R, @Nullable ResourceKey<Recipe<?>>> key)`**<br>With its first station on the tab.
- **`static <I extends RecipeInput, T extends Recipe<I>> Builder<RecipeHolder<T>> of(RecipeMap recipes, RecipeType<T> type, Function<T, @Nullable Page> page)`**<br>Every recipe of one type that the server sent. The kind has the type's id and each recipe its own key, so the + and choices in trees work by themselves. The server only sends types some mod asks for: call `sendRecipes(yourType)` in NeoForge's OnDatapackSyncEvent.
- **`static <R> Builder<R> of(Identifier id, Collection<R> recipes, Function<R, @Nullable Page> page)`**<br>Anything else that can be listed: any objects, and how a page is made of one.

#### Kind.Builder

What makes a kind step by step. Only the stations matter for most; without a title the first station's name is taken.

- **`Builder<R> stations(ItemLike... blocks)`**<br>The blocks or tools that do it, the usual one first.
- **`Builder<R> title(Component title)`**
- **`Builder<R> icon(ItemStack icon)`**<br>What stands on the tab, if not the first station.
- **`Builder<R> key(Function<R, @Nullable ResourceKey<Recipe<?>>> key)`**<br>Each recipe's name on the server, if it has one.
- **`Kind<R> build()`**

### Page

One recipe as it is drawn: slots, an arrow, the time under the arrow and short lines of text below. Only data, so it is made and tested without a screen. Pages of every mod look alike: use `flow`, which places everything, unless the places themselves say something, as a crafting grid's do. For a page all your own use `canvas`.

Its parts:

- `width` (`int`): how much room the slots take. The window is 190 pixels wide and grows for a page over 174, or over 153 when it has a +
- `height` (`int`)
- `slots` (`List<Slot>`)
- `arrowX` (`int`): where the arrow is, -1 for none
- `arrowY` (`int`)
- `ticks` (`int`): how long it takes, written under the arrow; 0 for not said
- `arrowNote` (`Component`, or null): the arrow's tooltip, or null
- `lines` (`List<Component>`): short lines below, broken where they are too long
- `extra` (`Extra`)

- **`static int CHART_W`**<br>The chart's size with its frame, a row's height under slots and in a list, and the width of a list.
- **`Page(int width, int height, List<Slot> slots, int arrowX, int arrowY, int ticks, @Nullable Component arrowNote, List<Component> lines)`**
- **`static Page listed(Row row, From from, List<Slot> unseen)`**<br>One line of a list.
- **`static Page charted(Chart chart, From from, List<Slot> unseen, List<Component> lines)`**
- **`Page with(From from, List<Slot> unseen, List<Row> rows)`**<br>The same with where it comes from, and rows below the slots.
- **`boolean isListed()`**<br>One line of a list, close to the next.
- **`static int ARROW`**<br>Where the arrow and the result stand, right of up to three columns of slots.
- **`static Page flow(List<Slot> in, List<Slot> out, int ticks, List<Component> lines)`**<br>What goes in on the left, the arrow, what comes out on the right. ticks: how long it takes, 0 for not said. All pages of a kind made with this get the same slots in the recipe window, as many as its recipes need; the unused ones stay empty.
- **`static Page row(List<Slot> in, Slot out)`**<br>Up to three things side by side in an order that matters (a smithing table's), and one result.
- **`Page taking(int ticks)`**<br>The same, taking so long.
- **`Page plus(Component... more)`**<br>The same with more lines below.
- **`Page arrowNoted(Component note)`**<br>The same with this tooltip on its arrow.
- **`Page alsoFoundBy(Slot... unseen)`**<br>The same, also found by looking up these, which have no slot on it.
- **`Page drawn(Part... parts)`**<br>The same with these drawn on it too.
- **`static Page text(List<Component> lines, Slot... unseen)`**<br>Only text, broken where it is too long: what a thing is good for. unseen: what it is found by.
- **`static Canvas canvas(int width, int height)`**<br>An empty page of this size where everything stands where you put it.
- **`static Page grid(List<Slot> cells, int columns, Slot result, @Nullable Component arrowNote)`**<br>A crafting grid, at least 3 by 3: cells row by row, columns wide.

#### Page.Extra

What only some pages have.

Its parts:

- `unseen` (`List<Slot>`): what it is also found by, without a slot on the page
- `from` (`From`, or null): where the thing comes from, if not from a machine; then this stands under its name
- `chart` (`Chart`, or null): how much there is at each height
- `rows` (`List<Row>`): a small table: under the slots, or the whole page if there are none, one line in a long list
- `parts` (`List<Part>`): what else is drawn, in this order, under the slots and the arrow

- **`static Extra NONE`**
- **`Extra(List<Slot> unseen, @Nullable From from, @Nullable Chart chart, List<Row> rows)`**

#### Page.Part

Something drawn on a page that is no slot. All places are pixels from the page's upper left corner.

#### Page.Part.Words

A line of text.

Its parts:

- `x` (`int`)
- `y` (`int`)
- `text` (`Component`)
- `colour` (`int`)
- `align` (`float`): 0: it begins at x. 0.5: x is its middle. 1: it ends at x
- `small` (`boolean`): in the small size of the time under an arrow

#### Page.Part.Box

A filled rectangle; colour is 0xAARRGGBB.

Its parts:

- `x` (`int`)
- `y` (`int`)
- `w` (`int`)
- `h` (`int`)
- `colour` (`int`)

#### Page.Part.Image

A piece of a picture, at its own size.

Its parts:

- `x` (`int`)
- `y` (`int`)
- `w` (`int`)
- `h` (`int`)
- `texture` (`Identifier`): the file, as "mymod:textures/gui/press.png"
- `u` (`int`): where the piece begins in the file, with v
- `v` (`int`)
- `fileW` (`int`): how large the whole file is, with fileH
- `fileH` (`int`)

#### Page.Part.Filling

A picture that fills up over so many ticks, again and again: a flame, a bar, an arrow.

Its parts:

- `image` (`Image`)
- `ticks` (`int`)
- `way` (`Way`)

#### Page.Part.Cell

An empty slot of 18 pixels: one the machine has and this recipe leaves free.

Its parts:

- `x` (`int`)
- `y` (`int`)

#### Page.Part.Hover

Where the mouse finds a tooltip.

Its parts:

- `area` (`Area`)
- `tip` (`List<Component>`)

#### Page.Part.Way

To which side a picture fills.

- **`RIGHT`**
- **`LEFT`**
- **`UP`**
- **`DOWN`**

#### Page.From

title: "Dropped by Blaze". name: "Blaze".

Its parts:

- `title` (`Component`)
- `name` (`Component`)

#### Page.Chart

amounts: one for each height from "from" up, the most is 1. bottom and top: the heights the picture goes to. caption: stands below it. tip: over it.

Its parts:

- `bottom` (`int`)
- `top` (`int`)
- `from` (`int`)
- `amounts` (`float[]`)
- `caption` (`Component`)
- `tip` (`List<Component>`)

#### Page.Row

name on the left, value on the right, count before it. tip: when the mouse is over it.

Its parts:

- `name` (`Component`)
- `count` (`Component`, or null)
- `value` (`Component`)
- `tip` (`List<Component>`)

#### Page.Canvas

What makes a page piece by piece. Parts are drawn in the order they were added, then the arrow and the slots over them.

- **`Canvas slot(Slot slot, int x, int y)`**<br>A slot; x and y are the corner of its frame, 18 pixels wide.
- **`Canvas big(Slot slot, int x, int y)`**<br>A large slot of 26 pixels, for the result.
- **`Canvas arrow(int x, int y, int ticks)`**<br>VEXI's arrow, 23 by 15 pixels, with the time under it; ticks: 0 for not said.
- **`Canvas arrowNote(Component note)`**<br>The arrow's tooltip.
- **`Canvas text(Component text, int x, int y)`**<br>Text in the window's dark grey.
- **`Canvas image(Identifier texture, int x, int y, int w, int h)`**<br>A whole picture file of this size.
- **`Canvas tip(int x, int y, int w, int h, Component... tip)`**<br>Where the mouse finds a tooltip.
- **`Canvas add(Part part)`**<br>Any part.
- **`Canvas line(Component line)`**<br>A line below the page.
- **`Page build()`**

### Slot

One slot of a recipe. It holds items, or a liquid, or `Stuff`, never two of them. Make one with `item`, `items`, `fluid` or `stuff`; `Page.flow` and the others place it.

Its parts:

- `x` (`int`)
- `y` (`int`)
- `role` (`Role`)
- `items` (`List<ItemStack>`): what may lie in it, shown one after another. The first one's count is what the recipe takes
- `fluid` (`FluidStack`): a liquid and how much of it
- `stuff` (`Stuff`, or null): something else, or null
- `amount` (`long`): how much of the stuff
- `big` (`boolean`): the 26 pixel slot of a single result
- `mark` (`Component`, or null): a very short text in the slot's corner ("25%"), the upper one if a count or an amount has the lower
- `note` (`Component`, or null): a line in its tooltip; a KEPT slot's note stands in place of "Not used up"
- `instead` (`boolean`): does in place of the slot before it, not with it, so the recipe tree counts only the first of them
- `bare` (`boolean`): without a frame, for a page that draws its own

- **`boolean isEmpty()`**
- **`int size()`**<br>Its size with the frame.
- **`long count()`**<br>How many or how much the recipe takes or makes: the first item's count, mB of a liquid, or the amount of stuff.
- **`Slot at(int x, int y)`**<br>The same at this place on its page.
- **`Slot at(int x, int y, boolean big)`**<br>The same at this place, large or not.
- **`Slot marked(@Nullable Component mark, @Nullable Component note)`**<br>With a very short text in its corner and a line in its tooltip; either may be null.
- **`Slot noted(Component note)`**<br>With a line in its tooltip.
- **`Slot chance(double chance)`**<br>It only comes now and then: 0.25 writes "25%" in the corner. Trees and the planner count the average.
- **`Slot orThis()`**<br>This or the one before it, not both.
- **`Slot bared()`**<br>Without a frame, for a page with a picture that has one.
- **`static Slot items(Role role, List<ItemStack> items)`**<br>Any of these items; an empty list is an empty slot.
- **`static Slot item(Role role, ItemStack stack)`**
- **`static Slot item(Role role, ItemLike item, int count)`**
- **`static Slot ingredient(Role role, Ingredient of, int count)`**<br>Any item of an ingredient, so many of it.
- **`static Slot fluid(Role role, FluidStack fluid)`**
- **`static Slot stuff(Role role, Stuff stuff, long amount)`**<br>Something that is neither item nor liquid.

#### Slot.Role

What the recipe does with it.

- **`IN`**<br>Used up.
- **`KEPT`**<br>Needed but not used up: a mold, a catalyst, a tool.
- **`OUT`**<br>Made.
- **`SHOWN`**<br>Only shown: looking up a recipe never finds this one by it.

### Stuff

Something that is neither an item nor a liquid: a gas, mana, souls. It lies in slots, can be looked up, and counts in trees, Materials and the factory planner. Two are the same if their `id` is. A gas that is a fluid in the game's registry needs none of this: use `Slot.fluid`.

Make one with `of`, or let your own class implement this.

- **`Identifier id()`**<br>Its own id. The part before the colon is the mod whose name its tooltip shows.
- **`Component name()`**
- **`Icon icon()`**
- **`List<Component> tip()`**<br>More lines for its tooltip, below the amount.
- **`String unit()`**<br>What stands behind an amount: "mB" gives "250 mB".
- **`static Stuff of(Identifier id, Component name, Icon icon, String unit)`**<br>One that is only data.

#### Stuff.Icon

16 by 16 pixels.

#### Stuff.Icon.OfItem

Looks like this item.

Its parts:

- `stack` (`ItemStack`)

#### Stuff.Icon.Texture

A picture of 16 by 16 pixels.

Its parts:

- `texture` (`Identifier`): the file, as "mymod:textures/gui/mana.png"
- `colour` (`int`): laid over it as 0xAARRGGBB; 0xFFFFFFFF leaves it as it is

### Ask

What is being looked up: an item, a liquid, or both for a bucket, which also stands for what is in it; or `Stuff`.

Its parts:

- `stack` (`ItemStack`): empty if no item is meant
- `fluid` (`Fluid`): Fluids.EMPTY if no liquid is meant
- `stuff` (`Stuff`, or null): null if none is meant

- **`Ask(ItemStack stack, Fluid fluid)`**
- **`static Ask of(ItemStack stack)`**<br>An item, and what is in it if it is a bucket, a cell or a can.
- **`static Ask of(ItemLike item)`**
- **`static Ask of(FluidStack fluid)`**
- **`static Ask of(Stuff stuff)`**
- **`static Ask of(Slot slot, ItemStack shown)`**<br>What lies in a slot; shown: which of its items, if it holds items.
- **`boolean isEmpty()`**
- **`static @Nullable Object variant(ItemStack stack)`**<br>What makes this stack another thing than others of its item, or null if nothing does or no mod said so.
- **`boolean strict()`**<br>Whether the stacks of this item differ in more than looks: a potion is what is in it, a drill with half its charge is still a drill.
- **`boolean is(ItemStack other)`**<br>Whether a recipe's stack is the one asked for. A plain one on either side stands for all of its item.
- **`boolean in(Slot slot)`**<br>Whether this slot holds it.
- **`boolean same(Ask other)`**<br>Whether both mean the same.

### Known

Every recipe the viewer holds, to be asked. It never changes: when the server's recipes, the language or a plugin's answers change there is a new one, so do not keep it. Any thread may ask. What a `Source` looks up is not in it.

- **`List<Kind<?>> kinds()`**<br>Every kind with recipes, in the tabs' order.
- **`boolean has(ResourceKey<Recipe<?>> key)`**<br>Whether a page here shows this recipe.
- **`int size()`**<br>How many recipes there are.
- **`List<Entry> making(Ask thing)`**<br>What makes it. Each page is made anew, so ask once, not on every frame.
- **`List<Entry> using(Ask thing)`**<br>What it goes into, and what is made in it if it is a machine.
- **`List<Entry> all(Identifier kind)`**<br>All of one kind; none if there is no such kind.

#### Known.Entry

One recipe.

Its parts:

- `kind` (`Kind<?>`)
- `recipe` (`Object`): as its kind knows it: what was given to `Kind`
- `key` (`ResourceKey<Recipe<?>>`, or null): its name on the server, or null if it is no recipe of the server
- `page` (`Page`)

### Work

How one machine does one recipe, for the factory planner: how long, and what it runs on. See `AddRecipes.addWork`.

Its parts:

- `machine` (`ItemStack`)
- `name` (`Component`, or null): what it is called, if not as the item is
- `tier` (`int`): how good it is: the same number for what a player has at the same time, higher for better, 0 for what needs nothing. The planner takes one tier for all, unless the player picks another machine
- `ticks` (`double`): how long one time takes when it runs without a pause, warmed up; a part of it for a machine that does several at once
- `energy` (`double`): what one time takes, below 0 for a machine that makes energy
- `unit` (`String`, or null): the energy's name, "EU"; empty for none; null if nobody knows what it runs on
- `fluid` (`FluidStack`): a liquid it runs on, for one time, that its page does not show: steam
- `build` (`List<ItemStack>`): what it is built from, if it is no one block: empty for the item itself

- **`static Work timed(ItemStack machine, double ticks)`**<br>One that only its time is known of.
- **`static Work free(ItemStack machine, int tier, double ticks)`**<br>One that runs on nothing.
- **`Component title()`**
- **`String id()`**<br>To be saved by.

#### Work.Worker

Every machine that does a recipe of one kind.

- **`@Nullable List<Work> of(Object recipe, Page page)`**<br>null if it can not be said in time, as it is done by hand or by strikes; then nobody guesses.
  - `recipe`: the kind's own recipe; the page itself for a page another viewer has

### Area

A rectangle on the screen, in the whole window's pixels, or on a page, from the page's corner.

Its parts:

- `x` (`int`)
- `y` (`int`)
- `w` (`int`)
- `h` (`int`)

- **`boolean has(double px, double py)`**<br>Whether this point is in it.
- **`boolean meets(int cx, int cy, int size)`**<br>Whether it touches a square of this size at this place.
