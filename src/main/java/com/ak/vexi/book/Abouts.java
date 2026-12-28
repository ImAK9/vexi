package com.ak.vexi.book;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.AddRecipes;
import com.ak.vexi.api.Ask;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

/** What mods tell about their things: a tab with nothing but text. No recipe for the tree. */
public final class Abouts {
    public static final ResourceLocation ID = Viewer.id("about");

    private Abouts() {}

    public static List<Kind<?>> of(List<AddRecipes.About> abouts) {
        if (abouts.isEmpty()) return List.of();
        return List.of(Kind.of(ID, abouts, Abouts::page).title(Component.translatable("vexi.about")).icon(new ItemStack(Items.WRITABLE_BOOK)).build());
    }

    private static Page page(AddRecipes.About about) {
        List<Slot> by = new ArrayList<>();
        for (Slot.Role role : List.of(Slot.Role.OUT, Slot.Role.IN)) for (Ask a : about.things()) by.add(slot(role, a));   // under Recipes and under Uses
        return Page.text(about.text(), by.toArray(new Slot[0]));
    }

    private static Slot slot(Slot.Role role, Ask a) {
        return a.stuff() != null ? Slot.stuff(role, a.stuff(), 1) : a.stack().isEmpty() ? Slot.fluid(role, new FluidStack(a.fluid(), 1)) : Slot.item(role, a.stack());
    }
}
