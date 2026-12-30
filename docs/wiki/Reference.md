# Reference

Every class and method in the API. This page is generated from the code.

`@Nullable` means it can be null, everything else can't.

## Your plugin

Package: `com.ak.vexi.api.client`

### VexiPlugin

Put this on your plugin class. It has to implement `Plugin` and have a public constructor with no parameters. VEXI finds it on its own. Only VEXI loads this class, so your mod still works without VEXI as long as you don't use the class anywhere else.

- **`String[] needs()`**<br>Mod ids that have to be installed, otherwise the plugin is skipped. Use it for plugins about another mod.

### Plugin

Your plugin. Add `VexiPlugin` to the class and override the methods you need. They all run on the main thread. If one throws an error it's logged, and VEXI and the other plugins keep going.

- **`void screens(AddScreens screens)`**<br>Runs once after the game has loaded. Set up your screens here.
- **`void items(AddItems items)`**<br>Runs every time the item list is built: when you join a world, and when tags, the language or resource packs change.
- **`void recipes(AddRecipes recipes)`**<br>Runs right after `items`. Add your recipes here.
- **`void ready(Known known)`**<br>Runs when everything is loaded and you can look up recipes.

### AddScreens

Connects your screens to VEXI. Anything you register for a class also works for its subclasses. All positions are for the whole window, so add leftPos and topPos.

- **`<S extends Screen> void keepClear(Class<S> screen, Function<S, List<Area>> areas)`**<br>Areas the item list and favourites should stay out of, like side panels. Checked every tick.
- **`<S extends Screen> void listBeside(Class<S> screen, Function<S, @Nullable Area> window)`**<br>Shows the item list next to a screen that has no slots. Return the area of your window, or null to hide the list for now. Checked every tick.
- **`void noList(Class<? extends Screen> screen)`**<br>Never shows the item list on this screen.
- **`<S extends Screen> void arrow(Class<S> screen, Function<S, @Nullable Arrow> arrow)`**<br>Makes your machine's arrow open its recipes. Return null if there's no arrow right now.
- **`<S extends Screen> void under(Class<S> screen, Under<S> under)`**<br>Makes things that aren't slots, like the fluid in a tank, work with the recipe, uses and tree keys. Item slots already do.
- **`<S extends Screen> void drops(Class<S> screen, BiFunction<S, Ask, List<Source.Drop>> places)`**<br>Where something from the item list can be dropped, like filter slots. Runs when the player starts dragging. The places light up while they do. Return an empty list if there are none.
- **`<S extends Screen> void send(Class<S> screen, BiPredicate<S, Ask> taken)`**<br>Shift + click on something in the item list. Put it in your first free slot and return true, or return false if you didn't use it.
- **`void plus(Class<? extends AbstractContainerMenu> menu, ResourceLocation kind, int... slots)`**<br>Adds the + button for a machine. It moves the items from the player's inventory into these slots, Shift fills in as many as possible. VEXI has to be on the server too, and the server checks every move.
  - `slots`: the menu's slot numbers, in the same order as the page's IN and KEPT slots. Skip fluids and `Stuff`
- **`void plus(Filler filler)`**<br>Adds a + button that does whatever you want, like locking a machine to a recipe. These run before all others.
- **`void paint(ResourceLocation kind, Painter painter)`**<br>Draws on the pages of a tab. Also works on tabs from vanilla and other mods.
- **`void source(Source source)`**<br>Adds recipes that are only looked up when someone asks for them. You probably don't need it, see `Source`.

#### AddScreens.Arrow

The clickable area on a machine's screen, and the tabs it can open. The first one with recipes is used.

Fields:

- `area` (`Area`)
- `kinds` (`ResourceLocation...`)

- **`Arrow(int x, int y, int w, int h, ResourceLocation... kinds)`**

#### AddScreens.Under

Finds what's at a position on your screen.

- **`@Nullable Ask at(S screen, double mx, double my)`**<br>What's at this position, or null.

### Painter

Draws on pages with your own code, for things `Page.Part` can't do, like a spinning mob. Register it with `AddScreens.paint`. The page still says what goes in and out. If it throws an error it's turned off until the game restarts.

- **`void behind(GuiGraphics g, Shown page)`**<br>Draws under everything else on the page.
- **`void over(GuiGraphics g, Shown page)`**<br>Draws on top of everything else on the page.
- **`boolean click(Shown page, int button)`**<br>A click on the page that didn't hit a slot. Return true if you used it. button is 0 for left and 1 for right.

#### Painter.Shown

The page that's on screen.

Fields:

- `recipe` (`Object`): the object the tab was made with
- `page` (`Page`)
- `x` (`int`): left edge of the page in the window
- `y` (`int`): top edge of the page in the window
- `mouseX` (`int`)
- `mouseY` (`int`)

- **`boolean over(int px, int py, int w, int h)`**<br>Is the mouse inside this rectangle on the page?

### Filler

What the + button does for a menu. Add yours with `AddScreens.plus`.

- **`@Nullable Offer offer(AbstractContainerMenu menu, Kind<?> kind, @Nullable ResourceLocation recipe, Page page)`**<br>What the + does for this recipe in this menu. Return null if it's not yours.

