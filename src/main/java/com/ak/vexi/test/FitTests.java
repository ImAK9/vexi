package com.ak.vexi.test;

import com.ak.vexi.client.Fit;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2f;

import java.util.Arrays;
import java.util.List;

import static com.ak.vexi.test.BookTests.check;
import static com.ak.vexi.test.BookTests.same;

/** Text on other mods' pages stays inside the window. Every letter is six wide here, the window from 100 to 282. */
final class FitTests {
    private static final StringSplitter FONT = new StringSplitter((letter, style) -> 6);

    private FitTests() {}

    private static List<Fit.Piece> fit(String text, int x, float small) {
        return Fit.pieces(FONT, Component.literal(text).getVisualOrderText(), new Matrix3x2f().translation(110, 50), x, 20, 100, 282, small);
    }

    private static String say(Fit.Piece p) {
        StringBuilder s = new StringBuilder();
        p.text().accept((i, style, c) -> {
            s.appendCodePoint(c);
            return true;
        });
        return s.toString();
    }

    static void fits(GameTestHelper h) {
        same(h, fit("5 s", 0, 0.5F), List.of(), "a line that fits");
        List<Fit.Piece> moved = fit("twenty letters long.", 60, 0.5F);
        same(h, moved.size() + " " + moved.getFirst().x() + " " + moved.getFirst().scale(), "1 162.0 1.0", "a line that fits further left");
        // Industry's own, in the middle of a page 162 wide
        String times = "10 s on bronze, 5 s on steel, 2,5 to 0,6 s on electric";
        int x = (162 - times.length() * 6) / 2;
        List<Fit.Piece> small = fit(times, x, 0.5F);
        same(h, small.size() + " " + small.getFirst().scale(), "1 0.5", "a long line is small");
        same(h, small.getFirst().x() + times.length() * 6 * 0.5F / 2, 110 + x + times.length() * 6 / 2F, "it stays in the middle");
        for (float scale : new float[]{0.5F, 2 / 3F, 1}) for (int at : new int[]{x, 0, 100}) {
            String text = times + " " + times;
            List<Fit.Piece> many = fit(text, at, scale);
            check(h, many.size() > 1, "a very long line is not put in several at " + scale);
            for (Fit.Piece p : many) check(h, p.x() >= 100 && p.x() + say(p).stripTrailing().length() * 6 * p.scale() <= 282.01F, "\"" + say(p) + "\" sticks out at " + scale);
            same(h, String.join(" ", many.stream().map(p -> say(p).strip()).toList()), text, "nothing is lost");
        }
    }

    static void caught(GameTestHelper h) {
        check(h, Arrays.stream(GuiGraphicsExtractor.class.getDeclaredMethods()).anyMatch(m -> m.getName().contains("vexi$fit")), "the game's text is not caught");
    }
}
