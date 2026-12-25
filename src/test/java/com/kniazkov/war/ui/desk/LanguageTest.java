package com.kniazkov.war.ui.desk;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** При добавлении перевода все ресурсы и параметры надписей должны совпадать. */
final class LanguageTest {
    private static final Pattern FORMAT = Pattern.compile("%[%sd]");

    @Test
    void dictionariesMatchAndCoverAllSides() {
        var russian = ResourceBundle.getBundle("wl.menu", Locale.forLanguageTag("ru"));
        for (var code : Words.languages()) {
            var language = ResourceBundle.getBundle("wl.menu", Locale.forLanguageTag(code));
            assertEquals(code, language.getLocale().getLanguage());
            assertEquals(russian.keySet(), language.keySet());
            assertFalse(Words.language(code).isBlank());
            for (var key : russian.keySet()) {
                var expected = FORMAT.matcher(russian.getString(key)).results().map(match -> match.group()).toList();
                var actual = FORMAT.matcher(language.getString(key)).results().map(match -> match.group()).toList();
                assertEquals(expected, actual, key);
            }
            for (var side : Side.values()) {
                assertTrue(language.containsKey("side." + side));
            }
            for (var type : UnitCatalog.V1.all()) {
                assertTrue(language.containsKey("unit." + type.code()));
            }
        }
    }

    @Test
    void scaleIsAppliedOnceAndRoundsDownAtTheMidpoint() {
        var manual = new Preferences("en", false, 175);
        assertEquals(100, Preferences.limit(1280, 720));
        assertEquals(125, Preferences.limit(1440, 750));
        assertEquals(125, Preferences.DEFAULT.effective(1.375, 200));
        assertEquals(150, Preferences.DEFAULT.effective(1.5, 200));
        assertEquals(125, manual.effective(2.0, 125));
        assertEquals(175, manual.effective(1, 200));
    }
}
