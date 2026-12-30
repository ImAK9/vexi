package com.ak.vexi.client;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.client.Source;
import com.ak.vexi.find.FindKinds;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Everything that can lie in one chest, opened from its line in a list. */
final class Inside {
    private static final int ROW = 18, WIDE = 166, NAME = 21, COUNT = 136, CHANCE = 163;

    private Inside() {}

    /** rows: how many things fit below each other. */
    static Source.Topic topic(FindKinds.Inside chest, Font font, int rows) {
        Draw.Icon icon = new Draw.Icon(new ItemStack(Items.CHEST));
        int pages = (chest.things().size() + rows - 1) / rows;
        return new Source.Topic(chest.id(), chest.name(), null, List.of(), false, uses -> List.of(new Source.Found(Viewer.id("inside"), chest.name(), (g, x, y) -> icon.draw(g, x, y, 0), List.of(), pages,
                i -> Source.Made.of(page(chest, chest.things().subList(i * rows, Math.min(chest.things().size(), (i + 1) * rows)), font)), Set.of())));
    }

    private static Page page(FindKinds.Inside chest, List<FindKinds.Thing> things, Font font) {
        Page.Canvas page = Page.canvas(WIDE, things.size() * ROW);
        for (int i = 0; i < things.size(); i++) {
            FindKinds.Thing t = things.get(i);
            int y = i * ROW;
            if (i % 2 == 0) page.add(new Page.Part.Box(ROW, y, WIDE - ROW, ROW, Draw.STRIPE));
            page.slot(Slot.item(Slot.Role.OUT, t.item()).marked(Component.empty(), t.note()), 0, y);
            int room = COUNT - NAME - (t.count() == null ? 0 : font.width(t.count()) + 4);
            Component name = t.item().getHoverName();
            boolean small = font.width(name) > room;
            int most = small ? (int) (room / Draw.small()) : room;
            if (font.width(name) > most) name = Component.literal(font.plainSubstrByWidth(name.getString(), most - font.width("...")) + "...");
            else name = Component.literal(name.getString());   // its own colour is made for dark tooltips
            page.add(new Page.Part.Words(NAME, y + (small ? 6 : 5), name, Draw.TEXT, 0, small));
            if (t.count() != null) page.add(new Page.Part.Words(COUNT, y + 5, Component.literal(t.count()), Draw.SOFT, 1, false));
            page.add(new Page.Part.Words(CHANCE, y + 5, Component.literal(t.chance()), Draw.TEXT, 1, false));
        }
        return page.build().with(new Page.From(chest.name(), chest.name()), List.of(), List.of());
    }
}