#### Filler.Offer

What the + looks like and does.

Fields:

- `can` (`boolean`): can it be used right now? If not, the + is grey and slots are marked red
- `tip` (`Component`): the tooltip of the +
- `run` (`Consumer<Boolean>`): runs on click, true if Shift is held
- `wrong` (`Predicate<Slot>`, or null): which slots to mark red when it can't be used. null marks everything the player doesn't have
- `own` (`Own`, or null): your own tooltip lines and markings, or null
- `times` (`Times`, or null): set this if it can do several at once, otherwise null

- **`Offer(boolean can, Component tip, Consumer<Boolean> run, @Nullable Predicate<Slot> wrong, @Nullable Own own)`**
- **`Offer(boolean can, Component tip, Consumer<Boolean> run, @Nullable Predicate<Slot> wrong)`**
- **`Offer(boolean can, Component tip, Consumer<Boolean> run)`**
- **`static Offer no(Component why, Predicate<Slot> wrong)`**<br>A grey + with a reason. The slots you pick are marked red.

#### Filler.Own

more: extra tooltip lines. tint: a color over the +, 0 for none. marks: drawn on the recipe while the mouse is over the +, x and y are the recipe's position in the window.

Fields:

- `more` (`List<Component>`)
- `tint` (`int`)
- `marks` (`Marks`)

#### Filler.Times

most: how many times the player can make it with what they have. run: fills it in that many times.

Fields:

- `most` (`int`)
- `run` (`IntConsumer`)

#### Filler.Marks

- **`void draw(GuiGraphics g, int mx, int my, int x, int y)`**

### Source

Recipes that are only looked up when a player asks, and that can draw themselves. Use it for another viewer's pages, or if there are too many to list. For normal recipes `AddRecipes` is better: it's faster and looks like everything else. Register it with `AddScreens.source`. Everything here runs on the main thread.

- **`List<ItemStack> items(List<ItemStack> all)`**<br>Changes the item list. Runs every time recipes load.
- **`List<Found> find(Ask ask, boolean uses, Known known)`**<br>Finds the recipes that make something, or use it if uses is true. known is what VEXI already has, so you can skip duplicates.
- **`Filler.@Nullable Offer offer(AbstractContainerScreen<?> screen, Kind<?> kind, @Nullable ResourceLocation key, Page page)`**<br>The + for VEXI's own recipes in this menu. Only used if no `Filler` wants it.
- **`boolean look(Screen screen, double mx, double my, boolean uses)`**<br>The recipe or uses key was pressed over something that isn't a slot, like a tank. Return true if you opened its recipes.
- **`boolean click(AbstractContainerScreen<?> screen, double mx, double my)`**<br>A click on something that opens recipes, like a machine's arrow. Return true if you opened them.
- **`List<Component> hint(AbstractContainerScreen<?> screen, double mx, double my)`**<br>The tooltip for that area, or an empty list.
- **`void shown(boolean on)`**<br>Tells you if VEXI's item list is on. Runs every tick while a screen is open, so another viewer can hide its own list.
- **`@Nullable Area window(Screen screen)`**<br>The window of a screen without slots, if the item list should show next to it. Checked every tick.
- **`List<Area> taken(Screen screen)`**<br>Areas next to the window the item list should stay out of. Checked every tick.
- **`@Nullable Drops drops(Screen screen, Ask thing)`**<br>The player started dragging something from the item list. Return where it can be dropped, or null.
- **`boolean send(Screen screen, Ask thing)`**<br>Shift + click on something in the item list. Return true if you used it.

#### Source.Found

One tab. If the id matches an existing tab, the recipes are added to that one.

Fields:

- `id` (`ResourceLocation`)
- `title` (`Component`)
- `icon` (`Picture`, or null): the tab's icon, or null to use the first station
- `stations` (`List<ItemStack>`)
- `count` (`int`): how many recipes there are
- `recipe` (`IntFunction<Made>`, or null): creates one of them when it's about to be shown, null if it can't be shown
- `hidden` (`Set<ResourceLocation>`): VEXI's own recipes to hide

#### Source.Topic

Something to look up that VEXI doesn't know about, like a gas or a fixed set of tabs. Open it with `Vexi.showTopic`.

Fields:

- `key` (`Object`): has to be equal for the same thing
- `title` (`Component`, or null): null to use the name of the open tab
- `picture` (`Picture`, or null): null to use the icon of the open tab
- `kinds` (`List<ResourceLocation>`): VEXI's own tabs to show with it, with all their recipes
- `both` (`boolean`): does it have recipes and uses? If not, those two buttons are hidden
- `find` (`Lookup`)

#### Source.Topic.Lookup

- **`List<Found> find(boolean uses)`**

#### Source.Picture

A 16x16 icon.

- **`void draw(GuiGraphics g, int x, int y)`**

#### Source.Made

One recipe. page is a normal page. If live is set it draws itself, and the page only gives the size. plus is its + button, or null. holds gives the slots of a live recipe so recipe trees can use it, their positions don't matter. recipe is the recipe itself, for whoever knows its machines.

Fields:

- `page` (`Page`)
- `live` (`Live`, or null)
- `plus` (`Plus`, or null)
- `holds` (`Supplier<Page>`, or null)
- `recipe` (`Object`, or null)

