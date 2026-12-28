# Testing and problems

## Testing without starting the game

Pages are only data, so a game test can go through all of them:

<!-- code: test -->
```java
/** From a game test: makes every page of a plugin and throws if one can not be made. */
public static void check(ServerLevel level, Plugin plugin) {
    AddRecipes recipes = new AddRecipes(level.registryAccess(), RecipeMap.create(level.getServer().reloadableRegistries().lookup().lookupOrThrow(Registries.RECIPE)));
    plugin.recipes(recipes);
    for (Kind<?> kind : recipes.finish()) check(kind);
}

private static <R> void check(Kind<R> kind) {
    for (R recipe : kind.recipes())
        if (kind.page().apply(recipe) == null) throw new IllegalStateException(kind.id() + " has no page for " + recipe);
}
```

Use `Page.slots()`, `ticks()` and `lines()` to check what's on a page.

## Check the log first

- `Plugins: ...` lists every plugin VEXI found, after the game has loaded.
- `... items and ... recipes of ... kinds ready in ... ms` shows up every time recipes load.
- `The plugin ... failed at "recipes"` means your plugin threw an error. The stack trace is right below it.

## Something's not showing up

| Problem | Check this |
|---|---|
| Plugin isn't in the log | The class has to be public, have `@VexiPlugin`, implement `Plugin` and have a public constructor with no parameters. On Fabric it also has to be in `fabric.mod.json`. Are all the mods in `needs` installed? |
| Tab is missing | Tabs without recipes are hidden. If you use recipe files, did you [send them](Getting-started#send-your-recipes)? |
| Some recipes are missing | Their page threw an error or returned `null`. |
| Two tabs for the same thing | VEXI already shows your recipe type, and you added another tab with a different id. Use the recipe type's id, or call `recipes.claim(type)`. |
| Looking up the machine shows nothing | Add it to `.stations(...)`. |
| Your change to another mod's tab does nothing | That tab probably comes from a JEI plugin, you can't change those. |
| A filled canister shows the recipes for all of them | Set up [`variants`](Items#variants). |
| No + button | Is the tab id right? Is VEXI on the server? Did you give a number for every input slot? |
| The + is grey but the player has everything | A slot's `mayPlace` says no, or it can't hold enough. |
| The list covers your side panel | Use [`keepClear`](Screens#side-panels), and add `leftPos` and `topPos`. |
| The planner doesn't show a machine count | The page has no `ticks` and there's no [`addWork`](Planner-and-trees#machine-speeds). |
| Crashes without VEXI installed | Something in your mod uses your plugin class or a VEXI class. See [Without VEXI](Getting-started#without-vexi). |

## Keeping it fast

- `items` and `recipes` run on the main thread while you join a world. Only collect your recipes there, and do the work in the page function.
- The page function runs once for every recipe in the background, then again for each page that's opened.
- `under`, `keepClear` and tooltips run every tick or frame. Don't search through whole registries in there.
