package com.ak.vexi.client;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.api.client.Source;
import com.ak.vexi.find.FindKinds;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Everything that one chest, mob, catch or villager gives, opened from its name. */
final class Inside {
    private static final int ROW = 18, HEAD = 18, DEAL = 19, WIDE = 166, NAME = 21, COUNT = 136, CHANCE = 163, COIN = 9, GAIN = 0xFF3F7F2F;

    private Inside() {}

    /** room: how high a page may be. */
    static Source.Topic topic(FindKinds.Inside all, Font font, int room) {
        Draw.Icon icon = new Draw.Icon(all.icon());
        List<List<FindKinds.Line>> pages = pages(all.lines(), room);
        return new Source.Topic(all.id(), all.name(), null, List.of(), false, uses -> List.of(new Source.Found(Viewer.id("inside"), all.name(), (g, x, y) -> icon.draw(g, x, y, 0), List.of(), pages.size(),
                i -> Source.Made.of(page(all, pages.get(i), font)), Set.of())));
    }

    private static int high(FindKinds.Line line) {
        return line instanceof FindKinds.Head ? HEAD : line instanceof FindKinds.Deal ? DEAL : ROW;
    }

    /** As many lines on each page as fit. What stands under one word stays together if a page can hold it, else the word is there again. */
    private static List<List<FindKinds.Line>> pages(List<FindKinds.Line> lines, int room) {
        List<List<FindKinds.Line>> pages = new ArrayList<>();
        List<FindKinds.Line> page = new ArrayList<>();
        FindKinds.Head head = null;
        int used = 0;
        for (int i = 0; i < lines.size(); i++) {
            FindKinds.Line line = lines.get(i);
            int needs = high(line);
            if (line instanceof FindKinds.Head h) {
                head = h;
                for (int n = i + 1; n < lines.size() && !(lines.get(n) instanceof FindKinds.Head); n++) needs += high(lines.get(n));
                if (needs > room) needs = HEAD + DEAL;
            }
            if (!page.isEmpty() && used + needs > room) {
                pages.add(page);
                page = new ArrayList<>();
                used = 0;
                if (head != null && line != head) {
                    page.add(head);
                    used = HEAD;
                }
            }
            page.add(line);
            used += high(line);
        }
        if (!page.isEmpty()) pages.add(page);
        return pages;
    }

    private static Page page(FindKinds.Inside all, List<FindKinds.Line> lines, Font font) {
        Page.Canvas page = Page.canvas(WIDE, lines.stream().mapToInt(Inside::high).sum());
        int y = 0, n = 0;
        for (FindKinds.Line line : lines) {
            switch (line) {
                case FindKinds.Head h -> page.add(new Page.Part.Words(0, y + 6, h.text(), Draw.SOFT, 0, false));
                case FindKinds.Thing t -> {
                    if (n++ % 2 == 0) page.add(new Page.Part.Box(ROW, y, WIDE - ROW, ROW, Draw.STRIPE));
                    page.slot(Slot.item(Slot.Role.OUT, t.item()).marked(Component.empty(), t.note()), 0, y);
                    name(page, font, t.item().getHoverName(), y, COUNT - (t.count() == null ? 0 : font.width(t.count()) + 4));
                    if (t.count() != null) page.add(new Page.Part.Words(COUNT, y + 5, Component.literal(t.count()), Draw.SOFT, 1, false));
                    page.add(new Page.Part.Words(CHANCE, y + 5, Component.literal(t.chance()), Draw.TEXT, 1, false));
                }
                case FindKinds.Deal d -> {
                    page.slot(d.item().bared(), 0, y);
                    name(page, font, d.name(), y, price(page, font, d, y) - 4);
                }
            }
            y += high(line);
        }
        return page.build().with(new Page.From(all.name(), all.name()), List.of(), List.of());
    }

    /** At the right end of its line, each thing small behind its number. Returns where it begins. */
    private static int price(Page.Canvas page, Font font, FindKinds.Deal d, int y) {
        int x = WIDE;
        for (FindKinds.Price p : d.price().reversed()) {
            x -= COIN;
            page.add(new Page.Part.Item(x, y + 4, p.item(), COIN));
            if (p.count() != null) {
                Component count = Component.literal((d.gain() ? "+" : "") + p.count());
                page.add(new Page.Part.Words(x - 2, y + 5, count, d.gain() ? GAIN : Draw.TEXT, 1, false));
                x -= 2 + font.width(count);
            }
            x -= 3;
        }
        page.tip(ROW, y, WIDE - ROW, DEAL, d.tip().toArray(Component[]::new));
        return x + 3;
    }

    /** Small if it is long, and cut if that is not enough: the slot beside it says it all. */
    private static void name(Page.Canvas page, Font font, Component name, int y, int to) {
        int room = to - NAME;
        boolean small = font.width(name) > room;
        int most = small ? (int) (room / Draw.small()) : room;
        if (font.width(name) > most) name = Component.literal(font.plainSubstrByWidth(name.getString(), most - font.width("...")) + "...");
        else name = Component.literal(name.getString());   // its own colour is made for dark tooltips
        page.add(new Page.Part.Words(NAME, y + (small ? 6 : 5), name, Draw.TEXT, 0, small));
    }
}