- **`Made(Page page, @Nullable Live live, @Nullable Plus plus, @Nullable Supplier<@Nullable Page> holds)`**
- **`static Made of(Page page)`**
- **`static Made of(Live live, int width, int height)`**
- **`Made with(Plus plus)`**
- **`Made holding(Supplier<@Nullable Page> holds)`**
- **`Made showing(Object recipe)`**
- **`@Nullable Page contents()`**<br>What goes in and out, or null if it's not known.

#### Source.Plus

What the + does on this screen, or null for no +. Checked every second.

- **`Filler.@Nullable Offer offer(AbstractContainerScreen<?> screen)`**

#### Source.Drops

done runs once when the player lets go, no matter where.

Fields:

- `places` (`List<Drop>`)
- `done` (`Runnable`)

#### Source.Drop

A place where something can be dropped.

- **`Area area()`**
- **`boolean marked()`**<br>Should this place light up while dragging?
- **`void take()`**<br>It was dropped here.
- **`static Drop of(Area area, Runnable take)`**

#### Source.Live

A recipe that draws itself and handles the mouse. All positions are for the whole window.

- **`void place(int x, int y)`**
- **`void draw(GuiGraphics g, int mx, int my)`**
- **`List<Area> solid()`**<br>Where its slots and images are. Long text is shrunk so it doesn't run into them.
- **`void tip(GuiGraphics g, int mx, int my)`**<br>Draws its tooltip. Only runs while the mouse is over it.
- **`@Nullable Ask under(double mx, double my)`**<br>What's under the mouse, or null.
- **`boolean look(double mx, double my, boolean uses)`**<br>A click or key on something that isn't an item or fluid. Return true if you opened its recipes.
- **`void tick()`**
- **`boolean press(double mx, double my, InputConstants.Key key, int modifiers, boolean down)`**<br>A mouse button or key was pressed or released. Return true if you used it.
- **`boolean drag(double mx, double my, InputConstants.Key button, double dx, double dy)`**
- **`boolean scroll(double mx, double my, double dx, double dy)`**

### DrawnStuff

`Stuff` that draws its own icon, for when an item, a block or a texture isn't enough. If it throws an error it's drawn as nothing.

- **`void draw(GuiGraphics g, int x, int y)`**<br>Draws the 16x16 icon with its top left corner at x and y.

### Vexi

Call VEXI from your own code. Only use it on the main thread, and if VEXI is optional for your mod check that "vexi" is loaded first.

- **`static Known known()`**<br>Every recipe VEXI has loaded. Empty until you're in a world.
- **`static void refresh()`**<br>Loads items and recipes again in the background, for when your plugin has something new to say. The old ones stay until it's done.
- **`static void showRecipes(Ask thing)`**<br>Opens the recipes for something, even if there are none.
- **`static void showUses(Ask thing)`**<br>Opens the uses of something.
- **`static boolean showKind(ResourceLocation... kinds)`**<br>Opens the first of these tabs that has recipes, with all of them. Returns false if there are none or VEXI is turned off.
- **`static void showTopic(Source.Topic topic, boolean uses)`**<br>Opens something VEXI doesn't know about, see `Source.Topic`.
- **`static void showTree(Ask thing)`**<br>Opens the recipe tree for something, and adds it to the player's trees if it isn't there yet.
- **`static @Nullable Screen behind()`**<br>The screen that was open before the recipe window or trees, or null if neither is open.
- **`static boolean isListed()`**<br>Is the item list showing right now?
- **`static void showList(boolean on)`**<br>Turns the item list on or off, like the key does.
- **`static List<ItemStack> visible()`**<br>The items on the current page of the list.
- **`static List<ItemStack> found()`**<br>Every item that matches the search.
- **`static String search()`**<br>The text in the search box.
- **`static void search(String text)`**<br>Sets the text in the search box.
- **`static boolean isTyping()`**<br>Is the player typing in the search box?
- **`static @Nullable Ask underInList()`**<br>What the mouse is over in the item list or favourites, or null.
- **`static @Nullable Ask underInWindow()`**<br>What the mouse is over in the recipe window, or null.

## Recipes and items

Package: `com.ak.vexi.api`

### AddRecipes

Add your recipes here, or change the ones from vanilla and other mods. You get a new one every time the server's recipes arrive. This runs on the main thread, the pages are created in the background.

Everything you do to a tab here works on vanilla tabs and tabs from any plugin, no matter which one was added first. It doesn't work on tabs that come from JEI plugins.

- **`AddRecipes(RegistryAccess registries, RecipeManager recipes)`**
- **`RegistryAccess registries()`**<br>All registries, including what data packs added.
- **`RecipeManager recipes()`**<br>Every recipe the server sent.
- **`void add(Kind<?> kind)`**<br>Adds a tab after the existing ones. If the id is already taken it replaces that tab, vanilla ones too.
- **`void addStations(ResourceLocation kind, ItemLike... blocks)`**<br>Adds more machines to an existing tab, like another furnace.
- **`void addBuild(ItemLike controller, List<ItemStack> blocks)`**<br>The blocks a multiblock needs, without the controller. The controller gets a tab that shows them, and they're added to its recipe tree.
- **`void addAbout(Ask thing, Component... text)`**<br>Adds an info page with its own tab. Every call makes one page, and long lines wrap.
  - `thing`: what the page is about, can also be a fluid or `Stuff`
