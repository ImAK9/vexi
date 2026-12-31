package com.ak.vexi.client;

import com.ak.vexi.Viewer;
import com.ak.vexi.api.Ask;
import com.ak.vexi.api.Page;
import com.ak.vexi.api.Slot;
import com.ak.vexi.book.Places;
import com.ak.vexi.book.Stuffs;
import com.ak.vexi.api.Stuff;
import com.ak.vexi.api.client.DrawnStuff;
import com.ak.vexi.loader.ClientLoader;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.datafixers.util.Either;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The pieces both the list and the recipe window are drawn from: the game's own light window and slots, plain items, tooltips. */
final class Draw {
    static final int PANEL = 0xFFC6C6C6, LIGHT = 0xFFFFFFFF, MID = 0xFF8B8B8B, DARK = 0xFF555555, TEXT = 0xFF404040, LINE = 0xFFABABAB, SLOT_DARK = 0xFF373737, WHITE = 0xFFFFFFFF, HOVER = 0x80FFFFFF, SOFT = 0xFF6A6A6A, HILL = 0xFFE6EEF2, STRIPE = 0xFFBDBDBD, CANVAS = 0xFFB4B4B4;
    /** Items whose drawing failed once: not tried again, said once. */
    private static final Set<Item> BROKEN = new HashSet<>();

    /** What {@link #tip} was told, until everything else is drawn. */
    private static @Nullable Runnable tip;
    /** Between the two calls of {@link #together}: items are drawn in one go, those with the same light at once. */
    private static boolean together, flat;

    private Draw() {}

    /** From here on everything is drawn over what is there, items too. */
    static void next(GuiGraphics g) {
        g.flush();
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }

    /** A tooltip for when all is drawn. The first one told in a frame is shown. */
    static void tip(GuiGraphics g, Font font, List<Component> lines, java.util.Optional<TooltipComponent> image, ItemStack stack, int mx, int my) {
        List<Either<FormattedText, TooltipComponent>> all = new ArrayList<>();
        for (Component line : lines) all.add(Either.left(line));
        image.ifPresent(i -> all.add(Math.min(1, all.size()), Either.right(i)));
        tip(g, font, all, mx, my, stack);
    }

    static void tip(GuiGraphics g, Font font, List<Component> lines, int mx, int my) {
        tip(g, font, lines, java.util.Optional.empty(), ItemStack.EMPTY, mx, my);
    }

    static void tip(GuiGraphics g, Font font, Component line, int mx, int my) {
        tip(g, font, List.of(line), mx, my);
    }

    static void tip(GuiGraphics g, Font font, List<Either<FormattedText, TooltipComponent>> lines, int mx, int my, ItemStack stack) {
        if (tip == null && !lines.isEmpty()) tip = () -> ClientLoader.show(g, font, lines, stack, mx, my);
    }

    /** Nothing told yet: a new frame. */
    static void noTip() {
        tip = null;
    }

    /** Puts the place and size back to what they are now, for after somebody else drew and failed halfway. */
    static Runnable keep(GuiGraphics g) {
        PoseStack pose = g.pose();
        PoseStack.Pose now = pose.last();
        Matrix4f place = new Matrix4f(now.pose());
        return () -> {
            while (pose.last() != now && !pose.clear()) pose.popPose();
            pose.last().pose().set(place);
        };
    }

    /** Draws what was told, over everything. */
    static void tips(GuiGraphics g) {
        Runnable t = tip;
        tip = null;
        if (t == null) return;
        next(g);
        t.run();
        g.flush();
    }

    /** All items drawn in here are drawn at once: many times faster than one by one. */
    static void together(GuiGraphics g, Runnable items) {
        g.flush();
        together = true;
        flat = false;
        try {
            items.run();
        } finally {
            together = false;
            light(g, false);
        }
    }

    private static void light(GuiGraphics g, boolean wanted) {
        g.flush();
        if (flat != wanted) {
            if (wanted) Lighting.setupForFlatItems();
            else Lighting.setupFor3DItems();
        }
        flat = wanted;
    }

    /** An item whose look is kept between frames; working it out is most of what an item costs. Made again every half second, for clocks and the like. */
    static final class Icon {
        private static final long KEEP = 500;
        ItemStack stack;
        /** What the stack is made of when it is first drawn, else null. */
        private net.minecraft.world.item.@Nullable Item later;
        private @Nullable BakedModel look;
        private long until;

        Icon(ItemStack stack) {
            this.stack = stack;
        }

