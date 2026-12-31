package com.kniazkov.war.ui.map;

import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.ui.desk.Words;
import java.util.List;
import java.util.MissingResourceException;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.ui.map.MapBackgroundComparisonTest.cropSame;
import static com.kniazkov.war.ui.map.MapBackgroundComparisonTest.differentMap;
import static com.kniazkov.war.ui.map.MapBackgroundComparisonTest.unchangedAfterOldButton;
import static com.kniazkov.war.ui.map.SwingRasterFixture.edt;
import static com.kniazkov.war.ui.map.SwingRasterFixture.eventually;
import static com.kniazkov.war.ui.map.SwingRasterFixture.same;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Обязательный новый фон зрителя и отсутствие прежней зоны в обоих словарях. */
final class MandatoryBackgroundTest {
    @Test
    void observerAlwaysUsesNewBackgroundAndOldButtonIsAbsentInBothLanguages() throws Exception {
        var initial = new SessionPosition(ComparisonGameFixture.game(Optional.empty()));
        assertTrue(initial.screen().key().spectator());
        for (String language : Words.languages()) {
            var words = new Words(language);
            for (String key : List.of("background.classic", "background.vector")) {
                assertThrows(MissingResourceException.class, () -> words.text(key));
            }
            verifyObserver(initial, language);
        }
    }

    private static void verifyObserver(SessionPosition initial, String language) throws Exception {
        var control = edt(() -> ComparisonGameFixture.legacy(initial, language));
        var page = edt(() -> new ComparisonGameFixture(initial, language));
        try {
            var classic = edt(control::paint);
            eventually(() -> page.raster().activeCount() == 0);
            assertTrue(page.raster().usedBytes() > 0);
            assertEquals(0, page.raster().reservedBytes());
            var vector = edt(page::paint);
            differentMap(classic, vector);
            cropSame(classic, vector, 880, 16, 256, 346);
            unchangedAfterOldButton(page, vector);
            page.reconnect();
            eventually(() -> page.raster().activeCount() == 0);
            assertTrue(page.raster().usedBytes() > 0);
            same(vector, edt(page::paint));
            assertTrue(page.sent().isEmpty());
            same(classic, edt(control::paint));
        } finally {
            page.close();
            control.close();
        }
    }

}