- **`void addAbout(ItemLike item, Component... text)`**
- **`void addAbout(List<Ask> things, Component... text)`**<br>One info page for several things.
- **`void addWork(ResourceLocation kind, Work.Worker worker)`**<br>Sets how fast each machine is and what it runs on. Without it the planner uses the page's time and the first station. If two plugins set it for the same tab, the last one wins. The recipe window shows it too: the power under the time if every machine uses the same, and each machine's speed when you hover the arrow.
- **`void addMachines(ResourceLocation kind, Work.Worker worker)`**<br>Adds your machines to a tab without touching the ones it already has. Use this if your machine does recipes of vanilla or another mod, like a powered furnace. If one of the items is already there, yours is used.
- **`void addUpgrades(ItemLike machine, Upgrade... upgrades)`**<br>Sets which upgrades fit into a machine, in all its tabs. Players pick how many they use, and the planner counts them in and adds them to what the factory costs.
- **`void addUpgrades(ItemLike machine, int slots, Upgrade... upgrades)`**<br>The same for a machine where all upgrades share the slots.
  - `slots`: how many upgrades fit in total
- **`void addPlanned(Kind<?> kind)`**<br>Adds ways to make something that only the planner knows about, like a tree tap or a turbine. They need `addWork` too. If the tab also has normal pages, the planner uses these instead. The first way to make something is the default, more of the same kind are used for leftovers, like a second fuel.
- **`void claim(RecipeType<?> type)`**<br>Tells VEXI that you show this recipe type yourself, so it doesn't add its own tab for it. You don't need this if your tab has the recipe type's id.
- **`void hideKind(ResourceLocation kind)`**<br>Hides a whole tab.
- **`void hide(ResourceLocation recipe)`**<br>Hides one recipe everywhere.
- **`void change(ResourceLocation kind, Change change)`**<br>Edits the pages of a tab, for example to add a line or a picture. If several plugins do it they run one after the other. This doesn't run on the main thread, and it runs again whenever a page is opened, so only read data and keep it fast.
- **`void putBefore(ResourceLocation kind, ResourceLocation other)`**<br>Moves a tab in front of another one.
- **`List<Kind<?>> finish()`**<br>All added tabs with their stations and edits, without the empty ones. Useful in your tests.

#### AddRecipes.Change

Edits a page.

- **`@Nullable Page change(Page page, Object recipe, @Nullable ResourceLocation key)`**
  - `recipe`: the object the tab was made with. For vanilla tabs use the key instead
  - `key`: the recipe's id, or null
  - returns the page to show, or null to hide this recipe

#### AddRecipes.About

One info page from `addAbout`.

Fields:

- `things` (`List<Ask>`)
- `text` (`List<Component>`)

### AddItems

Changes the item list and adds extra info to items. You get a new one every time the list is built, on the main thread. The list starts out the same as creative search.

- **`AddItems(RegistryAccess registries, List<ItemStack> items)`**
- **`RegistryAccess registries()`**<br>All registries, including what data packs added.
- **`List<ItemStack> items()`**<br>The list so far, including items that will be hidden.
- **`void add(ItemStack... stacks)`**<br>Adds items at the end, for things that aren't in a creative tab.
- **`void addAfter(ItemLike item, ItemStack... stacks)`**<br>Adds items behind this one, or at the end if it's not in the list.
- **`void hide(ItemLike... all)`**<br>Removes items from the list. Their recipes stay, use `AddRecipes.hide` for those.
- **`void hide(Predicate<ItemStack> which)`**<br>Removes everything that matches, no matter who added it.
- **`void addWords(ItemLike item, String... more)`**<br>Extra words to find an item by, like "ebf". For translated words use Component.translatable(...).getString().
- **`void addFamily(ResourceLocation id, Predicate<ItemStack> has)`**<br>Puts these items in one group. If an item matches several groups the first one gets it, and VEXI's own groups come last. Doesn't run on the main thread, so only read data.
- **`void addFamily(TagKey<Item> tag)`**
- **`void alone(Predicate<ItemStack> which)`**<br>Keeps these items out of groups.
- **`void variants(ItemLike item, Function<ItemStack, @Nullable Object> what)`**<br>Tells apart stacks of the same item, like canisters with different gases, so looking up one only shows its own recipes. Potions and enchanted books already work.
  - `what`: returns whatever makes them different, compared with equals. Return null for a plain one, that matches all of them. Only read data in here
- **`void addTip(Tip tip)`**<br>Adds lines below the name of items, only in VEXI's tooltips.

#### AddItems.Tip

Extra lines below an item's name.

- **`List<Component> of(Ask thing)`**<br>The lines for this item, or an empty list. Runs every frame while the player hovers it, so keep it fast.

#### AddItems.Family

Items that share a group in the list. If id is null they're never grouped.

Fields:

- `id` (`ResourceLocation`, or null)
- `has` (`Predicate<ItemStack>`)

### Kind

