# Testing and problems

## Test it without starting the game

Pages are data. A game test can make every one of them:

<!-- code: test -->
```java
/** From a game test: makes every page of a plugin and throws if one can not be made. */
public static void check(ServerLevel level, Plugin plugin) {
    AddRecipes recipes = new AddRecipes(level.registryAccess(), RecipeMap.create(level.recipeAccess().getRecipes()));
    plugin.recipes(recipes);
    for (Kind<?> kind : recipes.finish()) check(kind);
}

private static <R> void check(Kind<R> kind) {
    for (R recipe : kind.recipes())
        if (kind.page().apply(recipe) == null) throw new IllegalStateException(kind.id() + " has no page for " + recipe);
}
```

`Page.slots()`, `ticks()` and `lines()` let you check what is on them.

## Look in the log

- `Plugins: ...` when the game has loaded: every plugin VEXI found.
- `... items and ... recipes of ... kinds ready in ... ms`: each time all was read.
- `The plugin ... failed at "recipes"`: yours threw, with the whole trace. The others went on.

## It does not show

| What you see | Look at |
|---|---|
| Your plugin is not in the log | `@VexiPlugin` on the class, a public class that implements `Plugin`, a public constructor without parameters. Are all mods in `needs` there? |
| No tab | Is it a kind without recipes? Then it is left out. From recipe files: did you [send them](Getting-started#send-your-recipes)? |
| Some recipes are missing | Their page threw or was `null`. |
| Another mod's tab lost your change | It comes from its JEI plugin. Changes do not reach those. |
| Two tabs for the same thing | VEXI shows your recipe type by itself, and you add a kind with another id. Give the kind the type's id, or call `recipes.claim(type)`. |
| Looking up a machine shows nothing | It is not among the `.stations(...)`. |
| One filled canister finds the recipes of all | Tell them apart with [`variants`](Items#variants). |
| No + | Is the kind's id right? Is VEXI on the server? Does the page have more things going in than you named slots? |
| The + is grey, though the player has all | A slot's `mayPlace` refuses it, or it holds less than the recipe needs. |
| The list covers your panel | [`keepClear`](Screens#keep-the-list-off-your-side-panels), with `leftPos` and `topPos` added. |
| The planner says no number of machines | The page has no `ticks`, and there is no [`addWork`](Planner-and-trees). |
| It works in your workspace, but the game without VEXI crashes | Something besides VEXI names your plugin class or a class of VEXI. |

## Speed

- `items` and `recipes` run on the game's thread while a world is joined. Take only the time you need: hand over lists, and make the pages in the page function.
- The page function is called for every recipe once, away from the game's thread, and again for each page on screen.
- `under`, `keepClear` and tips are asked every tick or frame. Look nothing up in a registry of thousands there.
