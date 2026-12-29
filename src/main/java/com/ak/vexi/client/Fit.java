package com.ak.vexi.client;

import com.ak.vexi.api.Area;
import com.ak.vexi.Nums;
import com.ak.vexi.Viewer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.StringSplitter;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Keeps what other mods write on their own pages inside the window and off its other texts and pictures: a line that would stick out is moved, then made small, then put in several. */
public final class Fit {
    private static boolean on;
    private static float left, right;
    /** Where each page wrote in its last frame, before anything was moved: a line can only end before the next one if that is known. */
    private static final Map<Object, List<Box>> LAST = new WeakHashMap<>();
    private static List<Box> texts = List.of(), solid = List.of(), now = List.of();
    private static float[] scales = {};

    private Fit() {}

    /** On the screen. */
    public record Box(float x0, float y0, float x1, float y1) {
        /** Whether they share a good part of a line. */
        boolean beside(Box o) {
            return Math.min(y1, o.y1) - Math.max(y0, o.y0) >= 0.4F * Math.min(y1 - y0, o.y1 - o.y0);
        }

        boolean starts(Box in) {
            return beside(in) && x0 >= in.x0 && x0 < in.x1;
        }
    }

    /** One piece of the line, on the screen. */
    public record Piece(FormattedCharSequence text, float x, float y, float scale) {}

    /** While this page draws, text stays between the two and off the solid parts. */
    static void within(int from, int to, Object page, List<Area> parts, Runnable draw) {
        left = from;
        right = to;
        texts = LAST.getOrDefault(page, List.of());
        solid = parts.stream().map(a -> new Box(a.x(), a.y(), a.x() + a.w(), a.y() + a.h())).toList();
        now = new ArrayList<>();
        scales = scales(texts, solid, left, right, Draw::fitting, Draw.small());
        on = true;
        try {
            draw.run();
        } finally {
            on = false;
            LAST.put(page, now);
        }
    }

    /** How large each text is written. Lines under each other that start at the same place are one text: if one has to be smaller, all are. */
    public static float[] scales(List<Box> texts, List<Box> solid, float left, float right, FloatBinaryOperator fitting, float small) {
        float[] all = new float[texts.size()];
        for (int i = 0; i < all.length; i++) {
            Box t = texts.get(i);
            float to = end(t, texts, solid, right), from = to < right ? Math.max(left, t.x0) : left, wide = t.x1 - t.x0;
            all[i] = wide <= to - from ? 1 : Math.max(small, fitting.apply(wide, to - from));
        }
        for (boolean again = true; again; ) {
            again = false;
            for (int i = 0; i < all.length; i++) for (int j = 0; j < all.length; j++) {
                Box a = texts.get(i), b = texts.get(j);
                if (all[j] < all[i] && a.x0 == b.x0 && a.y1 - a.y0 == b.y1 - b.y0 && Math.abs(a.y0 - b.y0) <= 1.5F * (a.y1 - a.y0)) {
                    all[i] = all[j];
                    again = true;
                }
            }
        }
        return all;
    }

    public interface FloatBinaryOperator {
        float apply(float a, float b);
    }

    /** Where a text must end so that it does not run into what is right of it. What would leave it hardly any room is no reason: that page is made so. */
    public static float end(Box text, List<Box> texts, List<Box> solid, float right) {
        float end = right;
        for (Box o : texts) if (o.x0 > text.x0 + 4 && o.x0 < text.x1 - 1 && text.beside(o)) end = Math.min(end, o.x0 - 1);
        if (solid.stream().noneMatch(text::starts))   // else it is a number on a slot
            for (Box o : solid) if (o.x0 > text.x0 && o.x0 < text.x1 - 1 && text.beside(o)) end = Math.min(end, o.x0 - 1);
        return end - text.x0 < 0.4F * (text.x1 - text.x0) ? right : end;
    }

