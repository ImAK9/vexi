# Coming from JEI or EMI

On NeoForge you can keep your JEI plugin, the VEXI JEI Bridge shows its pages in VEXI. A real VEXI plugin is faster, doesn't need the bridge, works on Fabric and gives you the planner.

You can have both in one mod. As soon as you add one tab to VEXI under your mod's id, the bridge hides all of your JEI tabs so nothing shows up twice. So move all your categories over at once.

| JEI | EMI | VEXI |
|---|---|---|
| `@JeiPlugin`, `IModPlugin` | `@EmiEntrypoint`, `EmiPlugin` | [`@VexiPlugin`, `Plugin`](Getting-started) |
| `registerCategories` and `registerRecipes` | `addCategory` and `addRecipe` | [`recipes.add(Kind.of(...))`](Recipes) |
| `IRecipeCategory.setRecipe` | `EmiRecipe.addWidgets` | [`Page.flow` or `Page.canvas`](Pages) |
| `IRecipeCategory.draw` | your own widget | [`Painter`](Pages#drawing-with-code) |
| `registerRecipeCatalysts` | `addWorkstation` | [`.stations(...)`](Recipes#options), `addStations` |
| `addIngredientInfo` | `EmiInfoRecipe` | [`addAbout`](Recipes#info-pages) |
| `registerIngredients` | your own `EmiStack` | [`Stuff`](Stuff) |
| `registerItemSubtypes` | `setDefaultComparison` | [`variants`](Items#variants) |
| `registerIngredientAliases` | `addAlias` | [`addWords`](Items#extra-search-words) |
| `addIngredientsAtRuntime` | `addEmiStack` | [`items.add`](Items#adding-and-hiding) |
| `removeIngredientsAtRuntime` | `removeEmiStacks` | [`items.hide`](Items#adding-and-hiding) |
| `getGuiExtraAreas` | `addExclusionArea` | [`keepClear`](Screens#side-panels) |
| `addRecipeClickArea` | none | [`arrow`](Screens#clickable-arrows) |
| `getClickableIngredientUnderMouse` | `addStackProvider` | [`under`](Screens#tanks-and-other-things-that-arent-slots) |
| `addGhostIngredientHandler` | `addDragDropHandler` | [`drops` and `send`](Screens#dragging-into-filters) |
| `addGuiScreenHandler` | `addScreenBoundsProvider` | [`listBeside`](Screens#showing-or-hiding-the-list) |
| `registerRecipeTransferHandlers` | `addRecipeHandler` | [`plus`](The-plus-button) |
| recipe category decorators | `addRecipeDecorator` | [`paint` or `change`](Changing-pages) |
| `hideRecipes`, `hideRecipeCategory` | `removeRecipes` | [`hide`, `hideKind`](Changing-pages#hiding) |
| `IRecipesGui.show` | `EmiApi.displayRecipes` | [`Vexi.showRecipes`](Asking-VEXI#opening-it) |
| `IIngredientFilter` | `EmiApi.setSearchText` | [`Vexi.search`](Asking-VEXI#the-item-list-and-search) |
| `onRuntimeAvailable` | none | [`ready`](Asking-VEXI#looking-up-recipes) |
| advanced recipe manager plugin | `addDeferredRecipes`, partly | [`Source`](Sources) |

## Main differences

- You normally don't place slots yourself, `Page.flow` does it. Use `Page.canvas` if you want your own layout.
- You don't need a background texture. The window, title and machine icons are already there.
- The + button doesn't need a packet.
- Slots know if something isn't used up, is random, or is one of two options. That's how trees and the planner get their numbers right.
