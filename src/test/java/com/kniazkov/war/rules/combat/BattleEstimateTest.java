package com.kniazkov.war.rules.combat;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.List;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Контрольные позиции P10 и P45 из описания проходов ИИ. */
final class BattleEstimateTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;

    @Test
    void countsTiesForDefenseAndPricesBothLosses() {
        var line = BattleLine.visible(List.of(TYPES.spearman()), 0);
        var battle = BattleEstimate.calculate(List.of(line), line);
        equal("0.4", battle.victory());
        equal("1.8", battle.loss());
        equal("1.2", battle.damage());
    }

    @Test
    void theSameSurvivorMustWinBothFightsWithoutSupportBetweenDefenses() {
        var line = BattleLine.visible(List.of(TYPES.spearman()), 0);
        var battle = BattleEstimate.calculate(List.of(line), line.followedBy(line));
        // Первая победа с шансом 0,4 открывает вторую дуэль с тем же шансом.
        equal("0.16", battle.victory());
        equal("2.52", battle.loss());
        equal("1.68", battle.damage());
    }

    @Test
    void weakSpearmanAlwaysPrecedesBlessedOne() {
        var weak = new Unit(new UnitId(2), TYPES.spearman(), Side.RED);
        var strong = new Unit(new UnitId(1), TYPES.spearman(), Side.RED).withTempleVisited(new Cell(3, 3));
        var infantry = BattleLine.visible(List.of(TYPES.heavyInfantry()), 0);
        for (var order : List.of(List.of(strong, weak), List.of(weak, strong))) {
            var line = BattleLine.own(order, OptionalInt.empty());
            equal("0.4224", BattleEstimate.calculate(List.of(line), infantry).victory());
        }
    }

    @Test
    void retreatingKnightSpendsOnlyInvulnerability() {
        var cavalry = BattleLine.visible(List.of(TYPES.cavalry(), TYPES.cavalry()), 0);
        var knight = new Unit(new UnitId(1), TYPES.knight(), Side.RED)
                .withBonuses(List.of(Bonus.INVULNERABILITY));
        var defender = BattleLine.own(List.of(knight), OptionalInt.empty());
        var battle = BattleEstimate.calculate(List.of(cavalry), defender);
        equal("0.856", battle.victory());
        equal("4.28", battle.damage());
    }

    @Test
    void commandBonusIsAvailableOnlyInTheFullLine() {
        var knight = new Unit(new UnitId(1), TYPES.knight(), Side.RED).withBonuses(List.of(Bonus.COMMAND_4));
        var own = BattleLine.own(List.of(knight), OptionalInt.empty());
        var visible = BattleLine.visible(List.of(knight.type()), 0);
        equal("0.96", BattleEstimate.calculate(List.of(own), visible).victory());
        equal("0.4", BattleEstimate.calculate(List.of(visible), visible).victory());
    }

    @Test
    void consecutiveWavesFightSurvivorsWithoutSharingSupport() {
        var wall = BattleLine.visible(Collections.nCopies(16, TYPES.heavyInfantry()), 4);
        var wave = BattleLine.visible(Collections.nCopies(8, TYPES.catapult()), 0);
        var expected = List.of("0.0567", "0.3112", "0.6396");
        for (int i = 0; i < expected.size(); i++) {
            var battle = BattleEstimate.calculate(Collections.nCopies(i + 1, wave), wall);
            equal(expected.get(i), battle.victory().setScale(4, RoundingMode.HALF_UP));
        }
    }

    @Test
    void emptyCastleCostsNothingButRequiresAnAttacker() {
        var empty = BattleLine.visible(List.of(), 9);
        var archer = BattleLine.visible(List.of(TYPES.archer()), 0);
        var battle = BattleEstimate.calculate(List.of(archer), empty);
        equal("1", battle.victory());
        equal("0", battle.loss());
        equal("0", battle.damage());
        assertThrows(IllegalArgumentException.class, () -> BattleEstimate.calculate(List.of(), empty));
        assertThrows(IllegalArgumentException.class, () -> BattleEstimate.calculate(List.of(empty), empty));
    }

    private void equal(String expected, BigDecimal actual) {
        assertEquals(new BigDecimal(expected), actual.stripTrailingZeros());
    }
}