    /** Called for every text of the game: whether it was written here instead. */
    public static boolean write(GuiGraphics g, Font font, FormattedCharSequence text, float x, float y, int colour, boolean shadow) {
        if (!on || picture(text)) return false;
        on = false;   // for what is written here
        try {
            Matrix4f on = g.pose().last().pose();
            Matrix3x2f pose = new Matrix3x2f(on.m00(), on.m01(), on.m10(), on.m11(), on.m30(), on.m31());
            float deep = on.m32();
            float k = pose.m00(), wide = font.getSplitter().stringWidth(text) * k, from = k * x + pose.m20(), top = pose.m11() * y + pose.m21();
            float to = right, start = left;
            if (pose.m01() == 0 && pose.m10() == 0 && k > 0 && wide > 0) {
                Box box = new Box(from, top, from + wide, top + 8 * k);
                now.add(box);
                to = end(box, texts, solid, right);
                if (to < right) start = Math.max(left, from);   // it keeps its start, else it runs into what is left of it
            }
            float scale = now.isEmpty() ? 1 : scale(now.get(now.size() - 1));
            List<Piece> all = pieces(font.getSplitter(), text, pose, x, y, start, to, Math.min(scale, Draw.fitting(wide, to - start)));
            if (all.isEmpty() && scale < 1) all = List.of(new Piece(text, from, Math.round(top + 4.5F * k * (1 - scale)), k * scale));
            if (all.isEmpty()) return false;
            for (Piece p : all) {
                g.pose().pushPose();
                g.pose().last().pose().translation(p.x, p.y, deep).scale(p.scale, p.scale, 1);
                g.drawString(font, p.text, 0, 0, colour, shadow);
                g.pose().popPose();
            }
            return true;
        } catch (RuntimeException | LinkageError e) {
            Viewer.LOG.error("A text could not be made to fit", e);
            left = Float.NEGATIVE_INFINITY;   // as it is, until the next page
            right = Float.POSITIVE_INFINITY;
            return false;
        } finally {
            on = true;
        }
    }

    /** Whether it has letters that a resource pack made pictures of: nobody knows how wide those look. */
    public static boolean picture(FormattedCharSequence text) {
        boolean[] found = {false};
        text.accept((i, style, c) -> !(found[0] |= Character.getType(c) == Character.PRIVATE_USE));
        return found[0];
    }

    /** What was worked out for the text at this place. */
    private static float scale(Box box) {
        for (int i = 0; i < scales.length; i++) if (texts.get(i).equals(box)) return scales[i];
        return 1;
    }

    /** Where the text goes instead; nothing if it fits as it is. small: how much smaller it may get. */
    public static List<Piece> pieces(StringSplitter font, FormattedCharSequence text, Matrix3x2fc pose, float x, float y, float left, float right, float small) {
        float k = pose.m00(), room = right - left;
        if (pose.m01() != 0 || pose.m10() != 0 || k <= 0 || room <= 0) return List.of();   // turned
        float wide = font.stringWidth(text), from = k * x + pose.m20(), top = pose.m11() * y + pose.m21(), w = wide * k;
        if (from >= left && from + w <= right) return List.of();
        if (w <= room) return List.of(new Piece(text, Nums.clamp(from, left, right - w), top, k));
        float s = k * small, middle = from + w / 2;
        boolean centred = from < left;   // what starts inside keeps its start
        List<FormattedCharSequence> lines = wide * s <= room ? List.of(text) : split(font, text, (int) (room / s));
        List<Piece> all = new ArrayList<>();
        float line = 9 * s, at = Math.round(top + (9 * k - lines.size() * line) / 2);
        for (FormattedCharSequence l : lines) {
            float lw = font.stringWidth(l) * s;
            all.add(new Piece(l, Nums.clamp(centred ? middle - lw / 2 : from, left, Math.max(left, right - lw)), at, s));
            at += line;
        }
        return all;
    }

    private static List<FormattedCharSequence> split(StringSplitter font, FormattedCharSequence text, int room) {
        MutableComponent whole = Component.empty();
        StringBuilder part = new StringBuilder();
        Style[] last = {Style.EMPTY};
        text.accept((i, style, c) -> {
            if (!style.equals(last[0])) {
                whole.append(Component.literal(part.toString()).withStyle(last[0]));
                part.setLength(0);
                last[0] = style;
            }
            part.appendCodePoint(c);
            return true;
        });
        whole.append(Component.literal(part.toString()).withStyle(last[0]));
        List<FormattedText> lines = font.splitLines(whole, Math.max(1, room), Style.EMPTY);
        return Language.getInstance().getVisualOrder(lines);
    }
}
