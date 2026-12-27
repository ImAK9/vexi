package com.ak.vexi.client;

import com.ak.vexi.Viewer;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

import java.util.ArrayList;
import java.util.List;

/** Keeps what other mods write on their own pages inside the window: a line that would stick out is moved, then made small, then put in several. */
public final class Fit {
    private static boolean on;
    private static float left, right;

    private Fit() {}

    /** One piece of the line, on the screen. */
    public record Piece(FormattedCharSequence text, float x, float y, float scale) {}

    /** While this draws, text stays between the two. */
    static void within(int from, int to, Runnable draw) {
        left = from;
        right = to;
        on = true;
        try {
            draw.run();
        } finally {
            on = false;
        }
    }

    /** Called for every text of the game: whether it was written here instead. */
    public static boolean write(GuiGraphicsExtractor g, Font font, FormattedCharSequence text, int x, int y, int colour, boolean shadow) {
        if (!on) return false;
        on = false;   // for what is written here
        try {
            List<Piece> all = pieces(font.getSplitter(), text, g.pose(), x, y, left, right, Draw.small());
            if (all.isEmpty()) return false;
            for (Piece p : all) {
                g.pose().pushMatrix();
                g.pose().set(new Matrix3x2f().translation(p.x, p.y).scale(p.scale));
                g.text(font, p.text, 0, 0, colour, shadow);
                g.pose().popMatrix();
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

    /** Where the text goes instead; nothing if it fits as it is. small: how much smaller it may get. */
    public static List<Piece> pieces(StringSplitter font, FormattedCharSequence text, Matrix3x2fc pose, int x, int y, float left, float right, float small) {
        float k = pose.m00(), room = right - left;
        if (pose.m01() != 0 || pose.m10() != 0 || k <= 0 || room <= 0) return List.of();   // turned
        float wide = font.stringWidth(text), from = k * x + pose.m20(), top = pose.m11() * y + pose.m21(), w = wide * k;
        if (from >= left && from + w <= right) return List.of();
        if (w <= room) return List.of(new Piece(text, Math.clamp(from, left, right - w), top, k));
        float s = k * small, middle = from + w / 2;
        boolean centred = from < left;   // what starts inside keeps its start
        List<FormattedCharSequence> lines = wide * s <= room ? List.of(text) : split(font, text, (int) (room / s));
        List<Piece> all = new ArrayList<>();
        float line = 9 * s, at = Math.round(top + (9 * k - lines.size() * line) / 2);
        for (FormattedCharSequence l : lines) {
            float lw = font.stringWidth(l) * s;
            all.add(new Piece(l, Math.clamp(centred ? middle - lw / 2 : from, left, Math.max(left, right - lw)), at, s));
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
