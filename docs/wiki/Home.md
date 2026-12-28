# VEXI wiki

This is the wiki for adding VEXI support to your mod.

New here? Go to [Getting started](Getting-started). It gets you a working recipe tab with about 20 lines of code.

![A page made with the API](images/altar.png)

*Made with nothing but the API. The code for it is on [Pages](Pages#your-own-layout).*

## Do I even need a plugin?

Often you don't.

- Items show up in the list as long as they're in a creative tab.
- Recipes that use vanilla recipe types (crafting, smelting, stonecutting, smithing...) just work, data packs included.
- Your own recipe types can show up too, if `Recipe.display()` returns a vanilla display and you [send the recipes to the client](Getting-started#send-your-recipes).
- Already have a JEI plugin? On NeoForge the VEXI JEI Bridge can show it. There's no bridge for Fabric.

With a plugin you get a proper page for your machine, a working + button, the factory planner and faster lookups.

## Pages

**Showing your stuff**
- [Recipes](Recipes): add a tab for your machine
- [Pages](Pages): change how a recipe looks
- [Gas, mana and other stuff](Stuff): things that aren't items or fluids
- [Items](Items): add, hide and group items in the list

**Working with your screens**
- [Your screens](Screens): side panels, clickable arrows, tanks, dragging into filters
- [The + button](The-plus-button)
- [Planner and trees](Planner-and-trees): machine speeds and multiblocks

**Everything else**
- [Changing other pages](Changing-pages): edit or hide recipes from vanilla and other mods
- [Calling VEXI](Asking-VEXI): open it from your code, or look up recipes
- [Sources](Sources): recipes that can't be listed up front
- [Coming from JEI or EMI](Coming-from-JEI-or-EMI)
- [Testing and problems](Testing-and-problems): when something doesn't show up
- [Reference](Reference): every class and method

## Will it break?

Only use `com.ak.vexi.api` and `com.ak.vexi.api.client`. The rest of VEXI can change in any update. VEXI is at 0.2.2, so the API can still change before 1.0 too. If it does, it'll be in the changelog.
