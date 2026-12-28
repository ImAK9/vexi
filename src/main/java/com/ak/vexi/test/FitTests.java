package com.ak.vexi.test;

import com.ak.vexi.client.Fit;
import net.minecraft.client.StringSplitter;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2f;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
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

    /** Off other texts and off slots: where a line must end. */
    static void apart(GameTestHelper h) {
        Fit.Box text = new Fit.Box(110, 20, 200, 28), next = new Fit.Box(180, 20, 220, 28), slot = new Fit.Box(170, 15, 186, 31);
        same(h, Fit.end(text, List.of(text), List.of(), 282), 282F, "a line alone, or drawn twice");
        same(h, Fit.end(text, List.of(text, next), List.of(), 282), 179F, "a line before another");
        same(h, Fit.end(text, List.of(text, next), List.of(slot), 282), 169F, "a line before a slot");
        same(h, Fit.end(next, List.of(text, next), List.of(), 282), 282F, "the one on the right stays");
        same(h, Fit.end(text, List.of(new Fit.Box(180, 27, 220, 35)), List.of(), 282), 282F, "the next line down");
        same(h, Fit.end(new Fit.Box(175, 22, 200, 30), List.of(), List.of(slot, new Fit.Box(188, 15, 204, 31)), 282), 282F, "a number on a slot");
        same(h, Fit.end(text, List.of(new Fit.Box(120, 21, 220, 29)), List.of(), 282), 282F, "no room before the other");
        check(h, Fit.picture(Component.literal("Over: \uE805").getVisualOrderText()) && !Fit.picture(Component.literal("Over: Wither").getVisualOrderText()), "letters that are pictures");
        List<Fit.Box> lines = List.of(text, new Fit.Box(110, 30, 140, 38), new Fit.Box(110, 40, 150, 48), new Fit.Box(112, 50, 150, 58), new Fit.Box(110, 80, 150, 88));
        same(h, Arrays.toString(Fit.scales(lines, List.of(slot), 100, 282, (wide, room) -> 0.75F, 0.5F)), "[0.75, 0.75, 0.75, 1.0, 1.0]", "one text has one size");
    }

    static void caught(GameTestHelper h) {
        // no client here, so only whether the places it is caught at are there
        ClassNode game = read(h, "net/minecraft/client/gui/GuiGraphicsExtractor"), ours = read(h, "com/ak/vexi/mixin/GuiTextMixin");
        int found = 0;
        for (MethodNode m : ours.methods) for (AnnotationNode a : m.visibleAnnotations == null ? List.<AnnotationNode>of() : m.visibleAnnotations) {
            if (!a.desc.endsWith("/Inject;")) continue;
            String place = String.valueOf(((List<?>) a.values.get(a.values.indexOf("method") + 1)).getFirst());
            check(h, game.methods.stream().anyMatch(g -> (g.name + g.desc).equals(place)), "the game has no " + place);
            found++;
        }
        same(h, found, 1, "places where text is caught");
    }

    private static ClassNode read(GameTestHelper h, String name) {
        ClassNode node = new ClassNode();
        try (var in = FitTests.class.getClassLoader().getResourceAsStream(name + ".class")) {
            new ClassReader(in).accept(node, ClassReader.SKIP_CODE);
        } catch (IOException e) {
            h.fail(name + " can not be read: " + e);
        }
        return node;
    }
}
