# Calling VEXI

You can call `Vexi` from your own code whenever you want, as long as you're on the main thread. If VEXI is optional for your mod, [check that it's installed first](Getting-started#without-vexi).

## Opening it

<!-- code: open -->
```java
Vexi.showRecipes(Ask.of(Items.IRON_INGOT));
Vexi.showUses(Ask.of(new FluidStack(Fluids.LAVA, 1)));
Vexi.showKind(PRESS);
Vexi.showTree(Ask.of(Items.PISTON));
```

`showKind` opens the first of those tabs that has recipes, or returns `false` if none do.

An `Ask` is the thing you're looking up. Make one with `Ask.of(item)`, `Ask.of(stack)`, `Ask.of(fluidStack)` or `Ask.of(stuff)`.

## The item list and search

<!-- code: search -->
```java
if (Vexi.isListed()) Vexi.search("@example");
```

| Method | What it does |
|---|---|
| `isListed()` | Is the list showing right now? |
| `showList(on)` | Turns the list on or off |
| `search()`, `search(text)` | Gets or sets the search text |
| `found()` | Every item that matches the search |
| `visible()` | The items on the current page |
| `isTyping()` | Is the player typing in the search box? |
| `underInList()`, `underInWindow()` | What the mouse is over, or `null` |

## Looking up recipes

`Known` has every recipe VEXI has loaded. You get it in `ready`, or any time with `Vexi.known()`.

<!-- code: known -->
```java
for (Known.Entry e : known.making(Ask.of(Items.IRON_INGOT)))
    System.out.println(e.kind().title().getString() + ": " + e.key());
```

| Method | What it returns |
|---|---|
| `making(ask)` | Recipes that make it |
| `using(ask)` | Recipes that use it. For a machine, also what it makes |
| `all(kind)` | Every recipe in a tab |
| `kinds()` | Every tab, in order |
| `has(key)` | Whether VEXI shows this recipe |

A `Known` never changes, so you can use it from any thread. You get a new one whenever recipes reload, so don't store it. It's empty until you're in a world.

The pages are created on every call. Don't call it every frame, save the result.

## Reloading

Did something change, like the player unlocking a recipe? Call `Vexi.refresh()` and your plugin runs again. The recipes load in the background, usually in under a second, and the old ones stay until it's done.
