# Coming from JEI or EMI

You can keep your JEI plugin: the VEXI JEI Bridge shows its pages in VEXI. A plugin for VEXI itself is faster, needs no bridge, and the planner can count with it.

Both can be in one mod. Once your mod adds a kind to VEXI under its own id, the tabs of its JEI plugin are left out, so nothing shows twice. That is all or nothing: move all your categories over at once.

| JEI | EMI | VEXI |
|---|---|---|
| `@JeiPlugin`, `IModPlugin` | `@EmiEntrypoint`, `EmiPlugin` | [`@VexiPlugin`, `Plugin`](Getting-started) |
| `registerCategories` and `registerRecipes` | `addCategory` and `addRecipe` | [`recipes.add(Kind.of(...))`](Recipes) |
| `IRecipeCategory.setRecipe` | `EmiRecipe.addWidgets` | [`Page.flow` or `Page.canvas`](Pages) |
| `IRecipeCategory.draw` | a widget of your own | [`Painter`](Pages#drawing-with-code) |
| `registerRecipeCatalysts` | `addWorkstation` | [`.stations(...)`](Recipes#the-parts-of-a-kind), `addStations` |
| `addIngredientInfo` | `EmiInfoRecipe` | [`addAbout`](Recipes#a-text-about-an-item) |
| `registerIngredients` | your own `EmiStack` | [`Stuff`](Stuff) |
| `registerItemSubtypes` | `setDefaultComparison` | [`variants`](Items#variants) |
| `registerIngredientAliases` | `addAlias` | [`addWords`](Items#more-words-to-find-it-by) |
| `addIngredientsAtRuntime` | `addEmiStack` | [`items.add`](Items#adding-and-hiding) |
| `removeIngredientsAtRuntime` | `removeEmiStacks` | [`items.hide`](Items#adding-and-hiding) |
| `getGuiExtraAreas` | `addExclusionArea` | [`keepClear`](Screens#keep-the-list-off-your-side-panels) |
| `addRecipeClickArea` | none | [`arrow`](Screens#a-click-on-your-arrow-opens-recipes) |
| `getClickableIngredientUnderMouse` | `addStackProvider` | [`under`](Screens#what-is-under-the-mouse) |
| `addGhostIngredientHandler` | `addDragDropHandler` | [`drops` and `send`](Screens#dragging-into-a-filter) |
| `addGuiScreenHandler` | `addScreenBoundsProvider` | [`listBeside`](Screens#where-the-list-shows) |
| `registerRecipeTransferHandlers` | `addRecipeHandler` | [`plus`](The-plus-button) |
| recipe category decorators | `addRecipeDecorator` | [`paint` or `change`](Changing-pages) |
| `hideRecipes`, `hideRecipeCategory` | `removeRecipes` | [`hide`, `hideKind`](Changing-pages#hiding) |
| `IRecipesGui.show` | `EmiApi.displayRecipes` | [`Vexi.showRecipes`](Asking-VEXI#opening-it) |
| `IIngredientFilter` | `EmiApi.setSearchText` | [`Vexi.search`](Asking-VEXI#the-search-box) |
| `onRuntimeAvailable` | none | [`ready`](Asking-VEXI#asking-for-recipes) |
| an advanced recipe manager plugin | `addDeferredRecipes`, in part | [`Source`](Sources) |

## What is different

- You do not lay slots out. `Page.flow` does it, and all mods look alike. If you need your own layout use `Page.canvas`.
- There are no backgrounds to draw. The window, the title and the machines' icons are there already.
- The + for a machine needs no packet of yours.
- You say what a slot is for (`KEPT`, `.chance`, `.orThis`), and trees and the planner count with it.