        /** For a picture that is always the same: before a world is there the game can not make items. */
        static Icon of(net.minecraft.world.item.Item item) {
            Icon icon = new Icon(ItemStack.EMPTY);
            icon.later = item;
            return icon;
        }

        void draw(GuiGraphics g, int x, int y, long now) {
            if (later != null) {
                stack = new ItemStack(later);
                later = null;
            }
            if (stack.isEmpty() || BROKEN.contains(stack.getItem())) return;
            try {
                Minecraft mc = Minecraft.getInstance();
                if (look == null || now >= until) {
                    look = mc.getItemRenderer().getModel(stack, mc.level, null, 0);
                    until = now + KEEP + (System.identityHashCode(this) & 127);   // not all in the same frame
                }
                PoseStack pose = new PoseStack();   // its own: an item that fails half way leaves nothing behind
                pose.last().pose().set(whole(new Matrix4f(g.pose().last().pose()), x, y));
                pose.translate(x + 8, y + 8, 150);
                pose.scale(16, -16, 16);
                if (!together || flat == look.usesBlockLight()) light(g, !look.usesBlockLight());
                mc.getItemRenderer().render(stack, ItemDisplayContext.GUI, false, pose, g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, look);
                if (!together) light(g, false);
                if (stack.isBarVisible()) g.renderItemDecorations(Minecraft.getInstance().font, stack, x, y, "");
            } catch (RuntimeException | LinkageError e) {
                broken(stack, e);
            }
        }
    }

    /** Moved by less than a pixel of the screen, to start at a whole one: else a made smaller item has an edge of the one kept beside it. */
    private static Matrix4f whole(Matrix4f pose, int x, int y) {
        float k = (float) Minecraft.getInstance().getWindow().getGuiScale(), left = (pose.m00() * x + pose.m10() * y + pose.m30()) * k, top = (pose.m01() * x + pose.m11() * y + pose.m31()) * k;
        return pose.m30(pose.m30() + (Math.round(left) - left) / k).m31(pose.m31() + (Math.round(top) - top) / k);
    }

