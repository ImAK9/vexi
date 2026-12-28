// <wiki hello>
package com.ak.vexi.test.example;   // yours

import com.ak.vexi.api.AddRecipes;
import com.ak.vexi.api.Kind;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.client.Plugin;
import com.ak.vexi.api.client.VexiPlugin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Map;

@VexiPlugin(needs = "mymod")
public class HelloPlugin implements Plugin {
    private static final Map<Item, Item> DRYING = Map.of(Items.WET_SPONGE, Items.SPONGE, Items.KELP, Items.DRIED_KELP);

    @Override
    public void recipes(AddRecipes recipes) {
        recipes.add(Kind.of(ResourceLocation.parse("mymod:drying"), DRYING.entrySet(), e -> Page.flow(
                        List.of(Slot.item(Slot.Role.IN, e.getKey(), 1)),
                        List.of(Slot.item(Slot.Role.OUT, e.getValue(), 1)),
                        600, List.of()))
                .stations(Items.CAMPFIRE)
                .build());
    }
}
// </wiki>