One tab in the recipe window: crafting, smelting, or your machine. Create one with `of` for recipe files or `of` for anything else, then pass it to `AddRecipes.add`.

Fields:

- `id` (`ResourceLocation`)
- `title` (`Component`): the name in "Made in ..."
- `icon` (`ItemStack`): the tab's icon
- `stations` (`List<ItemStack>`): the blocks or tools that can do it, most common one first. Empty if there's no machine, like for fuel
- `recipes` (`List<R>`): your recipes, can be any object
- `page` (`Function<R, Page>`, or null): creates the page for a recipe. Doesn't run on the main thread and runs again whenever it's opened, so only read data. Recipes that throw an error or return null are skipped
- `key` (`Function<R, ResourceLocation>`, or null): the recipe's id, or null. Used by the + button and to tell recipes apart

- **`Kind(ResourceLocation id, Component title, List<ItemStack> stations, List<R> recipes, Function<R, @Nullable Page> page, Function<R, @Nullable ResourceLocation> key)`**<br>Uses the first station as the icon.
- **`static <C extends Container, T extends Recipe<C>> Builder<T> of(RecipeManager recipes, RecipeType<T> type, Function<T, @Nullable Page> page)`**<br>Every recipe of this type that the server sent. The tab uses the type's id and every recipe keeps its own id, so the + button and choices in trees just work.
- **`static <R> Builder<R> of(ResourceLocation id, Collection<R> recipes, Function<R, @Nullable Page> page)`**<br>Anything else you can list: any objects, and a function that creates a page for one.

#### Kind.Builder

Builds a tab. Usually you only need to set the stations. Without a title it uses the first station's name.

- **`Builder<R> stations(ItemLike... blocks)`**<br>The blocks or tools that can do it, most common one first.
- **`Builder<R> title(Component title)`**
- **`Builder<R> icon(ItemStack icon)`**<br>The tab's icon, if it shouldn't be the first station.
- **`Builder<R> key(Function<R, @Nullable ResourceLocation> key)`**<br>Returns a recipe's id, if it has one.
- **`Kind<R> build()`**

### Page

What one recipe looks like: slots, an arrow, the time and some lines of text. It's only data, so you can create and test it without a screen. Use `flow` if you can, it places everything for you and all mods look the same. For your own layout use `canvas`.

Fields:

- `width` (`int`): width of the slots. The window is 190 wide and grows if the page is wider than 174, or 153 if it has a +
- `height` (`int`)
- `slots` (`List<Slot>`)
- `arrowX` (`int`): position of the arrow, -1 for no arrow
- `arrowY` (`int`)
- `ticks` (`int`): how long it takes, shown under the arrow. 0 for no time
- `arrowNote` (`Component`, or null): the arrow's tooltip, or null
- `lines` (`List<Component>`): text below the recipe, long lines wrap
- `extra` (`Extra`)

- **`static int CHART_W`**<br>Size of a chart with its frame, height of a row under slots and in a list, width of a list.
- **`Page(int width, int height, List<Slot> slots, int arrowX, int arrowY, int ticks, @Nullable Component arrowNote, List<Component> lines)`**
- **`static Page listed(Row row, From from, List<Slot> unseen)`**<br>One line in a list.
- **`static Page charted(Chart chart, From from, List<Slot> unseen, List<Component> lines)`**
- **`Page with(From from, List<Slot> unseen, List<Row> rows)`**<br>Copy with where it comes from, and rows below the slots.
- **`boolean isListed()`**<br>Is this one line in a list?
- **`static int ARROW`**<br>Position of the arrow and the result, to the right of up to three columns of slots, and the sizes of the big slot and the arrow.
- **`static Page flow(List<Slot> in, List<Slot> out, int ticks, List<Component> lines)`**<br>Inputs on the left, an arrow, outputs on the right. ticks is how long it takes, 0 for no time. Every page in a tab made with this gets the same number of slots, the ones it doesn't need stay empty.
- **`static Page row(List<Slot> in, Slot out)`**<br>Up to three inputs in a fixed order, like a smithing table, and one result.
- **`Page taking(int ticks)`**<br>Copy with a different time.
- **`Page plus(Component... more)`**<br>Copy with more lines of text.
- **`Page arrowNoted(Component note)`**<br>Copy with this tooltip on the arrow.
- **`Page alsoFoundBy(Slot... unseen)`**<br>Copy that also shows up when looking up these, without a slot for them.
- **`Page drawn(Part... parts)`**<br>Copy with these drawn on it too.
- **`static Page text(List<Component> lines, Slot... unseen)`**<br>A page with only text, long lines wrap. unseen is what it's found by.
- **`static Canvas canvas(int width, int height)`**<br>An empty page of this size where you place everything yourself.
- **`static Page grid(List<Slot> cells, int columns, Slot result, @Nullable Component arrowNote)`**<br>A crafting grid, at least 3x3. cells go row by row.

#### Page.Extra

Things only some pages have.

Fields:

- `unseen` (`List<Slot>`): things it's also found by, without a slot on the page
- `from` (`From`, or null): where the item comes from if it's not a machine, shown under its name
- `chart` (`Chart`, or null): how much there is at each height
- `rows` (`List<Row>`): a small table under the slots. Without slots, the page is one line in a long list
- `parts` (`List<Part>`): extra things to draw, in this order, under the slots and the arrow

