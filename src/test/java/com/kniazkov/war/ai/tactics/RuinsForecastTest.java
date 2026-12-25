package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.ruins.BonusReward;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.ruins.UnitsReward;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.RuinsInspectionView;
import com.kniazkov.war.core.view.library.RuinsEntry;
import com.kniazkov.war.rules.combat.Duel;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Вероятности до обследования и после получения справочника. */
final class RuinsForecastTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final Unit KNIGHT = new Unit(new UnitId(1), TYPES.knight(), Side.RED);

    @Test
    void weighsBothTheRewardAndTheDuelInEightUnknownRuins() {
        var result = RuinsForecast.estimate(KNIGHT, List.of(KNIGHT), RuinsInspectionView.UNKNOWN, 8);
        assertEquals(0.15, result.goldChance(), 1e-12);
        assertEquals(0.475, result.victory(), 1e-12);
    }

    @Test
    void aKnownPurseStillRequiresVictoryAndATieIsLost() {
        var entry = new RuinsEntry(TYPES.wizard(), new GoldReward(1200));
        var result = known(entry);
        assertEquals(0.8, result.victory());
        assertEquals(0.8, result.goldChance());
        assertEquals(960, result.gold());
        assertEquals(0, result.wages());
    }

    @Test
    void distinguishesTreasureFromAlliesWhoNeedWages() {
        var guard = TYPES.dragon();
        var item = known(new RuinsEntry(guard, new BonusReward(Bonus.FLIGHT)));
        assertEquals(0, item.goldChance());
        assertEquals(0, item.wages());
        var units = known(new RuinsEntry(guard, new UnitsReward(guard, 2)));
        assertEquals(0, units.goldChance());
        assertEquals(0.2 * 18, units.spoils());
        assertEquals(0.2 * 2 * guard.salary(), units.wages());
    }

    @Test
    void aCompanionSupportsButDoesNotCommandTheExplorer() {
        var leader = new Unit(new UnitId(2), TYPES.knight(), Side.RED).withBonuses(List.of(Bonus.COMMAND_4));
        var hero = KNIGHT.withBonuses(List.of(Bonus.DEFENSE_5));
        var group = List.of(leader, hero);
        assertEquals(3, Duel.INSTANCE.successfulRolls(hero, group, 9));
        assertEquals(5, Duel.INSTANCE.successfulRolls(leader, group, 9));
        for (int guard = 6; guard <= 9; guard++) {
            var random = new Random(17);
            var expected = new Random(17);
            int wins = Duel.INSTANCE.successfulRolls(hero, group, guard);
            for (int i = 0; i < 32; i++) {
                assertEquals(expected.nextInt(5) >= 5 - wins, Duel.INSTANCE.explores(hero, group, guard, random));
            }
        }
    }

    private RuinsForecast known(RuinsEntry entry) {
        var info = new RuinsInspectionView.Known(entry);
        return RuinsForecast.estimate(KNIGHT, List.of(KNIGHT), info, 8);
    }
}
