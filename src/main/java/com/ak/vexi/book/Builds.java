package com.ak.vexi.book;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** The pages with the blocks of multiblocks: found by the controller, and by each block as one of its uses. No recipes, so the tree does not take them for one. */
public final class Builds {
    public static final ResourceLocation ID = Viewer.id("multiblock");

    private Builds() {}

    public static List<Kind<?>> of(Map<Item, List<ItemStack>> builds) {
        if (builds.isEmpty()) return List.of();
        var all = builds.entrySet().stream().sorted(Comparator.comparing(e -> Item.getId(e.getKey()))).toList();
        return List.of(new Kind<Map.Entry<Item, List<ItemStack>>>(ID, Component.translatable("vexi.multiblock"), new ItemStack(Items.BRICKS), List.of(), all, Builds::page, e -> null));
    }

    private static Page page(Map.Entry<Item, List<ItemStack>> build) {
        ItemStack controller = new ItemStack(build.getKey());
        List<Slot> in = new ArrayList<>(List.of(Slot.item(Slot.Role.SHOWN, controller)));
        for (ItemStack s : build.getValue()) in.add(Slot.item(Slot.Role.IN, s));
        return Page.flow(in, List.of(), 0, List.of()).with(new Page.From(Component.translatable("vexi.build"), controller.getHoverName()), List.of(Slot.item(Slot.Role.OUT, controller)), List.of());
    }
}