- **`static Extra NONE`**
- **`Extra(List<Slot> unseen, @Nullable From from, @Nullable Chart chart, List<Row> rows)`**

#### Page.Part

Something drawn on a page that isn't a slot. Positions are in pixels from the page's top left corner.

#### Page.Part.Words

A line of text.

Fields:

- `x` (`int`)
- `y` (`int`)
- `text` (`Component`)
- `colour` (`int`)
- `align` (`float`): 0 starts at x, 0.5 is centered on x, 1 ends at x
- `small` (`boolean`): uses the small text size, like the time under an arrow

#### Page.Part.Box

A filled rectangle. The color is 0xAARRGGBB.

Fields:

- `x` (`int`)
- `y` (`int`)
- `w` (`int`)
- `h` (`int`)
- `colour` (`int`)

#### Page.Part.Image

Part of a texture, not scaled.

Fields:

- `x` (`int`)
- `y` (`int`)
- `w` (`int`)
- `h` (`int`)
- `texture` (`ResourceLocation`): the file, like "mymod:textures/gui/press.png"
- `u` (`int`): where to start in the texture, left edge
- `v` (`int`): where to start in the texture, top edge
- `fileW` (`int`): width of the whole texture
- `fileH` (`int`): height of the whole texture

#### Page.Part.Filling

An image that fills up over this many ticks and then starts over, like a flame or progress bar.

Fields:

- `image` (`Image`)
- `ticks` (`int`)
- `way` (`Way`)

#### Page.Part.Cell

An empty slot, 18 pixels wide. For slots the machine has but this recipe doesn't use.

Fields:

- `x` (`int`)
- `y` (`int`)

#### Page.Part.Item

An item without a slot, scaled to this size. Only a picture: use a slot if players should be able to click it.

Fields:

- `x` (`int`)
- `y` (`int`)
- `item` (`ItemStack`)
- `size` (`int`)

#### Page.Part.Hover

An area with a tooltip.

Fields:

- `area` (`Area`)
- `tip` (`List<Component>`)

#### Page.Part.Way

The direction an image fills up in.

- **`RIGHT`**
- **`LEFT`**
- **`UP`**
- **`DOWN`**

#### Page.From

Where something comes from, for example title "Dropped by Blaze" and name "Blaze".

Fields:

- `title` (`Component`)
- `name` (`Component`)

#### Page.Chart

amounts: one value per height, starting at from, the highest is 1. bottom and top: the heights the chart covers. caption: text below it. tip: its tooltip.

Fields:

- `bottom` (`int`)
- `top` (`int`)
- `from` (`int`)
- `amounts` (`float[]`)
- `caption` (`Component`)
- `tip` (`List<Component>`)

#### Page.Row

name is on the left, value on the right and count before it. tip is the tooltip.

Fields:

- `name` (`Component`)
- `count` (`Component`, or null)
- `value` (`Component`)
- `tip` (`List<Component>`)

#### Page.Canvas

Builds a page piece by piece. Parts are drawn in the order you add them, then the arrow and slots on top.

- **`Canvas slot(Slot slot, int x, int y)`**<br>A slot, 18 pixels wide with its frame. x and y are its top left corner.
- **`Canvas big(Slot slot, int x, int y)`**<br>A big slot, 26 pixels wide, for the result.
- **`Canvas arrow(int x, int y, int ticks)`**<br>VEXI's arrow, 23x15 pixels, with the time under it. Use 0 ticks for no time.
- **`Canvas arrowNote(Component note)`**<br>The arrow's tooltip.
- **`Canvas text(Component text, int x, int y)`**<br>Dark grey text, like the rest of the window.
- **`Canvas image(ResourceLocation texture, int x, int y, int w, int h)`**<br>A whole texture of this size.
- **`Canvas tip(int x, int y, int w, int h, Component... tip)`**<br>An area with a tooltip.
- **`Canvas add(Part part)`**<br>Adds any part.
- **`Canvas line(Component line)`**<br>A line of text below the page.
- **`Page build()`**

### Slot

One slot of a recipe. It holds items, a fluid or `Stuff`, only one of them. Create one with `item`, `items`, `fluid` or `stuff`. `Page.flow` and the others place it for you.

Fields:

- `x` (`int`)
- `y` (`int`)
- `role` (`Role`)
- `items` (`List<ItemStack>`): the items that fit, shown one after another. The first one's count is how many the recipe needs
- `fluid` (`FluidStack`): the fluid and how much
- `stuff` (`Stuff`, or null): something that isn't an item or fluid, or null
- `amount` (`long`): how much of the stuff
- `big` (`boolean`): true for the big 26 pixel slot
- `mark` (`Component`, or null): short text in the corner, like "25%"
- `note` (`Component`, or null): a line in the tooltip. On a KEPT slot it replaces "Not used up"
- `instead` (`boolean`): can be used instead of the slot before it, so recipe trees only count the first
- `bare` (`boolean`): no frame, for pages that draw their own

