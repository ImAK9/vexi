package com.ak.vexi.test;

import com.ak.vexi.Viewer;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTestHelper;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static com.ak.vexi.test.BookTests.check;

/** Every language has every text, with the same places for numbers and names. */
final class LangTests {
    private static final List<String> OTHERS = List.of("de_de", "fr_fr", "es_es", "pt_br", "pl_pl", "ru_ru", "zh_cn", "ja_jp", "ko_kr");
    private static final Pattern PLACE = Pattern.compile("%(?:(\\d+)\\$)?(.)");

    private LangTests() {}

    private static JsonObject read(String language) {
        try (InputStream in = LangTests.class.getResourceAsStream("/assets/" + Viewer.ID + "/lang/" + language + ".json")) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Which value goes where, in the order of the values: "1 2" for two. */
    private static String places(String text) {
        int[] next = {0};
        Matcher m = PLACE.matcher(text);
        return m.results().map(r -> r.group(2).equals("%") ? "%" : r.group(2) + (r.group(1) != null ? r.group(1) : String.valueOf(++next[0]))).sorted().collect(Collectors.joining(" "));
    }

    static void same(GameTestHelper h) {
        JsonObject english = read("en_us");
        for (String other : OTHERS) {
            JsonObject texts = read(other);
            check(h, texts.keySet().equals(english.keySet()), other + " has other texts");
            for (String key : english.keySet()) {
                String is = texts.get(key).getAsString(), should = english.get(key).getAsString();
                check(h, !is.isBlank() && places(is).equals(places(should)), other + ", " + key + ": " + is);
            }
        }
    }
}
