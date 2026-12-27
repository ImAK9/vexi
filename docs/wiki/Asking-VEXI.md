# Asking VEXI

`Vexi` is for calls from your own code, at any time on the game's thread. If your mod runs without VEXI too, see [without VEXI](Getting-started#without-vexi).

## Opening it

<!-- code: open -->
```java
Vexi.showRecipes(Ask.of(Items.IRON_INGOT));
Vexi.showUses(Ask.of(new FluidStack(Fluids.LAVA, 1)));
Vexi.showKind(PRESS);
Vexi.showTree(Ask.of(Items.PISTON));
```

`showKind` opens all recipes of the first of these kinds there is, and returns `false` if there are none.

An `Ask` is what is looked up: `Ask.of(item)`, `Ask.of(stack)`, `Ask.of(fluidStack)` or `Ask.of(stuff)`.

## The search box

<!-- code: search -->
```java
if (Vexi.isListed()) Vexi.search("@example");
```

| Call | What it gives |
|---|---|
| `isListed()` | Whether the list stands beside the open screen |
| `showList(on)` | Switches it on or off, like its key |
| `search()`, `search(text)` | What is typed, or types something |
| `found()` | All items that fit what is typed |
| `visible()` | The items on the page that shows |
| `isTyping()` | Whether the search box has the cursor, so that keys are letters |
| `underInList()`, `underInWindow()` | What the mouse is on, or `null` |

## Asking for recipes

`Known` is everything VEXI holds. You get it in `ready`, or from `Vexi.known()` later.

<!-- code: known -->
```java
for (Known.Entry e : known.making(Ask.of(Items.IRON_INGOT)))
    System.out.println(e.kind().title().getString() + ": " + e.key());
```

| Call | What it gives |
|---|---|
| `making(ask)` | Every recipe that makes it |
| `using(ask)` | Every recipe it goes into, and what is made in it if it is a machine |
| `all(kind)` | Every recipe of a kind |
| `kinds()` | Every kind, in the tabs' order |
| `has(key)` | Whether a page shows this recipe |

- It never changes, and any thread may ask it.
- There is a new one each time the recipes are read, so do not keep it.
- Each call makes the pages anew. Ask once, not on every frame.
- Before a world is joined it is empty.

## When your answers change

If your plugin would say something else now, for example because the player learned a recipe, call `Vexi.refresh()`. Everything is read again beside the game, in well under a second even in a large pack. The old list stays until then.