- **`boolean isEmpty()`**
- **`int size()`**<br>Size with the frame.
- **`long count()`**<br>How much the recipe needs or makes: the first item's count, mB of a fluid or the amount of stuff.
- **`Slot at(int x, int y)`**<br>Copy at this position.
- **`Slot at(int x, int y, boolean big)`**<br>Copy at this position, big or not.
- **`Slot marked(@Nullable Component mark, @Nullable Component note)`**<br>Adds short text in the corner and a tooltip line. Either can be null.
- **`Slot noted(Component note)`**<br>Adds a tooltip line.
- **`Slot chance(double chance)`**<br>Only happens some of the time. 0.25 shows "25%" in the corner. Trees and the planner use the average.
- **`Slot orThis()`**<br>Use this or the slot before it, not both.
- **`Slot bared()`**<br>No frame, if your background already has one.
- **`static Slot items(Role role, List<ItemStack> items)`**<br>Any of these items. An empty list makes an empty slot.
- **`static Slot item(Role role, ItemStack stack)`**
- **`static Slot item(Role role, ItemLike item, int count)`**
- **`static Slot ingredient(Role role, Ingredient of, int count)`**<br>Any item that fits the ingredient, with this count.
- **`static Slot fluid(Role role, FluidStack fluid)`**
- **`static Slot stuff(Role role, Stuff stuff, long amount)`**<br>Something that isn't an item or fluid.

#### Slot.Role

What the recipe does with it.

- **`IN`**<br>Used up.
- **`KEPT`**<br>Needed but not used up, like a mold or a tool.
- **`OUT`**<br>The result.
- **`SHOWN`**<br>Just for show, looking this up won't find the recipe.

### Stuff

Something that isn't an item or a fluid, like mana, souls or your own gas. It works in slots, can be looked up and is counted in recipe trees and the planner. Two are the same if their `id` is the same. If your gas is a registered fluid use `Slot.fluid` instead.

Create one with `of`, or implement this yourself. To draw the icon with code see `DrawnStuff` in the client package.

- **`ResourceLocation id()`**<br>Its id. The tooltip shows the name of the mod before the colon.
- **`Component name()`**
- **`Icon icon()`**
- **`List<Component> tip()`**<br>Extra tooltip lines below the amount.
- **`String unit()`**<br>Goes after the amount, so "mB" shows "250 mB".
- **`static Stuff of(ResourceLocation id, Component name, Icon icon, String unit)`**<br>Creates a simple one.

#### Stuff.Icon

A 16x16 icon.

#### Stuff.Icon.OfItem

Looks like this item.

Fields:

- `stack` (`ItemStack`)

#### Stuff.Icon.OfBlock

Looks like this block, fully grown if it grows. For blocks without an item, like crops.

Fields:

- `block` (`Block`)

#### Stuff.Icon.Texture

A 16x16 texture.

Fields:

- `texture` (`ResourceLocation`): the file, like "mymod:textures/gui/mana.png"
- `colour` (`int`): tint as 0xAARRGGBB, 0xFFFFFFFF for none

### Ask

What's being looked up: an item, a fluid or `Stuff`. A filled bucket counts as both the item and the fluid.

Fields:

- `stack` (`ItemStack`): empty if it's not an item
- `fluid` (`Fluid`): Fluids.EMPTY if it's not a fluid
- `stuff` (`Stuff`, or null): null if it's not stuff

- **`Ask(ItemStack stack, Fluid fluid)`**
- **`static Ask of(ItemStack stack)`**<br>An item, and the fluid inside if it's a bucket or tank.
- **`static Ask of(ItemLike item)`**
- **`static Ask of(FluidStack fluid)`**
- **`static Ask of(Stuff stuff)`**
- **`static Ask of(Slot slot, ItemStack shown)`**<br>What's in a slot. shown is the item it's showing right now.
- **`boolean isEmpty()`**
- **`static @Nullable Object variant(ItemStack stack)`**<br>What makes this stack different from others of the same item, or null. See `AddItems.variants`.
- **`boolean strict()`**<br>Is this a different thing than a plain stack of the item? True for potions, false for a half charged drill.
- **`boolean is(ItemStack other)`**<br>Does this stack match? A plain stack on either side matches every stack of that item.
- **`boolean in(Slot slot)`**<br>Is it in this slot?
- **`boolean same(Ask other)`**<br>Do both mean the same thing?

### Same

Compares what's in item stacks. A new tool may or may not have "Damage: 0" written in its tag, here both are the same.

- **`static @Nullable CompoundTag data(ItemStack stack)`**<br>What's special about the stack, or null if it's a plain one. Don't change it.
- **`static boolean plain(ItemStack stack)`**<br>Is there nothing special about it?
- **`static boolean thing(ItemStack a, ItemStack b)`**<br>Is it the same item with the same data? The count doesn't matter.
- **`static int hash(ItemStack stack)`**<br>The same number for all stacks that are the same `thing`.

### Known

Every recipe VEXI has loaded. It never changes and works from any thread. You get a new one whenever something reloads, so don't store it. Recipes from a `Source` aren't in here.