    /** A box with a thin edge. Where things are made smaller an outline drawn over it can lose a side: the game rounds where a shape ends and puts what seems beside it below. */
    static void box(GuiGraphics g, int x, int y, int w, int h, int edge, int inside) {
        g.fill(x, y, x + w, y + h, edge);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, inside);
    }

    /** Nine pixels large. */
    static void small(GuiGraphics g, Icon icon, int x, int y, long now) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(9 / 16F, 9 / 16F, 1);
        icon.draw(g, 0, 0, now);
        g.pose().popPose();
    }

    private static void broken(ItemStack stack, Throwable e) {
        if (BROKEN.add(stack.getItem())) Viewer.LOG.error("{} can not be drawn", BuiltInRegistries.ITEM.getKey(stack.getItem()), e);
    }

    /** The game's own window. */
    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        int k = 0xFF000000;
        g.fill(x + 2, y, x + w - 3, y + 1, k);
        g.fill(x + 3, y + h - 1, x + w - 2, y + h, k);
        g.fill(x, y + 2, x + 1, y + h - 3, k);
        g.fill(x + w - 1, y + 3, x + w, y + h - 2, k);
        g.fill(x + 1, y + 1, x + 2, y + 2, k);
        g.fill(x + w - 3, y + 1, x + w - 2, y + 2, k);
        g.fill(x + w - 2, y + 2, x + w - 1, y + 3, k);
        g.fill(x + 1, y + h - 3, x + 2, y + h - 2, k);
        g.fill(x + 2, y + h - 2, x + 3, y + h - 1, k);
        g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, k);
        g.fill(x + 1, y + 2, x + w - 2, y + h - 3, PANEL);
        g.fill(x + 2, y + 1, x + w - 3, y + 2, PANEL);
        g.fill(x + 2, y + h - 3, x + w - 1, y + h - 2, PANEL);
        g.fill(x + w - 2, y + 3, x + w - 1, y + h - 3, PANEL);
        g.fill(x + 1, y + 2, x + 3, y + h - 4, LIGHT);
        g.fill(x + 2, y + 1, x + w - 4, y + 3, LIGHT);
        g.fill(x + 3, y + 3, x + 4, y + 4, LIGHT);
        g.fill(x + w - 3, y + 4, x + w - 1, y + h - 2, DARK);
        g.fill(x + 4, y + h - 3, x + w - 2, y + h - 1, DARK);
        g.fill(x + w - 4, y + h - 4, x + w - 3, y + h - 3, DARK);
    }

    static void slot(GuiGraphics g, int x, int y, int size) {
        g.fill(x, y, x + size, y + size, MID);
        g.fill(x, y, x + size - 1, y + 1, SLOT_DARK);
        g.fill(x, y, x + 1, y + size - 1, SLOT_DARK);
        g.fill(x + 1, y + size - 1, x + size, y + size, LIGHT);
        g.fill(x + size - 1, y + 1, x + size, y + size, LIGHT);
    }

    static void arrow(GuiGraphics g, int x, int y, int full) {
        arrow(g, x, y, com.ak.vexi.api.Page.ARROW_W, MID);
        if (full > 0) arrow(g, x, y, full, LIGHT);
    }

    private static void arrow(GuiGraphics g, int x, int y, int wide, int colour) {
        g.fill(x, y + 6, x + Math.min(wide, 15), y + 9, colour);
        for (int i = 0; i < wide - 15; i++) g.fill(x + 15 + i, y + i, x + 16 + i, y + 15 - i, colour);
    }

    /** How much there is at each height: a sunk field with a light hill, and the heights below it. */
    static void chart(GuiGraphics g, Font font, com.ak.vexi.api.Page.Chart c, int x, int y) {
        int w = com.ak.vexi.api.Page.CHART_W, h = com.ak.vexi.api.Page.CHART_H, in = w - 4, span = Math.max(1, c.top() - c.bottom());
        g.fill(x, y, x + w, y + h, MID);
        g.fill(x, y, x + w - 1, y + 1, SLOT_DARK);
        g.fill(x, y, x + 1, y + h - 1, SLOT_DARK);
        g.fill(x + 1, y + h - 1, x + w, y + h, LIGHT);
        g.fill(x + w - 1, y + 1, x + w, y + h, LIGHT);
        for (int i = 0; i < in; i++) {
            int from = c.bottom() + i * span / in - c.from(), to = Math.max(from + 1, c.bottom() + (i + 1) * span / in - c.from());
            float most = 0;
            for (int k = Math.max(0, from); k < Math.min(to, c.amounts().length); k++) most = Math.max(most, c.amounts()[k]);
            if (most > 0) g.fill(x + 2 + i, y + h - 2 - Math.max(1, Math.round(most * (h - 8))), x + 3 + i, y + h - 2, HILL);
        }
        int step = span > 128 ? 64 : 32;
        for (int v = -Math.floorDiv(-c.bottom(), step) * step; v <= c.top(); v += step) {
            String text = String.valueOf(v);
            float width = (font.width(text) - 1) * small(), at = x + 2 + (float) (v - c.bottom()) * in / span - width / 2;
            smallText(g, font, Component.literal(text).getVisualOrderText(), Math.clamp(at, x, x + w - width), y + h + 3, SOFT, false);
        }
        g.drawString(font, c.caption(), x + (w - font.width(c.caption())) / 2, y + h + 12, TEXT, false);
    }

    /** The + that fills the grid. */
    static void plus(GuiGraphics g, int x, int y, boolean can, boolean hot) {
        int c = button(g, x, y, can, hot);
        g.fill(x + 3, y + 6, x + 10, y + 7, c);
        g.fill(x + 6, y + 3, x + 7, y + 10, c);
    }

    /** The button that opens a tree, as large as the +. */
    static void tree(GuiGraphics g, int x, int y, boolean hot) {
        int c = button(g, x, y, true, hot);
        g.fill(x + 5, y + 3, x + 8, y + 5, c);
        g.fill(x + 6, y + 5, x + 7, y + 8, c);
        g.fill(x + 3, y + 6, x + 10, y + 7, c);
        g.fill(x + 3, y + 7, x + 4, y + 8, c);
        g.fill(x + 9, y + 7, x + 10, y + 8, c);
        for (int i = 2; i <= 8; i += 3) g.fill(x + i, y + 8, x + i + 3, y + 10, c);
    }

    /** A 13 px button that turns a page: an arrow head to one side. */
    static void turn(GuiGraphics g, int x, int y, boolean forward, boolean can, boolean hot) {
        int c = button(g, x, y, can, hot);
        for (int i = 0; i < 4; i++) {
            int at = forward ? x + 5 + i : x + 7 - i;
            g.fill(at, y + 3 + i, at + 1, y + 10 - i, c);
        }
    }

    /** A button of 13 pixels with the window's edge; returns the colour of what stands on it. */
    private static int button(GuiGraphics g, int x, int y, boolean can, boolean hot) {
        int edge = can ? 0xFF000000 : 0xFF8B8B8B;
        g.fill(x + 1, y, x + 12, y + 13, edge);
        g.fill(x, y + 1, x + 13, y + 12, edge);
        g.fill(x + 1, y + 1, x + 12, y + 12, can && hot ? 0xFFE3E3E3 : PANEL);
        if (!can) return 0xFFA0A0A0;
        g.fill(x + 1, y + 1, x + 11, y + 2, WHITE);
        g.fill(x + 1, y + 2, x + 2, y + 11, WHITE);
        g.fill(x + 2, y + 11, x + 12, y + 12, 0xFF6F6F6F);
        g.fill(x + 11, y + 2, x + 12, y + 11, 0xFF6F6F6F);
        return hot ? 0xFF202020 : TEXT;
    }

    /** A button beside the search box, in its look: 16 pixels large. */
    static void dark(GuiGraphics g, int x, int y, boolean on, boolean hot) {
        g.fill(x, y, x + 16, y + 16, on ? 0xFF3C5A34 : 0xFF000000);
        g.renderOutline(x, y, 16, 16, on || hot ? WHITE : 0xFFA0A0A0);
    }

    /** Under the small + and -, as dark as the shadow of the game's own white text. */
    private static final int SHADOW = 0xFF3F3F3F;

    /** The small + on a cell that holds several: in its lower corner, to cover as little as can be. */
    static void many(GuiGraphics g, int x, int y) {
        cross(g, x + 1, y + 1, SHADOW);
        cross(g, x, y, WHITE);
    }

    private static void cross(GuiGraphics g, int x, int y, int c) {
        g.fill(x + 13, y + 14, x + 16, y + 15, c);
        g.fill(x + 14, y + 13, x + 15, y + 16, c);
    }

    /** The small - on the first cell of an open group. */
    static void fewer(GuiGraphics g, int x, int y) {
        g.fill(x + 14, y + 15, x + 17, y + 16, SHADOW);
        g.fill(x + 13, y + 14, x + 16, y + 15, WHITE);
    }

    /** One cell of an open group: a light ground, and the border where the group ends. */
    static void group(GuiGraphics g, int x, int y, int edges) {
        int s = Places.CELL, c = 0xFFC8C8C8;
        g.fill(x, y, x + s, y + s, 0x30FFFFFF);
        if ((edges & Places.UP) != 0) g.fill(x, y, x + s, y + 1, c);
        if ((edges & Places.DOWN) != 0) g.fill(x, y + s - 1, x + s, y + s, c);
        if ((edges & Places.LEFT) != 0) g.fill(x, y, x + 1, y + s, c);
        if ((edges & Places.RIGHT) != 0) g.fill(x + s - 1, y, x + s, y + s, c);
        if ((edges & Places.UP_LEFT) != 0) g.fill(x, y, x + 1, y + 1, c);
        if ((edges & Places.UP_RIGHT) != 0) g.fill(x + s - 1, y, x + s, y + 1, c);
        if ((edges & Places.DOWN_LEFT) != 0) g.fill(x, y + s - 1, x + 1, y + s, c);
        if ((edges & Places.DOWN_RIGHT) != 0) g.fill(x + s - 1, y + s - 1, x + s, y + s, c);
    }

    /** A sunken line around a recipe. */
    static void frame(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w - 1, y + 1, MID);
        g.fill(x, y + 1, x + 1, y + h - 1, MID);
        g.fill(x + 1, y + h - 1, x + w, y + h, LIGHT);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, LIGHT);
    }

    /** The sunken ground a tree or a factory lies on. */
    static void canvas(GuiGraphics g, int x, int y, int w, int h) {
        frame(g, x, y, w, h);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, CANVAS);
    }

    /** The rows of {@link #star}, light on top. */
    private static final int[] GOLD = {0xFFFFF3A0, 0xFFFFEC82, 0xFFFFE25C, 0xFFFFD638, 0xFFFAC426, 0xFFECAA18, 0xFFDE9610};

    /** The small star on a recipe that is a favourite, in the corner the + of {@link #many} is not in. */
    static void star(GuiGraphics g, int x, int y) {
        int[][] rows = {{3, 0, 4}, {3, 1, 4}, {0, 2, 7}, {1, 3, 6}, {2, 4, 5}, {1, 5, 3}, {4, 5, 6}, {1, 6, 2}, {5, 6, 6}};
        for (int[] r : rows) {   // a brown edge all around
            g.fill(x + r[0], y + r[1] + 1, x + r[2] + 2, y + r[1] + 2, 0xFF6B4200);
            g.fill(x + r[0] + 1, y + r[1], x + r[2] + 1, y + r[1] + 3, 0xFF6B4200);
        }
        for (int[] r : rows) g.fill(x + r[0] + 1, y + r[1] + 1, x + r[2] + 1, y + r[1] + 2, GOLD[r[1]]);
    }

    /** Where each row of {@link #bolt} starts and ends, from the second row on. */
    private static final int[][] BOLT = {{8, 12}, {7, 11}, {7, 11}, {6, 10}, {5, 9}, {5, 13}, {4, 12}, {4, 11}, {7, 10}, {6, 9}, {6, 8}, {5, 7}, {5, 6}};

    /** Power, as large as an item: gold like {@link #star}. */
    static void bolt(GuiGraphics g, int x, int y, long now) {
        for (int i = 0; i < BOLT.length; i++) {
            g.fill(x + BOLT[i][0] - 1, y + 1 + i, x + BOLT[i][1] + 1, y + 2 + i, 0xFF6B4200);
            g.fill(x + BOLT[i][0], y + i, x + BOLT[i][1], y + 3 + i, 0xFF6B4200);
        }
        for (int i = 0; i < BOLT.length; i++) g.fill(x + BOLT[i][0], y + 1 + i, x + BOLT[i][1], y + 2 + i, GOLD[i * 7 / 13]);
    }

    /** A scale at which text is smaller but its pixels stay whole. */
    static float small() {
        int gui = (int) Minecraft.getInstance().getWindow().getGuiScale();
        return gui <= 1 ? 1 : (float) Math.round(gui * 0.6F) / gui;
    }

    /** The largest scale with whole pixels at which something that wide fits, but none under the small one. */
    static float fitting(float wide, float room) {
        int gui = (int) Minecraft.getInstance().getWindow().getGuiScale();
        float small = small();
        for (int n = gui - 1; n > small * gui; n--) if (wide * n / gui <= room) return (float) n / gui;
        return small;
    }

    /** One line that is made smaller if it is too long, and ends in dots if it still is. */
    static void line(GuiGraphics g, Font font, net.minecraft.network.chat.Component text, int x, int y, int room, int colour) {
        if (font.width(text) <= room) {
            g.drawString(font, text, x, y, colour, false);
            return;
        }
        float k = fitting(font.width(text), room);
        g.pose().pushPose();
        g.pose().translate(x, Math.round(y + 4.5F * (1 - k)), 0);
        g.pose().scale(k, k, 1);
        if (font.width(text) * k <= room) g.drawString(font, text, 0, 0, colour, false);
        else g.drawString(font, font.plainSubstrByWidth(text.getString(), (int) (room / k) - font.width("...")) + "...", 0, 0, colour, false);
        g.pose().popPose();
    }

    static void smallText(GuiGraphics g, Font font, net.minecraft.util.FormattedCharSequence text, float x, float y, int colour, boolean shadow) {
        float k = small();
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1);
        g.drawString(font, text, 0, 0, colour, shadow);
        g.pose().popPose();
    }

    /** What is in a slot whose inside starts here, with its count, amount or mark. */
    static void content(GuiGraphics g, Font font, Slot slot, @Nullable Icon icon, int x, int y, long now) {
        String corner = null;
        if (slot.stuff() != null) {
            stuff(g, slot.stuff(), x, y, now);
            corner = slot.amount() <= 0 ? null : slot.stuff().unit().equals("mB") ? amount((int) Math.min(Integer.MAX_VALUE, slot.amount())) : shorter(slot.amount());
        } else if (!slot.fluid().isEmpty()) {
            fluid(g, slot.fluid(), x, y);
            corner = amount(slot.fluid().getAmount());
        } else if (icon != null) {
            icon.draw(g, x, y, now);
            if (icon.stack.getCount() > 1) g.renderItemDecorations(font, icon.stack, x, y);
        }
        String mark = slot.mark() == null ? null : slot.mark().getString();
        if (mark != null && mark.isEmpty()) return;   // asked for without its amount
        if (corner == null && mark == null) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);   // over the item
        float k = small();
        if (mark != null) {
            if (corner == null && (icon == null || icon.stack.getCount() <= 1)) corner = mark;
            else smallText(g, font, Component.literal(mark).getVisualOrderText(), x, y, WHITE, true);
        }
        if (corner != null) smallText(g, font, Component.literal(corner).getVisualOrderText(), x + 16 - (font.width(corner) - 1) * k, y + 16 - 8 * k, WHITE, true);
        g.pose().popPose();
    }

    /** 250 is 250 mB, 1.5 B a bucket and a half; the tooltip has the whole number. */
    static String amount(int mb) {
        if (mb < 1000) return String.valueOf(mb);
        String s = String.format(Locale.ROOT, mb % 1000 == 0 || mb >= 100_000 ? "%.0f" : "%.1f", mb / 1000.0);
        return s + "B";
    }

    /** 12000 is 12k. */
    static String shorter(long n) {
        String s = n < 10_000 ? String.valueOf(n) : n < 1_000_000 ? String.format(Locale.ROOT, "%.1fk", n / 1000.0) : String.format(Locale.ROOT, "%.1fM", n / 1_000_000.0);
        return s.replace(".0", "");
    }

    /** Items of stuff that looks like an item, kept between frames. */
    private static final java.util.Map<net.minecraft.resources.ResourceLocation, Icon> STUFF = new java.util.HashMap<>();

    private static final Set<net.minecraft.resources.ResourceLocation> FAILED = new HashSet<>();

    static void stuff(GuiGraphics g, Stuff stuff, int x, int y, long now) {
        if (Stuffs.real(stuff) instanceof DrawnStuff own) {
            if (FAILED.contains(own.id())) return;
            g.pose().pushPose();
            try {
                own.draw(g, x, y);
            } catch (RuntimeException | LinkageError e) {
                FAILED.add(own.id());
                Viewer.LOG.warn("{} can not be drawn", own.id(), e);
            }
            g.pose().popPose();
            return;
        }
        switch (stuff.icon()) {
            case Stuff.Icon.OfItem(ItemStack like) -> {
                Icon icon = STUFF.get(stuff.id());
                if (icon == null || !ItemStack.isSameItemSameComponents(icon.stack, like)) STUFF.put(stuff.id(), icon = new Icon(like));
                icon.draw(g, x, y, now);
            }
            case Stuff.Icon.OfBlock(Block block) -> block(g, block, x, y);
            case Stuff.Icon.Texture(var texture, int colour) -> {
                g.flush();
                RenderSystem.enableBlend();
                g.setColor((colour >> 16 & 255) / 255F, (colour >> 8 & 255) / 255F, (colour & 255) / 255F, (colour >>> 24) / 255F);
                g.blit(texture, x, y, 0, 0, 16, 16, 16, 16);
                g.setColor(1, 1, 1, 1);
                RenderSystem.disableBlend();
            }
        }
    }

    /** One side of a plant: a part of its texture in pixels, u and v from the corner of the whole file. */
    private record Side(net.minecraft.resources.ResourceLocation file, int fileW, int fileH, int u, int v, int w, int h, int colour) {}

    private static final java.util.Map<Block, Side> SIDES = new java.util.IdentityHashMap<>();
    /** The models the sides are from: others after a resource pack changed. */
    private static @Nullable BakedModel models;

    /** A plant seen from the side, as large as a slot. */
    private static void block(GuiGraphics g, Block block, int x, int y) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel now = mc.getModelManager().getMissingModel();
        if (models != now) {
            models = now;
            SIDES.clear();
        }
        try {
            Side s = SIDES.computeIfAbsent(block, b -> side(mc, grown(b)));
            int most = Math.max(s.w, s.h), w = Math.max(1, Math.round(16F * s.w / most)), h = Math.max(1, Math.round(16F * s.h / most));
            g.flush();
            RenderSystem.enableBlend();
            g.setColor((s.colour >> 16 & 255) / 255F, (s.colour >> 8 & 255) / 255F, (s.colour & 255) / 255F, 1);
            g.blit(s.file, x + (16 - w) / 2, y + 16 - h, w, h, s.u, s.v, s.w, s.h, s.fileW, s.fileH);
            g.setColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
        } catch (RuntimeException | LinkageError e) {
            broken(new ItemStack(block), e);
        }
    }

    /** The largest upright picture in its model; a pack can make a crop two blocks high and keep other things in the same texture. */
    private static Side side(Minecraft mc, BlockState state) {
        BakedModel model = mc.getModelManager().getBlockModelShaper().getBlockModel(state);
        Side best = null;
        for (int d = -1; d < 6; d++) for (BakedQuad q : model.getQuads(state, d < 0 ? null : Direction.values()[d], RandomSource.create(0))) {
            if (q.getDirection().getAxis().isVertical()) continue;
            float u0 = 1, u1 = 0, v0 = 1, v1 = 0;
            int[] corners = q.getVertices();
            for (int i = 0, step = corners.length / 4; i < 4; i++) {   // where in the texture it is comes after its place and colour
                float u = Float.intBitsToFloat(corners[i * step + 4]), v = Float.intBitsToFloat(corners[i * step + 5]);
                u0 = Math.min(u0, u);
                u1 = Math.max(u1, u);
                v0 = Math.min(v0, v);
                v1 = Math.max(v1, v);
            }
            Side s = side(mc, state, q.getSprite(), q.getTintIndex(), u0, u1, v0, v1);
            if (s.w > 0 && s.h > 0 && (best == null || s.w * s.h > best.w * best.h)) best = s;
        }
        if (best != null) return best;
        TextureAtlasSprite sprite = model.getParticleIcon();
        return side(mc, state, sprite, 0, sprite.getU0(), sprite.getU1(), sprite.getV0(), sprite.getV1());
    }

    private static Side side(Minecraft mc, BlockState state, TextureAtlasSprite sprite, int tint, float u0, float u1, float v0, float v1) {
        int fileW = Math.round(sprite.contents().width() / (sprite.getU1() - sprite.getU0())), fileH = Math.round(sprite.contents().height() / (sprite.getV1() - sprite.getV0())), u = Math.round(u0 * fileW), v = Math.round(v0 * fileH);
        int colour = tint < 0 ? WHITE : 0xFF000000 | mc.getBlockColors().getColor(state, null, null, tint);
        int w = Math.round(u1 * fileW) - u, h = Math.round(v1 * fileH) - v, left = u - Math.round(sprite.getU0() * fileW), top = v - Math.round(sprite.getV0() * fileH);
        if (w > 16 || h > 16) {   // empty edges would only make it small
            while (h > 1 && empty(sprite, left, top, w, 1)) {
                top++;
                v++;
                h--;
            }
            while (h > 1 && empty(sprite, left, top + h - 1, w, 1)) h--;
            while (w > 1 && empty(sprite, left, top, 1, h)) {
                left++;
                u++;
                w--;
            }
            while (w > 1 && empty(sprite, left + w - 1, top, 1, h)) w--;
        }
        return new Side(sprite.atlasLocation(), fileW, fileH, u, v, w, h, colour);
    }

    private static boolean empty(TextureAtlasSprite sprite, int x, int y, int w, int h) {
        for (int i = x; i < x + w; i++) for (int j = y; j < y + h; j++) if (!sprite.contents().isTransparent(0, i, j)) return false;
        return true;
    }

    private static BlockState grown(Block block) {
        BlockState state = block.defaultBlockState();
        for (var p : state.getProperties()) if (p instanceof IntegerProperty age && age.getName().equals("age")) state = state.setValue(age, java.util.Collections.max(age.getPossibleValues()));
        return state.hasProperty(BlockStateProperties.BERRIES) ? state.setValue(BlockStateProperties.BERRIES, true) : state;
    }

    /** What a mod draws on its page. x and y: the page's corner. */
    static void part(GuiGraphics g, Font font, Page.Part part, int x, int y, long now) {
        switch (part) {
            case Page.Part.Words w -> {
                var text = w.text().getVisualOrderText();
                float wide = (font.width(text) - 1) * (w.small() ? small() : 1), at = x + w.x() - wide * w.align();
                if (w.small()) smallText(g, font, text, at, y + w.y(), w.colour(), false);
                else g.drawString(font, text, Math.round(at), y + w.y(), w.colour(), false);
            }
            case Page.Part.Box b -> g.fill(x + b.x(), y + b.y(), x + b.x() + b.w(), y + b.y() + b.h(), b.colour());
            case Page.Part.Image i -> image(g, i, x, y, 0, 0, i.w(), i.h());
            case Page.Part.Filling(Page.Part.Image i, int ticks, Page.Part.Way way) -> {
                boolean across = way == Page.Part.Way.RIGHT || way == Page.Part.Way.LEFT;
                int all = across ? i.w() : i.h(), n = (int) (now % (Math.max(1, ticks) * 50L) * (all + 1) / (Math.max(1, ticks) * 50L));
                if (n > 0) image(g, i, x, y, way == Page.Part.Way.LEFT ? all - n : 0, way == Page.Part.Way.UP ? all - n : 0, across ? n : i.w(), across ? i.h() : n);
            }
            case Page.Part.Cell c -> slot(g, x + c.x(), y + c.y(), 18);
            case Page.Part.Item i -> {
                g.pose().pushPose();
                g.pose().translate(x + i.x(), y + i.y(), 0);
                g.pose().scale(i.size() / 16F, i.size() / 16F, 1);
                new Icon(i.item()).draw(g, 0, 0, now);
                g.pose().popPose();
            }
            case Page.Part.Hover h -> {}
        }
    }

    private static void image(GuiGraphics g, Page.Part.Image i, int x, int y, int du, int dv, int w, int h) {
        g.flush();   // a picture is drawn at once, what was told before it only now
        RenderSystem.enableBlend();
        g.blit(i.texture(), x + i.x() + du, y + i.y() + dv, i.u() + du, i.v() + dv, w, h, i.fileW(), i.fileH());
        RenderSystem.disableBlend();
    }

    static void fluid(GuiGraphics g, FluidStack stack, int x, int y) {
        Fluid f = stack.getFluid();
        try {
            int tint = ClientLoader.colour(stack);
            var sprite = ClientLoader.texture(stack);
            g.flush();
            g.blit(x, y, 0, 16, 16, sprite, (tint >> 16 & 255) / 255F, (tint >> 8 & 255) / 255F, (tint & 255) / 255F, 1);
        } catch (RuntimeException | LinkageError e) {
            g.fill(x, y, x + 16, y + 16, 0xFF3F76E4);   // another mod's liquid that can not be drawn: plain blue, its name is in the tooltip
        }
    }

    /** An item's own tooltip, with its mod's name at the end if no other mod put it there. */
    static List<Component> tooltip(ItemStack stack, Component... under) {
        List<Component> lines;
        try {
            lines = new ArrayList<>(Screen.getTooltipFromItem(Minecraft.getInstance(), stack));
        } catch (RuntimeException | LinkageError e) {
            broken(stack, e);
            lines = new ArrayList<>(List.of(Component.literal(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())));
        }
        List<Component> more = new ArrayList<>(ViewerClient.tips(() -> Ask.of(stack)));
        more.addAll(List.of(under));
        lines.addAll(Math.min(1, lines.size()), more);
        String mod = ClientBook.modName(BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace());
        if (ViewerClient.OVERLAY.saved().modNames && lines.stream().skip(1).noneMatch(l -> l.getString().equals(mod))) lines.add(named = Component.literal(mod).withStyle(ChatFormatting.BLUE));
        return lines;
    }

    /** The mod's name we put at the end of a tooltip last. */
    private static @Nullable Component named;

    /** Some mods, Jade for one, put the mod's name there only when the tooltip is drawn: then ours goes. */
    static void nameOnce(List<Either<FormattedText, TooltipComponent>> lines) {
        Component ours = named;
        if (ours == null || lines.stream().noneMatch(l -> l.left().orElse(null) == ours)) return;
        if (lines.stream().skip(1).map(l -> l.left().orElse(null)).anyMatch(t -> t != null && t != ours && t.getString().equals(ours.getString()))) lines.removeIf(l -> l.left().orElse(null) == ours);
    }

    /** The same for what is no item. */
    static List<Component> tooltip(Ask thing, Component name, List<Component> under) {
        List<Component> lines = new ArrayList<>(List.of(name));
        lines.addAll(ViewerClient.tips(() -> thing));
        lines.addAll(under);
        if (thing.stuff() != null) {
            lines.addAll(thing.stuff().tip());
            lines.add(Component.literal(ClientBook.modName(thing.stuff().id().getNamespace())).withStyle(ChatFormatting.BLUE));
        }
        return lines;
    }

    static void show(GuiGraphics g, Font font, ItemStack stack, List<Component> lines, int mx, int my) {
        tip(g, font, lines, stack.isEmpty() ? java.util.Optional.empty() : stack.getTooltipImage(), stack, mx, my);
    }

    /** With rows of facts right below its name, and what a click does at the end, but for the mod's name. */
    static void show(GuiGraphics g, Font font, ItemStack stack, List<Component> lines, RowTip.Rows rows, int mx, int my) {
        List<Either<FormattedText, TooltipComponent>> all = new ArrayList<>();
        for (Component line : lines) all.add(Either.left(line));
        int wide = Math.max(new RowTip(rows.hints, 0).getWidth(font), new RowTip(rows.facts, 0).getWidth(font));
        for (Component line : lines) wide = Math.max(wide, font.width(line));
        if (!rows.hints.isEmpty()) all.add(all.size() > 1 && lines.getLast() == named ? all.size() - 1 : all.size(), Either.right(new RowTip.Of(rows.hints, wide)));
        if (!stack.isEmpty()) stack.getTooltipImage().ifPresent(image -> all.add(1, Either.right(image)));
        if (!rows.facts.isEmpty()) all.add(1, Either.right(new RowTip.Of(rows.facts, wide)));
        ClientLoader.show(g, font, all, stack, mx, my);
    }
}
