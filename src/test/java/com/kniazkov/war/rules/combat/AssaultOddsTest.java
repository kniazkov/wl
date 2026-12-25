package com.kniazkov.war.rules.combat;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Проверочные шансы из правил штурма и подготовки выхода из долины. */
final class AssaultOddsTest {
    @Test
    void firstAttackIncludesTempleAndChangesSupportAfterEveryDeath() {
        var pair = List.of(List.of(3, 6));
        assertChance("0.78208", new AssaultOdds(List.of(3, 3), 3).capture(pair));
        assertChance("0.492672", new AssaultOdds(List.of(3, 3, 3), 3).capture(pair));
        var archers = new AssaultOdds(List.of(4, 4), 3);
        assertChance("0.29472", archers.capture(pair));
        assertChance("0.6352", archers.capture(List.of(List.of(4, 7))));
        assertChance("0", new AssaultOdds(List.of(7, 7, 7), 3).capture(pair));
    }

    @Test
    void secondAttackFacesOnlySurvivorsOfTheFirstWave() {
        var spears = Collections.nCopies(8, 3);
        var odds = new AssaultOdds(List.of(5, 5), 5);
        assertChance("0.274251", odds.capture(List.of(spears)).setScale(6, java.math.RoundingMode.HALF_UP));
        assertChance("0.531314", odds.capture(List.of(spears, spears)).setScale(6, java.math.RoundingMode.HALF_UP));
        var blocked = new AssaultOdds(List.of(5, 5, 5, 8, 8, 8), 5);
        assertChance("0", blocked.capture(Collections.nCopies(12, spears)));
        assertThrows(IllegalArgumentException.class, () -> odds.capture(List.of(Collections.nCopies(9, 3))));
    }

    private void assertChance(String expected, BigDecimal actual) {
        assertEquals(new BigDecimal(expected), actual.stripTrailingZeros());
    }
}
