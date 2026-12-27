# VEXI for modders

VEXI shows every item and how it is made. This wiki is for people who make mods: how to put your machines, items and screens into it.

**Start here:** [Getting started](Getting-started) takes you from an empty class to a recipe on screen in about 20 lines.

![A page made with the API](images/altar.png)

*A page made with the API alone: a picture, a text with a tooltip, an item, mana, a flame that fills and the arrow. The code is on [Pages](Pages#a-page-all-your-own).*

## What you can do

| You want to | Page |
|---|---|
| Show what your machine makes | [Recipes](Recipes) |
| Decide how a recipe looks | [Pages](Pages) |
| Show gas, mana, souls or anything else that is no item | [Gas, mana and the like](Stuff) |
| Add, hide, group or describe items in the list | [Items](Items) |
| Keep the list off your side panel, make your arrow open recipes, take items dragged into a filter | [Your screens](Screens) |
| Give your machine a + | [The + button](The-plus-button) |
| Tell the factory planner how fast your machine is, and the tree what your multiblock takes | [Planner and trees](Planner-and-trees) |
| Change or hide pages of the game or another mod | [Changing other pages](Changing-pages) |
| Open VEXI from your mod, or ask what makes a thing | [Asking VEXI](Asking-VEXI) |
| Look recipes up only when somebody asks | [Sources](Sources) |
| Move over from JEI or EMI | [Coming from JEI or EMI](Coming-from-JEI-or-EMI) |
| Find out why something does not show | [Testing and problems](Testing-and-problems) |
| Read every class and method | [Reference](Reference) |

## Do you need any of this?

Maybe not.

- **Your items** are in the list if they are in a creative tab.
- **Recipes of the game's own types** (crafting, smelting, stonecutting, smithing and so on) show by themselves, from data packs too.
- **Your own recipe types** show by themselves if `Recipe.display()` gives one of the game's displays and your mod [sends them to the client](Getting-started#send-your-recipes).
- **A JEI plugin** you already have works through the VEXI JEI Bridge, a mod of its own.

A plugin gives you more: a page that looks right, a +, the planner, and the fastest lookups.

## What stays the same

Only `com.ak.vexi.api` and `com.ak.vexi.api.client` are for you. Anything else in VEXI may change with every version. VEXI is at 0.1.0, so until 1.0 the API may still change too; the news of each version will say how.