- **`List<Kind<?>> kinds()`**<br>Every tab that has recipes, in order.
- **`boolean has(ResourceLocation key)`**<br>Does VEXI show this recipe?
- **`int size()`**<br>How many recipes there are.
- **`List<Entry> making(Ask thing)`**<br>Recipes that make this. The pages are created on every call, so don't do it every frame.
- **`List<Entry> using(Ask thing)`**<br>Recipes that use this. For a machine, also what it makes.
- **`List<Entry> all(ResourceLocation kind)`**<br>Every recipe in a tab, or an empty list if there's no such tab.

#### Known.Entry

One recipe.

Fields:

- `kind` (`Kind<?>`)
- `recipe` (`Object`): the object that was passed to `Kind`
- `key` (`ResourceLocation`, or null): the recipe's id, or null if it's not from a recipe file
- `page` (`Page`)

### Work

How one machine does a recipe, for the factory planner. See `AddRecipes.addWork`.

Fields:

- `machine` (`ItemStack`)
- `name` (`Component`, or null): a different name for the machine, or null to use the item's name
- `tier` (`int`): machines players get around the same time share a number, higher is better. 0 is for things that need nothing. The planner uses one tier for everything until the player picks another machine
- `ticks` (`double`): time for one recipe at full speed. If the machine does several at once, divide by that
- `energy` (`double`): energy for one recipe, negative if the machine makes energy
- `unit` (`String`, or null): name of the energy, like "EU". Empty if it uses none, null if you don't know
- `fluid` (`FluidStack`): a fluid one recipe needs that isn't on the page, like steam
- `build` (`List<ItemStack>`): the blocks it's built from if it's a multiblock, otherwise empty
- `upgraded` (`Upgraded`, or null): what upgrades do to it if that depends on the recipe, see `upgraded`. Usually null

- **`Work(ItemStack machine, @Nullable Component name, int tier, double ticks, double energy, @Nullable String unit, FluidStack fluid, List<ItemStack> build)`**
- **`static Work timed(ItemStack machine, double ticks)`**<br>For a machine where you only know the time.
- **`static Work free(ItemStack machine, int tier, double ticks)`**<br>For a machine that doesn't use any power.
- **`Work with(double speed, double power)`**<br>The same machine with upgrades in it.
  - `speed`: how many times as fast it is
  - `power`: how many times the power it uses each tick. This also counts for the fluid it runs on
- **`Work upgraded(Upgraded how)`**<br>The same machine, but you work out yourself what its upgrades do. Use it if that depends on the recipe, or if the upgrades change each other. Their own effects aren't used then.
- **`Component title()`**
- **`String id()`**<br>An id for saving it.

#### Work.Upgraded

Returns the machine with these upgrades in it, and how many of each. Only the time, the energy and the fluid are used.

- **`Work with(Map<Upgrade, Integer> upgrades)`**

#### Work.Worker

Returns the machines for the recipes of a tab.

- **`@Nullable List<Work> of(Object recipe, Page page)`**<br>Every machine that can do this recipe. Return null if there's no fixed time, like for things done by hand. The planner won't guess a number then.
  - `recipe`: the object the tab was made with. For a page from another viewer it's the recipe that viewer has, or the page itself if it doesn't say

### Upgrade

An upgrade that goes into a machine, for the factory planner. Players pick how many they put in where they pick the machine. See `AddRecipes.addUpgrades`.

Fields:

- `item` (`ItemStack`): the upgrade
- `most` (`int`): how many of it fit into one machine
- `place` (`String`, or null): upgrades with the same place take turns, only one kind fits. Null if it goes in next to all others
- `effect` (`Effect`): what it does to the machine

- **`static Upgrade of(ItemLike item, int most, Effect effect)`**<br>For your own formula.
- **`static Upgrade of(ItemLike item, int most)`**<br>For machines that work out themselves what their upgrades do, see `Work.upgraded`.
- **`Upgrade in(String place)`**<br>The same upgrade, but only one kind with this place fits into a machine. The name can be anything.
- **`static Upgrade of(ItemLike item, int most, double speed, double power)`**<br>An upgrade that multiplies: every one you add helps by the same factor. For example, 8 of them make it 10 times as fast.
  - `speed`: how many times as fast it is with all of them in, 1 if it doesn't change
  - `power`: how many times the power it uses each tick with all of them in, 1 if it doesn't change
- **`static Upgrade even(ItemLike item, int most, double speed, double power)`**<br>The same, but every one you add gives the same amount. For example, each one adds 50% speed: with 4 of them the speed is 3.

#### Upgrade.Effect

What an upgrade does to a machine.

- **`Work with(Work work, int count)`**<br>Returns the machine with this many of the upgrade in it. Several kinds of upgrades run one after the other. Only the time, the energy and the fluid are used, the machine itself stays the same. `Work.with` does the maths for you.
  - `count`: how many are in the machine, at least 1

#### Upgrade.Slots

The upgrades of one machine.

Fields:

- `slots` (`int`): how many fit in total, or 0 if only each one's own limit counts
- `upgrades` (`List<Upgrade>`)

### Area

A rectangle, either on the whole window or on a page, counted from the page's top left corner.

Fields:

- `x` (`int`)
- `y` (`int`)
- `w` (`int`)
- `h` (`int`)

- **`boolean has(double px, double py)`**<br>Is this point inside?
- **`boolean meets(int cx, int cy, int size)`**<br>Does it overlap a square of this size at this position?
