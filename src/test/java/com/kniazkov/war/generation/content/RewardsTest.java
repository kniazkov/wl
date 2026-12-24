package com.kniazkov.war.generation.content;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.ruins.BonusReward;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.ruins.UnitsReward;
import com.kniazkov.war.core.unit.UnitCatalog;
import java.util.List;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Две особые награды, неделимый остаток и исчерпание восьми экземпляров неуязвимости. */
final class RewardsTest {
    @Test
    void theTwoSpecialItemsAreUniqueAndAllRemaindersGoToAllies() {
        for (int n : List.of(8, 32, 33, 34)) {
            var contents = new Rewards(new SplittableRandom(98)).draw(ruins(n));
            var prizes = contents.values().stream().map(s -> s.reward()).toList();
            int third = (n - 2) / 3;
            assertEquals(n, contents.size());
            assertEquals(third, prizes.stream().filter(GoldReward.class::isInstance).count());
            assertEquals(third + 2, prizes.stream().filter(BonusReward.class::isInstance).count());
            assertEquals(n - 2 - 2 * third, prizes.stream().filter(UnitsReward.class::isInstance).count());
            for (var bonus : List.of(Bonus.FLIGHT, Bonus.MOVEMENT)) {
                var prize = new BonusReward(bonus);
                var special = contents.values().stream().filter(s -> s.reward().equals(prize)).toList();
                assertEquals(1, special.size());
                assertEquals(UnitCatalog.V1.dragon(), special.getFirst().guard());
            }
            assertThrows(UnsupportedOperationException.class, contents::clear);
        }
    }

    @Test
    void ninthDragonStillGuardsATreasureButCannotOfferInvulnerability() {
        var last = new RandomGenerator() {
            @Override
            public long nextLong() {
                return 0;
            }

            @Override
            public int nextInt(int bound) {
                return bound - 1;
            }

            @Override
            public int nextInt(int origin, int bound) {
                return bound - 1;
            }
        };
        var contents = new Rewards(last).draw(ruins(32));
        var prizes = contents.values().stream().map(s -> s.reward()).toList();
        assertTrue(contents.values().stream().allMatch(s -> s.guard() == UnitCatalog.V1.dragon()));
        assertEquals(8, prizes.stream().filter(new BonusReward(Bonus.INVULNERABILITY)::equals).count());
        assertEquals(10, prizes.stream().filter(new GoldReward(3000)::equals).count());
        assertEquals(10, prizes.stream().filter(new UnitsReward(UnitCatalog.V1.dragon(), 2)::equals).count());
    }

    private List<MapObject> ruins(int size) {
        return IntStream.range(0, size).mapToObj(i -> new MapObject(MapObject.Type.RUINS, new Cell(i, 0))).toList();
    }
}
